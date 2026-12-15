package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.platform.AudioPlayer
import com.yeferess.notasvoz.platform.PlayerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeAudioPlayer(private val store: FakeAudioFileStore) : AudioPlayer {
    private val _state = MutableStateFlow<PlayerState>(PlayerState.Idle)
    override val state: StateFlow<PlayerState> = _state

    /** Archivos que existen pero están dañados: `play` devuelve false. */
    val corrupted = mutableSetOf<String>()

    override fun play(fileName: String): Boolean {
        if (!store.exists(fileName) || fileName in corrupted) return false
        _state.value = PlayerState.Playing(fileName)
        return true
    }

    override fun pause() {
        (_state.value as? PlayerState.Playing)?.let { _state.value = PlayerState.Paused(it.fileName) }
    }

    override fun stop() {
        _state.value = PlayerState.Idle
    }
}
