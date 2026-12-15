package com.yeferess.notasvoz.speech

import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.fakes.FakeSpeechModelStatus
import com.yeferess.notasvoz.settings.SettingsRepository
import com.yeferess.notasvoz.speech.LanguageAvailability.DOWNLOADABLE
import com.yeferess.notasvoz.speech.LanguageAvailability.DOWNLOADING
import com.yeferess.notasvoz.speech.LanguageAvailability.INSTALLED
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpeechLanguageServiceTest {

    private val db = createTestDatabase()
    private val settings = SettingsRepository(db)
    private val model = FakeSpeechModelStatus()

    private fun service(io: CoroutineContext) = SpeechLanguageService(model, settings, io)

    @Test
    fun en_automatico_usa_el_primero_instalado_y_lo_recuerda_para_el_proximo_arranque() = runTest {
        val io = UnconfinedTestDispatcher(testScheduler)
        model.availability = mapOf("es-US" to INSTALLED, "es-MX" to INSTALLED)
        val s = service(io)
        s.refresh()
        assertEquals("es-US", s.current())
        assertNull(s.state.value.manual)

        // Al volver a abrir, antes de consultar el teléfono, ya sabe qué idioma usar.
        assertEquals("es-US", service(io).current())
    }

    @Test
    fun el_usuario_elige_un_idioma_y_queda_guardado() = runTest {
        val io = UnconfinedTestDispatcher(testScheduler)
        model.availability = mapOf("es-CO" to INSTALLED, "es-MX" to INSTALLED)
        val s = service(io)
        s.refresh()
        s.select("es-MX")
        assertEquals("es-MX", s.current())
        assertEquals("es-MX", settings.get(SpeechLanguageService.KEY_MANUAL))

        val reopened = service(io)
        reopened.refresh()
        assertEquals("es-MX", reopened.current())

        // Volver a automático borra la elección.
        reopened.select(null)
        assertEquals("es-CO", reopened.current())
        assertNull(settings.get(SpeechLanguageService.KEY_MANUAL))
    }

    @Test
    fun elegir_un_idioma_descargable_pide_la_descarga() = runTest {
        val io = UnconfinedTestDispatcher(testScheduler)
        model.availability = mapOf("es-CO" to INSTALLED, "es-419" to DOWNLOADABLE)
        val s = service(io)
        s.refresh()
        s.select("es-419")
        assertEquals(listOf("es-419"), model.downloadRequests)
        assertEquals(DOWNLOADING, s.state.value.availability["es-419"])
    }

    @Test
    fun descargar_el_idioma_en_uso_si_falta() = runTest {
        val io = UnconfinedTestDispatcher(testScheduler)
        model.availability = mapOf("es-US" to DOWNLOADABLE)
        val s = service(io)
        s.refresh()
        assertEquals(DOWNLOADABLE, s.state.value.inUseAvailability)
        s.downloadCurrent()
        assertEquals(listOf("es-US"), model.downloadRequests)
        assertEquals(DOWNLOADING, s.state.value.inUseAvailability)
    }

    @Test
    fun si_el_telefono_no_responde_conserva_el_ultimo_idioma_conocido() = runTest {
        val io = UnconfinedTestDispatcher(testScheduler)
        model.availability = mapOf("es-MX" to INSTALLED)
        service(io).refresh()

        model.availability = emptyMap() // consulta sin respuesta
        val s = service(io)
        s.refresh()
        assertEquals("es-MX", s.current())
    }

    @Test
    fun sin_ningun_espanol_latinoamericano_graba_sin_transcribir() = runTest {
        val io = UnconfinedTestDispatcher(testScheduler)
        model.availability = mapOf("es-ES" to INSTALLED)
        val s = service(io)
        s.refresh()
        assertNull(s.current())
    }
}
