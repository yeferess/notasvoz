package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.catalog.CatalogKind
import com.yeferess.notasvoz.finance.model.YearMonthKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** T035: vigencia de los topes (FR-012, research R8). */
class BudgetRepositoryTest {
    private val dec = YearMonthKey(2025, 12)
    private val jan = YearMonthKey(2026, 1)

    @Test fun limitCarriesForwardAndChangesDoNotRewriteThePast() {
        val e = FinanceEnv()
        e.budgets.set(null, dec, 100_000)
        assertEquals(100_000, e.budgets.limitFor(null, jan))
        e.budgets.set(null, jan, 80_000)
        assertEquals(100_000, e.budgets.limitFor(null, dec))
        assertEquals(80_000, e.budgets.limitFor(null, YearMonthKey(2026, 6)))
        assertEquals(0, e.budgets.limitFor(null, YearMonthKey(2025, 11)))
    }

    @Test fun zeroMeansNoLimit() {
        val e = FinanceEnv()
        e.budgets.set(e.cat("Comida"), dec, 50_000)
        e.budgets.set(e.cat("Comida"), jan, 0)
        assertEquals(0, e.budgets.limitFor(e.cat("Comida"), jan))
        assertEquals(50_000, e.budgets.limitFor(e.cat("Comida"), dec))
    }

    @Test fun yearSumsMonthlyLimits() {
        val e = FinanceEnv()
        e.budgets.set(null, YearMonthKey(2025, 7), 10_000)
        assertEquals(60_000, BudgetRules.limitBetween(e.budgets.all(), null, YearMonthKey(2025, 1), dec))
    }

    @Test fun negativeIsRejected() {
        assertFalse(FinanceEnv().budgets.set(null, dec, -1))
    }

    @Test fun archivingCategoryRemovesLimitFromCurrentMonth() {
        val e = FinanceEnv()
        e.budgets.set(e.cat("Ropa"), dec, 40_000)
        e.catalog.setArchived(CatalogKind.CATEGORY, e.cat("Ropa"), true, jan)
        assertEquals(40_000, e.budgets.limitFor(e.cat("Ropa"), dec))
        assertEquals(0, e.budgets.limitFor(e.cat("Ropa"), jan))
    }

    @Test fun deletingCategoryDeletesItsLimits() {
        val e = FinanceEnv()
        val ropa = e.cat("Ropa")
        e.budgets.set(ropa, dec, 40_000)
        e.catalog.deleteCategory(ropa)
        assertEquals(0, e.budgets.all().count { it.categoryId == ropa })
    }
}
