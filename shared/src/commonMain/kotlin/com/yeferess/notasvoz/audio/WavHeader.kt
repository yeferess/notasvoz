package com.yeferess.notasvoz.audio

/**
 * Cabecera WAV para PCM 16 kHz, mono, 16 bit (research R4). Kotlin puro: la plataforma solo lee y
 * escribe bytes.
 *
 * Al empezar a grabar se escribe [provisional] (tamaños en 0); al terminar, o al recuperar una
 * grabación interrumpida, se reescribe con [forFileSize].
 */
object WavHeader {
    const val SAMPLE_RATE = 16_000
    const val CHANNELS = 1
    const val BITS_PER_SAMPLE = 16
    const val SIZE = 44
    const val BLOCK_ALIGN = CHANNELS * BITS_PER_SAMPLE / 8
    const val BYTES_PER_SECOND = SAMPLE_RATE * BLOCK_ALIGN

    fun build(dataBytes: Long): ByteArray {
        val h = ByteArray(SIZE)
        h.ascii(0, "RIFF")
        h.intLe(4, 36 + dataBytes)
        h.ascii(8, "WAVE")
        h.ascii(12, "fmt ")
        h.intLe(16, 16)
        h.shortLe(20, 1) // PCM
        h.shortLe(22, CHANNELS)
        h.intLe(24, SAMPLE_RATE.toLong())
        h.intLe(28, BYTES_PER_SECOND.toLong())
        h.shortLe(32, BLOCK_ALIGN)
        h.shortLe(34, BITS_PER_SAMPLE)
        h.ascii(36, "data")
        h.intLe(40, dataBytes)
        return h
    }

    fun provisional(): ByteArray = build(0)

    /** Bytes de audio válidos de un archivo, sin la cabecera ni una muestra incompleta al final. */
    fun dataBytes(fileBytes: Long): Long {
        val raw = (fileBytes - SIZE).coerceAtLeast(0)
        return raw - raw % BLOCK_ALIGN
    }

    fun forFileSize(fileBytes: Long): ByteArray = build(dataBytes(fileBytes))

    fun durationMs(fileBytes: Long): Long = dataBytes(fileBytes) * 1000 / BYTES_PER_SECOND

    private fun ByteArray.ascii(offset: Int, s: String) =
        s.forEachIndexed { i, c -> this[offset + i] = c.code.toByte() }

    private fun ByteArray.intLe(offset: Int, value: Long) {
        for (i in 0..3) this[offset + i] = ((value shr (8 * i)) and 0xFF).toByte()
    }

    private fun ByteArray.shortLe(offset: Int, value: Int) {
        this[offset] = (value and 0xFF).toByte()
        this[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }
}
