package com.yeferess.notasvoz.finance

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** T007: unidades, formato es-CO y lectura de montos (research R6, FR-004, FR-019). */
class CurrencyTest {
    @Test
    fun copHasNoDecimals() {
        assertEquals(15000, Currency.COP.fromUnits(15000))
        assertEquals("$15.000", Currency.COP.format(15000))
        assertEquals("$1.234.567", Currency.COP.format(1234567))
        assertEquals("-$5.000", Currency.COP.format(-5000))
        assertEquals("$0", Currency.COP.format(0))
    }

    @Test
    fun usdStoresCents() {
        assertEquals(1100, Currency.USD.fromUnits(11))
        assertEquals("US$11,50", Currency.USD.format(1150))
        assertEquals("US$1.000,05", Currency.USD.format(100005))
        assertEquals("11,50", Currency.USD.toInput(1150))
    }

    @Test
    fun parsesInputPerCurrency() {
        assertEquals(15000, Currency.COP.parseInput("15 mil"))
        assertEquals(120000, Currency.COP.parseInput("120.000"))
        assertEquals(1150, Currency.USD.parseInput("11,50"))
        assertEquals(1150, Currency.USD.parseInput("11.50"))
        assertEquals(1100, Currency.USD.parseInput("11"))
        assertEquals(100000, Currency.USD.parseInput("1.000"))
        assertEquals(-5000, Currency.COP.parseInput("-5000", allowNegative = true))
        assertNull(Currency.COP.parseInput("-5000"))
        assertNull(Currency.COP.parseInput("abc"))
        assertNull(Currency.COP.parseInput("1000000000000"))
    }

    @Test
    fun unknownCodeIsNull() {
        assertNull(Currency.of("XYZ"))
        assertEquals(Currency.EUR, Currency.of("EUR"))
    }
}
