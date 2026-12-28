package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** T012: una operación de dinero que no puede ser movimiento va a revisión (FR-023, research R1.1). */
class ReviewRulesFinanceTest {
    private val active = listOf("Nequi", "Bancolombia", "Efectivo")

    private fun d(type: OperationType = OperationType.GASTO, amount: Long? = 1000, account: String? = "Nequi", target: String? = null) =
        OperationDraft(type, amount, account, target, "Comida", false, null, "2025-12-15", null, null, 0.99, emptyList())

    private fun state(o: OperationDraft) = ReviewRules.initialState(o, incomplete = false, accounts = active)

    @Test fun validMoneyIsAutoSaved() {
        assertEquals(ReviewState.AUTO_UNREVIEWED, state(d()))
        assertEquals(ReviewState.AUTO_UNREVIEWED, state(d(account = "nequi")))
        assertEquals(ReviewState.AUTO_UNREVIEWED, state(d(OperationType.TRANSFERENCIA, target = "Efectivo")))
    }

    @Test fun withoutAmountGoesToReview() {
        assertEquals(ReviewState.PENDING_REVIEW, state(d(amount = null)))
        assertEquals("monto", ReviewRules.moneyIssue(d(amount = null), active))
    }

    @Test fun unknownOrArchivedAccountGoesToReview() {
        // Una cuenta archivada no está en la lista de activas.
        assertEquals(ReviewState.PENDING_REVIEW, state(d(account = "Daviplata")))
        assertEquals(ReviewState.PENDING_REVIEW, state(d(account = null)))
        assertEquals("cuenta", ReviewRules.moneyIssue(d(account = "Daviplata"), active))
    }

    @Test fun transferWithoutOrSameTargetGoesToReview() {
        assertEquals(ReviewState.PENDING_REVIEW, state(d(OperationType.TRANSFERENCIA, target = null)))
        assertEquals(ReviewState.PENDING_REVIEW, state(d(OperationType.TRANSFERENCIA, target = "NEQUI")))
        assertEquals(ReviewState.PENDING_REVIEW, state(d(OperationType.TRANSFERENCIA, target = "Daviplata")))
        assertEquals("cuenta_destino", ReviewRules.moneyIssue(d(OperationType.TRANSFERENCIA, target = null), active))
    }

    @Test fun notesAndRemindersAreNotAffected() {
        assertEquals(ReviewState.AUTO_UNREVIEWED, state(d(OperationType.NOTA, amount = null, account = null)))
        assertEquals(ReviewState.AUTO_UNREVIEWED, state(d(OperationType.RECORDATORIO, amount = null, account = null)))
    }

    @Test fun confirmRejectsArchivedAccount() {
        val issues = OperationRepository.validate(d(account = "Daviplata"), active, listOf("Comida"))
        assertTrue(FieldIssue.ACCOUNT in issues)
    }
}
