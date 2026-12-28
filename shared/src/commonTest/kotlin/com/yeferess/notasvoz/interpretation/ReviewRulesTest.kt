package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.ok
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.op
import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** T035: autoguardado o revisión, operación por operación (FR-008, SC-005). */
class ReviewRulesTest {
    private fun d(confidence: Double, missing: List<String> = emptyList()) = OperationDraft(
        OperationType.GASTO, 1000, "Nequi", null, "Comida", false, null, null, null, null, confidence, missing,
    )

    @Test fun clearOperationIsAutoSaved() {
        assertEquals(ReviewState.AUTO_UNREVIEWED, ReviewRules.initialState(d(0.85), incomplete = false))
        assertEquals(ReviewState.AUTO_UNREVIEWED, ReviewRules.initialState(d(1.0), incomplete = false))
    }

    @Test fun lowConfidenceGoesToReview() {
        assertEquals(ReviewState.PENDING_REVIEW, ReviewRules.initialState(d(0.849), incomplete = false))
    }

    @Test fun missingFieldsGoToReview() {
        assertEquals(ReviewState.PENDING_REVIEW, ReviewRules.initialState(d(0.99, listOf("cuenta")), incomplete = false))
    }

    @Test fun incompleteSendsAllToReview() {
        assertEquals(ReviewState.PENDING_REVIEW, ReviewRules.initialState(d(0.99), incomplete = true))
    }

    @Test fun eachOperationDecidedSeparately() = runTest {
        val e = InterpEnv(this)
        val id = e.note("pagué 50 mil del gas y algo más")
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(ok(op(confianza = 0.95), op(confianza = 0.6), op(cuenta = null, faltantes = listOf("cuenta"))))
        e.runner.drain()
        assertEquals(
            listOf(ReviewState.AUTO_UNREVIEWED, ReviewState.PENDING_REVIEW, ReviewState.PENDING_REVIEW),
            e.operations.forCapture(id).map { it.reviewState },
        )
    }

    @Test fun incompleteResponseAllPending() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(ok(op(), op(), incompleta = true))
        e.runner.drain()
        assertEquals(setOf(ReviewState.PENDING_REVIEW), e.operations.forCapture(id).map { it.reviewState }.toSet())
    }
}
