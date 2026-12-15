package com.yeferess.notasvoz.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Versiones mínimas para iOS (research R11). En esta feature iOS no graba: la UI solo ofrece
// teclado. Las implementaciones reales llegan en la feature 6.

class IosVoiceRecorder : VoiceRecorder {
    override val isAvailable = false
    override fun start(audioFile: String, language: String?, listener: VoiceRecorderListener) =
        throw RecorderStartException.MicrophoneUnavailable()
    override fun stop() = RecordingResult(0)
    override fun cancel() {}
}

class IosSpeechModelStatus : SpeechModelStatus {
    override suspend fun availability(languages: List<String>) =
        languages.associateWith { com.yeferess.notasvoz.speech.LanguageAvailability.UNSUPPORTED }
    override fun requestDownload(language: String) {}
}

/** Sin grabación en iOS todavía, nunca hay archivos de audio. */
class IosAudioFileStore : AudioFileStore {
    override fun exists(fileName: String) = false
    override fun sizeBytes(fileName: String) = 0L
    override fun repairWavHeader(fileName: String) {}
    override fun delete(fileName: String) {}
    override fun listAll(): List<String> = emptyList()
}

class IosAudioPlayer : AudioPlayer {
    override val state: StateFlow<PlayerState> = MutableStateFlow(PlayerState.Idle)
    override fun play(fileName: String) = false
    override fun pause() {}
    override fun stop() {}
}

/** Sin grabación en iOS todavía. */
class IosMicPermission : MicPermission {
    override fun isGranted() = false
    override fun request() {}
}
