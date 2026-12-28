package com.yeferess.notasvoz.finance

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.finance.model.BudgetRow
import com.yeferess.notasvoz.finance.model.YearMonthKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.coroutines.CoroutineContext

/** Topes mensuales vigentes hasta que cambien (FR-012, research R8). */
class BudgetRepository(private val db: NotasVozDatabase) {
    private val q get() = db.financeQueries

    fun all(): List<BudgetRow> = q.selectBudgets().executeAsList().map(::toRow)

    fun observe(context: CoroutineContext = Dispatchers.Default): Flow<List<BudgetRow>> =
        q.selectBudgets().asFlow().mapToList(context).map { l -> l.map(::toRow) }

    /** Fija el tope desde [from] (el mes actual); los meses anteriores no cambian. 0 = sin tope. */
    fun set(categoryId: Long?, from: YearMonthKey, amount: Long): Boolean {
        if (amount !in 0..Currency.MAX) return false
        q.upsertBudget(categoryId, from.toString(), amount)
        return true
    }

    fun limitFor(categoryId: Long?, month: YearMonthKey): Long = BudgetRules.limitFor(all(), categoryId, month)

    private fun toRow(r: com.yeferess.notasvoz.db.Budget) = BudgetRow(r.category_id, YearMonthKey.parse(r.month), r.amount)
}
