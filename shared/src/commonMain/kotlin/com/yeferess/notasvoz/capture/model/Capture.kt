package com.yeferess.notasvoz.capture.model

import kotlin.time.Instant

/** Origen de una nota (data-model.md `capture.source`). */
enum class CaptureSource { VOICE, KEYBOARD }

/** Estado de una nota (data-model.md `capture.status`). `RECORDING` nunca aparece en la bandeja. */
enum class CaptureStatus { RECORDING, PENDING, PROCESSED, DISCARDED }

/**
 * Nota cruda del usuario: la fuente de verdad que las features siguientes interpretarán.
 *
 * - [text]: transcripción o texto escrito; `null` en una nota de voz = "sin transcripción".
 * - [audioFile]: nombre del archivo dentro de la carpeta de audio; `null` en notas de teclado o
 *   cuando el audio ya se borró.
 * - [createdAt]: momento de captura (para voz, cuando empezó la grabación).
 * - [statusChangedAt]: cuándo pasó a `PROCESSED` o `DISCARDED`.
 * - [legacy]: nota anterior a la feature 2b o guardada sin interpretación configurada; no entra
 *   sola a la cola (FR-026).
 */
data class Capture(
    val id: Long,
    val source: CaptureSource,
    val status: CaptureStatus,
    val text: String?,
    val audioFile: String?,
    val audioDurationMs: Long?,
    val createdAt: Instant,
    val statusChangedAt: Instant?,
    val legacy: Boolean = false,
)
