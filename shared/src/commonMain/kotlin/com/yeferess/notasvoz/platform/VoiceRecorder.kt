package com.yeferess.notasvoz.platform

/**
 * Graba del micrófono a un archivo WAV y, a la vez, entrega texto del reconocedor local
 * (contracts/platform-interfaces.md).
 *
 * Garantías de cada implementación:
 * - El PCM se vacía a disco al menos cada 200 ms.
 * - La transcripción ocurre solo en el dispositivo; nunca abre conexiones de red.
 * - Un fallo del reconocedor NO detiene la grabación: solo llama a
 *   [VoiceRecorderListener.onTranscriptionUnavailable].
 * - [stop] retorna en menos de 200 ms; el texto final puede llegar después por
 *   [VoiceRecorderListener.onTranscript].
 */
interface VoiceRecorder {
    /** `false` si la plataforma o el teléfono no pueden grabar. */
    val isAvailable: Boolean

    /**
     * Empieza a escribir el WAV en [audioFile] (nombre dentro de la carpeta de audio) y transcribe
     * en [language] (BCP-47, p. ej. "es-CO"). Con `language = null` graba sin transcribir.
     * @throws RecorderStartException si no puede empezar.
     */
    fun start(audioFile: String, language: String?, listener: VoiceRecorderListener)

    /** Cierra el WAV y devuelve la duración real grabada. */
    fun stop(): RecordingResult

    /** Detiene la grabación sin conservarla (el núcleo borra el archivo). */
    fun cancel()
}

/** Los callbacks pueden llegar desde cualquier hilo. */
interface VoiceRecorderListener {
    /** Texto parcial o final del reconocedor; puede llegar después de [VoiceRecorder.stop]. */
    fun onTranscript(text: String, isFinal: Boolean)

    /** El reconocedor no puede transcribir; la grabación sigue. */
    fun onTranscriptionUnavailable(reason: TranscriptionIssue)

    /** La grabación se interrumpió y ya se detuvo; el núcleo decide si la guarda (FR-008). */
    fun onInterrupted(cause: InterruptionCause)
}

data class RecordingResult(val durationMs: Long)

/** Causas de interrupción (FR-008). */
enum class InterruptionCause {
    PHONE_CALL,
    AUDIO_FOCUS_LOST,
    MICROPHONE_TAKEN,
    PERMISSION_REVOKED,
    STORAGE_FULL,
    APP_BACKGROUND,
}

enum class TranscriptionIssue {
    LANGUAGE_NOT_INSTALLED,
    RECOGNIZER_UNAVAILABLE,
    RECOGNIZER_ERROR,
}

/** Errores tipados al empezar a grabar; el núcleo los traduce a avisos de la UI. */
sealed class RecorderStartException(message: String) : Exception(message) {
    class MicrophoneUnavailable : RecorderStartException("Micrófono no disponible")
    class PermissionDenied : RecorderStartException("Permiso de micrófono denegado")
    class StorageFull : RecorderStartException("Sin espacio de almacenamiento")
}
