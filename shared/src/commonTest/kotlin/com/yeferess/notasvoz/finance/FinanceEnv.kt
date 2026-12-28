package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.catalog.CatalogRepository
import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.interpretation.OperationRepository
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** Base en memoria con operaciones escritas directamente, para probar saldos. */
class FinanceEnv {
    val db = createTestDatabase()
    val captures = CaptureRepository(db)
    val finance = FinanceRepository(db)
    val budgets = BudgetRepository(db)
    val catalog = CatalogRepository(db)
    val operations = OperationRepository(db)
    val now: Instant = Instant.fromEpochMilliseconds(1_765_800_000_000) // 2025-12-15

    fun acc(name: String): Long = finance.accounts().first { it.name == name }.id

    fun cat(name: String): Long = db.catalogQueries.selectCategories().executeAsList().first { it.name == name }.id

    /** Inserta una nota con una operación; devuelve el id de la operación. */
    fun op(
        type: String, amount: Long?, account: String?, date: String? = "2025-12-10",
        state: String = "ACCEPTED", target: String? = null, category: String? = "Comida",
    ): Long {
        val c = captures.insert(CaptureSource.KEYBOARD, CaptureStatus.PROCESSED, "x", createdAt = now)
        db.interpretationQueries.insertOperation(
            capture_id = c, position = 0, type = type, amount = amount, account = account, target_account = target,
            category = category, category_is_new = 0, description = null, date = date, time = null, recurrence = null,
            confidence = 0.9, missing = "", review_state = state, review_changed_at = 1,
        )
        return db.interpretationQueries.selectOperationsForCapture(c).executeAsList().single().id
    }

    fun balance(account: String, upTo: LocalDate = LocalDate(2025, 12, 31)) = finance.balance(acc(account), upTo)

    fun total(upTo: LocalDate = LocalDate(2025, 12, 31)): Long {
        val s = finance.snapshot(upTo)
        return Ledger.total(s.accounts, s.movements, upTo)
    }
}
