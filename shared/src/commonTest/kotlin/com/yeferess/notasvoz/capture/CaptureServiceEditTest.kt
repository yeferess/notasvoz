package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.ui.VmEnv
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class CaptureServiceEditTest {

    private suspend fun VmEnv.voiceNote(text: String?): Long {
        val id = assertIs<StartResult.Started>(service.startVoice()).id
        recorder.record(1_000)
        text?.let { recorder.emitTranscript(it) }
        service.finishVoice()
        return id
    }

    @Test
    fun editar_reemplaza_el_texto_y_conserva_el_audio() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote("gaste 12 mil")
        val audio = env.repo.get(id)!!.audioFile

        assertEquals(EditResult.Saved, env.service.editText(id, "gasté 12 mil en almuerzo"))

        val c = env.repo.get(id)!!
        assertEquals("gasté 12 mil en almuerzo", c.text)
        assertEquals(audio, c.audioFile)
        assertEquals(CaptureStatus.PENDING, c.status)
    }

    @Test
    fun en_una_nota_de_teclado_no_se_acepta_vacio_ni_mas_de_1000_caracteres() = runTest {
        val env = VmEnv(this)
        val id = assertIs<SaveResult.Saved>(env.service.saveKeyboard("café")).id

        assertEquals(EditResult.Invalid, env.service.editText(id, "   "))
        assertEquals(EditResult.Invalid, env.service.editText(id, "a".repeat(1001)))
        assertEquals("café", env.repo.get(id)!!.text)
        assertEquals(EditResult.Saved, env.service.editText(id, "a".repeat(1000)))
    }

    @Test
    fun en_una_nota_de_voz_no_hay_limite_y_el_vacio_la_deja_sin_transcripcion() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote("algo")
        assertEquals(EditResult.Saved, env.service.editText(id, "a".repeat(3000)))
        assertEquals(3000, env.repo.get(id)!!.text!!.length)

        assertEquals(EditResult.Saved, env.service.editText(id, "  "))
        assertNull(env.repo.get(id)!!.text)
        assertEquals(CaptureSource.VOICE, env.repo.get(id)!!.source)
    }

    @Test
    fun el_texto_del_reconocedor_que_llega_despues_de_editar_no_la_reemplaza() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote("gaste")
        env.service.editText(id, "gasté 20 mil")

        env.recorder.emitTranscript("gaste veinte mil", isFinal = true)

        assertEquals("gasté 20 mil", env.repo.get(id)!!.text)
    }

    @Test
    fun editar_una_nota_que_no_esta_en_la_bandeja_no_hace_nada() = runTest {
        val env = VmEnv(this)
        assertEquals(EditResult.NotFound, env.service.editText(999, "x"))
    }
}
