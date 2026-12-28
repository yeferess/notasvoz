package com.yeferess.notasvoz

import android.app.Application
import android.content.Intent
import android.util.Log
import com.yeferess.notasvoz.interpretation.InterpretationConfig
import com.yeferess.notasvoz.platform.AndroidAudioFileStore
import com.yeferess.notasvoz.platform.AndroidAudioPlayer
import com.yeferess.notasvoz.platform.AndroidOperationNotifier
import com.yeferess.notasvoz.platform.AndroidSpeechModelStatus
import com.yeferess.notasvoz.platform.AndroidVoiceRecorder
import com.yeferess.notasvoz.platform.AppContainerHost
import com.yeferess.notasvoz.platform.DatabaseDriverFactory
import com.yeferess.notasvoz.platform.HttpInterpretationTransport
import com.yeferess.notasvoz.platform.WorkManagerScheduler

/**
 * Un solo contenedor por proceso (la base de datos se abre una vez), compartido por la pantalla,
 * el trabajo en segundo plano y las acciones de las notificaciones.
 */
class NotasVozApp : Application(), AppContainerHost {
    val permission by lazy { MainActivity.ActivityMicPermission(this) }

    val notifier by lazy {
        AndroidOperationNotifier(this, R.mipmap.ic_launcher) { ctx -> Intent(ctx, MainActivity::class.java) }
    }

    override val container: AppContainer by lazy {
        val files = AndroidAudioFileStore(this)
        // Token y URL metidos al compilar desde local.properties (research R10); nunca se registran.
        val config = InterpretationConfig(BuildConfig.PROXY_URL, BuildConfig.APP_TOKEN)
        AppContainer(
            driverFactory = DatabaseDriverFactory(this),
            recorder = AndroidVoiceRecorder(this, files),
            speechModel = AndroidSpeechModelStatus(this),
            files = files,
            player = AndroidAudioPlayer(files),
            permission = permission,
            interpretationConfig = config,
            transport = HttpInterpretationTransport(config.proxyUrl, config.appToken),
            scheduler = WorkManagerScheduler(this),
            notifier = notifier,
            log = { Log.i("NotasVoz", it) },
        )
    }
}
