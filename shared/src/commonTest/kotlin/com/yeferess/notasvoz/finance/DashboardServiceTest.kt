package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.finance.model.BudgetColor
import com.yeferess.notasvoz.finance.model.YearMonthKey
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/** T025: bloques del dashboard (FR-014, FR-015, contracts/ui-finanzas.md §Inicio) y SC-003. */
class DashboardServiceTest {
    private val today = LocalDate(2025, 12, 15)
    private val dec = Period.Month(2025, 12)

    private fun FinanceEnv.dash(p: Period = dec) = DashboardService(finance, budgets, db).build(p, today)

    @Test fun totalsAndAccounts() {
        val e = FinanceEnv()
        e.finance.setInitialBalance(e.acc("Nequi"), 100_000)
        e.op("GASTO", 15_000, "Nequi", date = "2025-12-10")
        e.op("INGRESO", 40_000, "Bancolombia", date = "2025-12-11", category = "Salario")
        e.op("GASTO", 1_000, "Nequi", date = "2026-01-02") // fuera del periodo
        val d = e.dash()
        assertEquals(125_000, d.total)
        assertEquals(15_000, d.expenses)
        assertEquals(40_000, d.income)
        val nequi = d.accounts.first { it.account.name == "Nequi" }
        assertEquals(85_000, nequi.balance)
        assertEquals(15_000, nequi.expenses)
    }

    @Test fun futureMovementInsidePeriodCounts() {
        val e = FinanceEnv()
        e.op("GASTO", 5_000, "Nequi", date = "2025-12-28")
        assertEquals(-5_000, e.dash().total)
    }

    @Test fun categoriesOrderedByBudgetThenAmountThenUncategorized() {
        val e = FinanceEnv()
        val m = YearMonthKey(2025, 12)
        e.budgets.set(e.cat("Comida"), m, 100_000)
        e.budgets.set(e.cat("Transporte"), m, 10_000)
        e.op("GASTO", 50_000, "Nequi", category = "Comida")      // 50 %
        e.op("GASTO", 9_500, "Nequi", category = "Transporte")   // 95 %
        e.op("GASTO", 70_000, "Nequi", category = "Ropa")        // sin tope
        e.op("GASTO", 80_000, "Nequi", category = "Salud")       // sin tope, más alto
        e.op("GASTO", 1_000, "Nequi", category = null)           // sin categoría
        val names = e.dash().categories.map { it.category?.name }
        assertEquals(listOf("Transporte", "Comida", "Salud", "Ropa", null), names)
        assertEquals(BudgetColor.ROJO, e.dash().categories.first().color)
    }

    @Test fun globalBudgetShowsExcess() {
        val e = FinanceEnv()
        e.budgets.set(null, YearMonthKey(2025, 12), 100_000)
        e.op("GASTO", 101_000, "Nequi")
        val g = e.dash().global!!
        assertEquals(BudgetColor.EXCEDIDO, g.color)
        assertEquals(1_000, g.excess)
    }

    @Test fun lastTenNewestFirstWithUnreviewedMark() {
        val e = FinanceEnv()
        (1..12).forEach { e.op("GASTO", it * 100L, "Nequi", date = "2025-12-${it.toString().padStart(2, '0')}", state = if (it == 12) "AUTO_UNREVIEWED" else "ACCEPTED") }
        val r = e.dash().recent
        assertEquals(10, r.size)
        assertEquals(LocalDate(2025, 12, 12), r.first().date)
        assertTrue(r.first().unreviewed)
    }

    @Test fun emptyPeriod() {
        val e = FinanceEnv()
        val d = e.dash(Period.Month(2025, 6))
        assertTrue(d.empty)
        assertEquals(0, d.expenses)
        assertNull(d.global)
    }

    @Test fun yearViewOfCurrentYearCountsBudgetUntilThisMonth() {
        val e = FinanceEnv()
        e.budgets.set(null, YearMonthKey(2025, 1), 100_000)
        e.op("GASTO", 30_000, "Nequi", date = "2025-03-10")
        e.op("GASTO", 20_000, "Nequi", date = "2025-12-31")
        val d = e.dash(Period.Year(2025))
        assertEquals(50_000, d.expenses)
        assertEquals(1_200_000, d.global!!.limit) // 12 meses hasta diciembre (mes actual)
        val other = e.dash(Period.Year(2026)) // otro año: los 12 meses
        assertEquals(1_200_000, other.global!!.limit)
    }

    @Test fun archivedAccountShownOnlyWithBalance() {
        val e = FinanceEnv()
        e.db.catalogQueries.setAccountArchived(1, e.acc("Daviplata"))
        e.db.catalogQueries.setAccountArchived(1, e.acc("Davivienda"))
        e.finance.setInitialBalance(e.acc("Davivienda"), 5_000)
        val names = e.dash().accounts.map { it.account.name }
        assertTrue("Davivienda" in names)
        assertTrue("Daviplata" !in names)
    }

    @Test fun initialBalanceNotice() {
        val e = FinanceEnv()
        assertTrue(e.dash().needsInitialBalances)
        e.finance.accounts().forEach { e.finance.setInitialBalance(it.id, 0) }
        assertTrue(!e.dash().needsInitialBalances)
    }

    @Test fun fiveThousandMovementsUnderOneSecond() {
        val e = FinanceEnv()
        val rnd = Random(5000)
        val names = listOf("Nequi", "Bancolombia", "Efectivo")
        val cats = listOf("Comida", "Mercado", "Transporte", "Salud")
        e.db.transaction {
            repeat(5_000) {
                val d = LocalDate(2023 + rnd.nextInt(3), 1 + rnd.nextInt(12), 1 + rnd.nextInt(28))
                e.op("GASTO", rnd.nextLong(1, 100_000), names[rnd.nextInt(3)], date = d.toString(), category = cats[rnd.nextInt(4)])
            }
        }
        val s = DashboardService(e.finance, e.budgets, e.db)
        s.build(Period.Month(2025, 12), today) // calentamiento
        val t = TimeSource.Monotonic.markNow()
        s.build(Period.Month(2025, 6), today)
        val month = t.elapsedNow()
        val t2 = TimeSource.Monotonic.markNow()
        s.build(Period.Year(2024), today)
        val year = t2.elapsedNow()
        assertTrue(month.inWholeMilliseconds < 1_000, "mes: $month")
        assertTrue(year.inWholeMilliseconds < 1_000, "año: $year")
    }
}
