package com.yeferess.notasvoz.capture.rules

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecordingRulesTest {
    @Test
    fun menos_de_medio_segundo_no_crea_nota() {
        assertFalse(RecordingRules.shouldSave(0))
        assertFalse(RecordingRules.shouldSave(499))
    }

    @Test
    fun medio_segundo_o_mas_crea_nota() {
        assertTrue(RecordingRules.shouldSave(500))
        assertTrue(RecordingRules.shouldSave(60_000))
    }

    @Test
    fun la_grabacion_se_corta_a_los_60_segundos() {
        assertFalse(RecordingRules.reachedMax(59_999))
        assertTrue(RecordingRules.reachedMax(60_000))
        assertTrue(RecordingRules.reachedMax(61_000))
    }
}
