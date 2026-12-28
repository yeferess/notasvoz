package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.model.Capture
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.interpretation.model.InterpretationStatus
import com.yeferess.notasvoz.interpretation.model.JobState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Decide qué notas entran a la cola y la despierta (FR-001, FR-021, FR-026). Con la app abierta
 * lanza la vuelta de inmediato (SC-001); en segundo plano la programa (research R2).
 */
class InterpretationCoordinator(
    private val captures: CaptureRepository,
    private val queue: InterpretationQueue,
    private val operations: OperationRepository,
    private val runner: InterpretationRunner,
    private val config: InterpretationConfig,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
) {
    val isConfigured: Boolean get() = config.isConfigured

    /**
     * Una nota quedó lista (guardada, transcrita o editada en la Bandeja). Sin texto no entra
     * (FR-021); sin configuración queda `legacy` (FR-026); las `legacy` esperan el botón.
     */
    suspend fun onNoteReady(captureId: Long) {
        val enqueued = withContext(io) {
            val c = captures.get(captureId) ?: return@withContext false
            if (c.status != CaptureStatus.PENDING || c.text.isNullOrBlank()) return@withContext false
            if (!config.isConfigured) {
                captures.setLegacy(captureId, true)
                return@withContext false
            }
            if (c.legacy) return@withContext false
            queue.enqueue(captureId, clock.now())
            true
        }
        if (enqueued) kick()
    }

    /** Botón "Interpretar" de una nota anterior o "Volver a interpretar" (FR-017, FR-026). */
    suspend fun interpretNow(captureId: Long) {
        if (!config.isConfigured) return
        val ok = withContext(io) {
            val c = captures.get(captureId) ?: return@withContext false
            if (c.text.isNullOrBlank() || c.status !in setOf(CaptureStatus.PENDING, CaptureStatus.PROCESSED)) return@withContext false
            queue.enqueueManual(captureId, clock.now())
            true
        }
        if (ok) kick()
    }

    /** Si "Volver a interpretar" debe pedir confirmación (FR-017). */
    suspend fun needsConfirmToReinterpret(captureId: Long): Boolean = withContext(io) { operations.hasUserDecisions(captureId) }

    /** Reintentar todas (FR-017). */
    suspend fun retryAllFailed() {
        if (!config.isConfigured) return
        withContext(io) { queue.requeueFailed(clock.now()) }
        kick()
    }

    /** Al abrir la app: recuperar lo interrumpido y seguir con la cola (FR-027). */
    fun onAppStart() {
        scope.launch { runner.drain() }
    }

    private fun kick() {
        scope.launch { runner.drain() }
    }

    companion object {
        /** Estado de cara al usuario (research R8). */
        fun statusOf(c: Capture, job: InterpretationJob?, now: Instant): InterpretationStatus = when {
            job == null -> if (c.text.isNullOrBlank()) InterpretationStatus.NoTranscript else InterpretationStatus.NotInterpreted
            job.state == JobState.RUNNING -> InterpretationStatus.Interpreting
            job.state == JobState.FAILED -> InterpretationStatus.Failed
            job.nextAttemptAt <= now -> InterpretationStatus.Pending
            job.lastError == RetryPolicy.RATE_LIMITED -> InterpretationStatus.Later(job.nextAttemptAt)
            RetryPolicy.isCostlyError(job.lastError) -> InterpretationStatus.RetryAt(job.nextAttemptAt)
            else -> InterpretationStatus.Pending
        }
    }
}
