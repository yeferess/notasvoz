package com.yeferess.notasvoz.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.speech.LanguageAvailability
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.availability_downloadable
import notasvoz.shared.generated.resources.availability_downloading
import notasvoz.shared.generated.resources.availability_installed
import notasvoz.shared.generated.resources.availability_unsupported
import notasvoz.shared.generated.resources.dismiss
import notasvoz.shared.generated.resources.lang_es_419
import notasvoz.shared.generated.resources.lang_es_co
import notasvoz.shared.generated.resources.lang_es_mx
import notasvoz.shared.generated.resources.lang_es_us
import notasvoz.shared.generated.resources.language_auto
import notasvoz.shared.generated.resources.language_auto_detail
import notasvoz.shared.generated.resources.language_in_use
import notasvoz.shared.generated.resources.language_none
import notasvoz.shared.generated.resources.language_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Elegir el español del reconocedor (FR-030, contracts/ui-capture-screen.md). */
@Composable
fun LanguagePickerDialog(
    picker: LanguagePickerUi,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.language_title)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(
                    stringResource(
                        Res.string.language_in_use,
                        picker.inUse?.let { stringResource(languageName(it)) } ?: stringResource(Res.string.language_none),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Option(
                    title = stringResource(Res.string.language_auto),
                    detail = stringResource(Res.string.language_auto_detail),
                    selected = picker.selected == null,
                    enabled = true,
                    onClick = { onSelect(null) },
                )
                picker.options.forEach { option ->
                    Option(
                        title = stringResource(languageName(option.code)),
                        detail = stringResource(availabilityText(option.availability)),
                        selected = picker.selected == option.code,
                        enabled = option.selectable,
                        onClick = { onSelect(option.code) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dismiss)) } },
    )
}

@Composable
private fun Option(title: String, detail: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 8.dp)) {
            val alpha = if (enabled) 1f else 0.5f
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
        }
    }
}

private fun languageName(code: String): StringResource = when (code) {
    "es-CO" -> Res.string.lang_es_co
    "es-US" -> Res.string.lang_es_us
    "es-MX" -> Res.string.lang_es_mx
    else -> Res.string.lang_es_419
}

private fun availabilityText(a: LanguageAvailability): StringResource = when (a) {
    LanguageAvailability.INSTALLED -> Res.string.availability_installed
    LanguageAvailability.DOWNLOADING -> Res.string.availability_downloading
    LanguageAvailability.DOWNLOADABLE -> Res.string.availability_downloadable
    LanguageAvailability.UNSUPPORTED -> Res.string.availability_unsupported
}
