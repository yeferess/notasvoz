package com.yeferess.notasvoz.settings

import com.yeferess.notasvoz.createTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsRepositoryTest {

    @Test
    fun guarda_reemplaza_y_borra_un_ajuste() {
        val settings = SettingsRepository(createTestDatabase())
        assertNull(settings.get("speech_language"))

        settings.put("speech_language", "es-CO")
        settings.put("speech_language", "es-MX")
        assertEquals("es-MX", settings.get("speech_language"))

        settings.remove("speech_language")
        assertNull(settings.get("speech_language"))
    }
}
