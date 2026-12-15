package com.yeferess.notasvoz.audio

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class WavHeaderTest {

    private fun ByteArray.intLe(offset: Int): Long =
        (0..3).sumOf { ((this[offset + it].toLong() and 0xFF) shl (8 * it)) }

    private fun ByteArray.shortLe(offset: Int): Int =
        (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)

    private fun ByteArray.ascii(offset: Int, len: Int) =
        (offset until offset + len).map { this[it].toInt().toChar() }.joinToString("")

    @Test
    fun header_tiene_44_bytes_y_formato_pcm_16khz_mono_16bit() {
        val h = WavHeader.build(dataBytes = 32_000)
        assertEquals(44, h.size)
        assertEquals("RIFF", h.ascii(0, 4))
        assertEquals(36L + 32_000, h.intLe(4))
        assertEquals("WAVE", h.ascii(8, 4))
        assertEquals("fmt ", h.ascii(12, 4))
        assertEquals(16L, h.intLe(16))
        assertEquals(1, h.shortLe(20)) // PCM
        assertEquals(1, h.shortLe(22)) // mono
        assertEquals(16_000L, h.intLe(24))
        assertEquals(32_000L, h.intLe(28)) // bytes por segundo
        assertEquals(2, h.shortLe(32)) // block align
        assertEquals(16, h.shortLe(34)) // bits
        assertEquals("data", h.ascii(36, 4))
        assertEquals(32_000L, h.intLe(40))
    }

    @Test
    fun duracion_se_calcula_desde_el_tamano_del_archivo() {
        assertEquals(1_000L, WavHeader.durationMs(fileBytes = 44L + 32_000))
        assertEquals(500L, WavHeader.durationMs(fileBytes = 44L + 16_000))
        assertEquals(0L, WavHeader.durationMs(fileBytes = 44L))
        assertEquals(0L, WavHeader.durationMs(fileBytes = 10L))
    }

    @Test
    fun datos_de_un_archivo_descartan_el_byte_suelto_de_una_muestra_incompleta() {
        assertEquals(16_000L, WavHeader.dataBytes(fileBytes = 44L + 16_001))
        assertEquals(0L, WavHeader.dataBytes(fileBytes = 20L))
    }

    @Test
    fun la_cabecera_provisional_se_repara_con_el_tamano_real() {
        val provisional = WavHeader.provisional()
        assertEquals(0L, provisional.intLe(40))
        val repaired = WavHeader.forFileSize(fileBytes = 44L + 48_000)
        assertContentEquals(WavHeader.build(48_000), repaired)
    }
}
