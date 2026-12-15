package com.yeferess.notasvoz.platform

import android.content.Context
import android.content.Intent
import android.speech.ModelDownloadListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Consulta si el español está instalado para el reconocedor del dispositivo y permite descargarlo
 * (research R3). Elige `es-CO` y, si no está, otro español instalado.
 */
class AndroidSpeechModelStatus(private val context: Context) : SpeechModelStatus {

    /** Idioma que usará el grabador. */
    @Volatile
    var language: String = PREFERRED
        private set

    override suspend fun check(): SpeechModelState = withContext(Dispatchers.Main) {
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            Log.i(TAG, "sin reconocedor en el dispositivo")
            return@withContext SpeechModelState.UNSUPPORTED
        }
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        try {
            val support = withTimeoutOrNull(TIMEOUT_MS) {
                suspendCancellableCoroutine<RecognitionSupport?> { cont ->
                    recognizer.checkRecognitionSupport(
                        intent(PREFERRED),
                        context.mainExecutor,
                        object : RecognitionSupportCallback {
                            override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                                if (cont.isActive) cont.resume(recognitionSupport)
                            }

                            override fun onError(error: Int) {
                                Log.i(TAG, "checkRecognitionSupport error $error")
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                }
            } ?: return@withContext SpeechModelState.UNSUPPORTED

            Log.i(TAG, "instalados=${support.installedOnDeviceLanguages} pendientes=${support.pendingOnDeviceLanguages} soportados=${support.supportedOnDeviceLanguages.filter { it.startsWith("es") }}")
            val installed = pickSpanish(support.installedOnDeviceLanguages)
            val pending = pickSpanish(support.pendingOnDeviceLanguages)
            val supported = pickSpanish(support.supportedOnDeviceLanguages)
            when {
                installed != null -> {
                    language = installed
                    SpeechModelState.INSTALLED
                }
                // Ya se está descargando: no insistir con el aviso.
                pending != null -> {
                    language = pending
                    SpeechModelState.INSTALLED
                }
                supported != null -> {
                    language = supported
                    SpeechModelState.DOWNLOADABLE
                }
                else -> SpeechModelState.UNSUPPORTED
            }
        } finally {
            recognizer.destroy()
        }
    }

    override fun requestDownload() {
        context.mainExecutor.execute {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer.triggerModelDownload(
                intent(language),
                context.mainExecutor,
                object : ModelDownloadListener {
                    override fun onProgress(completedPercent: Int) {}
                    override fun onSuccess() = recognizer.destroy()
                    override fun onScheduled() = recognizer.destroy()
                    override fun onError(error: Int) {
                        Log.i(TAG, "triggerModelDownload error $error")
                        recognizer.destroy()
                    }
                },
            )
        }
    }

    private fun intent(lang: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
    }

    private companion object {
        const val TAG = "NotasVozSpeechModel"
        const val PREFERRED = "es-CO"
        const val TIMEOUT_MS = 3_000L

        /** Orden de preferencia: español de Colombia, luego latinoamericano, luego cualquier español. */
        private val PREFERENCE = listOf(PREFERRED, "es-419", "es-US", "es-MX")

        fun pickSpanish(langs: List<String>): String? =
            PREFERENCE.firstNotNullOfOrNull { p -> langs.firstOrNull { it.equals(p, ignoreCase = true) } }
                ?: langs.firstOrNull { it.equals("es", true) || it.startsWith("es-", true) || it.startsWith("es_", true) }
    }
}
