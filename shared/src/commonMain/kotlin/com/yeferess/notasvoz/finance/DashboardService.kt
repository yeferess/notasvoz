package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.finance.model.AccountInfo
import com.yeferess.notasvoz.finance.model.BudgetColor
import com.yeferess.notasvoz.finance.model.BudgetRow
import com.yeferess.notasvoz.finance.model.CategoryInfo
import com.yeferess.notasvoz.finance.model.CategoryKind
import com.yeferess.notasvoz.finance.model.Movement
import com.yeferess.notasvoz.finance.model.MovementKind
import com.yeferess.notasvoz.finance.model.YearMonthKey
import kotlinx.datetime.LocalDate

data class AccountSummary(val account: AccountInfo, val balance: Long, val income: Long, val expenses: Long)

data class BudgetStatus(val spent: Long, val limit: Long, val color: BudgetColor, val excess: Long)

/** Gasto de una categoría en el periodo; [category] nulo = "Sin categoría". */
data class CategorySpending(val category: CategoryInfo?, val spent: Long, val budget: BudgetStatus?) {
    val color: BudgetColor? get() = budget?.color
}

/** Todo lo que muestra Inicio (contracts/ui-finanzas.md §Inicio). Montos en unidad mínima. */
data class Dashboard(
    val period: Period,
    val total: Long,
    val accounts: List<AccountSummary>,
    val income: Long,
    val expenses: Long,
    val global: BudgetStatus?,
    val categories: List<CategorySpending>,
    /** Gastos por día (mes) o por mes (año). */
    val series: List<Long>,
    val recent: List<Movement>,
    val needsInitialBalances: Boolean,
) {
    val empty: Boolean get() = income == 0L && expenses == 0L && recent.isEmpty()
}

/** Arma el dashboard desde los movimientos; nada se guarda (FR-005, FR-014). */
class DashboardService(
    private val finance: FinanceRepository,
    private val budgets: BudgetRepository,
    private val db: NotasVozDatabase,
) {
    fun categories(): List<CategoryInfo> = db.catalogQueries.selectCategories().executeAsList().map {
        CategoryInfo(it.id, it.name, CategoryKind.valueOf(it.kind), it.color.toInt(), it.archived != 0L)
    }

    fun build(period: Period, today: LocalDate): Dashboard {
        val snap = finance.snapshot(period.end)
        val cats = categories()
        val budgetRows = budgets.all()
        return compute(period, today, snap.accounts, snap.movements, cats, budgetRows)
    }

    companion object {
        fun compute(
            period: Period,
            today: LocalDate,
            accounts: List<AccountInfo>,
            movements: List<Movement>,
            categories: List<CategoryInfo>,
            budgets: List<BudgetRow>,
        ): Dashboard {
            val inPeriod = movements.filter { it.date in period }
            val effects = HashMap<Long, Long>()
            for (m in movements) {
                effects[m.accountId] = (effects[m.accountId] ?: 0) + Ledger.effect(m, m.accountId)
                val t = m.targetAccountId
                if (m.kind == MovementKind.TRANSFERENCIA && t != null && t != m.accountId) effects[t] = (effects[t] ?: 0) + m.amount
            }
            val summaries = accounts.map { a ->
                AccountSummary(
                    account = a,
                    balance = a.initialBalance + (effects[a.id] ?: 0),
                    income = inPeriod.filter { it.kind == MovementKind.INGRESO && it.accountId == a.id }.sumOf { it.amount },
                    expenses = inPeriod.filter { it.kind == MovementKind.GASTO && it.accountId == a.id }.sumOf { it.amount },
                )
            }
            val total = summaries.sumOf { it.balance }
            val shown = summaries.filter { !it.account.archived || it.balance != 0L }
            val expenses = inPeriod.filter { it.kind == MovementKind.GASTO }
            val income = inPeriod.filter { it.kind == MovementKind.INGRESO }.sumOf { it.amount }

            // Presupuestos: en el año en curso cuentan solo hasta el mes actual (FR-013).
            val (fromM, toM) = when (period) {
                is Period.Month -> YearMonthKey(period.year, period.month).let { it to it }
                is Period.Year -> YearMonthKey(period.year, 1) to
                    if (today.year == period.year) YearMonthKey.of(today) else YearMonthKey(period.year, 12)
            }
            val budgetEnd = when (period) {
                is Period.Month -> period.end
                is Period.Year -> if (today.year == period.year) Period.monthOf(today).end else period.end
            }
            val budgetExpenses = expenses.filter { it.date <= budgetEnd }
            fun status(spent: Long, limit: Long) =
                if (limit > 0) BudgetStatus(spent, limit, BudgetRules.color(spent, limit), BudgetRules.excess(spent, limit)) else null

            val global = status(budgetExpenses.sumOf { it.amount }, BudgetRules.limitBetween(budgets, null, fromM, toM))
            val byCat = expenses.groupBy { it.categoryId }
            val budgetByCat = budgetExpenses.groupBy { it.categoryId }
            val catIds = (byCat.keys.filterNotNull() + budgets.mapNotNull { it.categoryId }).toSet()
            val catItems = categories.filter { it.id in catIds }.mapNotNull { c ->
                val spent = byCat[c.id]?.sumOf { it.amount } ?: 0
                val st = status(budgetByCat[c.id]?.sumOf { it.amount } ?: 0, BudgetRules.limitBetween(budgets, c.id, fromM, toM))
                if (spent == 0L && st == null) null else CategorySpending(c, spent, st)
            }
            val withBudget = catItems.filter { it.budget != null }
                .sortedWith(compareByDescending<CategorySpending> { BudgetRules.percent(it.budget!!.spent, it.budget.limit) }.thenByDescending { it.spent })
            val withoutBudget = catItems.filter { it.budget == null }.sortedByDescending { it.spent }
            val uncategorized = byCat[null]?.sumOf { it.amount }?.takeIf { it > 0 }?.let { CategorySpending(null, it, null) }

            val series = when (period) {
                is Period.Month -> LongArray(period.days).also { arr -> expenses.forEach { arr[it.date.day - 1] += it.amount } }.toList()
                is Period.Year -> LongArray(12).also { arr -> expenses.forEach { arr[it.date.month.ordinal] += it.amount } }.toList()
            }

            return Dashboard(
                period = period,
                total = total,
                accounts = shown,
                income = income,
                expenses = expenses.sumOf { it.amount },
                global = global,
                categories = withBudget + withoutBudget + listOfNotNull(uncategorized),
                series = series,
                recent = inPeriod.take(10),
                needsInitialBalances = accounts.any { !it.archived && it.initialBalance == 0L && !it.initialBalanceEdited },
            )
        }
    }
}
