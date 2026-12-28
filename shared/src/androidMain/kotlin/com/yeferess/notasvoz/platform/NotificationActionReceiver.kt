package com.yeferess.notasvoz.platform

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Deshacer desde la notificación (FR-014): las autoguardadas de la nota vuelven a "Por revisar". */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UNDO) return
        val captureId = intent.getLongExtra(AndroidOperationNotifier.EXTRA_CAPTURE_ID, -1)
        if (captureId < 0) return
        val host = context.applicationContext as? AppContainerHost ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                host.container.undoAutoSaved(captureId)
                context.getSystemService(NotificationManager::class.java).cancel(captureId.toInt())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_UNDO = "com.yeferess.notasvoz.UNDO_OPERATIONS"
    }
}
