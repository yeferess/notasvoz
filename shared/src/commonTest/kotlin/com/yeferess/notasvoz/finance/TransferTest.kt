package com.yeferess.notasvoz.finance

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** T014: transferencias (FR-006): mueven saldo, no cambian el total ni cuentan como gasto o ingreso. */
class TransferTest {
    private val dec = Period.Month(2025, 12)

    @Test fun dictatedTransferMovesBalance() {
        val e = FinanceEnv()
        e.finance.setInitialBalance(e.acc("Bancolombia"), 200_000)
        e.op("TRANSFERENCIA", 50_000, "Bancolombia", target = "Nequi", category = null)
        assertEquals(150_000, e.balance("Bancolombia"))
        assertEquals(50_000, e.balance("Nequi"))
        assertEquals(200_000, e.total())
    }

    @Test fun manualTransferMovesBalance() {
        val e = FinanceEnv()
        e.finance.transfer(30_000, e.acc("Nequi"), e.acc("Efectivo"), LocalDate(2025, 12, 12), null, e.now)
        assertEquals(-30_000, e.balance("Nequi"))
        assertEquals(30_000, e.balance("Efectivo"))
        assertEquals(0, e.total())
    }

    @Test fun transfersAreNotExpensesOrIncome() {
        val e = FinanceEnv()
        e.op("TRANSFERENCIA", 50_000, "Bancolombia", target = "Nequi", category = null)
        e.finance.transfer(30_000, e.acc("Nequi"), e.acc("Efectivo"), LocalDate(2025, 12, 12), null, e.now)
        val m = e.finance.movementsUpTo(LocalDate(2025, 12, 31))
        assertEquals(0, Ledger.expenses(m, dec))
        assertEquals(0, Ledger.income(m, dec))
    }

    @Test fun manualTransferToSameAccountIsRejected() {
        val e = FinanceEnv()
        val r = e.finance.transfer(1_000, e.acc("Nequi"), e.acc("Nequi"), LocalDate(2025, 12, 12), null, e.now)
        assertEquals(ManualResult.Invalid(ManualError.SAME_ACCOUNT), r)
    }
}
