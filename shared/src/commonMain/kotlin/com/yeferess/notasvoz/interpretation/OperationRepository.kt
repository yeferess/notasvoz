package com.yeferess.notasvoz.interpretation

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.db.SelectOneWithCapture
import com.yeferess.notasvoz.db.SelectWithCapture
import com.yeferess.notasvoz.interpretation.contract.ContractValidator
import com.yeferess.notasvoz.interpretation.model.Operation
import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState
import com.yeferess.notasvoz.interpretation.model.ValidInterpretation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import com.yeferess.notasvoz.db.Operation as OperationRow

/** Campo que no pasa la validación al confirmar (FR-011) o cuyo nombre ya no existe (FR-023). */
enum class FieldIssue { TYPE, AMOUNT, ACCOUNT, TARGET_ACCOUNT, CATEGORY, DATE, TIME }

sealed interface ConfirmResult {
    data object Confirmed : ConfirmResult
    data class Invalid(val issues: Set<FieldIssue>) : ConfirmResult
    data object NotFound : ConfirmResult
}

/** Interpretaciones y operaciones guardadas, y sus transiciones (data-model.md). */
class OperationRepository(private val db: NotasVozDatabase) {
    private val q get() = db.interpretationQueries

    /**
     * Reemplaza la interpretación de una nota (FR-012, FR-017). Debe llamarse dentro de la
     * transacción que también saca la nota de la cola.
     */
    fun replaceInterpretation(
        captureId: Long,
        valid: ValidInterpretation,
        now: Instant,
        /** Fecha local de la nota para las operaciones sin fecha (FR-022, research R3). */
        noteDate: LocalDate? = null,
        /**
         * Hora local de la nota ("HH:MM"): la reciben las operaciones sin hora del mismo día de la nota,
         * salvo los recordatorios, cuya hora es la del aviso (hallazgo del teléfono, 2026-12-28).
         */
        noteTime: String? = null,
        /** Cuentas activas para FR-023; nulo = no se comprueba. */
        accounts: List<String>? = null,
        /** 10^decimales de la moneda: la IA da unidades enteras (research R6, FR-004). */
        unitFactor: Long = 1,
        /**
         * Categorías activas: una categoría "nueva" que ya existe (sin importar mayúsculas) se usa tal cual; una que
         * no existe va a revisión para que el usuario la acepte (spec 2b, US3 escenario 4). Nulo = no se comprueba.
         */
        categories: List<String>? = null,
    ) {
        q.deleteOperationsForCapture(captureId)
        q.upsertInterpretation(
            captureId, valid.contractVersion.toLong(), valid.provider, valid.model,
            if (valid.incomplete) 1L else 0L, now.toEpochMilliseconds(),
        )
        valid.operations.forEachIndexed { i, op ->
            val existing = if (op.categoryIsNew && op.category != null) {
                categories?.firstOrNull { it.equals(op.category, ignoreCase = true) }
            } else null
            val isNew = op.categoryIsNew && existing == null
            val base = ReviewRules.initialState(op, valid.incomplete, accounts)
            val state = if (isNew && categories != null && base == ReviewState.AUTO_UNREVIEWED) ReviewState.PENDING_REVIEW else base
            val issue = accounts?.let { ReviewRules.moneyIssue(op, it) }
            val missing = if (issue != null && issue !in op.missing) op.missing + issue else op.missing
            q.insertOperation(
                capture_id = captureId,
                position = i.toLong(),
                type = op.type.name,
                amount = op.amount?.let { it * unitFactor },
                account = op.account,
                target_account = op.targetAccount,
                category = existing ?: op.category,
                category_is_new = if (isNew) 1L else 0L,
                description = op.description,
                date = op.date ?: noteDate?.toString(),
                time = op.time ?: noteTime?.takeIf {
                    op.type != OperationType.RECORDATORIO && (op.date == null || op.date == noteDate?.toString())
                },
                recurrence = op.recurrence,
                confidence = op.confidence,
                missing = missing.joinToString(","),
                review_state = state.name,
                review_changed_at = now.toEpochMilliseconds(),
            )
        }
    }

    fun hasInterpretation(captureId: Long): Boolean = q.selectInterpretation(captureId).executeAsOneOrNull() != null

    fun forCapture(captureId: Long): List<Operation> = q.selectOperationsForCapture(captureId).executeAsList().map(::toDomain)

    fun get(id: Long): Operation? = q.selectOneWithCapture(id).executeAsOneOrNull()?.let(::toDomain)

    fun observe(states: Collection<ReviewState>, context: CoroutineContext = Dispatchers.Default): Flow<List<Operation>> =
        q.selectWithCapture(states.map { it.name }).asFlow().mapToList(context).map { l -> l.map(::toDomain) }

    fun observeCount(state: ReviewState, context: CoroutineContext = Dispatchers.Default): Flow<Long> =
        q.countByState(state.name).asFlow().mapToOne(context)

    fun byState(vararg states: ReviewState): List<Operation> =
        q.selectWithCapture(states.map { it.name }).executeAsList().map(::toDomain)

    /** Si el usuario ya aceptó o descartó alguna operación de la nota (FR-017: pedir confirmación). */
    fun hasUserDecisions(captureId: Long): Boolean = q.countUserTouched(captureId).executeAsOne() > 0

    /**
     * Confirma una operación, con o sin correcciones (FR-010, FR-011, FR-014). Valida con las
     * reglas del contrato y las listas actuales.
     */
    fun confirm(id: Long, edited: OperationDraft?, accounts: List<String>, categories: List<String>, now: Instant): ConfirmResult =
        db.transactionWithResult {
            val current = q.selectOperation(id).executeAsOneOrNull()?.let(::toDomain) ?: return@transactionWithResult ConfirmResult.NotFound
            if (current.reviewState == ReviewState.DISCARDED) return@transactionWithResult ConfirmResult.NotFound
            val d = edited ?: current.draft
            val issues = validate(d, accounts, categories)
            if (issues.isNotEmpty()) return@transactionWithResult ConfirmResult.Invalid(issues)
            q.updateFields(
                type = d.type.name, amount = d.amount, account = d.account, target_account = d.targetAccount,
                category = d.category, category_is_new = if (d.categoryIsNew) 1L else 0L, description = d.description,
                date = d.date, time = d.time, missing = "", review_state = ReviewState.ACCEPTED.name,
                review_changed_at = now.toEpochMilliseconds(), id = id,
            )
            ConfirmResult.Confirmed
        }

    fun discard(id: Long, now: Instant) =
        setState(id, ReviewState.DISCARDED, now, from = setOf(ReviewState.PENDING_REVIEW, ReviewState.AUTO_UNREVIEWED, ReviewState.ACCEPTED))

    /** Deshacer (notificación) o Devolver a revisión (FR-014). */
    fun returnToReview(id: Long, now: Instant) =
        setState(id, ReviewState.PENDING_REVIEW, now, from = setOf(ReviewState.AUTO_UNREVIEWED, ReviewState.ACCEPTED))

    fun undo(id: Long, now: Instant) = returnToReview(id, now)

    private fun setState(id: Long, to: ReviewState, now: Instant, from: Set<ReviewState>): Boolean = db.transactionWithResult {
        val current = q.selectOperation(id).executeAsOneOrNull() ?: return@transactionWithResult false
        if (ReviewState.valueOf(current.review_state) !in from) return@transactionWithResult false
        q.updateReviewState(to.name, now.toEpochMilliseconds(), id)
        true
    }

    fun unnotifiedAuto(): List<Operation> = q.selectUnnotifiedAuto().executeAsList().map(::toDomain)

    fun markNotified(ids: Collection<Long>) {
        if (ids.isNotEmpty()) q.markNotified(ids)
    }

    companion object {
        private val NEEDS_AMOUNT_AND_ACCOUNT = setOf(OperationType.GASTO, OperationType.INGRESO, OperationType.TRANSFERENCIA)

        /** Reglas del contrato para aceptar una operación (FR-011) con las listas actuales (FR-023). */
        fun validate(d: OperationDraft, accounts: List<String>, categories: List<String>): Set<FieldIssue> {
            val acc = accounts.map { it.lowercase() }.toSet()
            val cats = categories.map { it.lowercase() }.toSet()
            val issues = mutableSetOf<FieldIssue>()
            if (d.type in NEEDS_AMOUNT_AND_ACCOUNT) {
                if (d.amount == null || d.amount <= 0) issues += FieldIssue.AMOUNT
                if (d.account == null || d.account.lowercase() !in acc) issues += FieldIssue.ACCOUNT
            } else {
                if (d.amount != null && d.amount <= 0) issues += FieldIssue.AMOUNT
                if (d.account != null && d.account.lowercase() !in acc) issues += FieldIssue.ACCOUNT
            }
            if (d.type == OperationType.TRANSFERENCIA) {
                val t = d.targetAccount
                if (t == null || t.lowercase() !in acc || t.equals(d.account, ignoreCase = true)) issues += FieldIssue.TARGET_ACCOUNT
            } else if (d.targetAccount != null) {
                issues += FieldIssue.TARGET_ACCOUNT
            }
            d.category?.let { c ->
                val bad = c.isBlank() || c.length > 40 || (!d.categoryIsNew && c.lowercase() !in cats)
                if (bad) issues += FieldIssue.CATEGORY
            }
            if (d.type == OperationType.RECORDATORIO && d.date == null) issues += FieldIssue.DATE
            if (d.date != null && !ContractValidator.isRealDate(d.date)) issues += FieldIssue.DATE
            if (d.time != null && !ContractValidator.isTime(d.time)) issues += FieldIssue.TIME
            return issues
        }

        /** Campos de una operación cuyo nombre ya no está en las listas (FR-023), para resaltarlos. */
        fun staleNames(d: OperationDraft, accounts: List<String>, categories: List<String>): Set<FieldIssue> {
            val acc = accounts.map { it.lowercase() }.toSet()
            val cats = categories.map { it.lowercase() }.toSet()
            return buildSet {
                if (d.account != null && d.account.lowercase() !in acc) add(FieldIssue.ACCOUNT)
                if (d.targetAccount != null && d.targetAccount.lowercase() !in acc) add(FieldIssue.TARGET_ACCOUNT)
                if (d.category != null && !d.categoryIsNew && d.category.lowercase() !in cats) add(FieldIssue.CATEGORY)
            }
        }

        private fun draftOf(
            type: String, amount: Long?, account: String?, target: String?, category: String?, isNew: Long,
            description: String?, date: String?, time: String?, recurrence: String?, confidence: Double, missing: String,
        ) = OperationDraft(
            type = OperationType.valueOf(type), amount = amount, account = account, targetAccount = target,
            category = category, categoryIsNew = isNew != 0L, description = description, date = date, time = time,
            recurrence = recurrence, confidence = confidence,
            missing = missing.split(',').filter { it.isNotBlank() },
        )

        internal fun toDomain(r: OperationRow) = Operation(
            id = r.id, captureId = r.capture_id, position = r.position.toInt(),
            draft = draftOf(r.type, r.amount, r.account, r.target_account, r.category, r.category_is_new, r.description, r.date, r.time, r.recurrence, r.confidence, r.missing),
            reviewState = ReviewState.valueOf(r.review_state),
            reviewChangedAt = Instant.fromEpochMilliseconds(r.review_changed_at),
            notified = r.notified != 0L,
        )

        internal fun toDomain(r: SelectWithCapture) = Operation(
            id = r.id, captureId = r.capture_id, position = r.position.toInt(),
            draft = draftOf(r.type, r.amount, r.account, r.target_account, r.category, r.category_is_new, r.description, r.date, r.time, r.recurrence, r.confidence, r.missing),
            reviewState = ReviewState.valueOf(r.review_state),
            reviewChangedAt = Instant.fromEpochMilliseconds(r.review_changed_at),
            notified = r.notified != 0L,
            captureText = r.capture_text, captureAudio = r.capture_audio,
            captureCreatedAt = Instant.fromEpochMilliseconds(r.capture_created_at),
        )

        internal fun toDomain(r: SelectOneWithCapture) = Operation(
            id = r.id, captureId = r.capture_id, position = r.position.toInt(),
            draft = draftOf(r.type, r.amount, r.account, r.target_account, r.category, r.category_is_new, r.description, r.date, r.time, r.recurrence, r.confidence, r.missing),
            reviewState = ReviewState.valueOf(r.review_state),
            reviewChangedAt = Instant.fromEpochMilliseconds(r.review_changed_at),
            notified = r.notified != 0L,
            captureText = r.capture_text, captureAudio = r.capture_audio,
            captureCreatedAt = Instant.fromEpochMilliseconds(r.capture_created_at),
        )
    }
}
