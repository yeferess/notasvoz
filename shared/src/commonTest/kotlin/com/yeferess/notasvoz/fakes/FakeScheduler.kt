package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.platform.InterpretationScheduler
import kotlin.time.Duration

class FakeScheduler : InterpretationScheduler {
    val scheduled = mutableListOf<Duration>()
    override fun schedule(delay: Duration) {
        scheduled += delay
    }
}
