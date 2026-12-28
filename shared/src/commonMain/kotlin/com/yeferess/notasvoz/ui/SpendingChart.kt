package com.yeferess.notasvoz.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.finance.Currency
import com.yeferess.notasvoz.finance.Period

/**
 * Barras de gastos por día (mes) o por mes (año) con Canvas, sin dependencias (research R7). Al
 * tocar una barra se muestra su monto.
 */
@Composable
fun SpendingChart(series: List<Long>, period: Period, currency: Currency, modifier: Modifier = Modifier) {
    var selected by remember(series, period) { mutableStateOf<Int?>(null) }
    val bar = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val base = MaterialTheme.colorScheme.outlineVariant
    val max = series.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column(modifier) {
        Text(
            selected?.let { i -> "${label(period, i)}: ${currency.format(series[i])}" }
                ?: if (period is Period.Month) FinanceTexts.CHART_MONTH else FinanceTexts.CHART_YEAR,
            style = MaterialTheme.typography.labelLarge,
        )
        Canvas(
            Modifier.fillMaxWidth().height(120.dp).pointerInput(series) {
                detectTapGestures { pos ->
                    if (series.isEmpty()) return@detectTapGestures
                    val i = (pos.x / (size.width.toFloat() / series.size)).toInt().coerceIn(0, series.size - 1)
                    selected = if (selected == i) null else i
                }
            },
        ) {
            if (series.isEmpty()) return@Canvas
            val slot = size.width / series.size
            val w = (slot * 0.7f).coerceAtLeast(1f)
            series.forEachIndexed { i, v ->
                // Proporción en Float solo para dibujar; los montos siguen siendo Long (Principio IV).
                val h = (v.toDouble() / max.toDouble() * size.height).toFloat()
                drawRoundRect(
                    color = if (selected == null || selected == i) bar else dim,
                    topLeft = Offset(i * slot + (slot - w) / 2, size.height - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(2f, 2f),
                )
            }
            drawLine(base, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1f)
        }
    }
}

private fun label(period: Period, i: Int): String = when (period) {
    is Period.Month -> "${i + 1} de ${Period.MONTHS[period.month - 1]}"
    is Period.Year -> Period.MONTHS[i].replaceFirstChar { it.uppercase() }
}
