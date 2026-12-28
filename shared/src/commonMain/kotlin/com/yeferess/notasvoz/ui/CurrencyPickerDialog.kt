package com.yeferess.notasvoz.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import com.yeferess.notasvoz.finance.Currency

/** Elegir la moneda única: primera apertura (COP preseleccionado) o Ajustes sin movimientos (FR-018). */
@Composable
fun CurrencyPickerDialog(current: Currency, onSelect: (Currency) -> Unit, onDismiss: (() -> Unit)?) {
    var choice by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = { onDismiss?.invoke() },
        title = { Text(FinanceTexts.CHOOSE_CURRENCY) },
        text = {
            Column {
                Text(FinanceTexts.CURRENCY_HINT, style = MaterialTheme.typography.bodySmall)
                Currency.entries.forEach { c ->
                    Row(Modifier.fillMaxWidth().clickable { choice = c }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice == c, onClick = { choice = c })
                        Text("${c.label} (${c.code}) · ${c.format(c.fromUnits(15_000))}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSelect(choice) }) { Text(FinanceTexts.OK) } },
        dismissButton = onDismiss?.let { d -> { TextButton(onClick = d) { Text(InterpretationTexts.CANCEL) } } },
    )
}
