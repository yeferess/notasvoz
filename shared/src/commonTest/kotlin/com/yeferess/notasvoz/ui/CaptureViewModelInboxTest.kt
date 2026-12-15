package com.yeferess.notasvoz.ui

import com.yeferess.notasvoz.capture.SaveResult
import com.yeferess.notasvoz.capture.StartResult
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.platform.PlayerState
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class CaptureViewModelInboxTest {

    private suspend fun VmEnv.voiceNote(text: String? = "hola"): Long {
        val id = assertIs<StartResult.Started>(service.startVoice()).id
        recorder.record(1_000)
        text?.let { recorder.emitTranscript(it) }
        service.finishVoice()
        return id
    }

    private fun VmEnv.item(id: Long) = state.inbox.single { it.id == id }

    @Test
    fun bandeja_vacia() = runTest {
        val env = VmEnv(this)
        assertTrue(env.state.inbox.isEmpty())
    }

    @Test
    fun cada_item_expone_origen_texto_o_sin_transcripcion_y_audio() = runTest {
        val env = VmEnv(this)
        env.vm
        val voice = env.voiceNote("gasté 5 mil")
        val silent = env.voiceNote(text = null)
        val typed = assertIs<SaveResult.Saved>(env.service.saveKeyboard("café")).id

        assertEquals(CaptureSource.VOICE, env.item(voice).source)
        assertEquals("gasté 5 mil", env.item(voice).text)
        assertEquals(AudioAvailability.Available, env.item(voice).audio)
        assertNull(env.item(silent).text, "la UI muestra \"Sin transcripción\"")
        assertEquals(CaptureSource.KEYBOARD, env.item(typed).source)
        assertEquals(AudioAvailability.None, env.item(typed).audio)
    }

    @Test
    fun audio_faltante_o_danado_se_marca_no_disponible() = runTest {
        val env = VmEnv(this)
        env.vm
        val missing = env.voiceNote()
        val broken = env.voiceNote()
        env.files.delete(env.repo.get(missing)!!.audioFile!!)
        env.player.corrupted += env.repo.get(broken)!!.audioFile!!

        env.vm.onPlay(missing)
        env.vm.onPlay(broken)

        assertEquals(AudioAvailability.Unavailable, env.item(missing).audio)
        assertEquals(AudioAvailability.Unavailable, env.item(broken).audio)
        assertEquals(PlayerState.Idle, env.player.state.value)
    }

    @Test
    fun reproducir_y_pausar() = runTest {
        val env = VmEnv(this)
        env.vm
        val id = env.voiceNote()
        env.vm.onPlay(id)
        assertTrue(env.item(id).playing)
        env.vm.onPause()
        assertEquals(false, env.item(id).playing)
    }

    @Test
    fun descartar_la_nota_que_suena_detiene_el_audio_y_editar_no() = runTest {
        val env = VmEnv(this)
        env.vm
        val id = env.voiceNote()
        env.vm.onPlay(id)

        env.vm.onEdit(id)
        env.vm.onConfirmEdit("hola editado")
        assertIs<PlayerState.Playing>(env.player.state.value)
        assertEquals("hola editado", env.item(id).text)

        env.vm.onDiscard(id)
        assertEquals(PlayerState.Idle, env.player.state.value)
    }

    @Test
    fun descartar_otra_nota_no_detiene_el_audio() = runTest {
        val env = VmEnv(this)
        env.vm
        val playing = env.voiceNote()
        val other = env.voiceNote()
        env.vm.onPlay(playing)
        env.vm.onDiscard(other)
        assertIs<PlayerState.Playing>(env.player.state.value)
    }

    @Test
    fun deshacer_dura_5_segundos_y_luego_se_purga() = runTest {
        val env = VmEnv(this)
        env.vm
        val id = env.voiceNote()

        env.vm.onDiscard(id)
        assertEquals(id, assertNotNull(env.state.undo).id)
        assertTrue(env.state.inbox.isEmpty())

        advanceTimeBy(4_900.milliseconds)
        assertNotNull(env.state.undo)
        advanceTimeBy(200.milliseconds)
        assertNull(env.state.undo)
        assertNull(env.repo.get(id), "borrado definitivo")
        assertTrue(env.files.files.isEmpty())
    }

    @Test
    fun deshacer_devuelve_la_nota() = runTest {
        val env = VmEnv(this)
        env.vm
        val id = env.voiceNote()
        env.vm.onDiscard(id)
        advanceTimeBy(2.seconds)

        env.vm.onUndo()

        assertNull(env.state.undo)
        assertEquals(listOf(id), env.state.inbox.map { it.id })
        advanceTimeBy(10.seconds)
        assertNotNull(env.repo.get(id), "deshacer cancela la purga")
    }

    @Test
    fun editar_abre_el_dialogo_con_su_limite_y_un_texto_invalido_lo_deja_abierto() = runTest {
        val env = VmEnv(this)
        env.vm
        val typed = assertIs<SaveResult.Saved>(env.service.saveKeyboard("café")).id
        val voice = env.voiceNote()

        env.vm.onEdit(typed)
        assertEquals(EditUi(typed, "café", maxChars = 1000), env.state.editing)
        env.vm.onConfirmEdit("  ")
        assertNotNull(env.state.editing, "vacío no se acepta en una nota de teclado")
        env.vm.onCancelEdit()
        assertNull(env.state.editing)

        env.vm.onEdit(voice)
        assertEquals(EditUi(voice, "hola", maxChars = null), env.state.editing)
        env.vm.onConfirmEdit("")
        assertNull(env.state.editing)
        assertNull(env.item(voice).text)
    }
}
