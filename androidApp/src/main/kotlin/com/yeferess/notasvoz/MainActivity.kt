package com.yeferess.notasvoz

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.yeferess.notasvoz.platform.AndroidAudioFileStore
import com.yeferess.notasvoz.platform.AndroidAudioPlayer
import com.yeferess.notasvoz.platform.AndroidSpeechModelStatus
import com.yeferess.notasvoz.platform.AndroidVoiceRecorder
import com.yeferess.notasvoz.platform.DatabaseDriverFactory
import com.yeferess.notasvoz.platform.MicPermission

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = containerFor(applicationContext)
        DebugSeed.maybeSeed(intent, container)
        // El permiso se pide al primer intento de grabar (FR-009), no al abrir.
        permission.launcher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
        setContent { App(container) }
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

    companion object {
        private var container: AppContainer? = null
        private lateinit var permission: ActivityMicPermission

        /** Un solo contenedor por proceso: la base de datos se abre una vez. */
        fun containerFor(ctx: Context): AppContainer = container ?: run {
            permission = ActivityMicPermission(ctx)
            val files = AndroidAudioFileStore(ctx)
            val speechModel = AndroidSpeechModelStatus(ctx)
            AppContainer(
                driverFactory = DatabaseDriverFactory(ctx),
                recorder = AndroidVoiceRecorder(ctx, files) { speechModel.language },
                speechModel = speechModel,
                files = files,
                player = AndroidAudioPlayer(files),
                permission = permission,
            ).also { container = it }
        }
    }
}
