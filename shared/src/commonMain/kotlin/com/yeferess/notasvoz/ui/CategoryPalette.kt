package com.yeferess.notasvoz.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.yeferess.notasvoz.finance.model.BudgetColor

/**
 * Paleta de 12 colores de categoría (research R9), con un tono para tema claro y otro más claro
 * para tema oscuro. El índice se guarda en `category.color`.
 */
object CategoryPalette {
    private val light = listOf(
        0xFFE8590C, 0xFF2F9E44, 0xFF1971C2, 0xFFE67700, 0xFF7048E8, 0xFFC2255C,
        0xFF0C8599, 0xFF5C940D, 0xFF9C36B5, 0xFF364FC7, 0xFF087F5B, 0xFF8D5524,
    ).map(::Color)
    private val dark = listOf(
        0xFFFF922B, 0xFF69DB7C, 0xFF74C0FC, 0xFFFFC078, 0xFFB197FC, 0xFFF783AC,
        0xFF66D9E8, 0xFFA9E34B, 0xFFE599F7, 0xFF91A7FF, 0xFF63E6BE, 0xFFD8A47F,
    ).map(::Color)

    const val SIZE = 12

    @Composable
    fun color(index: Int): Color = (if (isSystemInDarkTheme()) dark else light)[index.mod(SIZE)]

    @Composable
    fun budget(c: BudgetColor): Color {
        val darkTheme = isSystemInDarkTheme()
        return when (c) {
            BudgetColor.VERDE -> if (darkTheme) Color(0xFF69DB7C) else Color(0xFF2F9E44)
            BudgetColor.AMARILLO -> if (darkTheme) Color(0xFFFFD43B) else Color(0xFFE67700)
            BudgetColor.ROJO -> if (darkTheme) Color(0xFFFF8787) else Color(0xFFE03131)
            BudgetColor.EXCEDIDO -> if (darkTheme) Color(0xFFFF6B6B) else Color(0xFFC92A2A)
        }
    }
}
