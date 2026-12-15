package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.capture.model.Capture
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.createTestDatabase
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class CaptureRepositoryTest {
    private fun at(ms: Long) = Instant.fromEpochMilliseconds(ms)

    @Test
    fun la_bandeja_solo_tiene_pendientes_de_la_mas_reciente_a_la_mas_antigua() {
        val repo = CaptureRepository(createTestDatabase())
        val old = repo.insert(CaptureSource.KEYBOARD, CaptureStatus.PENDING, "vieja", createdAt = at(1_000))
        val new = repo.insert(CaptureSource.KEYBOARD, CaptureStatus.PENDING, "nueva", createdAt = at(3_000))
        repo.insert(CaptureSource.VOICE, CaptureStatus.RECORDING, null, createdAt = at(4_000))
        repo.insert(CaptureSource.KEYBOARD, CaptureStatus.PROCESSED, "procesada", createdAt = at(5_000))
        repo.insert(CaptureSource.KEYBOARD, CaptureStatus.DISCARDED, "descartada", createdAt = at(6_000))

        assertEquals(listOf(new, old), repo.inbox().map(Capture::id))
    }

    @Test
    fun con_la_misma_fecha_gana_el_id_mayor() {
        val repo = CaptureRepository(createTestDatabase())
        val a = repo.insert(CaptureSource.KEYBOARD, CaptureStatus.PENDING, "a", createdAt = at(1_000))
        val b = repo.insert(CaptureSource.KEYBOARD, CaptureStatus.PENDING, "b", createdAt = at(1_000))

        assertEquals(listOf(b, a), repo.inbox().map(Capture::id))
    }

    @Test
    fun los_campos_se_guardan_y_se_leen_igual() {
        val repo = CaptureRepository(createTestDatabase())
        val id = repo.insert(
            CaptureSource.VOICE, CaptureStatus.PENDING, "hola",
            audioFile = "capture_1.wav", audioDurationMs = 1_234, createdAt = at(42),
        )

        val c = repo.get(id)!!
        assertEquals(CaptureSource.VOICE, c.source)
        assertEquals(CaptureStatus.PENDING, c.status)
        assertEquals("hola", c.text)
        assertEquals("capture_1.wav", c.audioFile)
        assertEquals(1_234L, c.audioDurationMs)
        assertEquals(at(42), c.createdAt)
        assertEquals(null, c.statusChangedAt)
    }

    @Test
    fun el_flujo_de_la_bandeja_emite_al_insertar_y_al_actualizar() = runTest {
        val repo = CaptureRepository(createTestDatabase())
        val seen = mutableListOf<List<String?>>()
        val unconfined = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(unconfined) {
            repo.observeInbox(unconfined).collect { list -> seen += list.map { it.text } }
        }

        val id = repo.insert(CaptureSource.KEYBOARD, CaptureStatus.PENDING, "uno", createdAt = at(1))
        repo.updateText(id, "uno editado")

        assertEquals(listOf(emptyList(), listOf("uno"), listOf("uno editado")), seen)
    }
}
