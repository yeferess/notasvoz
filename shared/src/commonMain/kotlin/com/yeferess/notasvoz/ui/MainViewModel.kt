package com.yeferess.notasvoz.ui

import androidx.lifecycle.ViewModel
import com.yeferess.notasvoz.capture.CaptureService
import com.yeferess.notasvoz.capture.EditResult
import com.yeferess.notasvoz.catalog.CatalogEntry
import com.yeferess.notasvoz.catalog.CatalogError
import com.yeferess.notasvoz.catalog.CatalogKind
import com.yeferess.notasvoz.catalog.CatalogRepository
import com.yeferess.notasvoz.interpretation.ConfirmResult
import com.yeferess.notasvoz.interpretation.FieldIssue
import com.yeferess.notasvoz.interpretation.InterpretationCoordinator
import com.yeferess.notasvoz.interpretation.InterpretationRunner
import com.yeferess.notasvoz.interpretation.OperationRepository
import com.yeferess.notasvoz.interpretation.model.Operation
import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState
import com.yeferess.notasvoz.finance.Currency
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

/** Inicio abre la app (FR-016); Movimientos reemplaza a Registradas (FR-017). */
enum class MainTab { HOME, INBOX, REVIEW, MOVEMENTS }

/** Campos de la tarjeta tal como los escribe el usuario (texto libre hasta confirmar). */
data class CardForm(
    val type: OperationType,
    val amount: String,
    val account: String?,
    val targetAccount: String?,
    val category: String?,
    val categoryIsNew: Boolean,
    val description: String,
    val date: String,
    val time: String,
)

/** Tarjeta de una operación (contracts/ui-tabs.md). */
data class CardUi(
    val operation: Operation,
    val form: CardForm,
    /** Faltantes del servicio, nombres que ya no existen (FR-023) o errores al confirmar (FR-011). */
    val issues: Set<FieldIssue> = emptySet(),
    val missing: List<String> = emptyList(),
    val editingTranscript: String? = null,
)

data class CatalogUi(
    val accounts: List<CatalogEntry> = emptyList(),
    val categories: List<CatalogEntry> = emptyList(),
    val error: CatalogError? = null,
)

data class MainUiState(
    val tab: MainTab = MainTab.HOME,
    val review: List<Operation> = emptyList(),
    val registered: List<Operation> = emptyList(),
    val showNotes: Boolean = false,
    val card: CardUi? = null,
    /** Tarjeta que espera a que el usuario termine de grabar o escribir (FR-015). */
    val queuedCardId: Long? = null,
    /** Nota cuya reinterpretación espera confirmación (FR-017). */
    val confirmReinterpret: Long? = null,
    /** Descartar una operación ya registrada pide confirmación (FR-014). */
    val confirmDiscard: Boolean = false,
    val settingsOpen: Boolean = false,
    val catalog: CatalogUi = CatalogUi(),
) {
    val reviewCount: Int get() = review.size
    /** Filtro "Notas" de Movimientos: notas y recordatorios, que no son movimientos (FR-017). */
    val visibleRegistered: List<Operation>
        get() = registered.filter { (it.draft.type == OperationType.NOTA || it.draft.type == OperationType.RECORDATORIO) == showNotes }
}

/**
 * Pestañas, tarjeta y Ajustes (research R12): todo el estado de navegación vive aquí, sin
 * librería de navegación.
 */
class MainViewModel(
    private val operations: OperationRepository,
    private val catalog: CatalogRepository,
    private val interpretation: InterpretationCoordinator,
    runner: InterpretationRunner,
    private val service: CaptureService,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    /** Moneda vigente: montos de la tarjeta en su unidad (feature 3, FR-019). */
    private val currency: () -> Currency = { Currency.DEFAULT },
) : ViewModel(scope) {
    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var accounts: List<String> = emptyList()
    private var categories: List<String> = emptyList()

    init {
        operations.observe(listOf(ReviewState.PENDING_REVIEW), io)
            .onEach { l -> _state.update { it.copy(review = l) } }
            .launchIn(scope)
        operations.observe(listOf(ReviewState.AUTO_UNREVIEWED, ReviewState.ACCEPTED), io)
            .onEach { l -> _state.update { it.copy(registered = l) } }
            .launchIn(scope)
        combine(catalog.observe(CatalogKind.ACCOUNT, io), catalog.observe(CatalogKind.CATEGORY, io)) { a, c -> a to c }
            .onEach { (a, c) ->
                // Solo las activas valen al confirmar (FR-023).
                accounts = a.filterNot { it.archived }.map { it.name }
                categories = c.filterNot { it.archived }.map { it.name }
                _state.update { it.copy(catalog = it.catalog.copy(accounts = a, categories = c)) }
            }
            .launchIn(scope)
        // Al terminar una interpretación con la app abierta, su tarjeta (FR-015).
        runner.interpreted.onEach(::onInterpreted).launchIn(scope)
    }

    fun onSelectTab(tab: MainTab) = _state.update { it.copy(tab = tab) }

    fun onToggleNotes() = _state.update { it.copy(showNotes = !it.showNotes) }

    // ------------------------------------------------------------ tarjeta

    /** Solo se abre si algo quedó por revisar; las autoguardadas no interrumpen (FR-015). */
    private suspend fun onInterpreted(captureId: Long) {
        val ops = withContext(io) { operations.forCapture(captureId) }
        val first = ops.firstOrNull { it.reviewState == ReviewState.PENDING_REVIEW } ?: return
        _state.update { if (it.card == null) it.copy(queuedCardId = first.id) else it }
    }

    /** La UI avisa si el usuario graba o escribe; la tarjeta en espera se abre al terminar (FR-015). */
    fun onCapturingChanged(capturing: Boolean) {
        val queued = _state.value.queuedCardId ?: return
        if (capturing) return
        _state.update { it.copy(queuedCardId = null) }
        openCard(queued)
    }

    /** Desde una lista o desde "Editar" de la notificación (FR-014). */
    fun openCard(operationId: Long) {
        scope.launch {
            val op = withContext(io) { operations.get(operationId) } ?: return@launch
            val issues = OperationRepository.staleNames(op.draft, accounts, categories)
            _state.update { it.copy(card = CardUi(op, formOf(op.draft, currency()), issues = issues, missing = op.draft.missing)) }
        }
    }

    fun onOpenRegistered() = _state.update { it.copy(tab = MainTab.MOVEMENTS) }

    fun closeCard() = _state.update { it.copy(card = null) }

    fun onFormChange(form: CardForm) = _state.update { s -> s.copy(card = s.card?.copy(form = form)) }

    fun onConfirm() {
        val card = _state.value.card ?: return
        val f = card.form
        val amount = f.amount.trim().takeIf { it.isNotEmpty() }?.let { currency().parseInput(it) ?: -1L }
        val draft = OperationDraft(
            type = f.type,
            amount = amount,
            account = f.account,
            targetAccount = f.targetAccount.takeIf { f.type == OperationType.TRANSFERENCIA },
            category = f.category?.trim()?.takeIf { it.isNotEmpty() },
            categoryIsNew = f.categoryIsNew,
            description = f.description.trim().takeIf { it.isNotEmpty() },
            date = f.date.trim().takeIf { it.isNotEmpty() },
            time = f.time.trim().takeIf { it.isNotEmpty() },
            recurrence = card.operation.draft.recurrence,
            confidence = card.operation.draft.confidence,
            missing = emptyList(),
        )
        scope.launch {
            val r = withContext(io) { operations.confirm(card.operation.id, draft, accounts, categories, clock.now()) }
            if (r == ConfirmResult.Confirmed && draft.categoryIsNew && draft.category != null &&
                (draft.type == OperationType.GASTO || draft.type == OperationType.INGRESO)
            ) {
                // Una categoría nueva aceptada entra a la lista con el tipo de la operación (FR-010, FR-011).
                withContext(io) { catalog.ensureCategory(draft.category, draft.type.name) }
            }
            when (r) {
                ConfirmResult.Confirmed, ConfirmResult.NotFound -> closeCard()
                is ConfirmResult.Invalid -> _state.update { s -> s.copy(card = s.card?.copy(issues = r.issues)) }
            }
        }
    }

    /** Por revisar: descarta enseguida. Registradas: primero pide confirmar. */
    fun onDiscardOperation() {
        val op = _state.value.card?.operation ?: return
        if (op.reviewState == ReviewState.PENDING_REVIEW) {
            cardAction { operations.discard(it, clock.now()) }
        } else {
            _state.update { it.copy(confirmDiscard = true) }
        }
    }

    fun onConfirmDiscard() {
        _state.update { it.copy(confirmDiscard = false) }
        cardAction { operations.discard(it, clock.now()) }
    }

    fun onCancelDiscard() = _state.update { it.copy(confirmDiscard = false) }

    fun onReturnToReview() = cardAction { operations.returnToReview(it, clock.now()) }

    private fun cardAction(block: (Long) -> Unit) {
        val id = _state.value.card?.operation?.id ?: return
        scope.launch {
            withContext(io) { block(id) }
            closeCard()
        }
    }

    fun onEditTranscript() = _state.update { s ->
        s.copy(card = s.card?.copy(editingTranscript = s.card.operation.captureText.orEmpty()))
    }

    fun onTranscriptChange(text: String) = _state.update { s -> s.copy(card = s.card?.copy(editingTranscript = text)) }

    /** Corrige el texto de una nota procesada; no la devuelve a la Bandeja (FR-017). */
    fun onSaveTranscript() {
        val card = _state.value.card ?: return
        val text = card.editingTranscript ?: return
        scope.launch {
            if (service.editProcessedText(card.operation.captureId, text) == EditResult.Saved) {
                _state.update { s ->
                    s.copy(card = s.card?.copy(editingTranscript = null, operation = s.card.operation.copy(captureText = text.trim())))
                }
            }
        }
    }

    // ------------------------------------------------------------ volver a interpretar (FR-017)

    fun onReinterpret() {
        val captureId = _state.value.card?.operation?.captureId ?: return
        scope.launch {
            if (interpretation.needsConfirmToReinterpret(captureId)) {
                _state.update { it.copy(confirmReinterpret = captureId) }
            } else {
                reinterpret(captureId)
            }
        }
    }

    fun onConfirmReinterpret() {
        val id = _state.value.confirmReinterpret ?: return
        _state.update { it.copy(confirmReinterpret = null) }
        scope.launch { reinterpret(id) }
    }

    fun onCancelReinterpret() = _state.update { it.copy(confirmReinterpret = null) }

    private suspend fun reinterpret(captureId: Long) {
        closeCard()
        interpretation.interpretNow(captureId)
    }

    // ------------------------------------------------------------ Ajustes (FR-022)

    fun onOpenSettings() = _state.update { it.copy(settingsOpen = true) }

    fun onCloseSettings() = _state.update { it.copy(settingsOpen = false, catalog = it.catalog.copy(error = null)) }

    companion object {
        fun formOf(d: OperationDraft, currency: Currency = Currency.DEFAULT) = CardForm(
            type = d.type,
            amount = d.amount?.let(currency::toInput).orEmpty(),
            account = d.account,
            targetAccount = d.targetAccount,
            category = d.category,
            categoryIsNew = d.categoryIsNew,
            description = d.description.orEmpty(),
            date = d.date.orEmpty(),
            time = d.time.orEmpty(),
        )
    }
}
