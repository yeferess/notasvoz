package com.yeferess.notasvoz.platform

import kotlin.time.Duration

/** Implementaciones vacías hasta la feature 6 (iOS): sin envío, sin cola en segundo plano, sin avisos. */
class IosInterpretationTransport : InterpretationTransport {
    override suspend fun post(body: String): TransportResult = TransportResult.NoNetwork
}

class IosInterpretationScheduler : InterpretationScheduler {
    override fun schedule(delay: Duration) = Unit
}

class IosOperationNotifier : OperationNotifier {
    override fun showSingle(captureId: Long, title: String, text: String, firstOperationId: Long) = Unit
    override fun showGrouped(count: Int, totalAmount: Long, totalText: String) = Unit
    override fun cancel(captureIds: List<Long>) = Unit
    override val isAppInForeground: Boolean = true
}
