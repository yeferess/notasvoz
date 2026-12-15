package com.yeferess.notasvoz.capture.rules

import com.yeferess.notasvoz.capture.model.CaptureSource

/** Reglas del texto de una nota (data-model.md, "Reglas de validación"; `capture.text`, `capture.source`). */
object TextRules {
    /** Máximo para notas escritas por teclado (FR-012). Las de voz no tienen límite. */
    const val KEYBOARD_MAX_CHARS = 1000

    fun normalize(text: String): String = text.trim()

    fun normalizeOrNull(text: String): String? = normalize(text).ifEmpty { null }

    /** FR-011, FR-012: no vacío y hasta 1000 caracteres. */
    fun isValidKeyboard(text: String): Boolean {
        val t = normalize(text)
        return t.isNotEmpty() && t.length <= KEYBOARD_MAX_CHARS
    }

    sealed interface Edit {
        /** Texto a guardar; `null` = "sin transcripción" (solo notas de voz). */
        data class Accept(val text: String?) : Edit
        data object Reject : Edit
    }

    fun forEdit(source: CaptureSource, text: String): Edit = when (source) {
        CaptureSource.KEYBOARD -> if (isValidKeyboard(text)) Edit.Accept(normalize(text)) else Edit.Reject
        CaptureSource.VOICE -> Edit.Accept(normalizeOrNull(text))
    }
}
