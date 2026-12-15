package com.yeferess.notasvoz.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.hold_to_record
import notasvoz.shared.generated.resources.recording
import notasvoz.shared.generated.resources.release_to_cancel
import org.jetbrains.compose.resources.stringResource

/** Distancia hacia arriba a partir de la cual soltar cancela la grabación (FR-006). */
private val CancelDragDistance = 96.dp

/**
 * Botón de mantener presionado para grabar (FR-001). Al presionar llama a [onPress]; mientras el
 * dedo se mueve informa si está sobre la zona de cancelar; al levantar el dedo llama a [onRelease].
 */
@Composable
fun RecordButton(
    recording: RecordingUi,
    enabled: Boolean,
    onPress: () -> Unit,
    onDrag: (overCancel: Boolean) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cancelPx = with(LocalDensity.current) { CancelDragDistance.toPx() }
    val active = recording as? RecordingUi.Recording
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (active != null) {
            Text(
                text = if (active.overCancelZone) stringResource(Res.string.release_to_cancel)
                else "${stringResource(Res.string.recording)} ${formatElapsed(active.elapsedMs)}",
                color = if (active.overCancelZone) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = active.liveText.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (active != null) 88.dp else 72.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !enabled -> MaterialTheme.colorScheme.surfaceVariant
                        active?.overCancelZone == true -> MaterialTheme.colorScheme.errorContainer
                        active != null -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        onPress()
                        var over = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val nowOver = down.position.y - change.position.y > cancelPx
                            if (nowOver != over) {
                                over = nowOver
                                onDrag(over)
                            }
                        }
                        onRelease()
                    }
                },
        ) {
            Text("🎤", fontSize = 28.sp)
        }
        if (active == null) {
            Text(
                stringResource(Res.string.hold_to_record),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** Aviso no bloqueante en la parte superior. */
@Composable
fun BannerRow(text: String, action: String?, onAction: () -> Unit, onDismiss: (() -> Unit)?) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(12.dp),
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (action != null) {
                androidx.compose.material3.TextButton(onClick = onAction) { Text(action) }
            }
            if (onDismiss != null) androidx.compose.material3.TextButton(onClick = onDismiss) { Text("✕") }
        }
    }
}
