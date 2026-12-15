package com.yeferess.notasvoz.platform

import kotlinx.coroutines.flow.StateFlow

interface AudioPlayer {
    val state: StateFlow<PlayerState>

    /**
     * Reproduce (o reanuda si estaba en pausa) [fileName].
     * @return `false` si el archivo falta o no se puede abrir → la UI muestra "Audio no disponible".
     */
    fun play(fileName: String): Boolean
    fun pause()
    fun stop()
}

sealed interface PlayerState {
    data object Idle : PlayerState
    data class Playing(val fileName: String) : PlayerState
    data class Paused(val fileName: String) : PlayerState
}
