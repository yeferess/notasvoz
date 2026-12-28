package com.yeferess.notasvoz.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.capture.model.CaptureSource
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.audio_unavailable
import notasvoz.shared.generated.resources.discard
import notasvoz.shared.generated.resources.edit
import notasvoz.shared.generated.resources.listen_original
import notasvoz.shared.generated.resources.no_transcript
import notasvoz.shared.generated.resources.pause
import notasvoz.shared.generated.resources.source_keyboard
import notasvoz.shared.generated.resources.source_voice
import org.jetbrains.compose.resources.stringResource

/** Una nota de la bandeja (FR-017): origen, fecha, texto o "Sin transcripción", y acciones. */
@Composable
fun InboxItemCard(
    item: InboxItem,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onEdit: () -> Unit,
    onDiscard: () -> Unit,
    statusLabel: String? = null,
    onInterpret: (() -> Unit)? = null,
    interpretLabel: String = "",
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 4.dp)) {
            val sourceLabel = stringResource(
                if (item.source == CaptureSource.VOICE) Res.string.source_voice else Res.string.source_keyboard,
            )
            Text(
                "${if (item.source == CaptureSource.VOICE) "🎤" else "⌨"} ${item.createdAtLocal} · $sourceLabel",
                style = MaterialTheme.typography.labelMedium,
            )
            if (item.text != null) {
                Text(item.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp, end = 8.dp))
            } else {
                Text(
                    stringResource(Res.string.no_transcript),
                    style = MaterialTheme.typography.bodyLarge,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (statusLabel != null) {
                Text(
                    statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.status == com.yeferess.notasvoz.interpretation.model.InterpretationStatus.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                when (item.audio) {
                    AudioAvailability.Available -> TextButton(onClick = if (item.playing) onPause else onPlay) {
                        Text(if (item.playing) "⏸ " + stringResource(Res.string.pause) else "▶ " + stringResource(Res.string.listen_original))
                    }
                    AudioAvailability.Unavailable -> Text(
                        stringResource(Res.string.audio_unavailable),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    AudioAvailability.None -> Unit
                }
                Spacer(Modifier.weight(1f))
                if (onInterpret != null) TextButton(onClick = onInterpret) { Text(interpretLabel) }
                TextButton(onClick = onEdit) { Text(stringResource(Res.string.edit)) }
                TextButton(onClick = onDiscard) { Text(stringResource(Res.string.discard)) }
            }
        }
    }
}
