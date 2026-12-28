package com.yeferess.notasvoz.catalog

import com.yeferess.notasvoz.finance.FinanceEnv
import com.yeferess.notasvoz.finance.model.YearMonthKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** T043: archivar y borrar cuentas (FR-007, FR-009). */
class AccountLifecycleTest {
    private val month = YearMonthKey(2025, 12)

    @Test fun archivingKeepsMovementsAndHidesFromService() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Daviplata")
        e.catalog.setArchived(CatalogKind.ACCOUNT, e.acc("Daviplata"), true, month)
        assertEquals(-15_000, e.balance("Daviplata"))
        assertEquals(-15_000, e.total())
        assertFalse("Daviplata" in e.catalog.accounts())
        e.catalog.setArchived(CatalogKind.ACCOUNT, e.acc("Daviplata"), false, month)
        assertTrue("Daviplata" in e.catalog.accounts())
    }

    @Test fun deleteOnlyWithoutMovements() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi")
        e.finance.transfer(1_000, e.acc("Efectivo"), e.acc("Bancolombia"), LocalDate(2025, 12, 1), null, e.now)
        assertEquals(CatalogResult.Error(CatalogError.HAS_MOVEMENTS), e.catalog.deleteAccount(e.acc("Nequi")))
        assertEquals(CatalogResult.Error(CatalogError.HAS_MOVEMENTS), e.catalog.deleteAccount(e.acc("Bancolombia")))
        assertEquals(CatalogResult.Ok, e.catalog.deleteAccount(e.acc("Davivienda")))
        assertFalse(e.finance.accounts().any { it.name == "Davivienda" })
    }
}
