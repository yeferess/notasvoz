package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.contract.ContractJson
import com.yeferess.notasvoz.interpretation.contract.ErrorEnvelopeDto
import com.yeferess.notasvoz.platform.TransportResult
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Resultado de un intento que no terminó en una interpretación guardada (research R3). */
sealed interface AttemptOutcome {
    /** No se pudo enviar. No gasta cupo; espera sin tope. */
    data object NoNetwork : AttemptOutcome

    /** Gastó cupo y se puede reintentar: 30 s, 2 min, y al tercero `FAILED`. */
    data class Costly(val code: String) : AttemptOutcome

    /** `limite_alcanzado`: no gasta cupo; espera lo que diga el servicio (mínimo 30 s). */
    data class RateLimited(val retryAfter: Duration) : AttemptOutcome

    /** Sin reintento automático. [costly] indica si gastó cupo. */
    data class Fatal(val code: String, val costly: Boolean) : AttemptOutcome
}

/** Lo que hay que hacer con el trabajo después del intento. */
sealed interface RetryDecision {
    data class Reschedule(val at: Instant, val costlyAttempts: Int, val backoffStep: Int, val lastError: String) : RetryDecision
    data class Fail(val costlyAttempts: Int, val lastError: String) : RetryDecision
}

/** Reglas de reintento (FR-004, FR-005, research R3). Funciones puras. */
object RetryPolicy {
    const val MAX_COSTLY_ATTEMPTS = 3
    val COSTLY_DELAYS = listOf(30.seconds, 2.minutes, 10.minutes)
    val NO_NETWORK_BASE = 30.seconds
    val NO_NETWORK_MAX = 1.hours
    val MIN_RATE_LIMIT = 30.seconds

    const val NO_NETWORK = "sin_red"
    const val TIMED_OUT = "tiempo_agotado"
    const val INVALID = "interpretacion_invalida"
    const val RATE_LIMITED = "limite_alcanzado"
    const val TEXT_CHANGED = "texto_cambiado"
    const val SAVE_FAILED = "error_al_guardar"

    /** Clasifica una respuesta que no es un 200 válido. */
    fun classify(result: TransportResult): AttemptOutcome = when (result) {
        TransportResult.NoNetwork -> AttemptOutcome.NoNetwork
        TransportResult.TimedOutAfterSend -> AttemptOutcome.Costly(TIMED_OUT)
        is TransportResult.Http -> classifyHttp(result)
    }

    private fun classifyHttp(r: TransportResult.Http): AttemptOutcome {
        val error = runCatching { ContractJson.decodeFromString(ErrorEnvelopeDto.serializer(), r.body).error }.getOrNull()
        val code = error?.codigo
        return when {
            r.status == 200 -> AttemptOutcome.Costly(INVALID) // 200 que no pasó la validación
            r.status == 429 -> AttemptOutcome.RateLimited(
                maxOf((error?.retryAfterS ?: r.retryAfterS ?: 0L).seconds, MIN_RATE_LIMIT),
            )
            code == "configuracion_invalida" -> AttemptOutcome.Fatal(code, costly = true)
            r.status in 400..499 -> AttemptOutcome.Fatal(code ?: "http_${r.status}", costly = false)
            else -> AttemptOutcome.Costly(code ?: "http_${r.status}")
        }
    }

    fun decide(outcome: AttemptOutcome, costlyAttempts: Int, backoffStep: Int, now: Instant): RetryDecision = when (outcome) {
        AttemptOutcome.NoNetwork -> RetryDecision.Reschedule(
            at = now + noNetworkDelay(backoffStep),
            costlyAttempts = costlyAttempts,
            backoffStep = backoffStep + 1,
            lastError = NO_NETWORK,
        )
        is AttemptOutcome.RateLimited -> RetryDecision.Reschedule(
            at = now + outcome.retryAfter,
            costlyAttempts = costlyAttempts,
            backoffStep = 0,
            lastError = RATE_LIMITED,
        )
        is AttemptOutcome.Costly -> {
            val attempts = costlyAttempts + 1
            if (attempts >= MAX_COSTLY_ATTEMPTS) {
                RetryDecision.Fail(attempts, outcome.code)
            } else {
                RetryDecision.Reschedule(now + costlyDelay(attempts), attempts, 0, outcome.code)
            }
        }
        is AttemptOutcome.Fatal -> RetryDecision.Fail(costlyAttempts + if (outcome.costly) 1 else 0, outcome.code)
    }

    /** Espera tras el intento número [attempts] que gastó cupo (1 → 30 s, 2 → 2 min, 3 → 10 min). */
    fun costlyDelay(attempts: Int): Duration = COSTLY_DELAYS[(attempts - 1).coerceIn(0, COSTLY_DELAYS.lastIndex)]

    /** 30 s × 4ⁿ, con tope de 1 h. */
    fun noNetworkDelay(step: Int): Duration {
        var d = NO_NETWORK_BASE
        repeat(step.coerceAtMost(10)) { d = minOf(d * 4, NO_NETWORK_MAX) }
        return minOf(d, NO_NETWORK_MAX)
    }

    /** Errores que gastaron cupo: la nota muestra "reintento en …" (research R8). */
    fun isCostlyError(code: String?): Boolean = code != null && code != NO_NETWORK && code != RATE_LIMITED
}
