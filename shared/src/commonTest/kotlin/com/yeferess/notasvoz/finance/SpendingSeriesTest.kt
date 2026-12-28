package com.yeferess.notasvoz.finance

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** T026: serie de la gráfica (contracts/ui-finanzas.md §Inicio, bloque 5). */
class SpendingSeriesTest {
    private val today = LocalDate(2025, 12, 15)

    @Test fun monthHasOneBarPerDay() {
        val e = FinanceEnv()
        e.op("GASTO", 10_000, "Nequi", date = "2025-12-01")
        e.op("GASTO", 5_000, "Nequi", date = "2025-12-01")
        e.op("GASTO", 7_000, "Nequi", date = "2025-12-31")
        e.op("INGRESO", 99_000, "Nequi", date = "2025-12-02", category = "Salario")
        val s = DashboardService(e.finance, e.budgets, e.db).build(Period.Month(2025, 12), today).series
        assertEquals(31, s.size)
        assertEquals(15_000, s[0])
        assertEquals(0, s[1])
        assertEquals(7_000, s[30])
    }

    @Test fun yearHasOneBarPerMonth() {
        val e = FinanceEnv()
        e.op("GASTO", 10_000, "Nequi", date = "2025-02-10")
        e.op("GASTO", 3_000, "Nequi", date = "2025-12-01")
        val s = DashboardService(e.finance, e.budgets, e.db).build(Period.Year(2025), today).series
        assertEquals(12, s.size)
        assertEquals(10_000, s[1])
        assertEquals(3_000, s[11])
        assertEquals(13_000, s.sum())
    }
}
