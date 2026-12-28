package com.yeferess.notasvoz.finance

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** T042: transferencias manuales (FR-021) y "Saldo de hoy" (FR-007). */
class ManualMovementTest {
    private val d = LocalDate(2025, 12, 15)

    @Test fun editAndDeleteTransfer() {
        val e = FinanceEnv()
        e.finance.transfer(30_000, e.acc("Nequi"), e.acc("Efectivo"), d, "retiro", e.now)
        val id = e.finance.movementsUpTo(d).single().sourceId
        assertEquals(ManualResult.Saved, e.finance.updateManual(id, 40_000, e.acc("Nequi"), e.acc("Bancolombia"), d, "otro"))
        assertEquals(-40_000, e.balance("Nequi", d))
        assertEquals(40_000, e.balance("Bancolombia", d))
        assertEquals(0, e.balance("Efectivo", d))
        assertEquals(ManualResult.Invalid(ManualError.SAME_ACCOUNT), e.finance.updateManual(id, 1, e.acc("Nequi"), e.acc("Nequi"), d, null))
        e.finance.deleteManual(id)
        assertNull(e.finance.manual(id))
        assertEquals(0, e.total(d))
    }

    @Test fun transferNeedsPositiveAmountAndShortDescription() {
        val e = FinanceEnv()
        assertEquals(ManualResult.Invalid(ManualError.AMOUNT), e.finance.transfer(0, e.acc("Nequi"), e.acc("Efectivo"), d, null, e.now))
        assertEquals(ManualResult.Invalid(ManualError.AMOUNT), e.finance.transfer(-5, e.acc("Nequi"), e.acc("Efectivo"), d, null, e.now))
        assertEquals(ManualResult.Invalid(ManualError.DESCRIPTION), e.finance.transfer(5, e.acc("Nequi"), e.acc("Efectivo"), d, "x".repeat(201), e.now))
    }

    @Test fun todayBalanceAccountsForMovementsUntilToday() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi", date = "2025-12-10")
        e.op("GASTO", 99_000, "Nequi", date = "2025-12-20") // futuro: no entra en "hoy"
        e.finance.setTodayBalance(e.acc("Nequi"), 85_000, d)
        assertEquals(85_000, e.balance("Nequi", d))
        val info = e.finance.accounts().first { it.name == "Nequi" }
        assertEquals(100_000, info.initialBalance)
        assertEquals(true, info.initialBalanceEdited)
    }
}
