package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.createTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.time.measureTime

/** Referencia para SC-006: la medición real es en el teléfono (quickstart §3). */
class InboxPerformanceTest {
    @Test
    fun con_500_notas_la_bandeja_responde_en_menos_de_1_segundo() {
        val repo = CaptureRepository(createTestDatabase())
        repo.transaction {
            repeat(500) { i ->
                repo.insert(
                    if (i % 2 == 0) CaptureSource.VOICE else CaptureSource.KEYBOARD,
                    CaptureStatus.PENDING,
                    "nota $i con un texto de ejemplo",
                    createdAt = Instant.fromEpochMilliseconds(1_700_000_000_000 + i * 60_000L),
                )
            }
        }
        repo.inbox() // calentar
        lateinit var inbox: List<*>
        val took = measureTime { inbox = repo.inbox() }
        assertEquals(500, inbox.size)
        assertTrue(took.inWholeMilliseconds < 1_000, "tomó $took")
    }
}
