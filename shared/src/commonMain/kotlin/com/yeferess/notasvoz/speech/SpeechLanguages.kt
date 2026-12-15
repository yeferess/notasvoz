package com.yeferess.notasvoz.speech

/** Estado de un idioma en el reconocedor del teléfono (research R3). */
enum class LanguageAvailability { INSTALLED, DOWNLOADING, DOWNLOADABLE, UNSUPPORTED }

/** Qué español usa el reconocedor (FR-030, research R3). */
object SpeechLanguages {

    /** Solo español de Latinoamérica, en este orden. Nunca es-ES ni otro idioma. */
    val PREFERENCE = listOf("es-CO", "es-US", "es-MX", "es-419")

    /**
     * Idioma para transcribir, o `null` si el teléfono no tiene ninguno de [PREFERENCE].
     * La elección del usuario ([manual]) manda mientras su teléfono la admita; si no, se usa el
     * primero instalado, luego el que se está descargando y luego el primero descargable.
     */
    fun choose(availability: Map<String, LanguageAvailability>, manual: String?): String? {
        fun of(code: String) = availability[code] ?: LanguageAvailability.UNSUPPORTED
        if (manual != null && manual in PREFERENCE && of(manual) != LanguageAvailability.UNSUPPORTED) return manual
        for (wanted in listOf(LanguageAvailability.INSTALLED, LanguageAvailability.DOWNLOADING, LanguageAvailability.DOWNLOADABLE)) {
            PREFERENCE.firstOrNull { of(it) == wanted }?.let { return it }
        }
        return null
    }
}
