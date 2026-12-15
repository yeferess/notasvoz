package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.fakes.FakeAudioFileStore
import com.yeferess.notasvoz.fakes.FakeClock
import com.yeferess.notasvoz.fakes.FakeVoiceRecorder
import com.yeferess.notasvoz.platform.InterruptionCause
import com.yeferess.notasvoz.platform.RecorderStartException
import com.yeferess.notasvoz.platform.TranscriptionIssue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class CaptureServiceVoiceTest {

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
        val events = mutableListOf<CaptureEvent>()

        init {
            test.backgroundScope.launch(dispatcher) { service.events.collect { events += it } }
        }
    }

    private suspend fun Env.started(): Long =
        assertIs<StartResult.Started>(service.startVoice()).id

    @Test
    fun empezar_crea_la_fila_en_recording_con_su_archivo_y_la_hora_de_inicio() = runTest {
        val env = Env(this)
        val startAt = env.clock.now()
        val id = env.started()

        val c = env.repo.get(id)!!
        assertEquals(CaptureStatus.RECORDING, c.status)
        assertEquals(CaptureSource.VOICE, c.source)
        assertEquals("capture_$id.wav", c.audioFile)
        assertEquals(startAt, c.createdAt)
        assertEquals("capture_$id.wav", env.recorder.currentFile)
        assertTrue(env.repo.inbox().isEmpty(), "una nota grabando no aparece en la bandeja")
    }

    @Test
    fun soltar_con_medio_segundo_o_mas_deja_la_nota_pendiente_con_su_duracion() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.record(1_500)

        val result = assertIs<FinishResult.Saved>(env.service.finishVoice())
        assertEquals(id, result.id)
        val c = env.repo.get(id)!!
        assertEquals(CaptureStatus.PENDING, c.status)
        assertEquals(1_500L, c.audioDurationMs)
        assertTrue(env.files.exists(c.audioFile!!))
    }

    @Test
    fun soltar_antes_de_medio_segundo_borra_fila_y_archivo() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.record(499)

        assertEquals(FinishResult.TooShort, env.service.finishVoice())
        assertNull(env.repo.get(id))
        assertTrue(env.files.files.isEmpty())
    }

    @Test
    fun cancelar_borra_fila_y_archivo() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.record(3_000)

        env.service.cancelVoice()
        assertNull(env.repo.get(id))
        assertTrue(env.files.files.isEmpty())
        assertEquals(1, env.recorder.cancelCount)
    }

    @Test
    fun cada_interrupcion_con_medio_segundo_o_mas_guarda_la_nota() = runTest {
        for (cause in InterruptionCause.entries) {
            val env = Env(this)
            val id = env.started()
            env.recorder.record(800)
            env.recorder.interrupt(cause)

            val c = env.repo.get(id)!!
            assertEquals(CaptureStatus.PENDING, c.status, "causa $cause")
            assertEquals(800L, c.audioDurationMs, "causa $cause")
            assertNull(env.service.activeRecording.value)
            assertEquals(CaptureEvent.Interrupted(cause, saved = true), env.events.last())
        }
    }

    @Test
    fun una_interrupcion_antes_de_medio_segundo_no_deja_nota() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.record(200)
        env.recorder.interrupt(InterruptionCause.PHONE_CALL)

        assertNull(env.repo.get(id))
        assertTrue(env.files.files.isEmpty())
        assertEquals(CaptureEvent.Interrupted(InterruptionCause.PHONE_CALL, saved = false), env.events.last())
    }

    @Test
    fun parciales_y_final_se_escriben_en_el_texto() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.record(1_000)
        env.recorder.emitTranscript("gasté")
        assertEquals("gasté", env.repo.get(id)!!.text)
        assertEquals("gasté", env.service.activeRecording.value?.liveText)
        env.recorder.emitTranscript("gasté 12 mil")
        env.service.finishVoice()
        env.recorder.emitTranscript("gasté 12 mil en almuerzo", isFinal = true)

        assertEquals("gasté 12 mil en almuerzo", env.repo.get(id)!!.text)
    }

    @Test
    fun texto_que_llega_mas_de_5_segundos_despues_de_soltar_se_ignora() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.record(1_000)
        env.recorder.emitTranscript("hola")
        env.service.finishVoice()
        advanceTimeBy(5.seconds + 1.milliseconds)
        env.recorder.emitTranscript("hola tarde", isFinal = true)

        assertEquals("hola", env.repo.get(id)!!.text)
    }

    @Test
    fun un_fallo_tras_un_parcial_conserva_el_ultimo_parcial() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.record(1_000)
        env.recorder.emitTranscript("compré pan")
        env.recorder.emitTranscriptionUnavailable(TranscriptionIssue.RECOGNIZER_ERROR)
        env.recorder.record(1_000)
        env.service.finishVoice()

        val c = env.repo.get(id)!!
        assertEquals("compré pan", c.text)
        assertEquals(CaptureStatus.PENDING, c.status, "el fallo del reconocedor no detiene la grabación")
        assertEquals(2_000L, c.audioDurationMs)
    }

    @Test
    fun sin_ningun_texto_la_nota_queda_sin_transcripcion() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.emitTranscriptionUnavailable(TranscriptionIssue.LANGUAGE_NOT_INSTALLED)
        env.recorder.record(1_000)
        env.service.finishVoice()

        assertNull(env.repo.get(id)!!.text)
        assertEquals(
            CaptureEvent.TranscriptionUnavailable(TranscriptionIssue.LANGUAGE_NOT_INSTALLED),
            env.events.single(),
        )
    }

    @Test
    fun un_parcial_vacio_no_borra_el_texto_ya_recibido() = runTest {
        val env = Env(this)
        val id = env.started()
        env.recorder.emitTranscript("uno")
        env.recorder.emitTranscript("   ")
        assertEquals("uno", env.repo.get(id)!!.text)
    }

    @Test
    fun si_el_microfono_no_puede_empezar_no_queda_ninguna_fila() = runTest {
        val cases = mapOf(
            RecorderStartException.MicrophoneUnavailable() to StartFailure.MIC_UNAVAILABLE,
            RecorderStartException.PermissionDenied() to StartFailure.PERMISSION_DENIED,
            RecorderStartException.StorageFull() to StartFailure.STORAGE_FULL,
        )
        for ((error, expected) in cases) {
            val env = Env(this)
            env.recorder.startError = error
            val result = assertIs<StartResult.Failed>(env.service.startVoice())
            assertEquals(expected, result.reason)
            assertEquals(0, env.repo.byStatus(CaptureStatus.RECORDING).size)
            assertTrue(env.files.files.isEmpty())
        }
    }
}
