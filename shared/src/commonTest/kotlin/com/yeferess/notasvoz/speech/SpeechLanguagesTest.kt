package com.yeferess.notasvoz.speech

import com.yeferess.notasvoz.speech.LanguageAvailability.DOWNLOADABLE
import com.yeferess.notasvoz.speech.LanguageAvailability.DOWNLOADING
import com.yeferess.notasvoz.speech.LanguageAvailability.INSTALLED
import com.yeferess.notasvoz.speech.LanguageAvailability.UNSUPPORTED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpeechLanguagesTest {

    @Test
    fun el_orden_de_preferencia_es_co_us_mx_419() {
        assertEquals(listOf("es-CO", "es-US", "es-MX", "es-419"), SpeechLanguages.PREFERENCE)
    }

    @Test
    fun usa_el_primero_instalado_segun_el_orden() {
        val av = mapOf("es-CO" to DOWNLOADABLE, "es-US" to DOWNLOADABLE, "es-MX" to INSTALLED, "es-419" to INSTALLED)
        assertEquals("es-MX", SpeechLanguages.choose(av, manual = null))
    }

    @Test
    fun sin_instalados_prefiere_el_que_se_esta_descargando_y_luego_el_descargable() {
        assertEquals("es-MX", SpeechLanguages.choose(mapOf("es-US" to DOWNLOADABLE, "es-MX" to DOWNLOADING), null))
        assertEquals("es-US", SpeechLanguages.choose(mapOf("es-US" to DOWNLOADABLE, "es-419" to DOWNLOADABLE), null))
    }

    @Test
    fun nunca_elige_es_es_ni_otro_idioma_fuera_de_la_lista() {
        // Caso real del Redmi 15: solo es-ES y en-US instalados; es-US descargable.
        val av = mapOf("es-ES" to INSTALLED, "en-US" to INSTALLED, "es-US" to DOWNLOADABLE)
        assertEquals("es-US", SpeechLanguages.choose(av, null))
        assertNull(SpeechLanguages.choose(mapOf("es-ES" to INSTALLED), null))
    }

    @Test
    fun respeta_la_eleccion_del_usuario_si_su_telefono_la_admite() {
        val av = mapOf("es-CO" to INSTALLED, "es-419" to DOWNLOADABLE)
        assertEquals("es-419", SpeechLanguages.choose(av, manual = "es-419"))
        // Si el teléfono ya no la admite, vuelve al automático.
        assertEquals("es-CO", SpeechLanguages.choose(av + ("es-419" to UNSUPPORTED), manual = "es-419"))
        // Un valor guardado que no es de la lista se ignora.
        assertEquals("es-CO", SpeechLanguages.choose(av, manual = "es-ES"))
    }
}
