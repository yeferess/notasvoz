package com.yeferess.notasvoz.capture.rules

/** Reglas de duración de una nota de voz (data-model.md `capture.audio_duration_ms`). */
object RecordingRules {
    /** Menos que esto es un toque accidental: no crea nota (FR-005). */
    const val MIN_DURATION_MS = 500L

    /** La grabación se corta y se guarda sola (FR-007). */
    const val MAX_DURATION_MS = 60_000L

    /** El reconocedor puede seguir entregando texto hasta este tiempo después de soltar (research R7). */
    const val TRANSCRIPT_GRACE_MS = 5_000L

    fun shouldSave(durationMs: Long) = durationMs >= MIN_DURATION_MS

    fun reachedMax(elapsedMs: Long) = elapsedMs >= MAX_DURATION_MS
}
