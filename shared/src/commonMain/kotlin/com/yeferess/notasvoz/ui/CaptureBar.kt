package com.yeferess.notasvoz.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.capture.rules.TextRules
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.draft_hint
import notasvoz.shared.generated.resources.save
import org.jetbrains.compose.resources.stringResource

/** Barra fija abajo: campo de teclado + "Guardar" y, debajo, el botón de grabar (FR-010, FR-001). */
@Composable
fun CaptureBar(
    state: CaptureUiState,
    voiceAvailable: Boolean,
    onDraftChange: (String) -> Unit,
    onSave: () -> Unit,
    onRecordPress: () -> Unit,
    onRecordDrag: (Boolean) -> Unit,
    onRecordRelease: () -> Unit,
) {
    val recording = state.recording is RecordingUi.Recording
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (!recording) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.draft,
                    onValueChange = { onDraftChange(it.take(TextRules.KEYBOARD_MAX_CHARS)) },
                    placeholder = { Text(stringResource(Res.string.draft_hint)) },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = onSave, enabled = state.canSave) {
                    Text(stringResource(Res.string.save))
                }
            }
        }
        if (voiceAvailable) {
            RecordButton(
                recording = state.recording,
                enabled = true,
                onPress = onRecordPress,
                onDrag = onRecordDrag,
                onRelease = onRecordRelease,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
