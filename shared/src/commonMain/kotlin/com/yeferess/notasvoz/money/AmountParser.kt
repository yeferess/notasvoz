package com.yeferess.notasvoz.money

/**
 * Interpreta un monto dicho o escrito en español de Latinoamérica y lo devuelve como número
 * entero de unidades de la moneda (pesos), nunca como Double (constitución, Principio IV).
 *
 * Acepta (research R16):
 * - cifras con o sin separador de miles: "120000", "120.000", "120,000", "1.250.000";
 * - cifra + "mil"/"millón"/"millones": "120 mil", "1,5 millones" (decimales solo aquí);
 * - palabras: "ciento veinte mil", "dos millones trescientos mil", "veintiún mil";
 * - "$", "peso(s)" y "cop" se ignoran; mayúsculas y tildes no importan.
 *
 * Devuelve `null` si el texto no es un monto entero positivo (p. ej. "12,50", "hola", "0").
 */
object AmountParser {

    /** Los acumuladores van en centésimas para que "1,5 millones" sea exacto. */
    private const val SCALE = 100L
    private const val MAX_UNITS = 1_000_000_000_000L // un billón

    private val THOUSANDS_GROUPED = Regex("""\d{1,3}([.,]\d{3})+""")
    private val PLAIN = Regex("""\d{1,13}""")
    private val DECIMAL = Regex("""(\d{1,13})[.,](\d{1,2})""")
    private val IGNORED = setOf("y", "peso", "pesos", "cop", "de")

    fun parse(text: String): Long? {
        val tokens = normalize(text).split(' ').filter { it.isNotEmpty() && it !in IGNORED }
        if (tokens.isEmpty()) return null

        var millions = 0L
        var thousands = 0L
        var current = 0L
        var decimalPending = false

        for (t in tokens) {
            when (t) {
                "mil" -> {
                    thousands += (if (current == 0L) SCALE else current) * 1_000
                    current = 0
                    decimalPending = false
                }
                "millon", "millones" -> {
                    val base = thousands + current
                    millions += (if (base == 0L) SCALE else base) * 1_000_000
                    thousands = 0
                    current = 0
                    decimalPending = false
                }
                else -> {
                    val n = number(t) ?: return null
                    current += n.scaled
                    if (n.decimal) decimalPending = true
                }
            }
            if (millions + thousands + current > MAX_UNITS * SCALE) return null
        }
        if (decimalPending) return null // "12,50" sin "mil"/"millones": hoy no hay centavos

        val total = millions + thousands + current
        if (total <= 0 || total % SCALE != 0L) return null
        return total / SCALE
    }

    private class Number(val scaled: Long, val decimal: Boolean)

    private fun number(t: String): Number? {
        if (THOUSANDS_GROUPED.matches(t)) return t.filter(Char::isDigit).toLongOrNull()?.let { Number(it * SCALE, false) }
        if (PLAIN.matches(t)) return Number(t.toLong() * SCALE, false)
        DECIMAL.matchEntire(t)?.let { m ->
            val whole = m.groupValues[1].toLong()
            val frac = m.groupValues[2].padEnd(2, '0').toLong()
            return Number(whole * SCALE + frac, true)
        }
        return WORDS[t]?.let { Number(it * SCALE, false) }
    }

    private fun normalize(text: String): String = text.lowercase()
        .map { c -> ACCENTS[c] ?: c }
        .joinToString("")
        .replace('$', ' ')
        .replace(Regex("""\s+"""), " ")
        .trim()

    private val ACCENTS = mapOf('á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u', 'ü' to 'u')

    private val WORDS: Map<String, Long> = buildMap {
        put("cero", 0); put("un", 1); put("uno", 1); put("una", 1)
        listOf("dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve")
            .forEachIndexed { i, w -> put(w, i + 2L) }
        listOf("diez", "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve")
            .forEachIndexed { i, w -> put(w, i + 10L) }
        put("veinte", 20); put("veintiun", 21); put("veintiuno", 21); put("veintiuna", 21)
        listOf("veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve")
            .forEachIndexed { i, w -> put(w, i + 22L) }
        listOf("treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
            .forEachIndexed { i, w -> put(w, (i + 3L) * 10) }
        put("cien", 100); put("ciento", 100)
        listOf("doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos")
            .forEachIndexed { i, w ->
                put(w, (i + 2L) * 100)
                put(w.removeSuffix("os") + "as", (i + 2L) * 100) // doscientas, quinientas…
            }
    }
}
