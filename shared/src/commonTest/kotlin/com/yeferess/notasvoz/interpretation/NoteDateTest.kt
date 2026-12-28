package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.platform.TransportResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

/** T017 / FR-022: "ahora" es la hora de la nota y una operación sin fecha recibe la fecha de la nota. */
class NoteDateTest {
    private fun okWithoutDate() = TransportResult.Http(
        200,
        """{"interpretacion":{"operaciones":[{"tipo":"gasto","monto":10000,"cuenta":"Nequi","cuenta_destino":null,
        |"categoria":"Comida","categoria_nueva":false,"descripcion":"almuerzo","fecha":null,"hora":null,
        |"recurrencia":null,"confianza":0.95,"faltantes":[]}],"incompleta":false},
        |"meta":{"proveedor":"anthropic","modelo":"claude-haiku-5-5","version_contrato":1,"tokens_entrada":10,"tokens_salida":5}}""".trimMargin(),
        null,
    )

    @Test fun sendsNoteTimeAsNow() = runTest {
        val e = InterpEnv(this)
        val id = e.note("ayer gasté 10 mil en almuerzo") // 2025-12-15 12:00 UTC = 07:00 en Bogotá
        e.clock.advance(30.hours) // se interpreta un día después, sin red mientras tanto
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(okWithoutDate())
        e.runner.drain()
        assertTrue(e.transport.sent.single().contains("\"ahora\":\"2025-12-15T07:00:00-05:00\""), e.transport.sent.single())
    }

    @Test fun operationWithoutDateGetsNoteDate() = runTest {
        val e = InterpEnv(this)
        val id = e.note("gasté 10 mil en almuerzo")
        e.clock.advance(30.hours)
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(okWithoutDate())
        e.runner.drain()
        assertEquals("2025-12-15", e.operations.forCapture(id).single().draft.date)
    }

    @Test fun operationWithoutTimeGetsNoteTime() = runTest {
        val e = InterpEnv(this)
        val id = e.note("gasté 10 mil en almuerzo") // 07:00 en Bogotá
        e.clock.advance(30.hours)
        e.queue.enqueue(id, e.clock.now())
        e.transport.enqueue(okWithoutDate())
        e.runner.drain()
        assertEquals("07:00", e.operations.forCapture(id).single().draft.time)
    }
}
