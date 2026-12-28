package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ValidInterpretation
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** T013: saldos desde la vista `movement` (US1, FR-001, FR-002, FR-005, contracts/money-rules.md). */
class BalanceTest {
    @Test fun expenseLowersAndIncomeRaises() {
        val e = FinanceEnv()
        e.finance.setInitialBalance(e.acc("Nequi"), 100_000)
        e.op("GASTO", 15_000, "Nequi")
        e.op("INGRESO", 50_000, "Nequi", category = "Salario")
        assertEquals(135_000, e.balance("Nequi"))
    }

    @Test fun pendingAndDiscardedDoNotCount() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi", state = "PENDING_REVIEW")
        e.op("GASTO", 20_000, "Nequi", state = "DISCARDED")
        e.op("GASTO", 5_000, "Nequi", state = "AUTO_UNREVIEWED")
        assertEquals(-5_000, e.balance("Nequi"))
    }

    @Test fun discardingRemovesTheMovement() {
        val e = FinanceEnv()
        val id = e.op("GASTO", 15_000, "Nequi")
        e.operations.discard(id, e.now)
        assertEquals(0, e.balance("Nequi"))
    }

    @Test fun editingAmountAccountAndDateIsReflected() {
        val e = FinanceEnv()
        val id = e.op("GASTO", 15_000, "Nequi", date = "2025-12-10")
        val accounts = e.catalog.accounts()
        val cats = e.catalog.categories()
        val base = e.operations.get(id)!!.draft
        e.operations.confirm(id, base.copy(amount = 20_000), accounts, cats, e.now)
        assertEquals(-20_000, e.balance("Nequi"))
        e.operations.confirm(id, base.copy(amount = 20_000, account = "Efectivo"), accounts, cats, e.now)
        assertEquals(0, e.balance("Nequi"))
        assertEquals(-20_000, e.balance("Efectivo"))
        // Cambiar la fecha a enero: deja de contar en diciembre.
        e.operations.confirm(id, base.copy(amount = 20_000, account = "Efectivo", date = "2026-01-05"), accounts, cats, e.now)
        assertEquals(0, e.balance("Efectivo", LocalDate(2025, 12, 31)))
        assertEquals(-20_000, e.balance("Efectivo", LocalDate(2026, 1, 31)))
    }

    @Test fun reinterpretingWithAnotherTypeReplacesTheMovement() {
        val e = FinanceEnv()
        val id = e.op("GASTO", 15_000, "Nequi")
        val capture = e.operations.get(id)!!.captureId
        val ingreso = OperationDraft(OperationType.INGRESO, 15_000, "Nequi", null, "Salario", false, null, "2025-12-10", null, null, 0.95, emptyList())
        e.operations.replaceInterpretation(capture, ValidInterpretation(listOf(ingreso), false, "p", "m", 1), e.now)
        assertEquals(15_000, e.balance("Nequi"))
        assertEquals(1, e.finance.movementsUpTo(LocalDate(2025, 12, 31)).size)
    }

    @Test fun balanceAtEndOfPeriodIgnoresLaterMovements() {
        val e = FinanceEnv()
        e.op("GASTO", 10_000, "Nequi", date = "2025-11-30")
        e.op("GASTO", 3_000, "Nequi", date = "2025-12-01")
        assertEquals(-10_000, e.balance("Nequi", LocalDate(2025, 11, 30)))
        assertEquals(-13_000, e.balance("Nequi", LocalDate(2025, 12, 31)))
    }

    @Test fun nameMatchIgnoresCase() {
        val e = FinanceEnv()
        e.op("GASTO", 7_000, "nequi")
        assertEquals(-7_000, e.balance("Nequi"))
    }

    @Test fun archivedAccountStillCountsInTotal() {
        val e = FinanceEnv()
        e.finance.setInitialBalance(e.acc("Daviplata"), 30_000)
        e.db.catalogQueries.setAccountArchived(1, e.acc("Daviplata"))
        assertEquals(30_000, e.total())
    }

    @Test fun todayBalanceSetsInitial() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi", date = "2025-12-10")
        e.finance.setTodayBalance(e.acc("Nequi"), 85_000, LocalDate(2025, 12, 15))
        assertEquals(100_000, e.finance.accounts().first { it.name == "Nequi" }.initialBalance)
        assertEquals(85_000, e.balance("Nequi", LocalDate(2025, 12, 15)))
    }
}
