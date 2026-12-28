package com.yeferess.notasvoz.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.finance.model.AccountInfo
import com.yeferess.notasvoz.finance.model.MovementKind

/** Ajustar saldo o transferencia, con editar y borrar (contracts/ui-finanzas.md §Formularios). */
@Composable
fun ManualMovementSheet(form: ManualForm, state: FinanceUiState, vm: FinanceViewModel) {
    val c = state.currency
    val accounts = state.accounts.filter { !it.archived || it.id == form.accountId || it.id == form.targetId }
    val isAdjust = form.kind == MovementKind.AJUSTE
    if (form.confirmDelete) {
        AlertDialog(
            onDismissRequest = vm::onCancelDeleteManual,
            text = { Text(FinanceTexts.DELETE_MANUAL) },
            confirmButton = { TextButton(onClick = vm::onDeleteManual) { Text(FinanceTexts.DELETE) } },
            dismissButton = { TextButton(onClick = vm::onCancelDeleteManual) { Text(InterpretationTexts.CANCEL) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = vm::onCloseManual,
        title = { Text(if (isAdjust) FinanceTexts.ADJUST else FinanceTexts.TRANSFER) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AccountPicker(if (isAdjust) FinanceTexts.ACCOUNT else FinanceTexts.FROM, form.accountId, accounts) {
                    vm.onManualChange(form.copy(accountId = it))
                }
                if (!isAdjust) {
                    AccountPicker(FinanceTexts.TO, form.targetId, accounts) { vm.onManualChange(form.copy(targetId = it)) }
                }
                OutlinedTextField(
                    form.amount, { vm.onManualChange(form.copy(amount = it)) },
                    label = {
                        Text(
                            when {
                                !isAdjust -> FinanceTexts.AMOUNT
                                form.editingId == null -> FinanceTexts.REAL_BALANCE
                                else -> FinanceTexts.DIFFERENCE
                            },
                        )
                    },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (isAdjust) {
                    form.calculated?.let { calc ->
                        val text = if (form.editingId == null) "Saldo calculado: ${c.format(calc)}"
                        else "Saldo que deja: ${c.format(calc)}"
                        Text(text, style = MaterialTheme.typography.labelMedium)
                    }
                }
                OutlinedTextField(form.date, { vm.onManualChange(form.copy(date = it)) }, label = { Text(FinanceTexts.DATE) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(form.description, { vm.onManualChange(form.copy(description = it)) },
                    label = { Text(FinanceTexts.DESCRIPTION) }, modifier = Modifier.fillMaxWidth())
                form.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp)) }
                if (form.editingId != null) {
                    TextButton(onClick = vm::onAskDeleteManual) { Text(FinanceTexts.DELETE, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(onClick = vm::onSaveManual) { Text(InterpretationTexts.SAVE) } },
        dismissButton = { TextButton(onClick = vm::onCloseManual) { Text(InterpretationTexts.CANCEL) } },
    )
}

@Composable
fun AccountPicker(label: String, selected: Long?, accounts: List<AccountInfo>, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text("$label: ${accounts.firstOrNull { it.id == selected }?.name ?: "—"}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            accounts.forEach { a -> DropdownMenuItem(text = { Text(a.name) }, onClick = { onSelect(a.id); open = false }) }
        }
    }
}
