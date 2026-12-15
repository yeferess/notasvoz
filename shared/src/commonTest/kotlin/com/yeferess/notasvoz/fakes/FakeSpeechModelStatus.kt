package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.platform.SpeechModelStatus
import com.yeferess.notasvoz.speech.LanguageAvailability

class FakeSpeechModelStatus(
    /** Lo que "responde el teléfono"; los idiomas que no aparecen no están disponibles. */
    var availability: Map<String, LanguageAvailability> = mapOf("es-CO" to LanguageAvailability.INSTALLED),
) : SpeechModelStatus {
    val downloadRequests = mutableListOf<String>()

    /** Devuelve todo, incluso idiomas fuera de la lista pedida, para probar que se ignoran. */
    override suspend fun availability(languages: List<String>): Map<String, LanguageAvailability> = availability

    override fun requestDownload(language: String) {
        downloadRequests += language
    }
}
