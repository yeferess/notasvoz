package com.yeferess.notasvoz.catalog

import com.yeferess.notasvoz.finance.FinanceEnv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** T016: renombrar arrastra el nombre a las operaciones (research R2); T023: solo activas al servicio. */
class CatalogFinanceTest {
    @Test fun renamingAccountKeepsBalance() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi")
        e.op("TRANSFERENCIA", 5_000, "Bancolombia", target = "nequi", category = null)
        assertEquals(CatalogResult.Ok, e.catalog.rename(CatalogKind.ACCOUNT, e.acc("Nequi"), "Nequi Ahorros"))
        assertEquals(-10_000, e.balance("Nequi Ahorros"))
        val ops = e.operations.byState(com.yeferess.notasvoz.interpretation.model.ReviewState.ACCEPTED)
        assertEquals(setOf("Nequi Ahorros", "Bancolombia"), ops.map { it.draft.account }.toSet())
        assertEquals("Nequi Ahorros", ops.first { it.draft.targetAccount != null }.draft.targetAccount)
    }

    @Test fun caseOnlyRenameIsAllowedAndCascades() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi")
        assertEquals(CatalogResult.Ok, e.catalog.rename(CatalogKind.ACCOUNT, e.acc("Nequi"), "NEQUI"))
        assertEquals(-15_000, e.balance("NEQUI"))
        assertEquals("NEQUI", e.operations.byState(com.yeferess.notasvoz.interpretation.model.ReviewState.ACCEPTED).single().draft.account)
    }

    @Test fun renamingCategoryCascades() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi", category = "comida")
        e.catalog.rename(CatalogKind.CATEGORY, e.cat("Comida"), "Restaurantes")
        val op = e.operations.byState(com.yeferess.notasvoz.interpretation.model.ReviewState.ACCEPTED).single()
        assertEquals("Restaurantes", op.draft.category)
        assertEquals(e.cat("Restaurantes"), e.finance.movementsUpTo(kotlinx.datetime.LocalDate(2025, 12, 31)).single().categoryId)
    }

    @Test fun onlyActiveListsAreSentToTheService() {
        val e = FinanceEnv()
        e.db.catalogQueries.setAccountArchived(1, e.acc("Daviplata"))
        e.db.catalogQueries.setCategoryArchived(1, e.cat("Ropa"))
        assertFalse("Daviplata" in e.catalog.accounts())
        assertFalse("Ropa" in e.catalog.categories())
    }
}
