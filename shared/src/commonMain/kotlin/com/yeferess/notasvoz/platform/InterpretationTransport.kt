package com.yeferess.notasvoz.platform

/**
 * Envía la petición al servicio de interpretación (contracts/platform-interfaces.md). La URL y el
 * token los recibe al construirse. Nunca registra el cuerpo ni el token (FR-020).
 */
interface InterpretationTransport {
    suspend fun post(body: String): TransportResult
}

sealed interface TransportResult {
    /** El servicio respondió (cualquier código HTTP). */
    data class Http(val status: Int, val body: String, val retryAfterS: Long?) : TransportResult

    /** No se pudo enviar: sin red, DNS o fallo al conectar. No gastó cupo. */
    data object NoNetwork : TransportResult

    /** Se envió, pero la respuesta no llegó a tiempo: puede haber gastado cupo (FR-005). */
    data object TimedOutAfterSend : TransportResult
}
