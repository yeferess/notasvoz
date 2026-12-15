package com.yeferess.notasvoz.platform

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Reproduce el audio de una nota con `MediaPlayer` (FR-017). Llamar desde el hilo principal. */
class AndroidAudioPlayer(private val files: AndroidAudioFileStore) : AudioPlayer {
    private val _state = MutableStateFlow<PlayerState>(PlayerState.Idle)
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var media: MediaPlayer? = null

    override fun play(fileName: String): Boolean {
        val current = _state.value
        if (current is PlayerState.Paused && current.fileName == fileName && media != null) {
            media?.start()
            _state.value = PlayerState.Playing(fileName)
            return true
        }
        release()
        val file = files.file(fileName)
        if (!file.isFile) return false
        return try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { stop() }
            mp.prepare()
            mp.start()
            media = mp
            _state.value = PlayerState.Playing(fileName)
            true
        } catch (e: Exception) {
            Log.w("NotasVozPlayer", "no se pudo abrir $fileName", e)
            release()
            false
        }
    }

    override fun pause() {
        val current = _state.value as? PlayerState.Playing ?: return
        media?.pause()
        _state.value = PlayerState.Paused(current.fileName)
    }

    override fun stop() {
        release()
        _state.value = PlayerState.Idle
    }

    private fun release() {
        media?.release()
        media = null
    }
}
