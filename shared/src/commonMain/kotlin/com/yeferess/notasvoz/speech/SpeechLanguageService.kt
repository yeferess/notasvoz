package com.yeferess.notasvoz.speech

import com.yeferess.notasvoz.platform.SpeechModelStatus
import com.yeferess.notasvoz.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

data class SpeechLanguageState(
    /** Elegido por el usuario en ajustes; `null` = automático. */
    val manual: String? = null,
    /** El que usará la próxima grabación; `null` = grabar sin transcribir. */
    val inUse: String? = null,
    val availability: Map<String, LanguageAvailability> = emptyMap(),
) {
    val inUseAvailability: LanguageAvailability
        get() = inUse?.let { availability[it] } ?: LanguageAvailability.UNSUPPORTED
}

/**
 * Decide y recuerda el idioma del reconocedor (FR-030). Guarda en ajustes la elección del usuario
 * y el último idioma usado, para no grabar sin transcripción mientras se consulta al teléfono.
 */
class SpeechLanguageService(
    private val model: SpeechModelStatus,
    private val settings: SettingsRepository,
    private val io: CoroutineContext,
) {
    private val _state = MutableStateFlow(
        SpeechLanguageState(manual = valid(settings.get(KEY_MANUAL)), inUse = valid(settings.get(KEY_LAST))),
    )
    val state: StateFlow<SpeechLanguageState> = _state.asStateFlow()

    /** Idioma para la grabación que empieza ahora. */
    fun current(): String? = _state.value.inUse

    /** Consulta al teléfono qué idiomas tiene; si no responde, conserva lo que sabía. */
    suspend fun refresh() {
        val reported = model.availability(SpeechLanguages.PREFERENCE)
            .filterKeys { it in SpeechLanguages.PREFERENCE }
        if (reported.isEmpty()) return
        apply(_state.value.manual, reported)
    }

    /** Guarda la elección del usuario (`null` = automático) y descarga el idioma si hace falta. */
    suspend fun select(language: String?) {
        require(language == null || language in SpeechLanguages.PREFERENCE) { "idioma no admitido: $language" }
        withContext(io) {
            if (language == null) settings.remove(KEY_MANUAL) else settings.put(KEY_MANUAL, language)
        }
        apply(language, _state.value.availability)
        downloadCurrent()
    }

    /** Pide al teléfono descargar el idioma en uso si todavía no está. */
    fun downloadCurrent() {
        val s = _state.value
        val language = s.inUse ?: return
        if (s.availability[language] != LanguageAvailability.DOWNLOADABLE) return
        model.requestDownload(language)
        _state.update { it.copy(availability = it.availability + (language to LanguageAvailability.DOWNLOADING)) }
    }

    private suspend fun apply(manual: String?, availability: Map<String, LanguageAvailability>) {
        val inUse = if (availability.isEmpty()) manual ?: _state.value.inUse
        else SpeechLanguages.choose(availability, manual)
        _state.value = SpeechLanguageState(manual, inUse, availability)
        withContext(io) {
            if (inUse == null) settings.remove(KEY_LAST) else settings.put(KEY_LAST, inUse)
        }
    }

    private fun valid(code: String?) = code?.takeIf { it in SpeechLanguages.PREFERENCE }

    companion object {
        const val KEY_MANUAL = "speech_language"
        const val KEY_LAST = "speech_language_last"
    }
}
