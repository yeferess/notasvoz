package com.yeferess.notasvoz.ui

import androidx.lifecycle.ViewModel
import com.yeferess.notasvoz.capture.CaptureEvent
import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.CaptureService
import com.yeferess.notasvoz.capture.DraftRepository
import com.yeferess.notasvoz.capture.EditResult
import com.yeferess.notasvoz.capture.FinishResult
import com.yeferess.notasvoz.capture.MaintenanceService
import com.yeferess.notasvoz.capture.StartFailure
import com.yeferess.notasvoz.capture.SaveResult
import com.yeferess.notasvoz.capture.StartResult
import com.yeferess.notasvoz.capture.model.Capture
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.rules.RecordingRules
import com.yeferess.notasvoz.capture.rules.RetentionPolicy
import com.yeferess.notasvoz.capture.rules.TextRules
import com.yeferess.notasvoz.interpretation.InterpretationCoordinator
import com.yeferess.notasvoz.interpretation.InterpretationJob
import com.yeferess.notasvoz.interpretation.InterpretationQueue
import com.yeferess.notasvoz.interpretation.model.InterpretationStatus
import com.yeferess.notasvoz.platform.AudioFileStore
import com.yeferess.notasvoz.platform.AudioPlayer
import com.yeferess.notasvoz.platform.InterruptionCause
import com.yeferess.notasvoz.platform.MicPermission
import com.yeferess.notasvoz.platform.PlayerState
import com.yeferess.notasvoz.platform.TranscriptionIssue
import com.yeferess.notasvoz.speech.LanguageAvailability
import com.yeferess.notasvoz.speech.SpeechLanguageService
import com.yeferess.notasvoz.speech.SpeechLanguageState
import com.yeferess.notasvoz.speech.SpeechLanguages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

/** Estado de la pantalla única (contracts/ui-capture-screen.md). */
data class CaptureUiState(
    val inbox: List<InboxItem> = emptyList(),
    val recording: RecordingUi = RecordingUi.Idle,
    val banner: Banner? = null,
    /** Texto del campo de teclado (máx. 1000), restaurado desde `keyboard_draft` (FR-028). */
    val draft: String = "",
    /** Nota recién descartada; "Deshacer" visible 5 s (FR-020). */
    val undo: UndoUi? = null,
    /** Nota abierta para editar (FR-019). */
    val editing: EditUi? = null,
    val player: PlayerState = PlayerState.Idle,
    /** Selector de idioma del reconocedor abierto (FR-030); `null` = cerrado. */
    val languagePicker: LanguagePickerUi? = null,
    /** Falta el token o la URL del servicio: la Bandeja lo avisa (feature 2b). */
    val interpretationConfigured: Boolean = true,
) {
    val canSave: Boolean get() = draft.isNotBlank()

    /** "Reintentar todas" aparece con 2 o más notas fallidas (FR-017). */
    val failedCount: Int get() = inbox.count { it.status == InterpretationStatus.Failed }

    /** Graba o escribe: la tarjeta de una interpretación espera (FR-015). */
    val isCapturing: Boolean get() = recording != RecordingUi.Idle || draft.isNotEmpty()
}

data class InboxItem(
    val id: Long,
    val source: CaptureSource,
    val createdAtLocal: String,
    /** `null` → la UI muestra "Sin transcripción". */
    val text: String?,
    val audio: AudioAvailability,
    val playing: Boolean = false,
    /** Estado de interpretación (FR-016, research R8). */
    val status: InterpretationStatus = InterpretationStatus.NotInterpreted,
)

data class UndoUi(val id: Long)

/** [selected] `null` = automático; [inUse] es el idioma que usará la próxima grabación. */
data class LanguagePickerUi(
    val selected: String?,
    val inUse: String?,
    val options: List<LanguageOptionUi>,
)

data class LanguageOptionUi(val code: String, val availability: LanguageAvailability) {
    val selectable: Boolean get() = availability != LanguageAvailability.UNSUPPORTED
}

/** [maxChars] = 1000 en notas de teclado; `null` (sin límite) en notas de voz (FR-012). */
data class EditUi(val id: Long, val text: String, val maxChars: Int?)

enum class AudioAvailability { None, Available, Unavailable }

sealed interface RecordingUi {
    data object Idle : RecordingUi
    data class Recording(val elapsedMs: Long, val liveText: String?, val overCancelZone: Boolean) : RecordingUi
}

/** Avisos no bloqueantes. */
enum class Banner { MicPermissionNeeded, SpeechModelMissing, MicUnavailable, StorageFull, HoldToRecord }

class CaptureViewModel(
    private val repository: CaptureRepository,
    private val service: CaptureService,
    private val maintenance: MaintenanceService,
    private val drafts: DraftRepository,
    private val speechLanguage: SpeechLanguageService,
    private val player: AudioPlayer,
    private val files: AudioFileStore,
    private val permission: MicPermission,
    private val clock: Clock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    private val ioContext: CoroutineContext,
    private val queue: InterpretationQueue? = null,
    private val interpretation: InterpretationCoordinator? = null,
) : ViewModel(scope) {

    private val _state = MutableStateFlow(CaptureUiState())
    val state: StateFlow<CaptureUiState> = _state.asStateFlow()

    /** Ordena presionar/soltar: soltar espera a que termine de empezar la grabación. */
    private val recordMutex = Mutex()
    private var overCancel = false
    private var ticker: Job? = null
    private var draftSave: Job? = null

    /** Notas de la bandeja tal como vienen de la base; los ítems se recalculan con el reproductor. */
    private var captures: List<Capture> = emptyList()

    /** Notas cuyo audio no se pudo abrir (R14). */
    private val unplayable = mutableSetOf<Long>()
    private var jobs: Map<Long, InterpretationJob> = emptyMap()
    private val purgeJobs = mutableMapOf<Long, Job>()

    init {
        scope.launch {
            val restored = withContext(ioContext) { drafts.load() }
            _state.update { if (it.draft.isEmpty()) it.copy(draft = restored) else it }
        }

        repository.observeInbox(ioContext)
            .onEach { list ->
                captures = list
                refreshInbox()
            }
            .launchIn(scope)

        player.state
            .onEach { p ->
                _state.update { it.copy(player = p) }
                refreshInbox()
            }
            .launchIn(scope)

        service.activeRecording
            .onEach { active ->
                _state.update { s ->
                    s.copy(
                        recording = if (active == null) RecordingUi.Idle else RecordingUi.Recording(
                            elapsedMs = (clock.now() - active.startedAt).inWholeMilliseconds,
                            liveText = active.liveText,
                            overCancelZone = overCancel,
                        ),
                    )
                }
                if (active == null) stopTicker()
            }
            .launchIn(scope)

        service.events.onEach(::onServiceEvent).launchIn(scope)

        if (interpretation != null) {
            _state.update { it.copy(interpretationConfigured = interpretation.isConfigured) }
            interpretation.onAppStart()
        }
        queue?.observeAll(ioContext)
            ?.onEach { list ->
                jobs = list.associateBy { it.captureId }
                refreshInbox()
            }
            ?.launchIn(scope)
        // Las esperas de reintento cambian de "reintento en …" a "Pendiente" con el tiempo.
        if (queue != null) scope.launch {
            while (true) {
                delay(STATUS_REFRESH_MS)
                refreshInbox()
            }
        }

        speechLanguage.state
            .onEach { s -> _state.update { if (it.languagePicker == null) it else it.copy(languagePicker = picker(s)) } }
            .launchIn(scope)
        scope.launch { refreshLanguage() }
        scope.launch { withContext(ioContext) { maintenance.run() } }
    }

    // ------------------------------------------------------------ grabación

    fun onRecordPress() {
        scope.launch {
            recordMutex.withLock {
                if (service.activeRecording.value != null) return@withLock
                if (!permission.isGranted()) {
                    permission.request()
                    showBanner(Banner.MicPermissionNeeded)
                    return@withLock
                }
                player.stop()
                overCancel = false
                when (val r = service.startVoice()) {
                    is StartResult.Started -> {
                        clearBanner(Banner.HoldToRecord, Banner.MicPermissionNeeded, Banner.MicUnavailable)
                        startTicker()
                    }
                    is StartResult.Failed -> when (r.reason) {
                        StartFailure.MIC_UNAVAILABLE -> showBanner(Banner.MicUnavailable)
                        StartFailure.PERMISSION_DENIED -> showBanner(Banner.MicPermissionNeeded)
                        StartFailure.STORAGE_FULL -> showBanner(Banner.StorageFull)
                        StartFailure.ALREADY_RECORDING -> Unit
                    }
                }
            }
        }
    }

    fun onRecordDrag(overCancel: Boolean) {
        this.overCancel = overCancel
        _state.update { s ->
            val r = s.recording as? RecordingUi.Recording ?: return@update s
            s.copy(recording = r.copy(overCancelZone = overCancel))
        }
    }

    fun onRecordRelease() {
        scope.launch {
            recordMutex.withLock {
                if (service.activeRecording.value == null) return@withLock
                if (overCancel) service.cancelVoice() else finish()
            }
        }
    }

    private suspend fun finish() {
        if (service.finishVoice() == FinishResult.TooShort) showBanner(Banner.HoldToRecord)
    }

    private fun startTicker() {
        stopTicker()
        ticker = scope.launch {
            while (true) {
                delay(TICK_MS)
                val active = service.activeRecording.value ?: break
                val elapsed = (clock.now() - active.startedAt).inWholeMilliseconds
                _state.update { s ->
                    val r = s.recording as? RecordingUi.Recording ?: return@update s
                    s.copy(recording = r.copy(elapsedMs = elapsed))
                }
                if (RecordingRules.reachedMax(elapsed)) {
                    recordMutex.withLock { if (service.activeRecording.value != null) finish() }
                    break
                }
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    // ------------------------------------------------------------ ciclo de vida

    fun onAppBackground() {
        persistDraftNow()
        scope.launch {
            recordMutex.withLock { if (service.activeRecording.value != null) finish() }
        }
    }

    fun onAppForeground() {
        scope.launch {
            if (service.activeRecording.value == null) withContext(ioContext) { maintenance.run() }
        }
        // El idioma pudo terminar de descargarse mientras la app estaba en segundo plano.
        scope.launch { refreshLanguage() }
        interpretation?.onAppStart()
    }

    // ------------------------------------------------------------ interpretación (feature 2b)

    /** "Interpretar" (notas anteriores) o "Volver a interpretar" de una nota fallida (FR-017, FR-026). */
    fun onInterpret(id: Long) {
        scope.launch { interpretation?.interpretNow(id) }
    }

    fun onRetryAllFailed() {
        scope.launch { interpretation?.retryAllFailed() }
    }

    // ------------------------------------------------------------ idioma (FR-030)

    fun onOpenLanguagePicker() {
        _state.update { it.copy(languagePicker = picker(speechLanguage.state.value)) }
        scope.launch { speechLanguage.refresh() }
    }

    fun onCloseLanguagePicker() = _state.update { it.copy(languagePicker = null) }

    /** [code] `null` = automático. Si el idioma no está instalado, se pide la descarga. */
    fun onSelectLanguage(code: String?) {
        scope.launch {
            speechLanguage.select(code)
            _state.update { it.copy(languagePicker = null) }
            clearBanner(Banner.SpeechModelMissing)
        }
    }

    private suspend fun refreshLanguage() {
        speechLanguage.refresh()
        if (speechLanguage.state.value.inUseAvailability == LanguageAvailability.DOWNLOADABLE) {
            showBanner(Banner.SpeechModelMissing)
        } else {
            clearBanner(Banner.SpeechModelMissing)
        }
    }

    private fun picker(s: SpeechLanguageState) = LanguagePickerUi(
        selected = s.manual,
        inUse = s.inUse,
        options = SpeechLanguages.PREFERENCE.map {
            LanguageOptionUi(it, s.availability[it] ?: LanguageAvailability.UNSUPPORTED)
        },
    )

    // ------------------------------------------------------------ teclado

    fun onDraftChange(text: String) {
        val capped = text.take(TextRules.KEYBOARD_MAX_CHARS)
        _state.update { it.copy(draft = capped) }
        draftSave?.cancel()
        draftSave = scope.launch {
            delay(DRAFT_DEBOUNCE_MS)
            withContext(ioContext) { drafts.save(capped, clock.now()) }
        }
    }

    private fun persistDraftNow() {
        draftSave?.cancel()
        val text = _state.value.draft
        scope.launch { withContext(ioContext) { drafts.save(text, clock.now()) } }
    }

    fun onSaveDraft() {
        val text = _state.value.draft
        if (!TextRules.isValidKeyboard(text)) return
        draftSave?.cancel()
        scope.launch {
            when (service.saveKeyboard(text)) {
                is SaveResult.Saved -> _state.update {
                    // Si el usuario siguió escribiendo mientras se guardaba, no borrar lo nuevo.
                    if (it.draft == text) it.copy(draft = "") else it
                }
                SaveResult.StorageFull -> showBanner(Banner.StorageFull)
                SaveResult.Invalid -> Unit
            }
        }
    }

    // ------------------------------------------------------------ bandeja

    fun onPlay(id: Long) {
        val file = captures.firstOrNull { it.id == id }?.audioFile ?: return
        if (!player.play(file)) {
            unplayable += id
            refreshInbox()
        }
    }

    fun onPause() = player.pause()

    /** Audio de una nota ya procesada, desde la tarjeta de su operación (FR-012). */
    fun onPlayFile(file: String) {
        player.play(file)
    }

    fun onEdit(id: Long) {
        val c = captures.firstOrNull { it.id == id } ?: return
        val max = if (c.source == CaptureSource.KEYBOARD) TextRules.KEYBOARD_MAX_CHARS else null
        _state.update { it.copy(editing = EditUi(id, c.text.orEmpty(), max)) }
    }

    fun onCancelEdit() = _state.update { it.copy(editing = null) }

    fun onConfirmEdit(text: String) {
        val editing = _state.value.editing ?: return
        scope.launch {
            when (service.editText(editing.id, text)) {
                EditResult.Saved, EditResult.NotFound -> _state.update { it.copy(editing = null) }
                EditResult.Invalid -> Unit // el diálogo sigue abierto
            }
        }
    }

    fun onDiscard(id: Long) {
        val file = captures.firstOrNull { it.id == id }?.audioFile
        val p = player.state.value
        if (file != null && (p == PlayerState.Playing(file) || p == PlayerState.Paused(file))) player.stop()
        scope.launch {
            service.discard(id)
            _state.update { it.copy(undo = UndoUi(id)) }
            purgeJobs.remove(id)?.cancel()
            purgeJobs[id] = scope.launch {
                delay(RetentionPolicy.UNDO_WINDOW)
                purgeJobs.remove(id)
                _state.update { if (it.undo?.id == id) it.copy(undo = null) else it }
                withContext(ioContext) { maintenance.purgeDiscarded() }
            }
        }
    }

    fun onUndo() {
        val id = _state.value.undo?.id ?: return
        purgeJobs.remove(id)?.cancel()
        _state.update { it.copy(undo = null) }
        scope.launch { service.undoDiscard(id) }
    }

    private fun refreshInbox() {
        val p = player.state.value
        val playingFile = (p as? PlayerState.Playing)?.fileName
        _state.update { s -> s.copy(inbox = captures.map { toItem(it, playingFile) }) }
    }

    // ------------------------------------------------------------ avisos

    fun onDownloadSpeechModel() {
        speechLanguage.downloadCurrent()
        clearBanner(Banner.SpeechModelMissing)
    }

    fun onDismissBanner() = _state.update { it.copy(banner = null) }

    private fun onServiceEvent(e: CaptureEvent) {
        when (e) {
            is CaptureEvent.Interrupted ->
                if (e.cause == InterruptionCause.STORAGE_FULL) showBanner(Banner.StorageFull)
            is CaptureEvent.TranscriptionUnavailable ->
                if (e.reason == TranscriptionIssue.LANGUAGE_NOT_INSTALLED) showBanner(Banner.SpeechModelMissing)
        }
    }

    private fun showBanner(b: Banner) = _state.update { it.copy(banner = b) }

    private fun clearBanner(vararg which: Banner) =
        _state.update { if (it.banner in which) it.copy(banner = null) else it }

    // ------------------------------------------------------------ bandeja

    private fun toItem(c: Capture, playingFile: String?) = InboxItem(
        id = c.id,
        source = c.source,
        createdAtLocal = DateLabels.label(c.createdAt, clock.now(), zone),
        text = c.text,
        audio = when {
            c.audioFile == null -> AudioAvailability.None
            c.id in unplayable || !files.exists(c.audioFile) -> AudioAvailability.Unavailable
            else -> AudioAvailability.Available
        },
        playing = c.audioFile != null && c.audioFile == playingFile,
        status = InterpretationCoordinator.statusOf(c, jobs[c.id], clock.now()),
    )

    private companion object {
        const val TICK_MS = 100L
        const val DRAFT_DEBOUNCE_MS = 300L
        const val STATUS_REFRESH_MS = 15_000L
    }
}
