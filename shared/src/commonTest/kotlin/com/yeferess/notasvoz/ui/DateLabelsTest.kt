package com.yeferess.notasvoz.ui

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class DateLabelsTest {
    private val bogota = TimeZone.of("America/Bogota")
    private fun local(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        LocalDateTime(y, mo, d, h, mi).toInstant(bogota)

    private val now = local(2026, 12, 15, 20, 0)

    @Test
    fun hoy_muestra_solo_la_hora() {
        assertEquals("hoy 10:42", DateLabels.label(local(2026, 12, 15, 10, 42), now, bogota))
        assertEquals("hoy 00:05", DateLabels.label(local(2026, 12, 15, 0, 5), now, bogota))
    }

    @Test
    fun otro_dia_del_mismo_anio_muestra_dia_y_mes_abreviado() {
        assertEquals("12 dic 18:05", DateLabels.label(local(2026, 12, 12, 18, 5), now, bogota))
        assertEquals("3 ene 07:30", DateLabels.label(local(2026, 1, 3, 7, 30), now, bogota))
    }

    @Test
    fun otro_anio_agrega_el_anio() {
        assertEquals("31 dic 2025 23:59", DateLabels.label(local(2025, 12, 31, 23, 59), now, bogota))
    }

    @Test
    fun usa_la_zona_horaria_local_y_no_utc() {
        // 02:00 del 16 en UTC = 21:00 del 15 en Bogotá → "hoy"
        val late = LocalDateTime(2026, 12, 16, 2, 0).toInstant(TimeZone.UTC)
        assertEquals("hoy 21:00", DateLabels.label(late, now, bogota))
    }
}
