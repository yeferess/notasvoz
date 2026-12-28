package com.yeferess.notasvoz.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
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
import com.yeferess.notasvoz.catalog.CatalogEntry
import com.yeferess.notasvoz.catalog.CatalogError
import com.yeferess.notasvoz.catalog.CatalogKind

/** Ajustes → Cuentas y categorías (FR-022, contracts/ui-tabs.md). Pantalla superpuesta (research R12). */
@Composable
fun CatalogSettingsScreen(state: CatalogUi, vm: MainViewModel) {
    var editing by remember { mutableStateOf<Pair<CatalogKind, CatalogEntry?>?>(null) }
    var removing by remember { mutableStateOf<Pair<CatalogKind, CatalogEntry>?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(InterpretationTexts.SETTINGS, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).padding(start = 8.dp))
                TextButton(onClick = vm::onCloseSettings) { Text(InterpretationTexts.CLOSE) }
            }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                section(InterpretationTexts.ACCOUNTS, CatalogKind.ACCOUNT, state.accounts, { editing = it }, { removing = it })
                section(InterpretationTexts.CATEGORIES, CatalogKind.CATEGORY, state.categories, { editing = it }, { removing = it })
            }
        }
    }
    editing?.let { (kind, entry) ->
        NameDialog(
            initial = entry?.name.orEmpty(),
            error = state.error,
            onSave = { name ->
                val ok = if (entry == null) vm.onAddEntry(kind, name) else vm.onRenameEntry(kind, entry.id, name)
                if (ok) editing = null
            },
            onDismiss = { editing = null; vm.onClearCatalogError() },
        )
    }
    removing?.let { (kind, entry) ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text("¿Quitar “${entry.name}”? Lo ya guardado no cambia.") },
            confirmButton = { TextButton(onClick = { vm.onRemoveEntry(kind, entry.id); removing = null }) { Text(InterpretationTexts.REMOVE) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(InterpretationTexts.CANCEL) } },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: String,
    kind: CatalogKind,
    entries: List<CatalogEntry>,
    onEdit: (Pair<CatalogKind, CatalogEntry?>) -> Unit,
    onRemove: (Pair<CatalogKind, CatalogEntry>) -> Unit,
) {
    item(key = "h-$kind") {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$title (${entries.size}/${kind.max})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { onEdit(kind to null) }, enabled = entries.size < kind.max) { Text(InterpretationTexts.ADD) }
        }
    }
    items(entries, key = { "$kind-${it.id}" }) { e ->
        Row(Modifier.fillMaxWidth().clickable { onEdit(kind to e) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(e.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { onRemove(kind to e) }) { Text(InterpretationTexts.REMOVE) }
        }
    }
}

@Composable
private fun NameDialog(initial: String, error: CatalogError?, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column {
                OutlinedTextField(text, { text = it }, singleLine = true, isError = error != null)
                error?.let {
                    Text(
                        when (it) {
                            CatalogError.DUPLICATE -> InterpretationTexts.EXISTS
                            CatalogError.TOO_LONG -> InterpretationTexts.TOO_LONG
                            CatalogError.EMPTY -> InterpretationTexts.EMPTY_NAME
                            CatalogError.LIMIT_REACHED -> InterpretationTexts.LIMIT
                            CatalogError.NOT_FOUND -> InterpretationTexts.EMPTY_NAME
                        },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(InterpretationTexts.SAVE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(InterpretationTexts.CANCEL) } },
    )
}
