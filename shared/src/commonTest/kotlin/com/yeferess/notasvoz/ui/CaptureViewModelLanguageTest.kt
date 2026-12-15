package com.yeferess.notasvoz.ui

import com.yeferess.notasvoz.speech.LanguageAvailability.DOWNLOADABLE
import com.yeferess.notasvoz.speech.LanguageAvailability.DOWNLOADING
import com.yeferess.notasvoz.speech.LanguageAvailability.INSTALLED
import com.yeferess.notasvoz.speech.LanguageAvailability.UNSUPPORTED
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** FR-030: idioma del reconocedor. */
class CaptureViewModelLanguageTest {

    @Test
    fun la_grabacion_usa_el_espanol_latinoamericano_disponible() = runTest {
        val env = VmEnv(this)
        env.speechModel.availability = mapOf("es-ES" to INSTALLED, "es-MX" to INSTALLED, "es-419" to INSTALLED)
        env.vm.onRecordPress()
        assertEquals("es-MX", env.recorder.lastLanguage)
    }

    @Test
    fun el_selector_muestra_los_cuatro_idiomas_en_orden_con_su_estado() = runTest {
        val env = VmEnv(this)
        env.speechModel.availability = mapOf("es-ES" to INSTALLED, "es-US" to DOWNLOADABLE)
        env.vm.onOpenLanguagePicker()

        val picker = assertNotNull(env.state.languagePicker)
        assertNull(picker.selected) // automático
        assertEquals("es-US", picker.inUse)
        assertEquals(listOf("es-CO", "es-US", "es-MX", "es-419"), picker.options.map { it.code })
        assertEquals(listOf(UNSUPPORTED, DOWNLOADABLE, UNSUPPORTED, UNSUPPORTED), picker.options.map { it.availability })
        assertFalse(picker.options[0].selectable)
        assertTrue(picker.options[1].selectable)
    }

    @Test
    fun elegir_un_idioma_lo_guarda_lo_descarga_si_falta_y_lo_usa_en_la_siguiente_grabacion() = runTest {
        val env = VmEnv(this)
        env.speechModel.availability = mapOf("es-CO" to INSTALLED, "es-MX" to DOWNLOADABLE)
        env.vm.onOpenLanguagePicker()
        env.vm.onSelectLanguage("es-MX")

        assertNull(env.state.languagePicker)
        assertEquals(listOf("es-MX"), env.speechModel.downloadRequests)
        assertEquals("es-MX", env.settings.get("speech_language"))
        assertEquals(DOWNLOADING, env.speechLanguage.state.value.inUseAvailability)

        env.vm.onRecordPress()
        assertEquals("es-MX", env.recorder.lastLanguage)
    }

    @Test
    fun volver_a_automatico() = runTest {
        val env = VmEnv(this)
        env.speechModel.availability = mapOf("es-CO" to INSTALLED, "es-MX" to INSTALLED)
        env.vm.onSelectLanguage("es-MX")
        env.vm.onSelectLanguage(null)
        assertNull(env.settings.get("speech_language"))
        env.vm.onRecordPress()
        assertEquals("es-CO", env.recorder.lastLanguage)
    }

    @Test
    fun sin_espanol_latinoamericano_se_graba_igual_sin_transcribir() = runTest {
        val env = VmEnv(this)
        env.speechModel.availability = mapOf("es-ES" to INSTALLED)
        env.vm.onRecordPress()
        env.recorder.record(1_000)
        env.vm.onRecordRelease()
        assertNull(env.recorder.lastLanguage)
        assertEquals(1, env.state.inbox.size)
    }
}
