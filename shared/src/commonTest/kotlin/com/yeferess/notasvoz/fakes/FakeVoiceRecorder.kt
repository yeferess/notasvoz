package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.audio.WavHeader
import com.yeferess.notasvoz.platform.InterruptionCause
import com.yeferess.notasvoz.platform.RecorderStartException
import com.yeferess.notasvoz.platform.RecordingResult
import com.yeferess.notasvoz.platform.TranscriptionIssue
import com.yeferess.notasvoz.platform.VoiceRecorder
import com.yeferess.notasvoz.platform.VoiceRecorderListener

/**
 * Grabador falso: escribe el WAV en [store] y deja que la prueba emita audio, texto e
 * interrupciones cuando quiera.
 */
class FakeVoiceRecorder(private val store: FakeAudioFileStore) : VoiceRecorder {
    override var isAvailable: Boolean = true
    var startError: RecorderStartException? = null

    var currentFile: String? = null
        private set
    var listener: VoiceRecorderListener? = null
        private set
    var startCount = 0
        private set

    /** Idioma recibido en el último [start]. */
    var lastLanguage: String? = null
        private set
    var cancelCount = 0
        private set

    val isRecording get() = currentFile != null

    override fun start(audioFile: String, language: String?, listener: VoiceRecorderListener) {
        startError?.let { throw it }
        startCount++
        lastLanguage = language
        currentFile = audioFile
        this.listener = listener
        store.files[audioFile] = WavHeader.provisional()
    }

    /** Simula [ms] milisegundos de audio grabado. */
    fun record(ms: Long) {
        store.appendAudio(checkNotNull(currentFile) { "no se está grabando" }, ms)
    }

    override fun stop(): RecordingResult {
        val file = checkNotNull(currentFile) { "no se está grabando" }
        store.repairWavHeader(file)
        currentFile = null
        return RecordingResult(WavHeader.durationMs(store.sizeBytes(file)))
    }

    override fun cancel() {
        cancelCount++
        currentFile = null
    }

    fun emitTranscript(text: String, isFinal: Boolean = false) =
        checkNotNull(listener).onTranscript(text, isFinal)

    fun emitTranscriptionUnavailable(reason: TranscriptionIssue) =
        checkNotNull(listener).onTranscriptionUnavailable(reason)

    /** Como en la plataforma real: la grabación ya se detuvo cuando llega la interrupción. */
    fun interrupt(cause: InterruptionCause) {
        currentFile?.let { store.repairWavHeader(it) }
        currentFile = null
        checkNotNull(listener).onInterrupted(cause)
    }
}
