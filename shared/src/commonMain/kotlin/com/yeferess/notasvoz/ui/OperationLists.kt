package com.yeferess.notasvoz.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.finance.Currency
import com.yeferess.notasvoz.interpretation.model.Operation
import com.yeferess.notasvoz.interpretation.model.ReviewState

/** Pestaña "Por revisar" (FR-010, FR-024): transcripción, resumen y faltantes resaltados. */
@Composable
fun ReviewTab(state: MainUiState, onOpen: (Long) -> Unit, currency: Currency = Currency.DEFAULT) {
    OperationList(state.review, InterpretationTexts.REVIEW_EMPTY, onOpen, currency)
}

@Composable
fun OperationList(ops: List<Operation>, empty: String, onOpen: (Long) -> Unit, currency: Currency = Currency.DEFAULT) {
    Box(Modifier.fillMaxSize()) {
        if (ops.isEmpty()) {
            Text(empty, Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodyLarge)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ops, key = { it.id }) { op -> OperationRow(op, currency) { onOpen(op.id) } }
            }
        }
    }
}

@Composable
private fun OperationRow(op: Operation, currency: Currency, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(InterpretationTexts.summary(op, currency), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (op.reviewState == ReviewState.AUTO_UNREVIEWED) {
                    Text(
                        InterpretationTexts.UNREVIEWED,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            op.captureText?.let {
                Text("“$it”", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            }
            if (op.draft.missing.isNotEmpty()) {
                Text(
                    "Falta: " + op.draft.missing.joinToString(", ") { InterpretationTexts.missing(it) },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
