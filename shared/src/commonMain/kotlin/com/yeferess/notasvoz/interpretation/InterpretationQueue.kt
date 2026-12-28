package com.yeferess.notasvoz.interpretation

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.yeferess.notasvoz.db.Interpretation_job
import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.interpretation.model.JobState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

/** Un trabajo de la cola (data-model.md `interpretation_job`). Sin contenido salvo [sentText]. */
data class InterpretationJob(
    val captureId: Long,
    val state: JobState,
    val sentText: String?,
    val costlyAttempts: Int,
    val backoffStep: Int,
    val nextAttemptAt: Instant,
    val lastError: String?,
    val enqueuedAt: Instant,
)

/** La cola de interpretación vive en la base local (research R1). */
class InterpretationQueue(private val db: NotasVozDatabase) {
    private val q get() = db.interpretationJobQueries

    fun get(captureId: Long): InterpretationJob? = q.selectJob(captureId).executeAsOneOrNull()?.let(::toDomain)

    fun all(): List<InterpretationJob> = q.selectAll().executeAsList().map(::toDomain)

    fun observeAll(context: CoroutineContext = Dispatchers.Default): Flow<List<InterpretationJob>> =
        q.selectAll().asFlow().mapToList(context).map { l -> l.map(::toDomain) }

    /**
     * Encola una nota (FR-001). Si ya espera o se está interpretando, no cambia nada; si había
     * fallado, vuelve a la cola con intentos nuevos.
     */
    fun enqueue(captureId: Long, now: Instant) = db.transaction {
        val existing = get(captureId)
        if (existing == null || existing.state == JobState.FAILED) insertFresh(captureId, now)
    }

    /** Volver a interpretar / Interpretar (FR-017, FR-026): 3 intentos nuevos, turno inmediato. */
    fun enqueueManual(captureId: Long, now: Instant) = db.transaction {
        if (get(captureId)?.state == JobState.RUNNING) return@transaction
        insertFresh(captureId, now)
    }

    private fun insertFresh(captureId: Long, now: Instant) =
        q.insertQueued(captureId, now.toEpochMilliseconds(), now.toEpochMilliseconds())

    fun nextDue(now: Instant): InterpretationJob? = q.selectNextDue(now.toEpochMilliseconds()).executeAsOneOrNull()?.let(::toDomain)

    /** Paso atómico `QUEUED → RUNNING` (FR-027). `false` si otro ya la tomó. */
    fun claim(captureId: Long, sentText: String): Boolean = db.transactionWithResult {
        q.claim(sentText, captureId)
        q.changes().executeAsOne() > 0
    }

    fun reschedule(captureId: Long, d: RetryDecision.Reschedule) =
        q.reschedule(d.costlyAttempts.toLong(), d.backoffStep.toLong(), d.at.toEpochMilliseconds(), d.lastError, captureId)

    fun fail(captureId: Long, d: RetryDecision.Fail) = q.fail(d.costlyAttempts.toLong(), d.lastError, captureId)

    fun delete(captureId: Long) = q.deleteJob(captureId)

    /** Los que quedaron `RUNNING` porque el proceso murió vuelven a la cola, con un intento más (FR-027). */
    fun recoverRunning() = db.transaction {
        q.recoverRunning()
        q.failExhausted(RetryPolicy.MAX_COSTLY_ATTEMPTS.toLong())
    }

    /** Reintentar todas (FR-017). */
    fun requeueFailed(now: Instant) = q.requeueFailed(now.toEpochMilliseconds())

    /** Tras un `limite_alcanzado`, nadie más se envía antes de [at]. */
    fun deferQueuedUntil(at: Instant) = db.transaction {
        for (j in all()) {
            if (j.state == JobState.QUEUED && j.nextAttemptAt < at) {
                q.reschedule(j.costlyAttempts.toLong(), j.backoffStep.toLong(), at.toEpochMilliseconds(), j.lastError, j.captureId)
            }
        }
    }

    fun nextAttemptAt(): Instant? = q.minNextAttempt().executeAsOne().next_at?.let(Instant::fromEpochMilliseconds)

    private fun toDomain(r: Interpretation_job) = InterpretationJob(
        captureId = r.capture_id,
        state = JobState.valueOf(r.state),
        sentText = r.sent_text,
        costlyAttempts = r.costly_attempts.toInt(),
        backoffStep = r.backoff_step.toInt(),
        nextAttemptAt = Instant.fromEpochMilliseconds(r.next_attempt_at),
        lastError = r.last_error,
        enqueuedAt = Instant.fromEpochMilliseconds(r.enqueued_at),
    )
}
