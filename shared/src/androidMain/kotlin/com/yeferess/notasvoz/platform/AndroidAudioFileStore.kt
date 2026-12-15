package com.yeferess.notasvoz.platform

import android.content.Context
import com.yeferess.notasvoz.audio.WavHeader
import java.io.File
import java.io.RandomAccessFile

/** Audio en el almacenamiento privado de la app: `files/audio/` (data-model.md "Audio en disco"). */
class AndroidAudioFileStore(context: Context) : AudioFileStore {
    val dir: File = File(context.filesDir, "audio").apply { mkdirs() }

    fun file(fileName: String) = File(dir, fileName)

    override fun exists(fileName: String) = file(fileName).isFile

    override fun sizeBytes(fileName: String) = file(fileName).takeIf { it.isFile }?.length() ?: 0L

    override fun repairWavHeader(fileName: String) {
        val f = file(fileName)
        if (!f.isFile) return
        RandomAccessFile(f, "rw").use { raf ->
            if (raf.length() < WavHeader.SIZE) raf.setLength(WavHeader.SIZE.toLong())
            raf.seek(0)
            raf.write(WavHeader.forFileSize(raf.length()))
            raf.fd.sync()
        }
    }

    override fun delete(fileName: String) {
        file(fileName).delete()
    }

    override fun listAll(): List<String> = dir.list()?.toList().orEmpty()
}
