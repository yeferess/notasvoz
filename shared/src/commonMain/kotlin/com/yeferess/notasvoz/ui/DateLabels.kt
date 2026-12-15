package com.yeferess.notasvoz.ui

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Fecha y hora de captura en la bandeja: "hoy 10:42", "12 dic 18:05", "31 dic 2025 23:59". */
object DateLabels {
    private val months = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    fun label(instant: Instant, now: Instant, zone: TimeZone): String {
        val t = instant.toLocalDateTime(zone)
        val today = now.toLocalDateTime(zone)
        val time = "${t.hour.pad()}:${t.minute.pad()}"
        return when {
            t.date == today.date -> "hoy $time"
            t.year == today.year -> "${t.date.day} ${months[t.month.ordinal]} $time"
            else -> "${t.date.day} ${months[t.month.ordinal]} ${t.year} $time"
        }
    }

    private fun Int.pad() = toString().padStart(2, '0')
}
