package com.yeferess.notasvoz.platform

/** Estado del idioma español para transcribir sin conexión (research R3). */
interface SpeechModelStatus {
    suspend fun check(): SpeechModelState

    /** Abre la descarga del idioma; no bloquea la captura. */
    fun requestDownload()
}

enum class SpeechModelState { INSTALLED, DOWNLOADABLE, UNSUPPORTED }
