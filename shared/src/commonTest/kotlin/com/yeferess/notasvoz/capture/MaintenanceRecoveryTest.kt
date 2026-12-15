package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.audio.WavHeader
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.fakes.FakeAudioFileStore
import com.yeferess.notasvoz.fakes.FakeClock
import com.yeferess.notasvoz.fakes.FakeVoiceRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

class MaintenanceRecoveryTest {

    private class Env(test: TestScope) {
        val dispatcher = UnconfinedTestDispatcher(test.testScheduler)
        val clock = FakeClock(scheduler = test.testScheduler)
        val files = FakeAudioFileStore()
        val recorder = FakeVoiceRecorder(files)
        val db = createTestDatabase()
        val repo = CaptureRepository(db)
        val service = CaptureService(
            repo, recorder, files, clock,
            scope = CoroutineScope(test.backgroundScope.coroutineContext + dispatcher),
            io = dispatcher,
            drafts = DraftRepository(db),
        )
        val maintenance = MaintenanceService(repo, files, clock, activeRecordingId = { service.activeRecording.value?.id })

        /** Fila que quedó en `RECORDING` porque el proceso murió a mitad de grabación. */
        fun orphanRecording(ms: Long): Long {
            val createdAt = clock.now()
            val id = repo.insert(CaptureSource.VOICE, CaptureStatus.RECORDING, "parcial", createdAt = createdAt)
            val file = files.newFileName(id)
            repo.setAudioFile(id, file)
            files.putWav(file, ms, provisionalHeader = true)
            return id
        }
    }

    @Test
    fun una_grabacion_interrumpida_de_medio_segundo_o_mas_se_recupera() = runTest {
        val env = Env(this)
        val id = env.orphanRecording(ms = 2_000)
        val createdAt = env.repo.get(id)!!.createdAt
        env.clock.advance(3.hours)

        env.maintenance.run()

        val c = env.repo.get(id)!!
        assertEquals(CaptureStatus.PENDING, c.status)
        assertEquals(2_000L, c.audioDurationMs)
        assertEquals(createdAt, c.createdAt, "conserva la hora en que empezó a grabarse")
        assertEquals("parcial", c.text)
        assertContentEquals(WavHeader.build(64_000), env.files.header(c.audioFile!!), "cabecera reparada")
        assertEquals(listOf(id), env.repo.inbox().map { it.id })
    }

    @Test
    fun una_grabacion_interrumpida_de_menos_de_medio_segundo_se_borra() = runTest {
        val env = Env(this)
        val id = env.orphanRecording(ms = 300)

        env.maintenance.run()

        assertNull(env.repo.get(id))
        assertTrue(env.files.files.isEmpty())
    }

    @Test
    fun una_fila_recording_sin_archivo_se_borra() = runTest {
        val env = Env(this)
        val id = env.orphanRecording(ms = 2_000)
        env.files.files.clear()

        env.maintenance.run()

        assertNull(env.repo.get(id))
    }

    @Test
    fun no_toca_la_grabacion_en_curso() = runTest {
        val env = Env(this)
        val active = assertIs<StartResult.Started>(env.service.startVoice()).id
        env.recorder.record(2_000)
        val before = env.files.files.getValue("capture_$active.wav").copyOf()

        env.maintenance.run()

        assertEquals(CaptureStatus.RECORDING, env.repo.get(active)!!.status)
        assertContentEquals(before, env.files.files.getValue("capture_$active.wav"))
    }

    @Test
    fun ejecutar_dos_veces_da_el_mismo_resultado() = runTest {
        val env = Env(this)
        val id = env.orphanRecording(ms = 1_000)
        env.maintenance.run()
        val once = env.repo.get(id)
        env.maintenance.run()
        assertEquals(once, env.repo.get(id))
    }
}
