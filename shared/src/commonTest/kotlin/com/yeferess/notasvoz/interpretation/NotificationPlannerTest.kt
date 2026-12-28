package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.ok
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.op
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** T045: individual, agrupada, sin notas y una sola vez (FR-013, FR-015, FR-025). */
class NotificationPlannerTest {
    private suspend fun InterpEnv.interpret(vararg ops: String): Long {
        val id = note("nota $ops")
        queue.enqueue(id, clock.now())
        transport.enqueue(ok(*ops))
        runner.drain()
        return id
    }

    @Test fun oneNoteGivesOneSingleNotification() = runTest {
        val e = InterpEnv(this)
        val id = e.interpret(op(monto = 20000), op(monto = 5000))
        assertEquals(1, e.notifier.singles.size)
        val n = e.notifier.singles.single()
        assertEquals(id, n.captureId)
        assertEquals("Gasto registrado", n.title)
        assertEquals("$20.000 · Nequi · Comida y 1 más", n.text)
    }

    @Test fun twoNotesWithinAMinuteAreGrouped() = runTest {
        val e = InterpEnv(this)
        val a = e.interpret(op(monto = 20000))
        e.clock.advance(30.seconds)
        val b = e.interpret(op(monto = 50000), op(monto = 15000))
        assertEquals(1, e.notifier.singles.size)
        assertEquals(FakeGrouped(3, 85000), e.notifier.grouped.last().let { FakeGrouped(it.count, it.total) })
        assertTrue(e.notifier.cancelled.containsAll(listOf(a, b)))
    }

    @Test fun afterTheWindowItIsSingleAgain() = runTest {
        val e = InterpEnv(this)
        e.interpret(op())
        e.clock.advance(61.seconds)
        e.interpret(op())
        assertEquals(2, e.notifier.singles.size)
        assertTrue(e.notifier.grouped.isEmpty())
    }

    @Test fun noteTypeIsNotNotified() = runTest {
        val e = InterpEnv(this)
        e.interpret(op(tipo = "nota", monto = null, cuenta = null, categoria = null))
        assertTrue(e.notifier.singles.isEmpty())
        e.interpret(op(tipo = "nota", monto = null, cuenta = null, categoria = null))
        assertTrue(e.notifier.grouped.isEmpty())
    }

    @Test fun pendingReviewIsNotNotified() = runTest {
        val e = InterpEnv(this)
        e.interpret(op(confianza = 0.5))
        assertTrue(e.notifier.singles.isEmpty())
    }

    @Test fun foregroundDoesNotNotifyAndNeverLater() = runTest {
        val e = InterpEnv(this)
        e.notifier.isAppInForeground = true
        e.interpret(op())
        e.notifier.isAppInForeground = false
        e.planner.onSaved(-1)
        e.interpret(op())
        assertEquals(1, e.notifier.singles.size)
    }

    @Test fun eachOperationOnlyOnce() = runTest {
        val e = InterpEnv(this)
        val id = e.interpret(op())
        e.planner.onSaved(id)
        e.planner.onSaved(id)
        assertEquals(1, e.notifier.singles.size)
        assertTrue(e.operations.forCapture(id).all { it.notified })
    }

    private data class FakeGrouped(val count: Int, val total: Long)
}
