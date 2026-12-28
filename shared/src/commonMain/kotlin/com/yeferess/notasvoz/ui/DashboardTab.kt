package com.yeferess.notasvoz.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.finance.BudgetStatus
import com.yeferess.notasvoz.finance.Currency
import com.yeferess.notasvoz.finance.Period
import com.yeferess.notasvoz.finance.model.Movement
import com.yeferess.notasvoz.finance.model.MovementKind

/** Pestaña Inicio (contracts/ui-finanzas.md §Inicio, FR-014, FR-015). */
@Composable
fun DashboardTab(
    state: FinanceUiState,
    vm: FinanceViewModel,
    onSeeAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMovement: (Movement) -> Unit,
) {
    val d = state.dashboard
    val c = state.currency
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "period") { PeriodSelector(state.period, vm) }
        if (d == null) return@LazyColumn
        if (d.needsInitialBalances && !state.noticeDismissed) {
            item(key = "notice") {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(FinanceTexts.SET_INITIAL, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onOpenSettings(); vm.onDismissNotice() }) { Text(FinanceTexts.SET) }
                        TextButton(onClick = vm::onDismissNotice) { Text(FinanceTexts.DISMISS) }
                    }
                }
            }
        }
        item(key = "total") {
            Column {
                Text(FinanceTexts.TOTAL, style = MaterialTheme.typography.labelLarge)
                Text(c.format(d.total), style = MaterialTheme.typography.headlineMedium, color = amountColor(d.total))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("${FinanceTexts.INCOME} ${c.format(d.income)}", style = MaterialTheme.typography.bodyMedium)
                    Text("${FinanceTexts.EXPENSES} ${c.format(d.expenses)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(d.accounts, key = { "acc-${it.account.id}" }) { a ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            a.account.name + if (a.account.archived) " (${FinanceTexts.ARCHIVED})" else "",
                            style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                        )
                        Text(c.format(a.balance), style = MaterialTheme.typography.titleMedium, color = amountColor(a.balance))
                    }
                    if (a.income != 0L || a.expenses != 0L) {
                        Text(
                            "+${c.format(a.income)} · −${c.format(a.expenses)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        d.global?.let { g -> item(key = "global") { BudgetBar(FinanceTexts.BUDGET, g, c) } }
        if (d.categories.isNotEmpty()) {
            item(key = "cats-h") { Text(FinanceTexts.SPENDING_BY_CATEGORY, style = MaterialTheme.typography.titleMedium) }
            items(d.categories, key = { "cat-${it.category?.id ?: 0}" }) { s ->
                val name = s.category?.name ?: FinanceTexts.UNCATEGORIZED
                val dot = s.category?.let { CategoryPalette.color(it.color) } ?: MaterialTheme.colorScheme.outline
                val b = s.budget
                if (b != null) {
                    BudgetBar(name, b, c, dot)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(dot)
                        Text(name, Modifier.weight(1f).padding(start = 8.dp))
                        Text(c.format(s.spent))
                    }
                }
            }
        }
        item(key = "chart") { SpendingChart(d.series, d.period, c, Modifier.fillMaxWidth()) }
        item(key = "recent-h") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(FinanceTexts.RECENT, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onSeeAll) { Text(FinanceTexts.SEE_ALL) }
            }
        }
        if (d.empty) {
            item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(FinanceTexts.EMPTY_PERIOD, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        items(d.recent, key = { "r-${it.source}-${it.sourceId}" }) { m -> MovementRow(m, state) { onOpenMovement(m) } }
    }
}

/** Selector Mes/Año con ‹ y › (FR-015). */
@Composable
fun PeriodSelector(period: Period, vm: FinanceViewModel) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = period is Period.Month, onClick = vm::onMonthMode, label = { Text(FinanceTexts.MONTH) })
        FilterChip(selected = period is Period.Year, onClick = vm::onYearMode, label = { Text(FinanceTexts.YEAR) }, modifier = Modifier.padding(start = 6.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = vm::onPrevious) { Text("‹") }
            Text(period.label, style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = vm::onNext) { Text("›") }
        }
    }
}

@Composable
private fun BudgetBar(title: String, b: BudgetStatus, c: Currency, dot: Color? = null) {
    val color = CategoryPalette.budget(b.color)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            dot?.let { Dot(it) }
            Text(title, Modifier.weight(1f).padding(start = if (dot != null) 8.dp else 0.dp), style = MaterialTheme.typography.bodyMedium)
            Text(FinanceTexts.spentOf(c.format(b.spent), c.format(b.limit)), style = MaterialTheme.typography.labelMedium)
        }
        LinearProgressIndicator(
            // Fracción en Float solo para dibujar la barra; el color sale de la regla entera (R4).
            progress = { (b.spent.toDouble() / b.limit.toDouble()).coerceIn(0.0, 1.0).toFloat() },
            color = color,
            modifier = Modifier.fillMaxWidth().height(6.dp).padding(top = 2.dp),
        )
        Text(
            if (b.excess > 0) FinanceTexts.excess(c.format(b.excess)) else FinanceTexts.budget(b.color),
            style = MaterialTheme.typography.labelSmall, color = color,
        )
    }
}

@Composable
fun Dot(color: Color) {
    Box(Modifier.size(10.dp).background(color, CircleShape))
}

@Composable
fun amountColor(v: Long): Color = if (v < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface

/** Fila de movimiento: tipo, monto con signo, cuentas, categoría con color, fecha y "Sin revisar". */
@Composable
fun MovementRow(m: Movement, state: FinanceUiState, onClick: () -> Unit) {
    val c = state.currency
    val cat = state.category(m.categoryId)
    val signed = when (m.kind) {
        MovementKind.GASTO -> -m.amount
        MovementKind.INGRESO, MovementKind.AJUSTE -> m.amount
        MovementKind.TRANSFERENCIA -> null
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(FinanceTexts.kind(m.kind), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (m.unreviewed) {
                    Text(InterpretationTexts.UNREVIEWED, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(end = 8.dp))
                }
                Text(
                    signed?.let { (if (it > 0) "+" else "") + c.format(it) } ?: c.format(m.amount),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (signed != null && signed < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                val accounts = listOfNotNull(state.accountName(m.accountId), state.accountName(m.targetAccountId)?.let { "→ $it" }).joinToString(" ")
                Text(accounts, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                cat?.let {
                    Dot(CategoryPalette.color(it.color))
                    Text(it.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
                }
                Text(m.date.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            m.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
