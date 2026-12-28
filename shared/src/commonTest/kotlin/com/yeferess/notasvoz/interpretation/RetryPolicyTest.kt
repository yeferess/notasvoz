package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.InterpEnv.Companion.error
import com.yeferess.notasvoz.platform.TransportResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** T021: una prueba por fila de research R3 (FR-004, FR-005, SC-006). */
class RetryPolicyTest {
    private val now = Instant.fromEpochMilliseconds(1_000_000)

    private fun decide(r: TransportResult, attempts: Int = 0, step: Int = 0) =
        RetryPolicy.decide(RetryPolicy.classify(r), attempts, step, now)

    @Test fun costlyErrorsWait30s2minThenFailAtThird() {
        for (code in listOf(502 to "interpretacion_invalida", 503 to "proveedor_no_disponible", 500 to "error_interno")) {
            val first = assertIs<RetryDecision.Reschedule>(decide(error(code.first, code.second), attempts = 0))
            assertEquals(now + 30.seconds, first.at)
            assertEquals(1, first.costlyAttempts)
            assertEquals(code.second, first.lastError)
            val second = assertIs<RetryDecision.Reschedule>(decide(error(code.first, code.second), attempts = 1))
            assertEquals(now + 2.minutes, second.at)
            val third = assertIs<RetryDecision.Fail>(decide(error(code.first, code.second), attempts = 2))
            assertEquals(3, third.costlyAttempts)
        }
    }

    @Test fun noNetworkGrowsWithoutCapAndCostsNothing() {
        val d0 = assertIs<RetryDecision.Reschedule>(decide(TransportResult.NoNetwork, attempts = 2, step = 0))
        assertEquals(now + 30.seconds, d0.at)
        assertEquals(2, d0.costlyAttempts)
        assertEquals(1, d0.backoffStep)
        val d1 = assertIs<RetryDecision.Reschedule>(decide(TransportResult.NoNetwork, step = 1))
        assertEquals(now + 2.minutes, d1.at)
        val d9 = assertIs<RetryDecision.Reschedule>(decide(TransportResult.NoNetwork, step = 9))
        assertEquals(now + 1.hours, d9.at)
        assertIs<RetryDecision.Reschedule>(decide(TransportResult.NoNetwork, attempts = 2, step = 50))
    }

    @Test fun rateLimitRespectsRetryAfterWithMinimum() {
        val d = assertIs<RetryDecision.Reschedule>(decide(error(429, "limite_alcanzado", 600), attempts = 1))
        assertEquals(now + 600.seconds, d.at)
        assertEquals(1, d.costlyAttempts)
        assertEquals(RetryPolicy.RATE_LIMITED, d.lastError)
        val short = assertIs<RetryDecision.Reschedule>(decide(error(429, "limite_alcanzado", 5)))
        assertEquals(now + 30.seconds, short.at)
        val headerOnly = assertIs<RetryDecision.Reschedule>(decide(TransportResult.Http(429, "", 90)))
        assertEquals(now + 90.seconds, headerOnly.at)
    }

    @Test fun badRequestAndUnauthorizedFailWithoutCost() {
        val a = assertIs<RetryDecision.Fail>(decide(error(400, "peticion_invalida"), attempts = 1))
        assertEquals(1, a.costlyAttempts)
        val b = assertIs<RetryDecision.Fail>(decide(error(401, "no_autorizado")))
        assertEquals(0, b.costlyAttempts)
        assertEquals("no_autorizado", b.lastError)
    }

    @Test fun invalidConfigurationFailsAndCosts() {
        val d = assertIs<RetryDecision.Fail>(decide(error(500, "configuracion_invalida")))
        assertEquals(1, d.costlyAttempts)
    }

    @Test fun timeoutAfterSendCostsLikeInvalid() {
        val d = assertIs<RetryDecision.Reschedule>(decide(TransportResult.TimedOutAfterSend))
        assertEquals(1, d.costlyAttempts)
        assertEquals(now + 30.seconds, d.at)
        assertIs<RetryDecision.Fail>(decide(TransportResult.TimedOutAfterSend, attempts = 2))
    }

    @Test fun invalid200CountsAsInvalidInterpretation() {
        val d = assertIs<RetryDecision.Reschedule>(decide(TransportResult.Http(200, "{}", null)))
        assertEquals(RetryPolicy.INVALID, d.lastError)
        assertEquals(1, d.costlyAttempts)
    }
}
