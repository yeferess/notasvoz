package com.yeferess.notasvoz.capture.rules

import com.yeferess.notasvoz.capture.model.CaptureStatus
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Plazos de borrado (data-model.md `capture.status`, `capture.status_changed_at`). */
object RetentionPolicy {
    /** Tiempo para "Deshacer" un descarte (FR-020). */
    val UNDO_WINDOW: Duration = 5.seconds

    fun undoExpired(discardedAt: Instant, now: Instant) = now >= discardedAt + UNDO_WINDOW

    /** El audio se conserva 30 × 24 h después de procesar la nota (FR-023). */
    val AUDIO_AFTER_PROCESSED: Duration = (30 * 24).hours

    /** Solo las notas procesadas pierden el audio; las de la bandeja lo conservan siempre (FR-022). */
    fun audioExpired(status: CaptureStatus, statusChangedAt: Instant?, now: Instant): Boolean =
        status == CaptureStatus.PROCESSED && statusChangedAt != null && now >= statusChangedAt + AUDIO_AFTER_PROCESSED
}
