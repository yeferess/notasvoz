package com.yeferess.notasvoz.catalog

import com.yeferess.notasvoz.createTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** T051: edición de cuentas y categorías (FR-022, FR-023). */
class CatalogRepositoryTest {
    private val repo = CatalogRepository(createTestDatabase())

    @Test fun addRenameRemove() {
        assertEquals(CatalogResult.Ok, repo.add(CatalogKind.ACCOUNT, "  Lulo   Bank "))
        assertEquals("Lulo Bank", repo.accounts().last())
        val lulo = repo.entries(CatalogKind.ACCOUNT).last()
        assertEquals(CatalogResult.Ok, repo.rename(CatalogKind.ACCOUNT, lulo.id, "Lulo"))
        assertEquals("Lulo", repo.accounts().last())
        repo.remove(CatalogKind.ACCOUNT, lulo.id)
        assertTrue("Lulo" !in repo.accounts())
    }

    @Test fun duplicateIgnoringCaseRejected() {
        assertEquals(CatalogResult.Error(CatalogError.DUPLICATE), repo.add(CatalogKind.ACCOUNT, "nequi"))
        assertEquals(CatalogResult.Error(CatalogError.DUPLICATE), repo.add(CatalogKind.CATEGORY, "COMIDA"))
        val nequi = repo.entries(CatalogKind.ACCOUNT).first()
        assertEquals(CatalogResult.Ok, repo.rename(CatalogKind.ACCOUNT, nequi.id, "NEQUI"))
        assertEquals(CatalogResult.Error(CatalogError.DUPLICATE), repo.rename(CatalogKind.ACCOUNT, nequi.id, "efectivo"))
    }

    @Test fun lengthLimits() {
        assertEquals(CatalogResult.Error(CatalogError.EMPTY), repo.add(CatalogKind.ACCOUNT, "   "))
        assertEquals(CatalogResult.Error(CatalogError.TOO_LONG), repo.add(CatalogKind.ACCOUNT, "x".repeat(41)))
        assertEquals(CatalogResult.Ok, repo.add(CatalogKind.ACCOUNT, "x".repeat(40)))
    }

    @Test fun maxFiftyAccountsAndHundredCategories() {
        repeat(45) { repo.add(CatalogKind.ACCOUNT, "Cuenta $it") }
        assertEquals(50, repo.accounts().size)
        assertEquals(CatalogResult.Error(CatalogError.LIMIT_REACHED), repo.add(CatalogKind.ACCOUNT, "Una más"))
        repeat(89) { repo.add(CatalogKind.CATEGORY, "Categoría $it") }
        assertEquals(100, repo.categories().size)
        assertEquals(CatalogResult.Error(CatalogError.LIMIT_REACHED), repo.add(CatalogKind.CATEGORY, "Otra"))
    }

    @Test fun moveReorders() {
        val efectivo = repo.entries(CatalogKind.ACCOUNT).last()
        repo.move(CatalogKind.ACCOUNT, efectivo.id, 0)
        assertEquals("Efectivo", repo.accounts().first())
    }
}
