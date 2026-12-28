package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.interpretation.model.JobState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** T022: qué notas entran a la cola (FR-001, FR-003, FR-021, FR-026). */
class InterpretationQueueTest {
    @Test fun newNoteWithTextIsQueuedWhenConfigured() = runTest {
        val e = InterpEnv(this)
        val id = e.note("gasté 20 mil en almuerzo")
        e.coordinator.onNoteReady(id)
        val job = assertNotNull(e.queue.get(id))
        assertEquals(JobState.QUEUED, job.state)
        assertEquals(0, job.costlyAttempts)
    }

    @Test fun voiceNoteWithoutTextIsNotQueued() = runTest {
        val e = InterpEnv(this)
        val id = e.note(null, CaptureSource.VOICE)
        e.coordinator.onNoteReady(id)
        assertNull(e.queue.get(id))
    }

    @Test fun withoutConfigurationNoteBecomesLegacy() = runTest {
        val e = InterpEnv(this, configured = false)
        val id = e.note("pagué el gas")
        e.coordinator.onNoteReady(id)
        assertNull(e.queue.get(id))
        assertTrue(e.captures.get(id)!!.legacy)
    }

    @Test fun legacyNotesAreNotQueuedAutomatically() = runTest {
        val e = InterpEnv(this)
        val id = e.note("nota vieja", legacy = true)
        e.coordinator.onNoteReady(id)
        assertNull(e.queue.get(id))
        e.coordinator.interpretNow(id)
        assertNotNull(e.queue.get(id))
    }

    @Test fun waitingNoteDoesNotBlockOthers() = runTest {
        val e = InterpEnv(this)
        val a = e.note("primera")
        val b = e.note("segunda")
        e.queue.enqueue(a, e.clock.now())
        e.queue.enqueue(b, e.clock.now())
        e.queue.reschedule(a, RetryDecision.Reschedule(e.clock.now() + kotlin.time.Duration.parse("10m"), 1, 0, "proveedor_no_disponible"))
        assertEquals(b, e.queue.nextDue(e.clock.now())?.captureId)
    }

    @Test fun oldestFirst() = runTest {
        val e = InterpEnv(this)
        val a = e.note("primera")
        e.queue.enqueue(a, e.clock.now())
        e.clock.advance(kotlin.time.Duration.parse("1s"))
        val b = e.note("segunda")
        e.queue.enqueue(b, e.clock.now())
        assertEquals(a, e.queue.nextDue(e.clock.now())?.captureId)
    }

    @Test fun enqueueAgainDoesNotResetWaitingJob() = runTest {
        val e = InterpEnv(this)
        val a = e.note("primera")
        e.queue.enqueue(a, e.clock.now())
        e.queue.reschedule(a, RetryDecision.Reschedule(e.clock.now(), 2, 0, "error_interno"))
        e.queue.enqueue(a, e.clock.now())
        assertEquals(2, e.queue.get(a)!!.costlyAttempts)
    }
}
