package com.yeferess.notasvoz.interpretation.model

import kotlin.time.Instant

/** Tipo de operación (data-model.md `operation.type`). */
enum class OperationType { GASTO, INGRESO, TRANSFERENCIA, RECORDATORIO, NOTA }

/** Estado de revisión de una operación (data-model.md `operation.review_state`). */
enum class ReviewState { AUTO_UNREVIEWED, PENDING_REVIEW, ACCEPTED, DISCARDED }

/** Estado de un trabajo de la cola (data-model.md `interpretation_job.state`). */
enum class JobState { QUEUED, RUNNING, FAILED }

/** Campos que el contrato puede marcar como faltantes (`faltantes`). */
object OperationFields {
    val KNOWN = setOf(
        "tipo", "monto", "cuenta", "cuenta_destino", "categoria", "descripcion", "fecha", "hora", "recurrencia",
    )
}

/**
 * Una operación tal como la interpretó el servicio o la corrigió el usuario. Montos en pesos como
 * `Long` (Principio IV); `confidence` no es dinero.
 */
data class OperationDraft(
    val type: OperationType,
    val amount: Long?,
    val account: String?,
    val targetAccount: String?,
    val category: String?,
    val categoryIsNew: Boolean,
    val description: String?,
    val date: String?,
    val time: String?,
    val recurrence: String?,
    val confidence: Double,
    val missing: List<String>,
)

/** Resultado válido del servicio, listo para guardarse (data-model.md `interpretation`). */
data class ValidInterpretation(
    val operations: List<OperationDraft>,
    val incomplete: Boolean,
    val provider: String,
    val model: String,
    val contractVersion: Int,
)

/** Operación guardada, con el texto y el audio de su nota para la UI. */
data class Operation(
    val id: Long,
    val captureId: Long,
    val position: Int,
    val draft: OperationDraft,
    val reviewState: ReviewState,
    val reviewChangedAt: Instant,
    val notified: Boolean,
    val captureText: String? = null,
    val captureAudio: String? = null,
    val captureCreatedAt: Instant? = null,
)

/** Estado de interpretación de una nota de la Bandeja, de cara al usuario (research R8). */
sealed interface InterpretationStatus {
    /** Turno vencido o esperando red. */
    data object Pending : InterpretationStatus

    /** Espera un reintento tras un error que gastó cupo. */
    data class RetryAt(val at: Instant) : InterpretationStatus

    data object Interpreting : InterpretationStatus

    /** El servicio pidió esperar (`limite_alcanzado`). */
    data class Later(val at: Instant) : InterpretationStatus

    data object Failed : InterpretationStatus

    /** Nota de voz sin texto: no tiene trabajo (FR-021). */
    data object NoTranscript : InterpretationStatus

    /** Nota anterior o guardada sin configuración: botón "Interpretar" (FR-026). */
    data object NotInterpreted : InterpretationStatus
}
