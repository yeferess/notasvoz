package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.audio.WavHeader
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.capture.rules.RecordingRules
import com.yeferess.notasvoz.capture.rules.RetentionPolicy
import com.yeferess.notasvoz.platform.AudioFileStore
import kotlin.time.Clock

/**
 * Mantenimiento que corre cada vez que la app se abre o vuelve al primer plano sin grabación en
 * curso (research R9). Es idempotente.
 *
 * [activeRecordingId] identifica la grabación en curso, que nunca se toca.
 */
class MaintenanceService(
    private val repo: CaptureRepository,
    private val files: AudioFileStore,
    private val clock: Clock,
    private val activeRecordingId: () -> Long?,
) {
    /** Orden: recuperar, purgar descartes, limpiar audio vencido y borrar huérfanos (FR-026). */
    fun run() {
        recoverRecordings()
        purgeDiscarded()
        cleanExpiredAudio()
        deleteOrphanFiles()
    }

    /** Borra el audio de las notas procesadas hace 30 días o más; el texto nunca se toca (FR-023, FR-025). */
    fun cleanExpiredAudio() {
        val now = clock.now()
        for (c in repo.processedWithAudio()) {
            if (!RetentionPolicy.audioExpired(c.status, c.statusChangedAt, now)) continue
            c.audioFile?.let(files::delete)
            repo.clearAudio(c.id)
        }
    }

    /** Archivos de la carpeta de audio que no pertenecen a ninguna nota (FR-027). */
    fun deleteOrphanFiles() {
        val referenced = repo.audioFiles()
        for (name in files.listAll()) {
            if (name !in referenced) files.delete(name)
        }
    }

    /** Borrado definitivo (fila y audio) de las notas descartadas cuyo "Deshacer" venció (FR-024, US4-6). */
    fun purgeDiscarded() {
        val now = clock.now()
        for (c in repo.byStatus(CaptureStatus.DISCARDED)) {
            val changedAt = c.statusChangedAt ?: continue
            if (!RetentionPolicy.undoExpired(changedAt, now)) continue
            c.audioFile?.let(files::delete)
            repo.delete(c.id)
        }
    }

    /** Notas que quedaron en `RECORDING` porque el proceso murió grabando (FR-008, US1-7). */
    fun recoverRecordings() {
        val active = activeRecordingId()
        for (c in repo.byStatus(CaptureStatus.RECORDING)) {
            if (c.id == active) continue
            val file = c.audioFile
            if (file == null || !files.exists(file)) {
                repo.delete(c.id)
                continue
            }
            files.repairWavHeader(file)
            val durationMs = WavHeader.durationMs(files.sizeBytes(file))
            if (RecordingRules.shouldSave(durationMs)) {
                repo.finishRecording(c.id, durationMs)
            } else {
                repo.delete(c.id)
                files.delete(file)
            }
        }
    }
}
