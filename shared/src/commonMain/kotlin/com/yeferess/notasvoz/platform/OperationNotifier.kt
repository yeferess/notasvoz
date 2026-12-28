package com.yeferess.notasvoz.platform

/** Avisos de operaciones autoguardadas (research R9). Sin permiso, no hace nada. */
interface OperationNotifier {
    /** Notificación de una nota, con Deshacer y Editar. */
    fun showSingle(captureId: Long, title: String, text: String, firstOperationId: Long)

    /** Notificación agrupada; tocarla abre "Movimientos". [totalText] ya viene con la moneda (FR-019). */
    fun showGrouped(count: Int, totalAmount: Long, totalText: String)

    fun cancel(captureIds: List<Long>)

    val isAppInForeground: Boolean
}
