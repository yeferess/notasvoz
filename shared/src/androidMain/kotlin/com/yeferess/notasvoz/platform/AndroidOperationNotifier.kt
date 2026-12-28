package com.yeferess.notasvoz.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.Notification

/**
 * Avisos de operaciones autoguardadas (research R9). Dos canales que el usuario puede apagar en
 * Ajustes de Android. Sin el permiso `POST_NOTIFICATIONS` no hace nada.
 *
 * [launchIntent] abre la app: con `operationId` abre la tarjeta (Editar); con `openRegistered`,
 * la pestaña "Registradas".
 */
class AndroidOperationNotifier(
    context: Context,
    private val smallIcon: Int,
    private val launchIntent: (Context) -> Intent,
) : OperationNotifier {
    private val app = context.applicationContext
    private val manager = app.getSystemService(NotificationManager::class.java)

    @Volatile
    override var isAppInForeground: Boolean = false

    init {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SINGLE, "Operaciones registradas", NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARY, "Resúmenes", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    private fun allowed() =
        app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    override fun showSingle(captureId: Long, title: String, text: String, firstOperationId: Long) {
        if (!allowed()) return
        val edit = PendingIntent.getActivity(
            app, (captureId * 2).toInt(),
            launchIntent(app).putExtra(EXTRA_OPERATION_ID, firstOperationId).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val undo = PendingIntent.getBroadcast(
            app, (captureId * 2 + 1).toInt(),
            Intent(app, NotificationActionReceiver::class.java)
                .setAction(NotificationActionReceiver.ACTION_UNDO)
                .putExtra(EXTRA_CAPTURE_ID, captureId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(app, CHANNEL_SINGLE)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(edit)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Deshacer", undo).build())
            .addAction(Notification.Action.Builder(null, "Editar", edit).build())
            .build()
        manager.notify(captureId.toInt(), n)
    }

    override fun showGrouped(count: Int, totalAmount: Long) {
        if (!allowed()) return
        val open = PendingIntent.getActivity(
            app, GROUP_ID,
            launchIntent(app).putExtra(EXTRA_OPEN_REGISTERED, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(app, CHANNEL_SUMMARY)
            .setSmallIcon(smallIcon)
            .setContentTitle("$count operaciones registradas")
            .setContentText("Total ${com.yeferess.notasvoz.interpretation.MoneyFormat.pesos(totalAmount)}")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(GROUP_ID, n)
    }

    override fun cancel(captureIds: List<Long>) {
        captureIds.forEach { manager.cancel(it.toInt()) }
    }

    companion object {
        const val CHANNEL_SINGLE = "ops_single"
        const val CHANNEL_SUMMARY = "ops_summary"
        const val EXTRA_OPERATION_ID = "operationId"
        const val EXTRA_OPEN_REGISTERED = "openRegistered"
        const val EXTRA_CAPTURE_ID = "captureId"
        const val GROUP_ID = Int.MAX_VALUE - 1
    }
}
