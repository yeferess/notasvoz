package com.yeferess.notasvoz.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.yeferess.notasvoz.audio.WavHeader
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * Graba con `AudioRecord` (PCM 16 kHz mono 16 bit) a un WAV y reenvía el mismo PCM por una tubería
 * al reconocedor **del dispositivo** (research R1). Nunca usa el reconocedor en la nube.
 *
 * Hilos: un hilo propio lee el micrófono y escribe el archivo; el reconocedor vive en el hilo
 * principal, como exige Android.
 */
class AndroidVoiceRecorder(
    private val context: Context,
    private val files: AndroidAudioFileStore,
    /** Idioma elegido por [AndroidSpeechModelStatus] (es-CO con respaldo es). */
    private val language: () -> String,
) : VoiceRecorder {

    override val isAvailable: Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    private val main = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(AudioManager::class.java)

    @Volatile
    private var session: Session? = null

    override fun start(audioFile: String, listener: VoiceRecorderListener) {
        check(session == null) { "ya hay una grabación en curso" }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw RecorderStartException.PermissionDenied()
        }
        if (files.dir.usableSpace < MIN_FREE_BYTES) throw RecorderStartException.StorageFull()

        val s = Session(audioFile, listener)
        s.open()
        session = s
    }

    override fun stop(): RecordingResult {
        val s = session ?: return RecordingResult(0)
        session = null
        s.finish(keepRecognizer = true)
        return RecordingResult(WavHeader.durationMs(files.sizeBytes(s.fileName)))
    }

    override fun cancel() {
        val s = session ?: return
        session = null
        s.finish(keepRecognizer = false)
        files.delete(s.fileName)
    }

    private inner class Session(val fileName: String, val listener: VoiceRecorderListener) {
        private lateinit var record: AudioRecord
        private lateinit var out: FileOutputStream
        private var pipeOut: OutputStream? = null
        private var pipeIn: ParcelFileDescriptor? = null
        private var recognizer: SpeechRecognizer? = null
        private var focusRequest: AudioFocusRequest? = null
        private var thread: Thread? = null

        @Volatile private var running = true
        @Volatile private var finished = false

        /** Segmentos ya cerrados por el reconocedor (sesión segmentada). */
        private val segments = mutableListOf<String>()

        @SuppressLint("MissingPermission") // comprobado en start()
        fun open() {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
            if (minBuf <= 0) throw RecorderStartException.MicrophoneUnavailable()
            record = try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, CHANNEL, ENCODING, maxOf(minBuf, CHUNK_BYTES * 4))
            } catch (e: Exception) {
                throw RecorderStartException.MicrophoneUnavailable()
            }
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                throw RecorderStartException.MicrophoneUnavailable()
            }
            try {
                out = FileOutputStream(files.file(fileName))
                out.write(WavHeader.provisional())
                out.flush()
                out.fd.sync()
            } catch (e: IOException) {
                record.release()
                files.delete(fileName)
                throw RecorderStartException.StorageFull()
            }
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                record.release()
                runCatching { out.close() }
                files.delete(fileName)
                throw RecorderStartException.MicrophoneUnavailable()
            }
            requestFocus()
            startRecognizer()
            thread = Thread(::loop, "NotasVoz-grabacion").apply { start() }
        }

        private fun loop() {
            val buf = ByteArray(CHUNK_BYTES)
            var lastSync = System.nanoTime()
            while (running) {
                val n = record.read(buf, 0, buf.size)
                if (n < 0) {
                    Log.w(TAG, "AudioRecord.read = $n")
                    interrupt(InterruptionCause.MICROPHONE_TAKEN)
                    return
                }
                if (n == 0) continue
                try {
                    out.write(buf, 0, n)
                    val now = System.nanoTime()
                    if (now - lastSync >= SYNC_EVERY_NS) {
                        out.flush()
                        out.fd.sync()
                        lastSync = now
                    }
                } catch (e: IOException) {
                    Log.w(TAG, "disco", e)
                    interrupt(InterruptionCause.STORAGE_FULL)
                    return
                }
                pipeOut?.let { p ->
                    try {
                        p.write(buf, 0, n)
                    } catch (e: IOException) {
                        // El reconocedor cerró la tubería: la grabación sigue sin transcripción.
                        pipeOut = null
                        runCatching { p.close() }
                    }
                }
            }
        }

        /** Llamado desde el hilo de grabación o desde el foco de audio. */
        fun interrupt(cause: InterruptionCause) {
            if (!running) return
            running = false
            main.post {
                // Si stop() o cancel() llegaron antes, ya no es la sesión activa: no avisar.
                if (session !== this) return@post
                session = null
                finish(keepRecognizer = true)
                listener.onInterrupted(cause)
            }
        }

        @Synchronized
        fun finish(keepRecognizer: Boolean) {
            if (finished) return
            finished = true
            running = false
            if (Thread.currentThread() !== thread) thread?.join(JOIN_TIMEOUT_MS)
            runCatching { record.stop() }
            record.release()
            runCatching {
                out.flush()
                out.fd.sync()
                out.close()
            }
            files.repairWavHeader(fileName)
            abandonFocus()
            // Cerrar la tubería le indica al reconocedor que el audio terminó: entrega el final.
            pipeOut?.let { runCatching { it.close() } }
            pipeOut = null
            main.post {
                if (keepRecognizer) main.postDelayed({ destroyRecognizer() }, RECOGNIZER_GRACE_MS)
                else destroyRecognizer()
            }
        }

        // ---------------------------------------------------------- reconocedor

        private fun startRecognizer() {
            if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                listener.onTranscriptionUnavailable(TranscriptionIssue.RECOGNIZER_UNAVAILABLE)
                return
            }
            val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
            pipeOut = ParcelFileDescriptor.AutoCloseOutputStream(writeEnd)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readEnd)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, ENCODING)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
                // Reconoce todo el audio de la tubería, no solo hasta el primer silencio.
                putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            }
            main.post {
                try {
                    val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    r.setRecognitionListener(Recognition())
                    r.startListening(intent)
                    recognizer = r
                } catch (e: Exception) {
                    Log.w(TAG, "reconocedor", e)
                    listener.onTranscriptionUnavailable(TranscriptionIssue.RECOGNIZER_UNAVAILABLE)
                }
            }
            // startListening() empaqueta el descriptor de forma asíncrona: nuestra copia del extremo
            // de lectura se cierra solo al destruir el reconocedor.
            pipeIn = readEnd
        }

        private fun destroyRecognizer() {
            recognizer?.destroy()
            recognizer = null
            pipeIn?.let { runCatching { it.close() } }
            pipeIn = null
        }

        private fun texts(b: Bundle?) =
            b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

        private fun joined(partial: String = "") =
            (segments + partial).filter { it.isNotBlank() }.joinToString(" ")

        private inner class Recognition : RecognitionListener {
            override fun onPartialResults(partialResults: Bundle?) {
                val text = joined(texts(partialResults))
                if (text.isNotBlank()) listener.onTranscript(text, isFinal = false)
            }

            override fun onSegmentResults(segmentResults: Bundle) {
                val seg = texts(segmentResults)
                if (seg.isNotBlank()) segments += seg
                val text = joined()
                if (text.isNotBlank()) listener.onTranscript(text, isFinal = false)
            }

            override fun onEndOfSegmentedSession() {
                val text = joined()
                if (text.isNotBlank()) listener.onTranscript(text, isFinal = true)
            }

            override fun onResults(results: Bundle?) {
                val text = joined(texts(results))
                if (text.isNotBlank()) listener.onTranscript(text, isFinal = true)
            }

            override fun onError(error: Int) {
                Log.i(TAG, "reconocedor error $error")
                listener.onTranscriptionUnavailable(
                    when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> TranscriptionIssue.LANGUAGE_NOT_INSTALLED
                        else -> TranscriptionIssue.RECOGNIZER_ERROR
                    },
                )
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }

        // ---------------------------------------------------------- foco de audio

        private fun requestFocus() {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setOnAudioFocusChangeListener({ change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        val cause = if (audioManager.mode == AudioManager.MODE_IN_CALL ||
                            audioManager.mode == AudioManager.MODE_RINGTONE ||
                            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
                        ) InterruptionCause.PHONE_CALL else InterruptionCause.AUDIO_FOCUS_LOST
                        interrupt(cause)
                    }
                }, main)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        }

        private fun abandonFocus() {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        }
    }

    private companion object {
        const val TAG = "NotasVozRecorder"
        const val SAMPLE_RATE = WavHeader.SAMPLE_RATE
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

        /** 100 ms de audio por lectura: `stop()` espera como mucho una lectura. */
        const val CHUNK_BYTES = WavHeader.BYTES_PER_SECOND / 10
        const val SYNC_EVERY_NS = 200_000_000L
        const val JOIN_TIMEOUT_MS = 150L
        const val RECOGNIZER_GRACE_MS = 5_500L
        const val MIN_FREE_BYTES = 1_000_000L
    }
}
