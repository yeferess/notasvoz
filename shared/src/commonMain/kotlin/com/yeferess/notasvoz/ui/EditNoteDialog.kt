package com.yeferess.notasvoz.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.cancel
import notasvoz.shared.generated.resources.confirm
import notasvoz.shared.generated.resources.edit_title
import org.jetbrains.compose.resources.stringResource

/**
 * Editar el texto de una nota (FR-019). Notas de teclado: máximo 1000 caracteres y no se acepta
 * vacío. Notas de voz: sin límite; vacío = "sin transcripción" (FR-012).
 */
@Composable
fun EditNoteDialog(editing: EditUi, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember(editing.id) { mutableStateOf(editing.text) }
    val keyboard = editing.maxChars != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.edit_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = editing.maxChars?.let { v.take(it) } ?: v },
                supportingText = editing.maxChars?.let { max -> { Text("${text.length} / $max") } },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = !keyboard || text.isNotBlank()) {
                Text(stringResource(Res.string.confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
