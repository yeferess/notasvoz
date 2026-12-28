package com.yeferess.notasvoz.ui

import com.yeferess.notasvoz.interpretation.FieldIssue
import com.yeferess.notasvoz.finance.Currency
import com.yeferess.notasvoz.interpretation.model.InterpretationStatus
import com.yeferess.notasvoz.interpretation.model.Operation
import com.yeferess.notasvoz.interpretation.model.OperationType
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Textos en español de la interpretación (feature 2b, contracts/ui-tabs.md). */
object InterpretationTexts {
    const val TAB_INBOX = "Bandeja"
    const val TAB_REVIEW = "Por revisar"
    const val TAB_HOME = "Inicio"
    const val TAB_MOVEMENTS = "Movimientos"
    const val NOT_CONFIGURED = "Interpretación no configurada"
    const val INTERPRET = "Interpretar"
    const val REINTERPRET = "Volver a interpretar"
    const val RETRY_ALL = "Reintentar todas"
    const val UNREVIEWED = "Sin revisar"
    const val NOTES_FILTER = "Notas"
    const val REVIEW_EMPTY = "Nada por revisar"
    const val REGISTERED_EMPTY = "Aún no hay operaciones registradas"
    const val CONFIRM = "Confirmar"
    const val DISCARD = "Descartar"
    const val RETURN_TO_REVIEW = "Devolver a revisión"
    const val CLOSE = "Cerrar"
    const val CANCEL = "Cancelar"
    const val REPLACE_WARNING = "Se reemplazarán las operaciones de esta nota, incluidas tus correcciones"
    const val REPLACE = "Reemplazar"
    const val DISCARD_WARNING = "¿Descartar esta operación? Desaparece de Movimientos y no se puede deshacer"
    const val SETTINGS = "Ajustes"
    const val ACCOUNTS = "Cuentas"
    const val CATEGORIES = "Categorías"
    const val ADD = "Agregar"
    const val REMOVE = "Quitar"
    const val SAVE = "Guardar"
    const val EXISTS = "Ya existe"
    const val TOO_LONG = "Máximo 40 caracteres"
    const val EMPTY_NAME = "Escribe un nombre"
    const val LIMIT = "Llegaste al máximo"
    const val NEW_CATEGORY = "nueva"
    const val EDIT_TRANSCRIPT = "Editar transcripción"

    fun status(s: InterpretationStatus, now: Instant, zone: TimeZone): String = when (s) {
        InterpretationStatus.Pending -> "Pendiente"
        is InterpretationStatus.RetryAt -> "Pendiente · reintento en ${remaining(s.at, now)}"
        InterpretationStatus.Interpreting -> "Interpretando…"
        is InterpretationStatus.Later -> "Se interpretará más tarde · ${whenLabel(s.at, now, zone)}"
        InterpretationStatus.Failed -> "No se pudo interpretar"
        InterpretationStatus.NoTranscript -> "Sin transcripción"
        InterpretationStatus.NotInterpreted -> "Sin interpretar"
    }

    fun type(t: OperationType) = when (t) {
        OperationType.GASTO -> "Gasto"
        OperationType.INGRESO -> "Ingreso"
        OperationType.TRANSFERENCIA -> "Transferencia"
        OperationType.RECORDATORIO -> "Recordatorio"
        OperationType.NOTA -> "Nota"
    }

    fun field(f: FieldIssue) = when (f) {
        FieldIssue.TYPE -> "tipo"
        FieldIssue.AMOUNT -> "monto"
        FieldIssue.ACCOUNT -> "cuenta"
        FieldIssue.TARGET_ACCOUNT -> "cuenta destino"
        FieldIssue.CATEGORY -> "categoría"
        FieldIssue.DATE -> "fecha"
        FieldIssue.TIME -> "hora"
    }

    /** Nombre en español de un campo de `faltantes`. */
    fun missing(name: String) = when (name) {
        "cuenta_destino" -> "cuenta destino"
        "categoria" -> "categoría"
        "descripcion" -> "descripción"
        else -> name
    }

    /** "Gasto · $20.000 · Nequi · Comida". */
    fun summary(op: Operation, currency: Currency = Currency.DEFAULT): String {
        val d = op.draft
        return listOfNotNull(
            type(d.type),
            d.amount?.let(currency::format),
            d.account,
            d.targetAccount?.let { "→ $it" },
            d.category,
            d.date,
            d.time,
            d.description.takeIf { d.type == OperationType.RECORDATORIO || d.type == OperationType.NOTA },
        ).joinToString(" · ")
    }

    private fun remaining(at: Instant, now: Instant): String {
        val s = (at - now).inWholeSeconds.coerceAtLeast(0)
        return if (s < 60) "$s s" else "${(s + 59) / 60} min"
    }

    private fun whenLabel(at: Instant, now: Instant, zone: TimeZone): String {
        val t = at.toLocalDateTime(zone)
        val today = now.toLocalDateTime(zone).date
        val hm = "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
        return if (t.date == today) hm else "${t.date} $hm"
    }
}
