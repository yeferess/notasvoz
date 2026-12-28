package com.yeferess.notasvoz.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.catalog.CatalogKind
import com.yeferess.notasvoz.finance.model.AccountInfo
import com.yeferess.notasvoz.finance.model.CategoryInfo
import com.yeferess.notasvoz.finance.model.CategoryKind

/**
 * Ajustes (contracts/ui-finanzas.md §Ajustes): Cuentas, Categorías, Presupuestos y Moneda. Reemplaza
 * a la pantalla de cuentas y categorías de la 2b.
 */
@Composable
fun FinanceSettingsScreen(state: FinanceUiState, vm: FinanceViewModel, onClose: () -> Unit) {
    var account by remember { mutableStateOf<AccountInfo?>(null) }
    var category by remember { mutableStateOf<CategoryInfo?>(null) }
    var adding by remember { mutableStateOf<CatalogKind?>(null) }
    var pickCurrency by remember { mutableStateOf(false) }
    val c = state.currency
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(InterpretationTexts.SETTINGS, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).padding(start = 8.dp))
                TextButton(onClick = onClose) { Text(InterpretationTexts.CLOSE) }
            }
            state.settings.message?.let {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::onClearMessage) { Text(FinanceTexts.DISMISS) }
                }
            }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                header(InterpretationTexts.ACCOUNTS, "${state.accounts.size}/${CatalogKind.ACCOUNT.max}") { adding = CatalogKind.ACCOUNT }
                items(state.accounts, key = { "a-${it.id}" }) { a ->
                    val b = state.settings.balancesToday[a.id] ?: 0
                    Row(Modifier.fillMaxWidth().clickable { account = a }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.name + if (a.archived) " (${FinanceTexts.ARCHIVED})" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(c.format(b), color = amountColor(b))
                    }
                }
                header(InterpretationTexts.CATEGORIES, "${state.categories.size}/${CatalogKind.CATEGORY.max}") { adding = CatalogKind.CATEGORY }
                items(state.categories, key = { "c-${it.id}" }) { cat ->
                    Row(Modifier.fillMaxWidth().clickable { category = cat }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Dot(CategoryPalette.color(cat.color))
                        Text(cat.name + if (cat.archived) " (${FinanceTexts.ARCHIVED})" else "", Modifier.weight(1f).padding(start = 8.dp))
                        Text(if (cat.kind == CategoryKind.INGRESO) FinanceTexts.KIND_INCOME else FinanceTexts.KIND_EXPENSE,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
                item(key = "budgets") {
                    Column(Modifier.padding(top = 16.dp)) {
                        Text(FinanceTexts.BUDGETS, style = MaterialTheme.typography.titleMedium)
                        Text(FinanceTexts.BUDGET_HINT, style = MaterialTheme.typography.bodySmall)
                        BudgetField(FinanceTexts.GLOBAL_BUDGET, vm.limitFor(null), state) { vm.onSetBudget(null, it) }
                    }
                }
                items(state.categories.filter { !it.archived && it.kind == CategoryKind.GASTO }, key = { "b-${it.id}" }) { cat ->
                    BudgetField(cat.name, vm.limitFor(cat.id), state) { vm.onSetBudget(cat.id, it) }
                }
                item(key = "currency") {
                    Column(Modifier.padding(vertical = 16.dp)) {
                        Text(FinanceTexts.CURRENCY, style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.label} (${c.code})", Modifier.weight(1f))
                            if (state.currencyLocked) Text(FinanceTexts.CURRENCY_LOCKED, style = MaterialTheme.typography.labelMedium)
                            else TextButton(onClick = { pickCurrency = true }) { Text(FinanceTexts.CHANGE) }
                        }
                    }
                }
            }
        }
    }
    adding?.let { kind ->
        NameOnlyDialog("", onSave = { if (vm.onAdd(kind, it)) adding = null }, onDismiss = { adding = null; vm.onClearMessage() })
    }
    account?.let { a ->
        AccountDialog(a, state, vm, onAdjust = { account = null; vm.onNewAdjustment(a.id) }, onDone = { account = null })
    }
    category?.let { cat -> CategoryDialog(cat, state, vm, onDone = { category = null }) }
    state.settings.reassignFor?.let { id ->
        ReassignDialog(id, state, vm)
    }
    if (pickCurrency) {
        CurrencyPickerDialog(c, onSelect = { vm.onChooseCurrency(it); pickCurrency = false }, onDismiss = { pickCurrency = false })
    }
}

private fun LazyListScope.header(title: String, count: String, onAdd: () -> Unit) {
    item(key = "h-$title") {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$title ($count)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onAdd) { Text(InterpretationTexts.ADD) }
        }
    }
}

@Composable
private fun BudgetField(label: String, current: Long, state: FinanceUiState, onSave: (String) -> Boolean) {
    var text by remember(current, state.currency) { mutableStateOf(if (current > 0) state.currency.toInput(current) else "") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, label = { Text(label) }, singleLine = true, modifier = Modifier.weight(1f))
        TextButton(onClick = { onSave(text) }) { Text(InterpretationTexts.SAVE) }
    }
}

@Composable
private fun NameOnlyDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { OutlinedTextField(text, { text = it }, label = { Text(FinanceTexts.NAME) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(InterpretationTexts.SAVE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(InterpretationTexts.CANCEL) } },
    )
}

/** Nombre, "Saldo de hoy" o saldo inicial, archivar, ajustar y borrar (FR-007, FR-009). */
@Composable
private fun AccountDialog(a: AccountInfo, state: FinanceUiState, vm: FinanceViewModel, onAdjust: () -> Unit, onDone: () -> Unit) {
    val c = state.currency
    var name by remember(a.id) { mutableStateOf(a.name) }
    var today by remember(a.id) { mutableStateOf(true) }
    val todayBalance = state.settings.balancesToday[a.id] ?: 0
    var balance by remember(a.id) { mutableStateOf(c.toInput(todayBalance)) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(a.name) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(FinanceTexts.NAME) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    FilterChip(today, { today = true; balance = c.toInput(todayBalance) }, label = { Text(FinanceTexts.TODAY_BALANCE) })
                    FilterChip(!today, { today = false; balance = c.toInput(a.initialBalance) }, label = { Text(FinanceTexts.INITIAL_BALANCE) })
                }
                OutlinedTextField(balance, { balance = it }, label = { Text(if (today) FinanceTexts.TODAY_BALANCE else FinanceTexts.INITIAL_BALANCE) },
                    singleLine = true)
                state.settings.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row {
                    TextButton(onClick = { vm.onArchive(CatalogKind.ACCOUNT, a.id, !a.archived); onDone() }) {
                        Text(if (a.archived) FinanceTexts.UNARCHIVE else FinanceTexts.ARCHIVE)
                    }
                    TextButton(onClick = onAdjust) { Text(FinanceTexts.ADJUST) }
                    TextButton(onClick = { if (vm.onDeleteAccount(a.id)) onDone() }) { Text(FinanceTexts.DELETE, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val renamed = name.trim() == a.name || vm.onRename(CatalogKind.ACCOUNT, a.id, name)
                val original = if (today) c.toInput(todayBalance) else c.toInput(a.initialBalance)
                val saved = balance.trim() == original || vm.onSetBalance(a.id, balance, isToday = today)
                if (renamed && saved) onDone()
            }) { Text(InterpretationTexts.SAVE) }
        },
        dismissButton = { TextButton(onClick = { vm.onClearMessage(); onDone() }) { Text(InterpretationTexts.CANCEL) } },
    )
}

/** Nombre, tipo, color, archivar y borrar con reasignación (FR-009 a FR-011). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CategoryDialog(cat: CategoryInfo, state: FinanceUiState, vm: FinanceViewModel, onDone: () -> Unit) {
    var name by remember(cat.id) { mutableStateOf(cat.name) }
    val live = state.categories.firstOrNull { it.id == cat.id } ?: cat
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(cat.name) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(FinanceTexts.NAME) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    FilterChip(live.kind == CategoryKind.GASTO, { vm.onCategoryKind(cat.id, "GASTO") }, label = { Text(FinanceTexts.KIND_EXPENSE) })
                    FilterChip(live.kind == CategoryKind.INGRESO, { vm.onCategoryKind(cat.id, "INGRESO") }, label = { Text(FinanceTexts.KIND_INCOME) })
                }
                Text(FinanceTexts.COLOR, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (0 until CategoryPalette.SIZE).forEach { i ->
                        val selected = live.color == i
                        Box(
                            Modifier.size(28.dp)
                                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .padding(3.dp)
                                .background(CategoryPalette.color(i), CircleShape)
                                .clickable { vm.onCategoryColor(cat.id, i) },
                        )
                    }
                }
                state.settings.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row {
                    TextButton(onClick = { vm.onArchive(CatalogKind.CATEGORY, cat.id, !cat.archived); onDone() }) {
                        Text(if (cat.archived) FinanceTexts.UNARCHIVE else FinanceTexts.ARCHIVE)
                    }
                    TextButton(onClick = { vm.onDeleteCategory(cat.id); onDone() }) { Text(FinanceTexts.DELETE, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.trim() == cat.name || vm.onRename(CatalogKind.CATEGORY, cat.id, name)) onDone()
            }) { Text(InterpretationTexts.SAVE) }
        },
        dismissButton = { TextButton(onClick = { vm.onClearMessage(); onDone() }) { Text(InterpretationTexts.CANCEL) } },
    )
}

@Composable
private fun ReassignDialog(id: Long, state: FinanceUiState, vm: FinanceViewModel) {
    val others = state.categories.filter { it.id != id && !it.archived }
    AlertDialog(
        onDismissRequest = vm::onCancelReassign,
        title = { Text(state.category(id)?.name.orEmpty()) },
        text = {
            Column {
                Text(FinanceTexts.REASSIGN)
                others.forEach { o ->
                    Row(Modifier.fillMaxWidth().clickable { vm.onDeleteCategory(id, o.id) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Dot(CategoryPalette.color(o.color))
                        Text(o.name, Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = vm::onCancelReassign) { Text(InterpretationTexts.CANCEL) } },
    )
}
