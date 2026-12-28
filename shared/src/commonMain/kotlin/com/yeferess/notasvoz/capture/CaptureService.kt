package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.audio.WavHeader
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.capture.rules.RecordingRules
import com.yeferess.notasvoz.capture.rules.TextRules
import com.yeferess.notasvoz.platform.AudioFileStore
import com.yeferess.notasvoz.platform.InterruptionCause
import com.yeferess.notasvoz.platform.RecorderStartException
import com.yeferess.notasvoz.platform.TranscriptionIssue
import com.yeferess.notasvoz.platform.VoiceRecorder
import com.yeferess.notasvoz.platform.VoiceRecorderListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant

/** Grabación en curso, para la UI. */
data class ActiveRecording(val id: Long, val startedAt: Instant, val liveText: String?)

sealed interface StartResult {
    data class Started(val id: Long) : StartResult
    data class Failed(val reason: StartFailure) : StartResult
}

enum class StartFailure { MIC_UNAVAILABLE, PERMISSION_DENIED, STORAGE_FULL, ALREADY_RECORDING }

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    data object Invalid : SaveResult
    data object StorageFull : SaveResult
}

enum class EditResult { Saved, Invalid, NotFound }

sealed interface FinishResult {
    data class Saved(val id: Long, val durationMs: Long) : FinishResult
    data object TooShort : FinishResult
    data object NotRecording : FinishResult
}

/** Avisos que ocurren sin que la UI los pida (llegan desde el grabador). */
sealed interface CaptureEvent {
    data class Interrupted(val cause: InterruptionCause, val saved: Boolean) : CaptureEvent
    data class TranscriptionUnavailable(val reason: TranscriptionIssue) : CaptureEvent
}

/**
 * Núcleo de la captura (Principio I): toda nota queda en la base antes de cualquier otra cosa.
 *
 * Voz (research R6–R7): la fila nace en `RECORDING` al empezar a grabar; al soltar pasa a
 * `PENDING` o se borra (< 0,5 s). El texto del reconocedor se escribe en la nota mientras la sesión
 * de transcripción esté abierta: hasta 5 s después de soltar, o hasta que el usuario la edite.
 *
 * Todas las operaciones se serializan con un [Mutex]; los callbacks del grabador pueden llegar desde
 * cualquier hilo y se reenvían a [scope].
 */
class CaptureService(
    private val repo: CaptureRepository,
    private val recorder: VoiceRecorder,
    private val files: AudioFileStore,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val drafts: DraftRepository,
    /** Idioma del reconocedor para cada grabación nueva (FR-030); `null` = sin transcribir. */
    private val language: () -> String? = { null },
    /** Una nota quedó lista para interpretarse (feature 2b, FR-001). Corre fuera del candado. */
    private val onNoteReady: suspend (Long) -> Unit = {},
) {
    private val mutex = Mutex()

    private val _activeRecording = MutableStateFlow<ActiveRecording?>(null)
    val activeRecording: StateFlow<ActiveRecording?> = _activeRecording.asStateFlow()

    private val _events = MutableSharedFlow<CaptureEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<CaptureEvent> = _events.asSharedFlow()

    /** Sesiones de transcripción abiertas, por id de nota. */
    private val sessions = mutableMapOf<Long, TranscriptSession>()

    private class TranscriptSession(val captureId: Long) {
        var open = true
    }

    private suspend fun <T> locked(block: suspend () -> T): T = withContext(io) { mutex.withLock { block() } }

    // ---------------------------------------------------------------- teclado

    /**
     * Guarda una nota de teclado y vacía el borrador en una sola transacción (FR-010, FR-028,
     * research R13). Si el disco está lleno no cambia nada (FR-015).
     */
    suspend fun saveKeyboard(text: String): SaveResult = locked {
        saveKeyboardLocked(text)
    }.also { if (it is SaveResult.Saved) onNoteReady(it.id) }

    private fun saveKeyboardLocked(text: String): SaveResult {
        if (!TextRules.isValidKeyboard(text)) return SaveResult.Invalid
        try {
            val now = clock.now()
            val id = repo.transaction {
                val id = repo.insert(CaptureSource.KEYBOARD, CaptureStatus.PENDING, TextRules.normalize(text), createdAt = now)
                drafts.clear(now)
                id
            }
            return SaveResult.Saved(id)
        } catch (e: Exception) {
            if (isDiskFull(e)) return SaveResult.StorageFull else throw e
        }
    }

    // ---------------------------------------------------------------- bandeja

    /**
     * Reemplaza el texto de una nota de la bandeja (FR-019). La edición manda: cierra la sesión de
     * transcripción para que el texto tardío del reconocedor no la pise (FR-029).
     */
    suspend fun editText(id: Long, text: String): EditResult = locked {
        val c = repo.get(id)?.takeIf { it.status == CaptureStatus.PENDING } ?: return@locked EditResult.NotFound
        when (val r = TextRules.forEdit(c.source, text)) {
            TextRules.Edit.Reject -> EditResult.Invalid
            is TextRules.Edit.Accept -> {
                closeSession(id)
                repo.updateText(id, r.text)
                EditResult.Saved
            }
        }
    }.also { if (it == EditResult.Saved) onNoteReady(id) }

    /**
     * Corrige la transcripción de una nota ya procesada (FR-017). No la devuelve a la Bandeja ni
     * la encola: la UI ofrece "Volver a interpretar".
     */
    suspend fun editProcessedText(id: Long, text: String): EditResult = locked {
        val c = repo.get(id)?.takeIf { it.status == CaptureStatus.PROCESSED } ?: return@locked EditResult.NotFound
        when (val r = TextRules.forEdit(c.source, text)) {
            TextRules.Edit.Reject -> EditResult.Invalid
            is TextRules.Edit.Accept -> {
                repo.updateText(id, r.text)
                EditResult.Saved
            }
        }
    }

    /** Saca la nota de la bandeja; se borra del todo cuando vence el "Deshacer" (FR-020, research R8). */
    suspend fun discard(id: Long) = locked {
        val c = repo.get(id)?.takeIf { it.status == CaptureStatus.PENDING } ?: return@locked
        closeSession(c.id)
        repo.updateStatus(id, CaptureStatus.DISCARDED, clock.now())
    }

    suspend fun undoDiscard(id: Long) {
        val restored = locked {
            if (repo.get(id)?.status != CaptureStatus.DISCARDED) return@locked false
            repo.updateStatus(id, CaptureStatus.PENDING, null)
            true
        }
        if (restored) onNoteReady(id)
    }

    // ---------------------------------------------------------------- voz

    suspend fun startVoice(): StartResult = locked {
        if (_activeRecording.value != null) return@locked StartResult.Failed(StartFailure.ALREADY_RECORDING)
        val startedAt = clock.now()
        val id = repo.insert(CaptureSource.VOICE, CaptureStatus.RECORDING, text = null, createdAt = startedAt)
        val file = files.newFileName(id)
        repo.setAudioFile(id, file)
        val session = TranscriptSession(id)
        try {
            recorder.start(file, language(), Listener(session))
        } catch (e: RecorderStartException) {
            repo.delete(id)
            files.delete(file)
            return@locked StartResult.Failed(
                when (e) {
                    is RecorderStartException.MicrophoneUnavailable -> StartFailure.MIC_UNAVAILABLE
                    is RecorderStartException.PermissionDenied -> StartFailure.PERMISSION_DENIED
                    is RecorderStartException.StorageFull -> StartFailure.STORAGE_FULL
                },
            )
        }
        sessions[id] = session
        _activeRecording.value = ActiveRecording(id, startedAt, liveText = null)
        StartResult.Started(id)
    }

    suspend fun finishVoice(): FinishResult = locked {
        val active = _activeRecording.value ?: return@locked FinishResult.NotRecording
        val reported = recorder.stop().durationMs
        _activeRecording.value = null
        // El archivo es la verdad: si una interrupción ganó la carrera al soltar, el grabador ya
        // no tiene sesión y reporta 0, pero el audio está en disco.
        val onDisk = repo.get(active.id)?.audioFile?.let { WavHeader.durationMs(files.sizeBytes(it)) } ?: 0L
        settle(active.id, maxOf(reported, onDisk))
    }

    suspend fun cancelVoice() = locked {
        val active = _activeRecording.value ?: return@locked
        recorder.cancel()
        _activeRecording.value = null
        discardRecording(active.id)
    }

    /** Guarda o borra una grabación que ya terminó, según su duración (FR-005). */
    private fun settle(id: Long, durationMs: Long): FinishResult {
        if (!RecordingRules.shouldSave(durationMs)) {
            discardRecording(id)
            return FinishResult.TooShort
        }
        // Si falla (p. ej. disco lleno), la fila sigue en RECORDING con su audio y la recupera el
        // mantenimiento en la próxima apertura (FR-008, FR-015).
        runCatching { repo.finishRecording(id, durationMs) }
        closeSessionLater(id)
        return FinishResult.Saved(id, durationMs)
    }

    private fun discardRecording(id: Long) {
        sessions.remove(id)?.open = false
        val file = repo.get(id)?.audioFile
        repo.delete(id)
        file?.let(files::delete)
    }

    /** Al cerrarse la transcripción, la nota de voz con texto queda lista para interpretarse. */
    private fun closeSessionLater(id: Long) {
        scope.launch {
            delay(RecordingRules.TRANSCRIPT_GRACE_MS)
            val wasOpen = mutex.withLock { sessions.remove(id)?.also { it.open = false } != null }
            if (wasOpen) onNoteReady(id)
        }
    }

    /** La edición del usuario manda: el texto tardío del reconocedor ya no la pisa (FR-029). */
    private fun closeSession(id: Long) {
        sessions.remove(id)?.open = false
    }

    private inner class Listener(private val session: TranscriptSession) : VoiceRecorderListener {
        override fun onTranscript(text: String, isFinal: Boolean) {
            scope.launch {
                locked {
                    if (!session.open || text.isBlank()) return@locked
                    repo.updateText(session.captureId, text)
                    _activeRecording.update { a -> if (a?.id == session.captureId) a.copy(liveText = text) else a }
                }
            }
        }

        override fun onTranscriptionUnavailable(reason: TranscriptionIssue) {
            _events.tryEmit(CaptureEvent.TranscriptionUnavailable(reason))
        }

        override fun onInterrupted(cause: InterruptionCause) {
            scope.launch {
                locked {
                    if (_activeRecording.value?.id != session.captureId) return@locked
                    _activeRecording.value = null
                    val file = repo.get(session.captureId)?.audioFile
                    val durationMs = file?.let {
                        files.repairWavHeader(it)
                        WavHeader.durationMs(files.sizeBytes(it))
                    } ?: 0L
                    val saved = settle(session.captureId, durationMs) is FinishResult.Saved
                    _events.tryEmit(CaptureEvent.Interrupted(cause, saved))
                }
            }
        }
    }
}

/** SQLite avisa "database or disk is full" (SQLITE_FULL, código 13) por cualquier driver. */
internal fun isDiskFull(e: Throwable): Boolean =
    generateSequence(e) { it.cause }.any { t ->
        t::class.simpleName?.contains("SQLiteFull") == true ||
            t.message?.contains("SQLITE_FULL") == true ||
            t.message?.contains("disk is full", ignoreCase = true) == true
    }
