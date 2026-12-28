package com.yeferess.notasvoz.platform

import kotlin.time.Duration

/** Despierta la cola en segundo plano cuando haya red (research R2). Solo dice "revisa la cola". */
interface InterpretationScheduler {
    fun schedule(delay: Duration)
}
