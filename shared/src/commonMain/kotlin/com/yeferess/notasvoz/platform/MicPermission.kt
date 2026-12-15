package com.yeferess.notasvoz.platform

/** Permiso de micrófono. Pedirlo muestra el diálogo del sistema; el resultado se lee con [isGranted]. */
interface MicPermission {
    fun isGranted(): Boolean
    fun request()
}
