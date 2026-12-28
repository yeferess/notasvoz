package com.yeferess.notasvoz

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.yeferess.notasvoz.platform.AndroidOperationNotifier
import com.yeferess.notasvoz.platform.MicPermission
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private lateinit var permission: ActivityMicPermission
    private lateinit var notificationPermission: ActivityResultLauncher<String>
    private val container get() = (application as NotasVozApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as NotasVozApp).container
        permission = (application as NotasVozApp).permission
        DebugSeed.maybeSeed(intent, container)
        // El permiso se pide al primer intento de grabar (FR-009), no al abrir.
        permission.launcher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
        notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
        handleNotificationIntent(intent)
        setContent { App(container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    /** Editar → abre la tarjeta; la agrupada → "Registradas" (FR-013, FR-014). */
    private fun handleNotificationIntent(intent: Intent?) {
        intent ?: return
        val opId = intent.getLongExtra(AndroidOperationNotifier.EXTRA_OPERATION_ID, -1)
        if (opId >= 0) container.openOperationRequest.value = opId
        if (intent.getBooleanExtra(AndroidOperationNotifier.EXTRA_OPEN_REGISTERED, false)) container.openRegisteredRequest.value = true
        intent.removeExtra(AndroidOperationNotifier.EXTRA_OPERATION_ID)
        intent.removeExtra(AndroidOperationNotifier.EXTRA_OPEN_REGISTERED)
    }

    /**
     * El permiso de notificaciones se pide al abrir la app, una sola vez, cuando ya hay operaciones
     * autoguardadas (research R9). Si se niega, no se vuelve a pedir.
     */
    private fun maybeAskNotificationPermission() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        thread {
            if (!container.shouldAskNotificationPermission()) return@thread
            container.markNotificationPermissionAsked()
            runOnUiThread { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as NotasVozApp).notifier.isAppInForeground = true
        maybeAskNotificationPermission()
    }

    override fun onStop() {
        super.onStop()
        (application as NotasVozApp).notifier.isAppInForeground = false
    }

    override fun onDestroy() {
        super.onDestroy()
        permission.launcher = null
    }

    /** Permiso de micrófono atado a la actividad visible. */
    class ActivityMicPermission(private val context: Context) : MicPermission {
        var launcher: ActivityResultLauncher<String>? = null

        override fun isGranted() =
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        override fun request() {
            launcher?.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
