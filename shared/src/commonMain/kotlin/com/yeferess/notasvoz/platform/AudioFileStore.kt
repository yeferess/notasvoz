package com.yeferess.notasvoz.platform

/**
 * Operaciones de archivo sobre la carpeta privada de audio. Los nombres son relativos a esa
 * carpeta (p. ej. `capture_42.wav`).
 */
interface AudioFileStore {
    fun newFileName(captureId: Long): String = "capture_$captureId.wav"
    fun exists(fileName: String): Boolean
    fun sizeBytes(fileName: String): Long

    /** Reescribe los tamaños de la cabecera WAV según el tamaño real (usa `WavHeader`). */
    fun repairWavHeader(fileName: String)

    /** Idempotente. */
    fun delete(fileName: String)
    fun listAll(): List<String>
}
