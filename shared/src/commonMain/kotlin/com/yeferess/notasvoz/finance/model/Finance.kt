package com.yeferess.notasvoz.finance.model

import kotlinx.datetime.LocalDate

/** Tipo de movimiento (data-model.md, vista `movement.kind`). */
enum class MovementKind { GASTO, INGRESO, TRANSFERENCIA, AJUSTE }

/** De dónde viene un movimiento: una operación de una nota o el formulario (FR-021). */
enum class MovementSource { NOTE, MANUAL }

/** Un movimiento leído de la vista `movement`. Montos en unidad mínima (Principio IV). */
data class Movement(
    val source: MovementSource,
    val sourceId: Long,
    val kind: MovementKind,
    val amount: Long,
    val accountId: Long,
    val targetAccountId: Long?,
    val categoryId: Long?,
    val description: String?,
    val date: LocalDate,
    val unreviewed: Boolean,
    val captureId: Long?,
)

/** Cuenta con sus datos financieros (data-model.md `account`). */
data class AccountInfo(
    val id: Long,
    val name: String,
    val initialBalance: Long,
    val archived: Boolean,
    val initialBalanceEdited: Boolean,
)

enum class CategoryKind { GASTO, INGRESO }

/** Categoría con tipo y color (data-model.md `category`). */
data class CategoryInfo(
    val id: Long,
    val name: String,
    val kind: CategoryKind,
    val color: Int,
    val archived: Boolean,
)

/** Color de un presupuesto (contracts/money-rules.md §Presupuesto). */
enum class BudgetColor { VERDE, AMARILLO, ROJO, EXCEDIDO }

/** Una fila de `budget`: tope desde un mes; `categoryId` nulo = global. */
data class BudgetRow(val categoryId: Long?, val month: YearMonthKey, val amount: Long)

/** Mes como clave "AAAA-MM", comparable. */
data class YearMonthKey(val year: Int, val month: Int) : Comparable<YearMonthKey> {
    override fun compareTo(other: YearMonthKey): Int = compareValuesBy(this, other, { it.year }, { it.month })

    fun next(): YearMonthKey = if (month == 12) YearMonthKey(year + 1, 1) else YearMonthKey(year, month + 1)

    override fun toString(): String = "$year-${month.toString().padStart(2, '0')}"

    companion object {
        fun parse(s: String): YearMonthKey {
            val (y, m) = s.split('-')
            return YearMonthKey(y.toInt(), m.toInt())
        }

        fun of(d: LocalDate) = YearMonthKey(d.year, d.month.ordinal + 1)
    }
}
