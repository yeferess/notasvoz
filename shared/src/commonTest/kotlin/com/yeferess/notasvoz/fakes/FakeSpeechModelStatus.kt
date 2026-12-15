package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.platform.SpeechModelState
import com.yeferess.notasvoz.platform.SpeechModelStatus

class FakeSpeechModelStatus(var state: SpeechModelState = SpeechModelState.INSTALLED) : SpeechModelStatus {
    var downloadRequests = 0
        private set

    override suspend fun check(): SpeechModelState = state

    override fun requestDownload() {
        downloadRequests++
    }
}
