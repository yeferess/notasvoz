package com.yeferess.notasvoz.finance

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.finance.model.AccountInfo
import com.yeferess.notasvoz.finance.model.Movement
import com.yeferess.notasvoz.finance.model.MovementKind
import com.yeferess.notasvoz.finance.model.MovementSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.datetime.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant
import com.yeferess.notasvoz.db.Account as AccountRow
import com.yeferess.notasvoz.db.Movement as MovementRow

/** Resultado de crear o editar un movimiento manual (FR-021, FR-008). */
sealed interface ManualResult {
    data object Saved : ManualResult
    /** El ajuste no cambia el saldo: no se crea nada. */
    data object NoChange : ManualResult
    data class Invalid(val reason: ManualError) : ManualResult
}

enum class ManualError { AMOUNT, SAME_ACCOUNT, ACCOUNT, DESCRIPTION }

/** Lo que el dashboard y Movimientos necesitan leer de una vez. */
data class FinanceSnapshot(val accounts: List<AccountInfo>, val movements: List<Movement>)

/** Movimientos (vista `movement`), saldos y movimientos manuales (research R1, R5). */
class FinanceRepository(private val db: NotasVozDatabase) {
    private val fq get() = db.financeQueries
    private val cq get() = db.catalogQueries

    fun accounts(): List<AccountInfo> = cq.selectAccounts().executeAsList().map(::toAccount)

    fun movementsUpTo(date: LocalDate): List<Movement> = fq.selectMovementsUpTo(date.toString()).executeAsList().map(::toMovement)

    fun snapshot(upTo: LocalDate): FinanceSnapshot = db.transactionWithResult { FinanceSnapshot(accounts(), movementsUpTo(upTo)) }

    /** Se vuelve a emitir al cambiar operaciones, cuentas o movimientos manuales. */
    fun observe(upTo: LocalDate, context: CoroutineContext = Dispatchers.Default): Flow<FinanceSnapshot> =
        combine(
            cq.selectAccounts().asFlow().mapToList(context),
            fq.selectMovementsUpTo(upTo.toString()).asFlow().mapToList(context),
        ) { a, m -> FinanceSnapshot(a.map(::toAccount), m.map(::toMovement)) }

    /**
     * Emite cada vez que cambian operaciones, cuentas, categorías, topes, movimientos manuales o la
     * moneda. Las consultas no se ejecutan: solo sirven de aviso.
     */
    fun changes(): Flow<Unit> = merge(
        cq.selectAccounts().asFlow(),
        cq.selectCategories().asFlow(),
        fq.selectBudgets().asFlow(),
        fq.selectManual(-1).asFlow(),
        db.interpretationQueries.countByState("ACCEPTED").asFlow(),
        db.settingsQueries.get("currency").asFlow(),
    ).map { }

    fun balance(accountId: Long, upTo: LocalDate): Long {
        val s = snapshot(upTo)
        val acc = s.accounts.firstOrNull { it.id == accountId } ?: return 0
        return Ledger.balance(acc, s.movements, upTo)
    }

    /** "Saldo de hoy": guarda el saldo inicial que lo produce (FR-007). */
    fun setTodayBalance(accountId: Long, todayBalance: Long, today: LocalDate): Boolean {
        if (todayBalance !in -Currency.MAX..Currency.MAX) return false
        db.transaction {
            val initial = Ledger.initialFromToday(accountId, todayBalance, movementsUpTo(today), today)
            cq.setInitialBalance(initial, accountId)
        }
        return true
    }

    fun setInitialBalance(accountId: Long, initial: Long): Boolean {
        if (initial !in -Currency.MAX..Currency.MAX) return false
        cq.setInitialBalance(initial, accountId)
        return true
    }

    /** Ajuste a un saldo real en [date]: guarda la diferencia (FR-008, D2). */
    fun adjustTo(accountId: Long, realBalance: Long, date: LocalDate, description: String?, now: Instant): ManualResult =
        db.transactionWithResult {
            if (realBalance !in -Currency.MAX..Currency.MAX) return@transactionWithResult ManualResult.Invalid(ManualError.AMOUNT)
            val acc = accounts().firstOrNull { it.id == accountId } ?: return@transactionWithResult ManualResult.Invalid(ManualError.ACCOUNT)
            val diff = realBalance - Ledger.balance(acc, movementsUpTo(date), date)
            if (diff == 0L) return@transactionWithResult ManualResult.NoChange
            insert(MovementKind.AJUSTE, diff, accountId, null, date, description, now)
        }

    fun transfer(amount: Long, from: Long, to: Long, date: LocalDate, description: String?, now: Instant): ManualResult =
        db.transactionWithResult { insert(MovementKind.TRANSFERENCIA, amount, from, to, date, description, now) }

    /** Edita un ajuste (por su diferencia) o una transferencia manual. */
    fun updateManual(id: Long, amount: Long, account: Long, target: Long?, date: LocalDate, description: String?): ManualResult =
        db.transactionWithResult {
            val row = fq.selectManual(id).executeAsOneOrNull() ?: return@transactionWithResult ManualResult.Invalid(ManualError.ACCOUNT)
            val kind = MovementKind.valueOf(row.kind)
            validate(kind, amount, account, if (kind == MovementKind.TRANSFERENCIA) target else null, description)?.let {
                return@transactionWithResult ManualResult.Invalid(it)
            }
            fq.updateManual(amount, account, if (kind == MovementKind.TRANSFERENCIA) target else null, date.toString(), description?.trim()?.ifEmpty { null }, id)
            ManualResult.Saved
        }

    fun deleteManual(id: Long) = fq.deleteManual(id)

    /** Hay algún movimiento (de nota o manual): la moneda queda fija (FR-018). */
    fun hasMovements(): Boolean = fq.countMovements().executeAsOne() > 0

    fun manual(id: Long): Movement? = fq.selectManual(id).executeAsOneOrNull()?.let {
        Movement(
            MovementSource.MANUAL, it.id, MovementKind.valueOf(it.kind), it.amount, it.account_id, it.target_account_id,
            null, it.description, LocalDate.parse(it.date), false, null,
        )
    }

    private fun insert(kind: MovementKind, amount: Long, account: Long, target: Long?, date: LocalDate, description: String?, now: Instant): ManualResult {
        validate(kind, amount, account, target, description)?.let { return ManualResult.Invalid(it) }
        fq.insertManual(kind.name, amount, account, target, date.toString(), description?.trim()?.ifEmpty { null }, now.toEpochMilliseconds())
        return ManualResult.Saved
    }

    private fun validate(kind: MovementKind, amount: Long, account: Long, target: Long?, description: String?): ManualError? {
        val ids = accounts().map { it.id }.toSet()
        if (amount == 0L || amount !in -Currency.MAX..Currency.MAX) return ManualError.AMOUNT
        if (account !in ids) return ManualError.ACCOUNT
        if ((description?.trim()?.length ?: 0) > 200) return ManualError.DESCRIPTION
        if (kind == MovementKind.TRANSFERENCIA) {
            if (amount < 0) return ManualError.AMOUNT
            if (target == null || target !in ids) return ManualError.ACCOUNT
            if (target == account) return ManualError.SAME_ACCOUNT
        }
        return null
    }

    companion object {
        internal fun toAccount(r: AccountRow) =
            AccountInfo(r.id, r.name, r.initial_balance, r.archived != 0L, r.initial_balance_edited != 0L)

        internal fun toMovement(r: MovementRow) = Movement(
            source = MovementSource.valueOf(r.source),
            sourceId = r.source_id,
            kind = MovementKind.valueOf(r.kind),
            amount = r.amount,
            accountId = r.account_id,
            targetAccountId = r.target_account_id,
            categoryId = r.category_id,
            description = r.description,
            date = LocalDate.parse(r.date),
            unreviewed = r.unreviewed != 0L,
            captureId = r.capture_id,
        )
    }
}
