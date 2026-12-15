package com.yeferess.notasvoz

import android.content.Intent

/** En release no hace nada: la carga de notas de prueba existe solo en depuración. */
object DebugSeed {
    @Suppress("UNUSED_PARAMETER")
    fun maybeSeed(intent: Intent?, container: AppContainer) = Unit
}
