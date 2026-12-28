package com.yeferess.notasvoz.capture

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.yeferess.notasvoz.capture.model.Capture
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.db.NotasVozDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant
import com.yeferess.notasvoz.db.Capture as CaptureRow

/**
 * Acceso a la tabla `capture` (data-model.md). Operaciones síncronas: SQLite local responde en
 * milisegundos; quien llama decide en qué hilo.
 */
class CaptureRepository(private val db: NotasVozDatabase) {
    private val q get() = db.captureQueries

    fun observeInbox(context: CoroutineContext = Dispatchers.Default): Flow<List<Capture>> =
        q.selectInbox().asFlow().mapToList(context).map { rows -> rows.map(::toDomain) }

    fun inbox(): List<Capture> = q.selectInbox().executeAsList().map(::toDomain)

    fun byStatus(status: CaptureStatus): List<Capture> =
        q.selectByStatus(status.name).executeAsList().map(::toDomain)

    fun get(id: Long): Capture? = q.selectById(id).executeAsOneOrNull()?.let(::toDomain)

    fun insert(
        source: CaptureSource,
        status: CaptureStatus,
        text: String?,
        audioFile: String? = null,
        audioDurationMs: Long? = null,
        createdAt: Instant,
        statusChangedAt: Instant? = null,
        legacy: Boolean = false,
    ): Long = q.transactionWithResult {
        q.insert(
            source = source.name,
            status = status.name,
            text = text,
            audio_file = audioFile,
            audio_duration_ms = audioDurationMs,
            created_at = createdAt.toEpochMilliseconds(),
            status_changed_at = statusChangedAt?.toEpochMilliseconds(),
            legacy = if (legacy) 1L else 0L,
        )
        q.lastInsertRowId().executeAsOne()
    }

    fun setAudioFile(id: Long, audioFile: String) = q.setAudioFile(audioFile, id)

    fun updateText(id: Long, text: String?) = q.updateText(text, id)

    fun updateStatus(id: Long, status: CaptureStatus, changedAt: Instant?) =
        q.updateStatus(status.name, changedAt?.toEpochMilliseconds(), id)

    /** `RECORDING` → `PENDING` con su duración. No hace nada si la nota ya no está grabando. */
    fun finishRecording(id: Long, durationMs: Long) = q.finishRecording(durationMs, id)

    fun clearAudio(id: Long) = q.clearAudio(id)

    /** La nota sale de la bandeja como procesada. La usan las pruebas y la feature 2. */
    fun markProcessed(id: Long, at: Instant) = updateStatus(id, CaptureStatus.PROCESSED, at)

    fun processedWithAudio(): List<Capture> = byStatus(CaptureStatus.PROCESSED).filter { it.audioFile != null }

    fun setLegacy(id: Long, legacy: Boolean) = q.setLegacy(if (legacy) 1L else 0L, id)

    /** Borrado completo: la nota, su trabajo de la cola, su interpretación y sus operaciones. */
    fun delete(id: Long) = db.transaction {
        db.interpretationJobQueries.deleteJob(id)
        db.interpretationQueries.deleteOperationsForCapture(id)
        db.interpretationQueries.deleteInterpretation(id)
        q.deleteById(id)
    }

    fun audioFiles(): Set<String> = q.selectAudioFiles().executeAsList().filterNotNull().toSet()

    fun <R> transaction(body: () -> R): R = db.transactionWithResult { body() }

    private fun toDomain(row: CaptureRow) = Capture(
        id = row.id,
        source = CaptureSource.valueOf(row.source),
        status = CaptureStatus.valueOf(row.status),
        text = row.text,
        audioFile = row.audio_file,
        audioDurationMs = row.audio_duration_ms,
        createdAt = Instant.fromEpochMilliseconds(row.created_at),
        statusChangedAt = row.status_changed_at?.let(Instant::fromEpochMilliseconds),
        legacy = row.legacy != 0L,
    )
}
