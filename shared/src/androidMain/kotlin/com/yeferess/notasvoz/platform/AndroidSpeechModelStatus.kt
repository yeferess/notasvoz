package com.yeferess.notasvoz.platform

import android.content.Context
import android.content.Intent
import android.speech.ModelDownloadListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.yeferess.notasvoz.speech.LanguageAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Consulta al reconocedor sin conexión del teléfono qué idiomas tiene instalados, cuáles se están
 * descargando y cuáles se pueden descargar (`checkRecognitionSupport`, Android 13+), y pide
 * descargas con `triggerModelDownload` (research R3). La elección del idioma vive en el núcleo.
 */
class AndroidSpeechModelStatus(private val context: Context) : SpeechModelStatus {

    override suspend fun availability(languages: List<String>): Map<String, LanguageAvailability> =
        withContext(Dispatchers.Main) {
            if (languages.isEmpty()) return@withContext emptyMap()
            if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                Log.i(TAG, "sin reconocedor en el dispositivo")
                return@withContext languages.associateWith { LanguageAvailability.UNSUPPORTED }
            }
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            try {
                val support = withTimeoutOrNull(TIMEOUT_MS) {
                    suspendCancellableCoroutine<RecognitionSupport?> { cont ->
                        recognizer.checkRecognitionSupport(
                            intent(languages.first()),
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
                } ?: return@withContext emptyMap() // sin respuesta: el núcleo conserva lo que sabía

                Log.i(
                    TAG,
                    "instalados=${support.installedOnDeviceLanguages} pendientes=${support.pendingOnDeviceLanguages} " +
                        "descargables=${support.supportedOnDeviceLanguages}",
                )
                languages.associateWith { lang ->
                    when {
                        support.installedOnDeviceLanguages.hasLanguage(lang) -> LanguageAvailability.INSTALLED
                        support.pendingOnDeviceLanguages.hasLanguage(lang) -> LanguageAvailability.DOWNLOADING
                        support.supportedOnDeviceLanguages.hasLanguage(lang) -> LanguageAvailability.DOWNLOADABLE
                        else -> LanguageAvailability.UNSUPPORTED
                    }
                }
            } finally {
                recognizer.destroy()
            }
        }

    override fun requestDownload(language: String) {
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
                        Log.i(TAG, "triggerModelDownload($language) error $error")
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
        const val TIMEOUT_MS = 3_000L

        /** El teléfono puede informar "es-CO", "es_CO" o en otra caja. */
        fun List<String>.hasLanguage(lang: String) =
            any { it.replace('_', '-').equals(lang, ignoreCase = true) }
    }
}
