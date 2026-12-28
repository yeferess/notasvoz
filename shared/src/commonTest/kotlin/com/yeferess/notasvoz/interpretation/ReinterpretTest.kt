package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.error
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.ok
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.op
import com.yeferess.notasvoz.interpretation.model.JobState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** T055: volver a interpretar y reintentar todas (FR-017). */
class ReinterpretTest {
    private suspend fun InterpEnv.processed(): Long {
        val id = note("15 mil de taxi")
        queue.enqueue(id, clock.now())
        transport.enqueue(ok(op(monto = 15000)))
        runner.drain()
        return id
    }

    @Test fun editingProcessedNoteKeepsItOutOfInbox() = runTest {
        val e = InterpEnv(this)
        val id = e.processed()
        e.captures.updateText(id, "50 mil de taxi")
        e.coordinator.onNoteReady(id)
        assertEquals(CaptureStatus.PROCESSED, e.captures.get(id)!!.status)
        assertEquals(null, e.queue.get(id))
    }

    @Test fun reinterpretReplacesAndKeepsProcessed() = runTest {
        val e = InterpEnv(this)
        val id = e.processed()
        e.captures.updateText(id, "50 mil de taxi")
        e.transport.enqueue(ok(op(monto = 50000)))
        e.coordinator.interpretNow(id)
        e.runner.drain()
        val ops = e.operations.forCapture(id)
        assertEquals(listOf(50000L), ops.map { it.draft.amount })
        assertEquals(CaptureStatus.PROCESSED, e.captures.get(id)!!.status)
    }

    @Test fun failedReinterpretKeepsPrevious() = runTest {
        val e = InterpEnv(this)
        val id = e.processed()
        e.transport.fallback = error(503, "proveedor_no_disponible")
        e.coordinator.interpretNow(id)
        repeat(5) { e.runner.drain(); e.clock.advance(kotlin.time.Duration.parse("1h")) }
        assertEquals(JobState.FAILED, e.queue.get(id)!!.state)
        assertEquals(listOf(15000L), e.operations.forCapture(id).map { it.draft.amount })
    }

    @Test fun manualRetryResetsAttempts() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.queue.fail(id, RetryDecision.Fail(3, "error_interno"))
        e.coordinator.interpretNow(id)
        val job = e.queue.get(id)!!
        assertEquals(JobState.QUEUED, job.state)
        assertEquals(0, job.costlyAttempts)
    }

    @Test fun confirmationNeededOnlyWithUserDecisions() = runTest {
        val e = InterpEnv(this)
        val id = e.processed()
        assertFalse(e.coordinator.needsConfirmToReinterpret(id))
        val opId = e.operations.forCapture(id).single().id
        e.operations.confirm(opId, null, e.catalog.accounts(), e.catalog.categories(), e.clock.now())
        assertTrue(e.coordinator.needsConfirmToReinterpret(id))
    }

    @Test fun retryAllRequeuesEveryFailed() = runTest {
        val e = InterpEnv(this)
        val a = e.note("a"); val b = e.note("b")
        listOf(a, b).forEach {
            e.queue.enqueue(it, e.clock.now())
            e.queue.fail(it, RetryDecision.Fail(3, "error_interno"))
        }
        e.transport.enqueue(ok(), ok())
        e.coordinator.retryAllFailed()
        e.runner.drain()
        assertEquals(CaptureStatus.PROCESSED, e.captures.get(a)!!.status)
        assertEquals(CaptureStatus.PROCESSED, e.captures.get(b)!!.status)
    }
}
