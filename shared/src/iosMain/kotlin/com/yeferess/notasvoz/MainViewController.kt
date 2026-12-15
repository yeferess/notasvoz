package com.yeferess.notasvoz

import androidx.compose.ui.window.ComposeUIViewController
import com.yeferess.notasvoz.platform.DatabaseDriverFactory
import com.yeferess.notasvoz.platform.IosAudioFileStore
import com.yeferess.notasvoz.platform.IosAudioPlayer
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
    )
}

fun MainViewController() = ComposeUIViewController { App(container) }
