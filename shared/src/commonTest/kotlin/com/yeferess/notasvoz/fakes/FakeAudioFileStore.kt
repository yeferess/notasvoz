package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.audio.WavHeader
import com.yeferess.notasvoz.platform.AudioFileStore

/** Carpeta de audio en memoria: nombre → bytes. */
class FakeAudioFileStore : AudioFileStore {
    val files = linkedMapOf<String, ByteArray>()

    override fun exists(fileName: String) = fileName in files
    override fun sizeBytes(fileName: String) = files[fileName]?.size?.toLong() ?: 0L

    override fun repairWavHeader(fileName: String) {
        val bytes = files[fileName] ?: return
        val body = if (bytes.size > WavHeader.SIZE) bytes.copyOfRange(WavHeader.SIZE, bytes.size) else ByteArray(0)
        files[fileName] = WavHeader.forFileSize(bytes.size.toLong()) + body
    }

    override fun delete(fileName: String) {
        files.remove(fileName)
    }

    override fun listAll(): List<String> = files.keys.toList()

    /** Crea un WAV con cabecera provisional y [ms] milisegundos de audio. */
    fun putWav(fileName: String, ms: Long, provisionalHeader: Boolean = false) {
        val data = ByteArray((ms * WavHeader.BYTES_PER_SECOND / 1000).toInt())
        val header = if (provisionalHeader) WavHeader.provisional() else WavHeader.build(data.size.toLong())
        files[fileName] = header + data
    }

    fun appendAudio(fileName: String, ms: Long) {
        val extra = ByteArray((ms * WavHeader.BYTES_PER_SECOND / 1000).toInt())
        files[fileName] = (files[fileName] ?: WavHeader.provisional()) + extra
    }

    fun header(fileName: String): ByteArray = files.getValue(fileName).copyOfRange(0, WavHeader.SIZE)
}
