package com.yeferess.notasvoz.ui

import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.platform.InterruptionCause
import com.yeferess.notasvoz.platform.PlayerState
import com.yeferess.notasvoz.platform.RecorderStartException
import com.yeferess.notasvoz.speech.LanguageAvailability
import com.yeferess.notasvoz.platform.TranscriptionIssue
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class CaptureViewModelVoiceTest {

    @Test
    fun sin_permiso_lo_pide_y_muestra_el_aviso_sin_grabar() = runTest {
        val env = VmEnv(this)
        env.permission.granted = false

        env.vm.onRecordPress()

        assertEquals(1, env.permission.requests)
        assertEquals(Banner.MicPermissionNeeded, env.state.banner)
        assertEquals(RecordingUi.Idle, env.state.recording)
        assertEquals(0, env.recorder.startCount)
    }

    @Test
    fun soltar_tras_un_segundo_guarda_y_la_nota_aparece_en_la_bandeja() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        assertIs<RecordingUi.Recording>(env.state.recording)
        env.recorder.record(1_000)
        env.recorder.emitTranscript("gasté 12 mil")
        advanceTimeBy(1.seconds)
        assertEquals("gasté 12 mil", (env.state.recording as RecordingUi.Recording).liveText)

        env.vm.onRecordRelease()

        assertEquals(RecordingUi.Idle, env.state.recording)
        val item = env.state.inbox.single()
        assertEquals(CaptureSource.VOICE, item.source)
        assertEquals("gasté 12 mil", item.text)
        assertEquals(AudioAvailability.Available, item.audio)
    }

    @Test
    fun soltar_antes_de_medio_segundo_muestra_mantener_presionado() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.record(300)
        advanceTimeBy(300.milliseconds)
        env.vm.onRecordRelease()

        assertEquals(Banner.HoldToRecord, env.state.banner)
        assertTrue(env.state.inbox.isEmpty())
    }

    @Test
    fun soltar_sobre_la_zona_de_cancelar_no_crea_nota() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.record(2_000)
        env.vm.onRecordDrag(overCancel = true)
        assertTrue((env.state.recording as RecordingUi.Recording).overCancelZone)

        env.vm.onRecordRelease()

        assertEquals(RecordingUi.Idle, env.state.recording)
        assertTrue(env.state.inbox.isEmpty())
        assertTrue(env.files.files.isEmpty())
    }

    @Test
    fun a_los_60_segundos_se_corta_y_guarda_sola() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.record(60_000)
        advanceTimeBy(60.seconds + 200.milliseconds)

        assertEquals(RecordingUi.Idle, env.state.recording)
        assertEquals(60_000L, env.repo.inbox().single().audioDurationMs)
        assertFalse(env.recorder.isRecording)

        env.vm.onRecordRelease() // soltar después del corte no hace nada
        assertEquals(1, env.repo.inbox().size)
        assertNull(env.state.banner)
    }

    @Test
    fun pasar_a_segundo_plano_grabando_guarda_la_nota() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.record(1_200)

        env.vm.onAppBackground()

        assertEquals(RecordingUi.Idle, env.state.recording)
        assertEquals(CaptureStatus.PENDING, env.repo.inbox().single().status)
    }

    @Test
    fun una_interrupcion_vuelve_al_estado_inicial_y_guarda() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.record(1_000)
        env.recorder.interrupt(InterruptionCause.PHONE_CALL)

        assertEquals(RecordingUi.Idle, env.state.recording)
        assertEquals(1, env.state.inbox.size)
    }

    @Test
    fun sin_espacio_durante_la_grabacion_guarda_y_avisa() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.record(1_000)
        env.recorder.interrupt(InterruptionCause.STORAGE_FULL)

        assertEquals(Banner.StorageFull, env.state.banner)
        assertEquals(1, env.state.inbox.size)
    }

    @Test
    fun idioma_local_faltante_avisa_sin_bloquear_la_grabacion() = runTest {
        val env = VmEnv(this)
        env.speechModel.availability = mapOf("es-US" to LanguageAvailability.DOWNLOADABLE)
        env.vm // se crea y revisa el idioma
        assertEquals(Banner.SpeechModelMissing, env.state.banner)

        env.vm.onRecordPress()
        env.recorder.record(1_000)
        env.vm.onRecordRelease()
        assertEquals(1, env.state.inbox.size)

        env.vm.onDownloadSpeechModel()
        assertEquals(listOf("es-US"), env.speechModel.downloadRequests)
        assertNull(env.state.banner)
    }

    @Test
    fun el_reconocedor_avisa_que_falta_el_idioma_durante_la_grabacion() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.emitTranscriptionUnavailable(TranscriptionIssue.LANGUAGE_NOT_INSTALLED)
        assertEquals(Banner.SpeechModelMissing, env.state.banner)
        assertIs<RecordingUi.Recording>(env.state.recording)
    }

    @Test
    fun microfono_ocupado_avisa_sin_dejar_filas() = runTest {
        val env = VmEnv(this)
        env.recorder.startError = RecorderStartException.MicrophoneUnavailable()

        env.vm.onRecordPress()

        assertEquals(Banner.MicUnavailable, env.state.banner)
        assertEquals(RecordingUi.Idle, env.state.recording)
        assertEquals(0, env.repo.byStatus(CaptureStatus.RECORDING).size)
    }

    @Test
    fun empezar_a_grabar_detiene_la_reproduccion() = runTest {
        val env = VmEnv(this)
        env.files.putWav("x.wav", 1_000)
        env.player.play("x.wav")

        env.vm.onRecordPress()

        assertEquals(PlayerState.Idle, env.player.state.value)
    }

    @Test
    fun volver_al_primer_plano_recupera_grabaciones_pero_no_la_activa() = runTest {
        val env = VmEnv(this)
        env.vm.onRecordPress()
        env.recorder.record(1_000)
        env.vm.onAppForeground()
        assertEquals(CaptureStatus.RECORDING, env.repo.byStatus(CaptureStatus.RECORDING).single().status)
    }
}
