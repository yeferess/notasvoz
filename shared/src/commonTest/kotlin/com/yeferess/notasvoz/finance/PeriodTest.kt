package com.yeferess.notasvoz.finance

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** T009: límites de mes y año, inclusive (FR-014, FR-015). */
class PeriodTest {
    @Test
    fun monthBounds() {
        val feb = Period.Month(2028, 2)
        assertEquals(LocalDate(2028, 2, 1), feb.start)
        assertEquals(LocalDate(2028, 2, 29), feb.end)
        assertEquals(29, feb.days)
        assertEquals(LocalDate(2027, 12, 31), Period.Month(2027, 12).end)
        assertEquals("diciembre de 2027", Period.Month(2027, 12).label)
    }

    @Test
    fun navigatesAcrossYears() {
        assertEquals(Period.Month(2027, 1), Period.Month(2026, 12).next())
        assertEquals(Period.Month(2026, 12), Period.Month(2027, 1).previous())
        assertEquals(Period.Year(2025), Period.Year(2026).previous())
    }

    @Test
    fun containsIsInclusive() {
        val m = Period.Month(2026, 12)
        assertTrue(LocalDate(2026, 12, 1) in m)
        assertTrue(LocalDate(2026, 12, 31) in m)
        assertFalse(LocalDate(2027, 1, 1) in m)
        assertTrue(LocalDate(2026, 12, 31) in Period.Year(2026))
    }
}
