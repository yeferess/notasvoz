package com.yeferess.notasvoz.platform

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.yeferess.notasvoz.AppContainer

/** La aplicación expone su contenedor para el trabajo en segundo plano y las notificaciones. */
interface AppContainerHost {
    val container: AppContainer
}

/** Una vuelta de la cola (research R2): procesa lo que tiene turno y programa la siguiente. */
class InterpretationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val host = applicationContext as? AppContainerHost ?: return Result.success()
        host.container.runner.drain()
        return Result.success()
    }
}
