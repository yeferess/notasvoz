package com.yeferess.notasvoz

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.CaptureService
import com.yeferess.notasvoz.capture.DraftRepository
import com.yeferess.notasvoz.capture.MaintenanceService
import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.platform.AudioFileStore
import com.yeferess.notasvoz.platform.AudioPlayer
import com.yeferess.notasvoz.platform.DatabaseDriverFactory
import com.yeferess.notasvoz.platform.MicPermission
import com.yeferess.notasvoz.platform.SpeechModelStatus
import com.yeferess.notasvoz.platform.VoiceRecorder
import com.yeferess.notasvoz.settings.SettingsRepository
import com.yeferess.notasvoz.speech.SpeechLanguageService
import com.yeferess.notasvoz.ui.CaptureViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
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
) {
    val clock: Clock = Clock.System
    val database = NotasVozDatabase(driverFactory.create())
    val repository = CaptureRepository(database)
    val drafts = DraftRepository(database)
    val settings = SettingsRepository(database)
    val speechLanguage = SpeechLanguageService(speechModel, settings, Dispatchers.IO)

    /** Vive lo que el proceso: las sesiones de transcripción no dependen de la pantalla. */
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val service = CaptureService(repository, recorder, files, clock, serviceScope, Dispatchers.IO, drafts, speechLanguage::current)
    val maintenance = MaintenanceService(repository, files, clock) { service.activeRecording.value?.id }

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
    )
}
