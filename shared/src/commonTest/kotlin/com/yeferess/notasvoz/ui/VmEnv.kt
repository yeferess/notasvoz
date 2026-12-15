package com.yeferess.notasvoz.ui

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.CaptureService
import com.yeferess.notasvoz.capture.DraftRepository
import com.yeferess.notasvoz.capture.MaintenanceService
import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.createTestDriver
import com.yeferess.notasvoz.fakes.FailingDriver
import com.yeferess.notasvoz.fakes.FakeAudioFileStore
import com.yeferess.notasvoz.fakes.FakeAudioPlayer
import com.yeferess.notasvoz.fakes.FakeClock
import com.yeferess.notasvoz.fakes.FakeMicPermission
import com.yeferess.notasvoz.fakes.FakeSpeechModelStatus
import com.yeferess.notasvoz.fakes.FakeVoiceRecorder
import com.yeferess.notasvoz.settings.SettingsRepository
import com.yeferess.notasvoz.speech.SpeechLanguageService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.TimeZone

/** Todo el armado del ViewModel con dobles de prueba y tiempo virtual. */
class VmEnv(test: TestScope) {
    val dispatcher = UnconfinedTestDispatcher(test.testScheduler)
    val scope = CoroutineScope(test.backgroundScope.coroutineContext + dispatcher)
    val driver = FailingDriver(createTestDriver())
    val db = createTestDatabase(driver)
    val clock = FakeClock(scheduler = test.testScheduler)
    val files = FakeAudioFileStore()
    val recorder = FakeVoiceRecorder(files)
    val player = FakeAudioPlayer(files)
    val speechModel = FakeSpeechModelStatus()
    val permission = FakeMicPermission()
    val repo = CaptureRepository(db)
    val drafts = DraftRepository(db)
    val settings = SettingsRepository(db)
    val speechLanguage = SpeechLanguageService(speechModel, settings, dispatcher)
    val service = CaptureService(
        repo, recorder, files, clock, scope = scope, io = dispatcher, drafts = drafts,
        language = speechLanguage::current,
    )
    val maintenance = MaintenanceService(repo, files, clock, activeRecordingId = { service.activeRecording.value?.id })

    private var _vm: CaptureViewModel? = null
    val vm: CaptureViewModel get() = _vm ?: createVm()

    fun createVm(): CaptureViewModel = CaptureViewModel(
        repository = repo,
        service = service,
        maintenance = maintenance,
        drafts = drafts,
        speechLanguage = speechLanguage,
        player = player,
        files = files,
        permission = permission,
        clock = clock,
        zone = TimeZone.of("America/Bogota"),
        scope = scope,
        ioContext = dispatcher,
    ).also { _vm = it }

    val state get() = vm.state.value
}
