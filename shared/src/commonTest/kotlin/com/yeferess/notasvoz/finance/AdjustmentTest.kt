package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.finance.model.MovementKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** T041: ajustes guardan la diferencia y no se recalculan (FR-008, D2). */
class AdjustmentTest {
    private val d = LocalDate(2025, 12, 15)

    @Test fun storesTheDifference() {
        val e = FinanceEnv()
        e.finance.setInitialBalance(e.acc("Nequi"), 100_000)
        e.op("GASTO", 5_000, "Nequi", date = "2025-12-10")
        assertEquals(ManualResult.Saved, e.finance.adjustTo(e.acc("Nequi"), 90_000, d, null, e.now))
        val adj = e.finance.movementsUpTo(d).single { it.kind == MovementKind.AJUSTE }
        assertEquals(-5_000, adj.amount)
        assertEquals(90_000, e.balance("Nequi", d))
    }

    @Test fun isNotRecalculatedWhenEarlierMovementsChange() {
        val e = FinanceEnv()
        e.finance.adjustTo(e.acc("Nequi"), 50_000, d, null, e.now)
        e.op("GASTO", 10_000, "Nequi", date = "2025-12-01")
        assertEquals(40_000, e.balance("Nequi", d))
    }

    @Test fun sameBalanceCreatesNothing() {
        val e = FinanceEnv()
        assertEquals(ManualResult.NoChange, e.finance.adjustTo(e.acc("Nequi"), 0, d, null, e.now))
        assertEquals(0, e.finance.movementsUpTo(d).size)
    }

    @Test fun negativeToZero() {
        val e = FinanceEnv()
        e.finance.setInitialBalance(e.acc("Nequi"), -10_000)
        e.finance.adjustTo(e.acc("Nequi"), 0, d, null, e.now)
        assertEquals(10_000, e.finance.movementsUpTo(d).single().amount)
        assertEquals(0, e.balance("Nequi", d))
    }

    @Test fun limits() {
        val e = FinanceEnv()
        assertEquals(ManualResult.Invalid(ManualError.AMOUNT), e.finance.adjustTo(e.acc("Nequi"), Currency.MAX + 1, d, null, e.now))
        assertEquals(ManualResult.Saved, e.finance.adjustTo(e.acc("Nequi"), -Currency.MAX, d, null, e.now))
    }
}
