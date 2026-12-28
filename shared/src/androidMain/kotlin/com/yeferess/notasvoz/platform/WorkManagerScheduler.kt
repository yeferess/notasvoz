package com.yeferess.notasvoz.platform

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/**
 * Un trabajo único `interpretation-queue` con la condición "hay red" (research R2). Si ya hay uno
 * esperando para más tarde, se reemplaza; si está corriendo, el nuevo va después.
 */
class WorkManagerScheduler(context: Context) : InterpretationScheduler {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("interpretation_scheduler", Context.MODE_PRIVATE)

    override fun schedule(delay: Duration) {
        val wm = WorkManager.getInstance(app)
        val delayMs = delay.inWholeMilliseconds.coerceAtLeast(0)
        val target = System.currentTimeMillis() + delayMs
        val state = runCatching { wm.getWorkInfosForUniqueWork(WORK_NAME).get().firstOrNull()?.state }.getOrNull()
        val policy = when (state) {
            WorkInfo.State.RUNNING -> ExistingWorkPolicy.APPEND_OR_REPLACE
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                if (target < prefs.getLong(KEY_TARGET, Long.MAX_VALUE)) ExistingWorkPolicy.REPLACE else return
            else -> ExistingWorkPolicy.REPLACE
        }
        val request = OneTimeWorkRequestBuilder<InterpretationWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(WORK_NAME, policy, request)
        prefs.edit().putLong(KEY_TARGET, target).apply()
    }

    companion object {
        const val WORK_NAME = "interpretation-queue"
        private const val KEY_TARGET = "target_at"
    }
}
