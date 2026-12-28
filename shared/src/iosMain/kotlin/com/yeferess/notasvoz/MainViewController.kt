package com.yeferess.notasvoz

import androidx.compose.ui.window.ComposeUIViewController
import com.yeferess.notasvoz.platform.DatabaseDriverFactory
import com.yeferess.notasvoz.platform.IosAudioFileStore
import com.yeferess.notasvoz.interpretation.InterpretationConfig
import com.yeferess.notasvoz.platform.IosAudioPlayer
import com.yeferess.notasvoz.platform.IosInterpretationScheduler
import com.yeferess.notasvoz.platform.IosInterpretationTransport
import com.yeferess.notasvoz.platform.IosOperationNotifier
import com.yeferess.notasvoz.platform.IosMicPermission
import com.yeferess.notasvoz.platform.IosSpeechModelStatus
import com.yeferess.notasvoz.platform.IosVoiceRecorder

private val container by lazy {
    AppContainer(
        driverFactory = DatabaseDriverFactory(),
        recorder = IosVoiceRecorder(),
        speechModel = IosSpeechModelStatus(),
        files = IosAudioFileStore(),
        player = IosAudioPlayer(),
        permission = IosMicPermission(),
        // iOS interpreta desde la feature 6.
        interpretationConfig = InterpretationConfig.NONE,
        transport = IosInterpretationTransport(),
        scheduler = IosInterpretationScheduler(),
        notifier = IosOperationNotifier(),
    )
}

fun MainViewController() = ComposeUIViewController { App(container) }
