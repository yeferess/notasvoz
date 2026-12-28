package com.yeferess.notasvoz.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * `POST` al servicio con `HttpURLConnection` (research R4): solo HTTPS, `Authorization: Bearer`,
 * plazo de 20 s. No registra el cuerpo ni el token (FR-020).
 */
class HttpInterpretationTransport(private val url: String, private val token: String) : InterpretationTransport {

    override suspend fun post(body: String): TransportResult = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "El servicio de interpretación debe usar HTTPS" }
        val conn = URL(url).openConnection() as HttpURLConnection
        var sent = false
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.doOutput = true
            conn.useCaches = false
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            val bytes = body.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            sent = true
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val retryAfter = conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
            TransportResult.Http(status, text, retryAfter)
        } catch (e: SocketTimeoutException) {
            if (sent) TransportResult.TimedOutAfterSend else TransportResult.NoNetwork
        } catch (e: IOException) {
            // Sin red, DNS o conexión rechazada antes de enviar; si ya se envió, pudo gastar cupo.
            if (sent) TransportResult.TimedOutAfterSend else TransportResult.NoNetwork
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 20_000
    }
}
