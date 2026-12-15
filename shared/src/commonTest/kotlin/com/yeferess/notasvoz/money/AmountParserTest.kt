package com.yeferess.notasvoz.money

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountParserTest {

    private fun assertAmount(expected: Long, text: String) = assertEquals(expected, AmountParser.parse(text), "\"$text\"")

    @Test
    fun las_cuatro_formas_de_ciento_veinte_mil_dan_120000() {
        assertAmount(120_000, "120.000")
        assertAmount(120_000, "120,000")
        assertAmount(120_000, "120 mil")
        assertAmount(120_000, "ciento veinte mil")
    }

    @Test
    fun cifras_con_y_sin_separadores_de_miles() {
        assertAmount(120_000, "120000")
        assertAmount(1_250_000, "1.250.000")
        assertAmount(1_250_000, "1,250,000")
        assertAmount(500, "500")
    }

    @Test
    fun ignora_el_signo_de_pesos_la_moneda_mayusculas_y_tildes() {
        assertAmount(120_000, "$120.000")
        assertAmount(120_000, "$ 120.000 pesos")
        assertAmount(120_000, "Ciento Veinte Mil")
        assertAmount(1_000_000, "un millón")
        assertAmount(1_000_000, "un millon")
    }

    @Test
    fun montos_en_palabras() {
        assertAmount(1_000, "mil")
        assertAmount(500, "quinientos")
        assertAmount(12_500, "doce mil quinientos")
        assertAmount(21_000, "veintiún mil")
        assertAmount(35_000, "treinta y cinco mil")
        assertAmount(2_300_000, "dos millones trescientos mil")
        assertAmount(1_000_000_000, "mil millones")
    }

    @Test
    fun decimales_solo_antes_de_mil_o_millones() {
        assertAmount(1_500_000, "1,5 millones")
        assertAmount(2_500, "2.5 mil")
        assertAmount(12_500, "12,5 mil")
    }

    @Test
    fun rechaza_lo_que_no_es_un_monto_entero_positivo() {
        listOf("", "   ", "hola", "mil hola", "0", "cero", "12,50", "120.00", "1.2345", "$", "pesos")
            .forEach { assertNull(AmountParser.parse(it), "\"$it\"") }
    }
}
