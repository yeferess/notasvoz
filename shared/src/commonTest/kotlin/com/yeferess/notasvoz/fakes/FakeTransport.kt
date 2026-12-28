package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.platform.InterpretationTransport
import com.yeferess.notasvoz.platform.TransportResult

/** Respuestas en guion; sin guion responde [fallback]. Guarda los cuerpos enviados. */
class FakeTransport(var fallback: TransportResult = TransportResult.NoNetwork) : InterpretationTransport {
    val script = ArrayDeque<TransportResult>()
    val sent = mutableListOf<String>()

    /** Se ejecuta durante el envío, antes de responder (para simular cambios concurrentes). */
    var duringSend: (suspend () -> Unit)? = null

    fun enqueue(vararg r: TransportResult) = script.addAll(r)

    override suspend fun post(body: String): TransportResult {
        sent += body
        duringSend?.invoke()
        return script.removeFirstOrNull() ?: fallback
    }
}
