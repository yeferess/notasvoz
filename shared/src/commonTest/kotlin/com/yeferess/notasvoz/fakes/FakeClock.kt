package com.yeferess.notasvoz.fakes

import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * Reloj de pruebas. Avanza a mano con [advance] y, si se le pasa un [scheduler], también con el
 * tiempo virtual de las corrutinas de prueba.
 */
class FakeClock(
    private val start: Instant = Instant.fromEpochMilliseconds(1_765_800_000_000), // 2025-12-15
    private val scheduler: TestCoroutineScheduler? = null,
) : Clock {
    private var offset: Duration = Duration.ZERO

    override fun now(): Instant =
        start + offset + (scheduler?.currentTime ?: 0L).milliseconds

    fun advance(by: Duration) {
        offset += by
    }
}
