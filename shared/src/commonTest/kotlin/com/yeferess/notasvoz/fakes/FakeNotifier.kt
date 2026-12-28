package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.platform.OperationNotifier

class FakeNotifier(override var isAppInForeground: Boolean = false) : OperationNotifier {
    data class Single(val captureId: Long, val title: String, val text: String, val firstOperationId: Long)
    data class Grouped(val count: Int, val total: Long)

    val singles = mutableListOf<Single>()
    val grouped = mutableListOf<Grouped>()
    val cancelled = mutableListOf<Long>()

    override fun showSingle(captureId: Long, title: String, text: String, firstOperationId: Long) {
        singles += Single(captureId, title, text, firstOperationId)
    }

    override fun showGrouped(count: Int, totalAmount: Long, totalText: String) {
        grouped += Grouped(count, totalAmount)
    }

    override fun cancel(captureIds: List<Long>) {
        cancelled += captureIds
    }
}
