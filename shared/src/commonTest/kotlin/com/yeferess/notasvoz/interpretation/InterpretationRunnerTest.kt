package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.error
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.ok
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.op
import com.yeferess.notasvoz.interpretation.model.JobState
import com.yeferess.notasvoz.platform.TransportResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** T023: el runner guarda todo o nada y nunca envía una nota dos veces (FR-012, FR-027, R7). */
class InterpretationRunnerTest {
    @Test fun validResponseSavesAtomically() = runTest {
        val e = InterpEnv(this)
        val id = e.note("gasté 20 mil en almuerzo con nequi")
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(ok())
        e.runner.drain()
        assertEquals(CaptureStatus.PROCESSED, e.captures.get(id)!!.status)
        assertNull(e.queue.get(id))
        val ops = e.operations.forCapture(id)
        assertEquals(1, ops.size)
        assertEquals(20000L, ops.single().draft.amount)
        assertTrue(e.operations.hasInterpretation(id))
    }

    @Test fun invalidOrOtherVersionRetriesAsInvalid() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(ok(version = 2))
        e.runner.drain()
        val job = assertNotNull(e.queue.get(id))
        assertEquals(JobState.QUEUED, job.state)
        assertEquals(1, job.costlyAttempts)
        assertEquals(RetryPolicy.INVALID, job.lastError)
        assertEquals(CaptureStatus.PENDING, e.captures.get(id)!!.status)
    }

    @Test fun neverMoreThanThreeCostlyAttempts() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.fallback = error(503, "proveedor_no_disponible")
        repeat(10) {
            e.runner.drain()
            e.clock.advance(kotlin.time.Duration.parse("1h"))
        }
        assertEquals(3, e.transport.sent.size)
        assertEquals(JobState.FAILED, e.queue.get(id)!!.state)
    }

    @Test fun noRetryBeforeWaitTime() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.fallback = error(429, "limite_alcanzado", 120)
        e.runner.drain()
        e.clock.advance(kotlin.time.Duration.parse("119s"))
        e.runner.drain()
        assertEquals(1, e.transport.sent.size)
        e.clock.advance(kotlin.time.Duration.parse("2s"))
        e.runner.drain()
        assertEquals(2, e.transport.sent.size)
        assertEquals(0, e.queue.get(id)!!.costlyAttempts)
    }

    @Test fun rateLimitDefersTheWholeQueue() = runTest {
        val e = InterpEnv(this)
        val a = e.note("a"); val b = e.note("b")
        e.queue.enqueue(a, e.clock.now()); e.queue.enqueue(b, e.clock.now())
        e.transport.enqueue(error(429, "limite_alcanzado", 60))
        e.runner.drain()
        assertEquals(1, e.transport.sent.size)
        assertNull(e.queue.nextDue(e.clock.now()))
    }

    @Test fun unauthorizedFailsWithoutRetry() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(error(401, "no_autorizado"))
        e.runner.drain()
        e.clock.advance(kotlin.time.Duration.parse("1h"))
        e.runner.drain()
        assertEquals(1, e.transport.sent.size)
        assertEquals(JobState.FAILED, e.queue.get(id)!!.state)
    }

    @Test fun textChangedDuringSendDiscardsResponseAndRequeues() = runTest {
        val e = InterpEnv(this)
        val id = e.note("15 mil")
        e.queue.enqueue(id, e.clock.now())
        e.transport.duringSend = { e.captures.updateText(id, "50 mil"); e.transport.duringSend = null }
        e.transport.enqueue(ok(), ok(op(monto = 50000)))
        e.runner.drain()
        assertEquals(2, e.transport.sent.size)
        assertTrue(e.transport.sent[1].contains("50 mil"))
        assertEquals(50000L, e.operations.forCapture(id).single().draft.amount)
    }

    @Test fun discardedWhileInterpretingIsNotSaved() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.duringSend = { e.captures.updateStatus(id, CaptureStatus.DISCARDED, e.clock.now()) }
        e.transport.enqueue(ok())
        e.runner.drain()
        assertFalse(e.operations.hasInterpretation(id))
        assertNull(e.queue.get(id))
    }

    @Test fun runningJobRecoversWithOneMoreAttempt() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        assertTrue(e.queue.claim(id, "algo"))
        e.runner.recover()
        val job = e.queue.get(id)!!
        assertEquals(JobState.QUEUED, job.state)
        assertEquals(1, job.costlyAttempts)
    }

    @Test fun recoveredJobAtCapFails() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.queue.reschedule(id, RetryDecision.Reschedule(e.clock.now(), 2, 0, "error_interno"))
        assertTrue(e.queue.claim(id, "algo"))
        e.runner.recover()
        assertEquals(JobState.FAILED, e.queue.get(id)!!.state)
    }

    @Test fun concurrentDrainsSendOnce() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(ok())
        listOf(async { e.runner.drain() }, async { e.runner.drain() }, async { e.runner.drain() }).awaitAll()
        assertEquals(1, e.transport.sent.size)
        assertFalse(e.queue.claim(id, "algo"))
    }

    @Test fun saveFailureKeepsNoteQueued() = runTest {
        val e = InterpEnv(this)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.transport.duringSend = { e.driver.failWrites = true }
        e.transport.enqueue(ok())
        e.runner.drain()
        e.driver.failWrites = false
        assertEquals(CaptureStatus.PENDING, e.captures.get(id)!!.status)
        assertFalse(e.operations.hasInterpretation(id))
        assertNotNull(e.queue.get(id))
        // Al reiniciar el proceso, el intento cuenta.
        val restarted = InterpretationRunner(
            e.captures, e.queue, e.operations, e.catalog, e.transport, e.scheduler, e.config, e.clock,
            { kotlinx.datetime.TimeZone.UTC }, e.dispatcher,
        )
        restarted.recover()
        assertEquals(1, e.queue.get(id)!!.costlyAttempts)
    }

    @Test fun requestHasOnlyTextDateZoneAndLists() = runTest {
        val e = InterpEnv(this)
        val id = e.note("  gasté 20 mil  ")
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(ok())
        e.runner.drain()
        val json = Json.parseToJsonElement(e.transport.sent.single()).jsonObject
        assertEquals(setOf("transcripcion", "ahora", "zona_horaria", "cuentas", "categorias"), json.keys)
        assertEquals("gasté 20 mil", json["transcripcion"]!!.jsonPrimitive.content)
        assertEquals("America/Bogota", json["zona_horaria"]!!.jsonPrimitive.content)
        assertTrue(json["ahora"]!!.jsonPrimitive.content.endsWith("-05:00"))
        assertFalse(e.transport.sent.single().contains(".wav"))
    }

    @Test fun noNetworkStopsTheRoundAndSchedules() = runTest {
        val e = InterpEnv(this)
        val a = e.note("a"); val b = e.note("b")
        e.queue.enqueue(a, e.clock.now()); e.queue.enqueue(b, e.clock.now())
        e.transport.fallback = TransportResult.NoNetwork
        e.runner.drain()
        assertEquals(1, e.transport.sent.size)
        assertTrue(e.scheduler.scheduled.isNotEmpty())
        assertEquals(0, e.queue.get(a)!!.costlyAttempts)
    }

    @Test fun notConfiguredSendsNothing() = runTest {
        val e = InterpEnv(this, configured = false)
        val id = e.note("algo")
        e.queue.enqueue(id, e.clock.now())
        e.runner.drain()
        assertTrue(e.transport.sent.isEmpty())
    }
}
