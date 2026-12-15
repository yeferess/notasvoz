package com.yeferess.notasvoz.platform

import com.yeferess.notasvoz.speech.LanguageAvailability

/** Idiomas del reconocedor sin conexión del teléfono (research R3). */
interface SpeechModelStatus {
    /**
     * Estado de cada idioma de [languages]. Un mapa vacío significa "no se pudo consultar"
     * (el núcleo conserva el último idioma conocido).
     */
    suspend fun availability(languages: List<String>): Map<String, LanguageAvailability>

    /** Pide la descarga del idioma; no bloquea la captura. */
    fun requestDownload(language: String)
}
