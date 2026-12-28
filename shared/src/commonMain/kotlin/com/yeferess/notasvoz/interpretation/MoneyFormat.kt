package com.yeferess.notasvoz.interpretation

/** "$85.000": pesos enteros con punto de miles (Principio IV: nunca decimales). */
object MoneyFormat {
    fun pesos(amount: Long): String {
        val digits = kotlin.math.abs(amount).toString()
        val grouped = digits.reversed().chunked(3).joinToString(".").reversed()
        return (if (amount < 0) "-$" else "$") + grouped
    }
}
