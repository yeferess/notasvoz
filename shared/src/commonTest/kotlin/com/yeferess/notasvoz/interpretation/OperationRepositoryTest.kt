package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.ok
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.op
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** T036: transiciones de data-model.md y validación al confirmar (FR-011, FR-014, FR-023). */
class OperationRepositoryTest {
    private suspend fun InterpEnv.interpreted(vararg ops: String): List<Long> {
        val id = note("nota")
        queue.enqueue(id, clock.now())
        transport.enqueue(ok(*ops))
        runner.drain()
        return operations.forCapture(id).map { it.id }
    }

    private val acc get() = listOf("Nequi", "Bancolombia", "Efectivo")
    private val cat get() = listOf("Comida", "Transporte")

    @Test fun confirmAutoSavedMakesItAccepted() = runTest {
        val e = InterpEnv(this)
        val id = e.interpreted(op()).single()
        assertEquals(ConfirmResult.Confirmed, e.operations.confirm(id, null, acc, cat, e.clock.now()))
        assertEquals(ReviewState.ACCEPTED, e.operations.get(id)!!.reviewState)
    }

    @Test fun undoMovesAutoSavedToReview() = runTest {
        val e = InterpEnv(this)
        val id = e.interpreted(op()).single()
        assertTrue(e.operations.undo(id, e.clock.now()))
        assertEquals(ReviewState.PENDING_REVIEW, e.operations.get(id)!!.reviewState)
    }

    @Test fun acceptedCanReturnToReview() = runTest {
        val e = InterpEnv(this)
        val id = e.interpreted(op()).single()
        e.operations.confirm(id, null, acc, cat, e.clock.now())
        assertTrue(e.operations.returnToReview(id, e.clock.now()))
        assertEquals(ReviewState.PENDING_REVIEW, e.operations.get(id)!!.reviewState)
    }

    @Test fun pendingCanBeDiscardedAndDisappears() = runTest {
        val e = InterpEnv(this)
        val id = e.interpreted(op(confianza = 0.5)).single()
        assertTrue(e.operations.discard(id, e.clock.now()))
        assertEquals(ReviewState.DISCARDED, e.operations.get(id)!!.reviewState)
        val visible = e.operations.byState(ReviewState.PENDING_REVIEW, ReviewState.AUTO_UNREVIEWED, ReviewState.ACCEPTED)
        assertTrue(visible.none { it.id == id })
    }

    @Test fun registeredCanBeDiscarded() = runTest {
        val e = InterpEnv(this)
        val auto = e.interpreted(op()).single()
        assertTrue(e.operations.discard(auto, e.clock.now()))
        val accepted = e.interpreted(op()).single()
        e.operations.confirm(accepted, null, acc, cat, e.clock.now())
        assertTrue(e.operations.discard(accepted, e.clock.now()))
        assertEquals(ReviewState.DISCARDED, e.operations.get(accepted)!!.reviewState)
        assertTrue(e.operations.byState(ReviewState.AUTO_UNREVIEWED, ReviewState.ACCEPTED).isEmpty())
    }

    @Test fun completingMissingAccountThenConfirm() = runTest {
        val e = InterpEnv(this)
        val id = e.interpreted(op(cuenta = null, faltantes = listOf("cuenta"))).single()
        val draft = e.operations.get(id)!!.draft
        val r = assertIs<ConfirmResult.Invalid>(e.operations.confirm(id, null, acc, cat, e.clock.now()))
        assertTrue(FieldIssue.ACCOUNT in r.issues)
        assertEquals(ConfirmResult.Confirmed, e.operations.confirm(id, draft.copy(account = "Efectivo"), acc, cat, e.clock.now()))
        val saved = e.operations.get(id)!!
        assertEquals(ReviewState.ACCEPTED, saved.reviewState)
        assertTrue(saved.draft.missing.isEmpty())
    }

    @Test fun confirmValidatesContractRules() = runTest {
        val e = InterpEnv(this)
        val id = e.interpreted(op(confianza = 0.5)).single()
        val base = e.operations.get(id)!!.draft
        fun issues(d: com.yeferess.notasvoz.interpretation.model.OperationDraft) =
            assertIs<ConfirmResult.Invalid>(e.operations.confirm(id, d, acc, cat, e.clock.now())).issues
        assertTrue(FieldIssue.AMOUNT in issues(base.copy(amount = null)))
        assertTrue(FieldIssue.AMOUNT in issues(base.copy(amount = -1)))
        assertTrue(FieldIssue.ACCOUNT in issues(base.copy(account = "Lulo")))
        assertTrue(FieldIssue.DATE in issues(base.copy(date = "2026-02-30")))
        assertTrue(FieldIssue.CATEGORY in issues(base.copy(category = "Viajes", categoryIsNew = false)))
        assertTrue(FieldIssue.TARGET_ACCOUNT in issues(base.copy(type = OperationType.TRANSFERENCIA, targetAccount = "Nequi")))
        assertTrue(FieldIssue.DATE in issues(base.copy(type = OperationType.RECORDATORIO, amount = null, account = null, date = null)))
        assertEquals(ConfirmResult.Confirmed, e.operations.confirm(id, base.copy(category = "Viajes", categoryIsNew = true), acc, cat, e.clock.now()))
    }

    @Test fun amountTypedAsWordsIsParsedByTheCard() {
        assertEquals(120000L, com.yeferess.notasvoz.money.AmountParser.parse("120 mil"))
    }

    @Test fun removedNameIsFlaggedButDataUnchanged() = runTest {
        val e = InterpEnv(this)
        val id = e.interpreted(op(confianza = 0.5)).single()
        val nequi = e.catalog.entries(com.yeferess.notasvoz.catalog.CatalogKind.ACCOUNT).first { it.name == "Nequi" }
        e.catalog.remove(com.yeferess.notasvoz.catalog.CatalogKind.ACCOUNT, nequi.id)
        val op = e.operations.get(id)!!
        assertEquals("Nequi", op.draft.account)
        assertEquals(setOf(FieldIssue.ACCOUNT), OperationRepository.staleNames(op.draft, e.catalog.accounts(), e.catalog.categories()))
    }
}
