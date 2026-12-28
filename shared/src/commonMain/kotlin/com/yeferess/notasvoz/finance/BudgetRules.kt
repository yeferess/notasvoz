package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.finance.model.BudgetColor
import com.yeferess.notasvoz.finance.model.BudgetRow
import com.yeferess.notasvoz.finance.model.YearMonthKey

/** Colores y vigencia de presupuestos en aritmética entera (contracts/money-rules.md, FR-013). */
object BudgetRules {
    /** Color con g = gastado y t = tope > 0. */
    fun color(spent: Long, limit: Long): BudgetColor {
        require(limit > 0)
        return when {
            spent > limit -> BudgetColor.EXCEDIDO
            spent * 100 > limit * 90 -> BudgetColor.ROJO
            spent * 100 >= limit * 70 -> BudgetColor.AMARILLO
            else -> BudgetColor.VERDE
        }
    }

    /** Porcentaje entero consumido (para ordenar y mostrar), sin decimales. */
    fun percent(spent: Long, limit: Long): Long = if (limit <= 0) 0 else spent * 100 / limit

    fun excess(spent: Long, limit: Long): Long = (spent - limit).coerceAtLeast(0)

    /** Tope vigente en [month]: la fila con el mes más reciente ≤ [month]; 0 o ninguna = sin tope (R8). */
    fun limitFor(rows: List<BudgetRow>, categoryId: Long?, month: YearMonthKey): Long =
        rows.filter { it.categoryId == categoryId && it.month <= month }.maxByOrNull { it.month }?.amount ?: 0

    /** Suma de topes vigentes de [from] a [to] inclusive (vista de año). */
    fun limitBetween(rows: List<BudgetRow>, categoryId: Long?, from: YearMonthKey, to: YearMonthKey): Long {
        var m = from
        var sum = 0L
        while (m <= to) {
            sum += limitFor(rows, categoryId, m)
            m = m.next()
        }
        return sum
    }
}
