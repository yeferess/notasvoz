package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.error
import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.ok
import com.yeferess.notasvoz.platform.TransportResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** T024: los registros nunca llevan la transcripción, montos ni el token (FR-020, SC-007). */
class InterpretationLoggingTest {
    @Test fun logsHaveNoContent() = runTest {
        val e = InterpEnv(this)
        val texts = listOf("gasté 98765 en farmacia secreta", "pagué 4321 con nequi", "otra 55555")
        val ids = texts.map { e.note(it) }
        ids.forEach { e.queue.enqueue(it, e.clock.now()) }
        e.transport.enqueue(ok(), error(503, "proveedor_no_disponible"), TransportResult.NoNetwork)
        e.runner.drain()
        e.config.toString().let { assertFalse(it.contains("token-secreto-123")) }
        assertTrue(e.logs.isNotEmpty())
        val all = e.logs.joinToString("\n")
        for (t in texts) assertFalse(all.contains(t))
        for (secret in listOf("98765", "4321", "55555", "20000", "token-secreto-123", "farmacia", "nequi")) {
            assertFalse(all.contains(secret), "el registro contiene $secret")
        }
    }
}
