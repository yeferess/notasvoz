package com.yeferess.notasvoz.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.interpretation.FieldIssue
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState

/**
 * Tarjeta de una operación como hoja inferior: va sobre la barra de captura, nunca la tapa, y se
 * cierra deslizándola hacia abajo (FR-015, contracts/ui-tabs.md).
 */
@Composable
fun OperationCardSheet(
    card: CardUi,
    accounts: List<String>,
    categories: List<String>,
    canPlay: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    vm: MainViewModel,
) {
    var drag by remember(card.operation.id) { mutableFloatStateOf(0f) }
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { drag += it },
                    onDragStopped = {
                        if (drag > 80f) vm.closeCard()
                        drag = 0f
                    },
                ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(Modifier.size(width = 40.dp, height = 4.dp), shape = RoundedCornerShape(2.dp), color = MaterialTheme.colorScheme.outline) {}
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
                CardBody(card, accounts, categories, canPlay, playing, onPlay, onPause, vm)
            }
        }
    }
}

@Composable
private fun CardBody(
    card: CardUi,
    accounts: List<String>,
    categories: List<String>,
    canPlay: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    vm: MainViewModel,
) {
    val f = card.form
    val issues = card.issues + card.missing.mapNotNull(::issueOf)
    val op = card.operation

    // Transcripción y audio (FR-010, FR-012).
    if (card.editingTranscript != null) {
        OutlinedTextField(card.editingTranscript, vm::onTranscriptChange, Modifier.fillMaxWidth(), label = { Text(InterpretationTexts.EDIT_TRANSCRIPT) })
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = vm::onSaveTranscript) { Text(InterpretationTexts.SAVE) }
        }
    } else {
        Text("“${op.captureText.orEmpty()}”", style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (canPlay) TextButton(onClick = if (playing) onPause else onPlay) { Text(if (playing) "⏸ Pausar" else "▶ Escuchar") }
            TextButton(onClick = vm::onEditTranscript) { Text(InterpretationTexts.EDIT_TRANSCRIPT) }
            TextButton(onClick = vm::onReinterpret) { Text(InterpretationTexts.REINTERPRET) }
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OperationType.entries.forEach { t ->
            FilterChip(selected = f.type == t, onClick = { vm.onFormChange(f.copy(type = t)) }, label = { Text(InterpretationTexts.type(t)) })
        }
    }
    OutlinedTextField(
        f.amount, { vm.onFormChange(f.copy(amount = it)) },
        label = { Text("Monto") }, isError = FieldIssue.AMOUNT in issues, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        modifier = Modifier.fillMaxWidth(),
    )
    NamePicker("Cuenta", f.account, accounts, FieldIssue.ACCOUNT in issues) { vm.onFormChange(f.copy(account = it)) }
    if (f.type == OperationType.TRANSFERENCIA) {
        NamePicker("Cuenta destino", f.targetAccount, accounts, FieldIssue.TARGET_ACCOUNT in issues) { vm.onFormChange(f.copy(targetAccount = it)) }
    }
    CategoryField(f.category.orEmpty(), f.categoryIsNew, categories, FieldIssue.CATEGORY in issues) { name, isNew ->
        vm.onFormChange(f.copy(category = name, categoryIsNew = isNew))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(f.date, { vm.onFormChange(f.copy(date = it)) }, label = { Text("Fecha (AAAA-MM-DD)") },
            isError = FieldIssue.DATE in issues, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(f.time, { vm.onFormChange(f.copy(time = it)) }, label = { Text("Hora (HH:MM)") },
            isError = FieldIssue.TIME in issues, singleLine = true, modifier = Modifier.weight(0.7f))
    }
    OutlinedTextField(f.description, { vm.onFormChange(f.copy(description = it)) }, label = { Text("Descripción") }, modifier = Modifier.fillMaxWidth())
    if (card.issues.isNotEmpty()) {
        Text(
            "Revisa: " + card.issues.joinToString(", ") { InterpretationTexts.field(it) },
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium,
        )
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        when (op.reviewState) {
            ReviewState.PENDING_REVIEW -> TextButton(onClick = vm::onDiscardOperation) { Text(InterpretationTexts.DISCARD) }
            ReviewState.AUTO_UNREVIEWED, ReviewState.ACCEPTED -> {
                TextButton(onClick = vm::onDiscardOperation) { Text(InterpretationTexts.DISCARD) }
                TextButton(onClick = vm::onReturnToReview) { Text(InterpretationTexts.RETURN_TO_REVIEW) }
            }
            ReviewState.DISCARDED -> Unit
        }
        OutlinedButton(onClick = vm::onConfirm) { Text(InterpretationTexts.CONFIRM) }
    }
}

private fun issueOf(missing: String): FieldIssue? = when (missing) {
    "monto" -> FieldIssue.AMOUNT
    "cuenta" -> FieldIssue.ACCOUNT
    "cuenta_destino" -> FieldIssue.TARGET_ACCOUNT
    "categoria" -> FieldIssue.CATEGORY
    "fecha" -> FieldIssue.DATE
    "hora" -> FieldIssue.TIME
    "tipo" -> FieldIssue.TYPE
    else -> null
}

@Composable
private fun NamePicker(label: String, value: String?, options: List<String>, isError: Boolean, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                "$label: ${value ?: "—"}",
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { onSelect(o); open = false }) }
            DropdownMenuItem(text = { Text("—") }, onClick = { onSelect(null); open = false })
        }
    }
}

/** Categoría de la lista o nueva: si el nombre no está en la lista, se marca "nueva". */
@Composable
private fun CategoryField(value: String, isNew: Boolean, categories: List<String>, isError: Boolean, onChange: (String?, Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedTextField(
            value = value,
            onValueChange = { t -> onChange(t, t.isNotBlank() && categories.none { it.equals(t.trim(), ignoreCase = true) }) },
            label = { Text(if (isNew) "Categoría (${InterpretationTexts.NEW_CATEGORY})" else "Categoría") },
            isError = isError,
            singleLine = true,
            trailingIcon = { TextButton(onClick = { open = true }) { Text("▾") } },
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            categories.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { onChange(c, false); open = false }) }
        }
    }
}

/** Confirmación antes de descartar una operación ya registrada (FR-014). */
@Composable
fun ConfirmDiscardDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(InterpretationTexts.DISCARD_WARNING) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(InterpretationTexts.DISCARD) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(InterpretationTexts.CANCEL) } },
    )
}

/** Confirmación antes de reemplazar correcciones al volver a interpretar (FR-017). */
@Composable
fun ConfirmReinterpretDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(InterpretationTexts.REPLACE_WARNING) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(InterpretationTexts.REPLACE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(InterpretationTexts.CANCEL) } },
    )
}
