package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState
import com.yeferess.notasvoz.interpretation.model.ValidInterpretation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant

/**
 * Spec 2b US3 escenario 4 (hallazgo del teléfono, 2026-12-28): una categoría nueva que no existe va a revisión
 * aunque la confianza sea alta; si ya existe, se usa con su nombre guardado y sin marcarla como nueva.
 */
class NewCategoryReviewTest {
    private val db = createTestDatabase()
    private val captures = CaptureRepository(db)
    private val ops = OperationRepository(db)
    private val now = Instant.fromEpochMilliseconds(1_765_800_000_000)
    private val categories = listOf("Comida", "Salario", "Ventas")

    private fun save(category: String): com.yeferess.notasvoz.interpretation.model.Operation {
        val id = captures.insert(CaptureSource.KEYBOARD, CaptureStatus.PROCESSED, "x", createdAt = now)
        val draft = OperationDraft(
            OperationType.INGRESO, 300_000, "Nequi", null, category, categoryIsNew = true, description = "venta",
            date = "2025-12-15", time = null, recurrence = null, confidence = 0.95, missing = emptyList(),
        )
        ops.replaceInterpretation(
            id, ValidInterpretation(listOf(draft), false, "anthropic", "claude-haiku-5-5", 1), now,
            accounts = listOf("Nequi"), categories = categories,
        )
        return ops.forCapture(id).single()
    }

    @Test fun unknownNewCategoryGoesToReview() {
        val op = save("Gimnasio")
        assertEquals(ReviewState.PENDING_REVIEW, op.reviewState)
        assertEquals(true, op.draft.categoryIsNew)
    }

    @Test fun existingCategoryIsUsedAsIs() {
        val op = save("ventas")
        assertEquals(ReviewState.AUTO_UNREVIEWED, op.reviewState)
        assertEquals("Ventas", op.draft.category)
        assertFalse(op.draft.categoryIsNew)
    }
}
