package com.yeferess.notasvoz

import android.content.Intent
import android.util.Log
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import kotlin.time.Duration.Companion.minutes

/**
 * Solo en builds de depuración: carga 500 notas de prueba para medir la bandeja (SC-006).
 * `adb shell am start -n com.yeferess.notasvoz/.MainActivity --ez seed_notes true`
 */
object DebugSeed {
    fun maybeSeed(intent: Intent?, container: AppContainer) {
        if (intent?.getBooleanExtra("seed_notes", false) != true) return
        intent.removeExtra("seed_notes")
        val now = container.clock.now()
        container.repository.transaction {
            repeat(COUNT) { i ->
                container.repository.insert(
                    source = if (i % 3 == 0) CaptureSource.KEYBOARD else CaptureSource.VOICE,
                    status = CaptureStatus.PENDING,
                    text = if (i % 7 == 0) null else "Nota de prueba ${i + 1}: gasté ${(i % 50 + 1) * 1000} en almuerzo",
                    createdAt = now - (i * 37).minutes,
                )
            }
        }
        Log.i("NotasVozDebug", "$COUNT notas de prueba cargadas")
    }

    private const val COUNT = 500
}
