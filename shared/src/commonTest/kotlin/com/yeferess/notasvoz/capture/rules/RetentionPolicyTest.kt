package com.yeferess.notasvoz.capture.rules

import com.yeferess.notasvoz.capture.model.CaptureStatus
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class RetentionPolicyTest {
    private val now = Instant.fromEpochMilliseconds(1_800_000_000_000)

    @Test
    fun una_nota_pendiente_conserva_el_audio_aunque_sea_vieja() {
        assertFalse(RetentionPolicy.audioExpired(CaptureStatus.PENDING, now - 90.days, now))
    }

    @Test
    fun procesada_hace_29_dias_conserva_el_audio() {
        assertFalse(RetentionPolicy.audioExpired(CaptureStatus.PROCESSED, now - 29.days, now))
        assertFalse(RetentionPolicy.audioExpired(CaptureStatus.PROCESSED, now - (30 * 24).hours + 1.milliseconds, now))
    }

    @Test
    fun procesada_hace_exactamente_30_dias_o_mas_lo_pierde() {
        assertTrue(RetentionPolicy.audioExpired(CaptureStatus.PROCESSED, now - (30 * 24).hours, now))
        assertTrue(RetentionPolicy.audioExpired(CaptureStatus.PROCESSED, now - 31.days, now))
    }

    @Test
    fun sin_fecha_de_procesado_no_se_borra() {
        assertFalse(RetentionPolicy.audioExpired(CaptureStatus.PROCESSED, null, now))
    }
}
