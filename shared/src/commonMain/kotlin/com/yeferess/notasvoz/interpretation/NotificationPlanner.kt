package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.finance.Currency
import com.yeferess.notasvoz.interpretation.model.Operation
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.platform.OperationNotifier
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Decide qué notificar tras guardar una interpretación (FR-013, FR-015, FR-025, research R9):
 * - con la app en pantalla, nada (la UI abre la tarjeta);
 * - una nota → notificación individual con Deshacer y Editar;
 * - operaciones de 2 o más notas en 60 s → una agrupada que reemplaza a las individuales;
 * - las operaciones de tipo `NOTA` no se notifican ni suman.
 * Cada operación se notifica una sola vez (`operation.notified`).
 */
class NotificationPlanner(
    private val operations: OperationRepository,
    private val notifier: OperationNotifier,
    private val clock: Clock,
    /** Moneda vigente para formatear montos (feature 3, FR-019). */
    private val currency: () -> Currency = { Currency.DEFAULT },
) {
    private data class Shown(val captureId: Long, val at: Instant, val count: Int, val total: Long)

    private val shown = mutableListOf<Shown>()

    fun onSaved(captureId: Long) {
        val pending = operations.unnotifiedAuto().filter { it.captureId == captureId }
        if (pending.isEmpty()) return
        operations.markNotified(pending.map { it.id })
        if (notifier.isAppInForeground) return
        val ops = pending.filter { it.draft.type != OperationType.NOTA }
        if (ops.isEmpty()) return

        val now = clock.now()
        shown.removeAll { now - it.at > WINDOW }
        val entry = Shown(captureId, now, ops.size, ops.sumOf { it.draft.amount ?: 0L })
        val others = shown.filter { it.captureId != captureId }
        shown.removeAll { it.captureId == captureId }
        shown += entry
        if (others.isEmpty()) {
            notifier.showSingle(captureId, title(ops.first()), text(ops, currency()), ops.first().id)
        } else {
            notifier.cancel(shown.map { it.captureId })
            val total = shown.sumOf { it.total }
            notifier.showGrouped(shown.sumOf { it.count }, total, currency().format(total))
        }
    }

    companion object {
        val WINDOW = 60.seconds

        fun title(op: Operation): String = when (op.draft.type) {
            OperationType.GASTO -> "Gasto registrado"
            OperationType.INGRESO -> "Ingreso registrado"
            OperationType.TRANSFERENCIA -> "Transferencia registrada"
            OperationType.RECORDATORIO -> "Recordatorio registrado"
            OperationType.NOTA -> "Nota registrada"
        }

        /** "$20.000 · Nequi · Comida" (+ " y 1 más"). */
        fun text(ops: List<Operation>, currency: Currency = Currency.DEFAULT): String {
            val d = ops.first().draft
            val parts = listOfNotNull(
                d.amount?.let(currency::format),
                d.account,
                d.targetAccount?.let { "→ $it" },
                d.category,
                d.date.takeIf { d.type == OperationType.RECORDATORIO },
                d.description.takeIf { d.amount == null && d.type == OperationType.RECORDATORIO },
            )
            val extra = if (ops.size > 1) " y ${ops.size - 1} más" else ""
            return parts.joinToString(" · ") + extra
        }
    }
}
