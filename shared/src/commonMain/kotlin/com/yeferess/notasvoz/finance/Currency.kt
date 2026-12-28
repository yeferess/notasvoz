package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.money.AmountParser

/**
 * Moneda única de la app (research R6, FR-018, FR-019). Montos en unidad mínima: pesos en COP,
 * centavos en USD. Formato es-CO: miles con "." y decimales con ",".
 */
enum class Currency(val code: String, val digits: Int, val symbol: String, val label: String) {
    COP("COP", 0, "$", "Peso colombiano"),
    USD("USD", 2, "US$", "Dólar estadounidense"),
    EUR("EUR", 2, "€", "Euro"),
    MXN("MXN", 2, "MX$", "Peso mexicano"),
    PEN("PEN", 2, "S/", "Sol peruano"),
    CLP("CLP", 0, "CLP$", "Peso chileno"),
    ARS("ARS", 2, "ARS$", "Peso argentino"),
    ;

    private val factor: Long get() = pow10(digits)

    /** Monto de la IA (unidades enteras) → unidad mínima (FR-004). */
    fun fromUnits(units: Long): Long = units * factor

    fun format(minor: Long): String {
        val neg = minor < 0
        val abs = if (neg) -minor else minor
        val whole = abs / factor
        val frac = abs % factor
        val grouped = group(whole)
        val body = if (digits == 0) grouped else "$grouped,${frac.toString().padStart(digits, '0')}"
        return (if (neg) "-" else "") + symbol + body
    }

    /** Valor para un campo de texto: sin símbolo ni miles ("15000", "11,50"). */
    fun toInput(minor: Long): String {
        if (digits == 0) return minor.toString()
        val neg = minor < 0
        val abs = if (neg) -minor else minor
        return (if (neg) "-" else "") + "${abs / factor},${(abs % factor).toString().padStart(digits, '0')}"
    }

    /**
     * Texto del usuario → unidad mínima, o nulo si no es un monto. En monedas sin decimales usa el
     * mismo lector que las notas ("15 mil"); con decimales acepta "11,50" o "11.50".
     */
    fun parseInput(raw: String, allowNegative: Boolean = false): Long? {
        var spoken = raw.trim()
        var neg = false
        if (allowNegative && (spoken.startsWith("-") || spoken.startsWith("−"))) {
            neg = true
            spoken = spoken.drop(1).trim()
        }
        if (spoken.isEmpty()) return null
        val t = spoken.replace(" ", "")
        val value = if (digits == 0) {
            AmountParser.parse(spoken)
        } else {
            val m = Regex("""^(\d{1,3}(?:\.\d{3})*|\d+)(?:,(\d{1,$digits}))?$""").matchEntire(t)
                ?: Regex("""^(\d+)(?:\.(\d{1,$digits}))?$""").matchEntire(t)
            m?.let {
                val whole = it.groupValues[1].replace(".", "").toLongOrNull() ?: return null
                val frac = it.groupValues[2].padEnd(digits, '0').ifEmpty { "0" }.toLong()
                whole * factor + frac
            } ?: AmountParser.parse(spoken)?.let { it * factor }
        } ?: return null
        if (value > MAX) return null
        return if (neg) -value else value
    }

    companion object {
        const val MAX = 999_999_999_999L
        val DEFAULT = COP

        fun of(code: String?): Currency? = entries.firstOrNull { it.code == code }

        private fun pow10(n: Int): Long {
            var r = 1L
            repeat(n) { r *= 10 }
            return r
        }

        private fun group(n: Long): String {
            val s = n.toString()
            val sb = StringBuilder()
            s.forEachIndexed { i, ch ->
                if (i > 0 && (s.length - i) % 3 == 0) sb.append('.')
                sb.append(ch)
            }
            return sb.toString()
        }
    }
}
