package com.yeferess.notasvoz.catalog

import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.finance.FinanceEnv
import com.yeferess.notasvoz.finance.model.YearMonthKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** T049: categorías nuevas, color libre, reasignar al borrar (FR-009 a FR-011). */
class CategoryLifecycleTest {
    private fun FinanceEnv.catRow(name: String) = db.catalogQueries.selectCategories().executeAsList().first { it.name == name }

    @Test fun newCategoryFromOperationGetsKindAndFirstFreeColor() {
        val e = FinanceEnv()
        // Las 11 categorías iniciales usan los colores 0..10.
        assertTrue(e.catalog.ensureCategory("Gimnasio", "GASTO"))
        assertEquals(11, e.catRow("Gimnasio").color)
        assertEquals("GASTO", e.catRow("Gimnasio").kind)
        assertTrue(e.catalog.ensureCategory("Freelance", "INGRESO"))
        assertEquals("INGRESO", e.catRow("Freelance").kind)
        // Paleta llena: se repite un color de la paleta.
        assertTrue(e.catRow("Freelance").color in 0..11)
        assertEquals(false, e.catalog.ensureCategory("gimnasio", "GASTO"))
    }

    @Test fun acceptedCategoryIsNoLongerNew() {
        val e = FinanceEnv()
        val c = e.captures.insert(CaptureSource.KEYBOARD, CaptureStatus.PROCESSED, "x", createdAt = e.now)
        e.db.interpretationQueries.insertOperation(
            capture_id = c, position = 0, type = "GASTO", amount = 80_000, account = "Nequi", target_account = null,
            category = "Gimnasio", category_is_new = 1, description = null, date = "2025-12-10", time = null,
            recurrence = null, confidence = 0.9, missing = "", review_state = "ACCEPTED", review_changed_at = 1,
        )
        val id = e.db.interpretationQueries.selectOperationsForCapture(c).executeAsList().single().id
        e.catalog.ensureCategory("gimnasio", "GASTO")
        assertEquals(0L, e.db.interpretationQueries.selectOperation(id).executeAsOne().category_is_new)
    }

    @Test fun freedColorIsReused() {
        val e = FinanceEnv()
        e.catalog.setArchived(CatalogKind.CATEGORY, e.cat("Mercado"), true, YearMonthKey(2025, 12)) // libera el 1
        e.catalog.ensureCategory("Gimnasio", "GASTO")
        assertEquals(1, e.catRow("Gimnasio").color)
    }

    @Test fun deletingUsedCategoryNeedsReassignment() {
        val e = FinanceEnv()
        e.op("GASTO", 15_000, "Nequi", category = "Ropa")
        e.op("GASTO", 5_000, "Nequi", category = "Ropa", state = "PENDING_REVIEW")
        assertEquals(CatalogResult.Error(CatalogError.NEEDS_REASSIGN), e.catalog.deleteCategory(e.cat("Ropa")))
        assertEquals(CatalogResult.Ok, e.catalog.deleteCategory(e.cat("Ropa"), reassignTo = e.cat("Entretenimiento")))
        val m = e.finance.movementsUpTo(LocalDate(2025, 12, 31)).single()
        assertEquals(e.cat("Entretenimiento"), m.categoryId)
        assertEquals(0, e.db.financeQueries.countOperationsWithCategory("Ropa").executeAsOne())
    }

    @Test fun unusedCategoryIsDeletedDirectly() {
        val e = FinanceEnv()
        assertEquals(CatalogResult.Ok, e.catalog.deleteCategory(e.cat("Mascotas")))
    }

    @Test fun kindAndColorCanChange() {
        val e = FinanceEnv()
        e.catalog.setCategoryKind(e.cat("Comida"), "INGRESO")
        e.catalog.setCategoryColor(e.cat("Comida"), 7)
        assertEquals("INGRESO", e.catRow("Comida").kind)
        assertEquals(7, e.catRow("Comida").color)
    }
}
