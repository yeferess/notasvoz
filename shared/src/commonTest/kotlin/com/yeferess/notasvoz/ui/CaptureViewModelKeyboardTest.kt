package com.yeferess.notasvoz.ui

import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.platform.RecorderStartException
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class CaptureViewModelKeyboardTest {

    @Test
    fun can_save_depende_del_texto() = runTest {
        val env = VmEnv(this)
        assertFalse(env.state.canSave)
        env.vm.onDraftChange("   ")
        assertFalse(env.state.canSave)
        env.vm.onDraftChange("café")
        assertTrue(env.state.canSave)
    }

    @Test
    fun el_borrador_se_persiste_300_ms_despues_de_la_ultima_tecla() = runTest {
        val env = VmEnv(this)
        env.vm.onDraftChange("c")
        advanceTimeBy(200.milliseconds)
        env.vm.onDraftChange("ca")
        advanceTimeBy(200.milliseconds)
        assertEquals("", env.drafts.load(), "todavía no han pasado 300 ms desde la última tecla")
        advanceTimeBy(150.milliseconds)
        assertEquals("ca", env.drafts.load())
    }

    @Test
    fun pasar_a_segundo_plano_persiste_el_borrador_de_inmediato() = runTest {
        val env = VmEnv(this)
        env.vm.onDraftChange("transferí 50 mil")
        env.vm.onAppBackground()
        assertEquals("transferí 50 mil", env.drafts.load())
    }

    @Test
    fun al_abrir_se_restaura_el_borrador() = runTest {
        val env = VmEnv(this)
        env.drafts.save("a medio escribir", env.clock.now())
        assertEquals("a medio escribir", env.state.draft)
        assertTrue(env.state.canSave)
    }

    @Test
    fun guardar_vacia_el_campo_y_la_nota_aparece_en_la_bandeja() = runTest {
        val env = VmEnv(this)
        env.vm.onDraftChange("café 5 mil")
        env.vm.onSaveDraft()

        assertEquals("", env.state.draft)
        assertFalse(env.state.canSave)
        assertEquals("", env.drafts.load())
        val item = env.state.inbox.single()
        assertEquals(CaptureSource.KEYBOARD, item.source)
        assertEquals("café 5 mil", item.text)
        assertEquals(AudioAvailability.None, item.audio)
    }

    @Test
    fun el_borrador_no_pasa_de_1000_caracteres() = runTest {
        val env = VmEnv(this)
        env.vm.onDraftChange("a".repeat(1200))
        assertEquals(1000, env.state.draft.length)
    }

    @Test
    fun sin_permiso_o_con_el_microfono_ocupado_se_puede_guardar_por_teclado() = runTest {
        val env = VmEnv(this)
        env.permission.granted = false
        env.vm.onRecordPress()
        env.vm.onDraftChange("sin micrófono")
        assertTrue(env.state.canSave)
        env.vm.onSaveDraft()
        assertEquals(1, env.state.inbox.size)

        env.permission.granted = true
        env.recorder.startError = RecorderStartException.MicrophoneUnavailable()
        env.vm.onRecordPress()
        assertEquals(Banner.MicUnavailable, env.state.banner)
        env.vm.onDraftChange("micrófono ocupado")
        env.vm.onSaveDraft()
        assertEquals(2, env.state.inbox.size)
    }

    @Test
    fun sin_espacio_avisa_y_conserva_el_texto_en_el_campo() = runTest {
        val env = VmEnv(this)
        env.vm.onDraftChange("arriendo 1 millón")
        env.driver.failWrites = true

        env.vm.onSaveDraft()

        assertEquals(Banner.StorageFull, env.state.banner)
        assertEquals("arriendo 1 millón", env.state.draft)
        env.driver.failWrites = false
        assertTrue(env.state.inbox.isEmpty())
    }
}
