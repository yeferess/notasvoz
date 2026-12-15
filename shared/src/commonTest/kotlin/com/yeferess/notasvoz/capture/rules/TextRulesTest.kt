package com.yeferess.notasvoz.capture.rules

import com.yeferess.notasvoz.capture.model.CaptureSource.KEYBOARD
import com.yeferess.notasvoz.capture.model.CaptureSource.VOICE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextRulesTest {
    @Test
    fun vacio_o_solo_espacios_no_es_una_nota_de_teclado_valida() {
        assertFalse(TextRules.isValidKeyboard(""))
        assertFalse(TextRules.isValidKeyboard("   \n\t "))
        assertTrue(TextRules.isValidKeyboard(" café "))
    }

    @Test
    fun una_nota_de_teclado_admite_hasta_1000_caracteres() {
        assertTrue(TextRules.isValidKeyboard("a".repeat(1000)))
        assertFalse(TextRules.isValidKeyboard("a".repeat(1001)))
    }

    @Test
    fun editar_una_nota_de_voz_no_tiene_limite_y_el_vacio_la_deja_sin_transcripcion() {
        val long = "a".repeat(5000)
        assertEquals(TextRules.Edit.Accept(long), TextRules.forEdit(VOICE, long))
        assertEquals(TextRules.Edit.Accept(null), TextRules.forEdit(VOICE, "   "))
    }

    @Test
    fun editar_una_nota_de_teclado_aplica_las_reglas_de_teclado() {
        assertEquals(TextRules.Edit.Reject, TextRules.forEdit(KEYBOARD, " "))
        assertEquals(TextRules.Edit.Reject, TextRules.forEdit(KEYBOARD, "a".repeat(1001)))
        assertEquals(TextRules.Edit.Accept("hola"), TextRules.forEdit(KEYBOARD, " hola "))
    }

    @Test
    fun el_texto_se_guarda_sin_espacios_de_los_extremos() {
        assertEquals("café 5 mil", TextRules.normalize("  café 5 mil \n"))
        assertNull(TextRules.normalizeOrNull("   "))
    }
}
