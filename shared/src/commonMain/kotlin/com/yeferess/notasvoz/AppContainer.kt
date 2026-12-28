package com.yeferess.notasvoz

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.CaptureService
import com.yeferess.notasvoz.capture.DraftRepository
import com.yeferess.notasvoz.capture.MaintenanceService
import com.yeferess.notasvoz.catalog.CatalogRepository
import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.finance.BudgetRepository
import com.yeferess.notasvoz.finance.Currency
import com.yeferess.notasvoz.finance.DashboardService
import com.yeferess.notasvoz.ui.FinanceViewModel
import com.yeferess.notasvoz.finance.FinanceRepository
import com.yeferess.notasvoz.interpretation.InterpretationConfig
import com.yeferess.notasvoz.interpretation.InterpretationCoordinator
import com.yeferess.notasvoz.interpretation.InterpretationQueue
import com.yeferess.notasvoz.interpretation.InterpretationRunner
import com.yeferess.notasvoz.interpretation.NotificationPlanner
import com.yeferess.notasvoz.interpretation.model.ReviewState
import com.yeferess.notasvoz.interpretation.OperationRepository
import com.yeferess.notasvoz.platform.InterpretationScheduler
import com.yeferess.notasvoz.platform.InterpretationTransport
import com.yeferess.notasvoz.platform.OperationNotifier
import com.yeferess.notasvoz.platform.AudioFileStore
import com.yeferess.notasvoz.platform.AudioPlayer
import com.yeferess.notasvoz.platform.DatabaseDriverFactory
import com.yeferess.notasvoz.platform.MicPermission
import com.yeferess.notasvoz.platform.SpeechModelStatus
import com.yeferess.notasvoz.platform.VoiceRecorder
import com.yeferess.notasvoz.settings.SettingsRepository
import com.yeferess.notasvoz.speech.SpeechLanguageService
import com.yeferess.notasvoz.ui.CaptureViewModel
import com.yeferess.notasvoz.ui.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/** Armado manual de dependencias (research R10): sin framework de inyección. */
class AppContainer(
    driverFactory: DatabaseDriverFactory,
    val recorder: VoiceRecorder,
    val speechModel: SpeechModelStatus,
    val files: AudioFileStore,
    val player: AudioPlayer,
    val permission: MicPermission,
    /** Servicio de interpretación (feature 2b). Sin configuración, la app no interpreta. */
    val interpretationConfig: InterpretationConfig,
    transport: InterpretationTransport,
    val scheduler: InterpretationScheduler,
    val notifier: OperationNotifier,
    /** Registro de diagnóstico: solo códigos e ids, nunca contenido (FR-020). */
    log: (String) -> Unit = {},
) {
    val clock: Clock = Clock.System
    val database = NotasVozDatabase(driverFactory.create())
    val repository = CaptureRepository(database)
    val drafts = DraftRepository(database)
    val settings = SettingsRepository(database)
    val speechLanguage = SpeechLanguageService(speechModel, settings, Dispatchers.IO)

    val catalog = CatalogRepository(database)
    val queue = InterpretationQueue(database)
    val operations = OperationRepository(database)

    // Feature 3: finanzas.
    val finance = FinanceRepository(database)
    val budgets = BudgetRepository(database)
    val dashboard = DashboardService(finance, budgets, database)

    init {
        // Instalaciones con notas previas quedan en COP sin preguntar (research R6).
        settings.ensureDefaultCurrency(hasNotes = database.captureQueries.countAll().executeAsOne() > 0)
    }

    /** Moneda vigente; COP mientras el usuario no elija en el primer uso. */
    fun currency(): Currency = settings.currency() ?: Currency.DEFAULT

    /** Vive lo que el proceso: las sesiones de transcripción no dependen de la pantalla. */
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val runner = InterpretationRunner(
        captures = repository,
        queue = queue,
        operations = operations,
        catalog = catalog,
        transport = transport,
        scheduler = scheduler,
        config = interpretationConfig,
        clock = clock,
        zone = { TimeZone.currentSystemDefault() },
        io = Dispatchers.IO,
        log = log,
        afterSave = { planner.onSaved(it) },
        currency = ::currency,
    )
    val planner = NotificationPlanner(operations, notifier, clock, currency = ::currency)
    val interpretation = InterpretationCoordinator(
        repository, queue, operations, runner, interpretationConfig, clock, serviceScope, Dispatchers.IO,
    )
    val service = CaptureService(
        repository, recorder, files, clock, serviceScope, Dispatchers.IO, drafts, speechLanguage::current,
        onNoteReady = interpretation::onNoteReady,
    )
    val maintenance = MaintenanceService(repository, files, clock) { service.activeRecording.value?.id }

    /** Pedidos que llegan desde una notificación: abrir una tarjeta (Editar) o "Registradas". */
    val openOperationRequest = MutableStateFlow<Long?>(null)
    val openRegisteredRequest = MutableStateFlow(false)

    /** Si ya hay autoguardadas y nunca se pidió el permiso de notificaciones (research R9). */
    fun shouldAskNotificationPermission(): Boolean =
        settings.get(NOTIFICATION_PERMISSION_ASKED) == null &&
            operations.byState(ReviewState.AUTO_UNREVIEWED, ReviewState.ACCEPTED).isNotEmpty()

    fun markNotificationPermissionAsked() = settings.put(NOTIFICATION_PERMISSION_ASKED, "1")

    fun createMainViewModel(scope: CoroutineScope = MainScope()) = MainViewModel(
        operations, catalog, interpretation, runner, service, clock, scope, Dispatchers.IO, currency = ::currency,
    )

    fun createFinanceViewModel(scope: CoroutineScope = MainScope()) = FinanceViewModel(
        finance, budgets, dashboard, catalog, settings, clock, TimeZone.currentSystemDefault(), scope, Dispatchers.IO,
    )

    /** Deshacer de la notificación (FR-014): las autoguardadas de la nota vuelven a "Por revisar". */
    fun undoAutoSaved(captureId: Long) {
        val now = clock.now()
        operations.forCapture(captureId)
            .filter { it.reviewState == ReviewState.AUTO_UNREVIEWED }
            .forEach { operations.undo(it.id, now) }
    }

    fun createViewModel(scope: CoroutineScope = MainScope()) = CaptureViewModel(
        repository = repository,
        service = service,
        maintenance = maintenance,
        drafts = drafts,
        speechLanguage = speechLanguage,
        player = player,
        files = files,
        permission = permission,
        clock = clock,
        zone = TimeZone.currentSystemDefault(),
        scope = scope,
        ioContext = Dispatchers.IO,
        queue = queue,
        interpretation = interpretation,
    )

    private companion object {
        const val NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked"
    }
}
