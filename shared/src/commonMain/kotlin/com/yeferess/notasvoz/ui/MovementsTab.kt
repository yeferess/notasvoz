package com.yeferess.notasvoz.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.finance.model.Movement

/**
 * Pestaña Movimientos (FR-017): reemplaza a "Registradas". Lista del periodo con filtros por cuenta
 * y categoría, y el filtro "Notas" para notas y recordatorios.
 */
@Composable
fun MovementsTab(
    finance: FinanceUiState,
    main: MainUiState,
    vm: FinanceViewModel,
    onOpenOperation: (Long) -> Unit,
    onToggleNotes: () -> Unit,
    onOpenMovement: (Movement) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (!main.showNotes) PeriodSelector(finance.period, vm)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = main.showNotes, onClick = onToggleNotes, label = { Text(InterpretationTexts.NOTES_FILTER) })
                if (!main.showNotes) {
                    Picker(FinanceTexts.ACCOUNT, finance.accountName(finance.filterAccount), finance.accounts.map { it.id to it.name }, vm::onFilterAccount)
                    Picker(InterpretationTexts.CATEGORIES, finance.category(finance.filterCategory)?.name,
                        finance.categories.map { it.id to it.name }, vm::onFilterCategory)
                    OutlinedButton(onClick = { vm.onNewAdjustment() }) { Text("+ ${FinanceTexts.ADJUST}") }
                    OutlinedButton(onClick = vm::onNewTransfer) { Text("+ ${FinanceTexts.TRANSFER}") }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            if (main.showNotes) {
                OperationList(main.visibleRegistered, InterpretationTexts.REGISTERED_EMPTY, onOpenOperation, finance.currency)
            } else {
                val list = finance.visibleMovements
                if (list.isEmpty()) {
                    Text(FinanceTexts.EMPTY_PERIOD, Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodyLarge)
                } else {
                    // Con claves, la lista se queda anclada en el primer movimiento visible y los nuevos entran por
                    // encima, fuera de la pantalla (hallazgo del teléfono, 2026-12-28): al llegar uno nuevo, se vuelve arriba.
                    val listState = rememberLazyListState()
                    val firstKey = list.first().let { "${it.source}-${it.sourceId}" }
                    LaunchedEffect(firstKey) { listState.scrollToItem(0) }
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(list, key = { "${it.source}-${it.sourceId}" }) { m -> MovementRow(m, finance) { onOpenMovement(m) } }
                    }
                }
            }
        }
    }
}

/** Filtro con lista desplegable; "Todas" quita el filtro. */
@Composable
private fun Picker(label: String, value: String?, options: List<Pair<Long, String>>, onSelect: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected = value != null, onClick = { open = true }, label = { Text(value ?: label) })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(FinanceTexts.ALL) }, onClick = { onSelect(null); open = false })
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); open = false }) }
        }
    }
}
