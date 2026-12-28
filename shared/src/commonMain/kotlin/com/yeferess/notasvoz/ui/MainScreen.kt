package com.yeferess.notasvoz.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yeferess.notasvoz.platform.PlayerState
import kotlinx.datetime.TimeZone
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.language_button
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * Pantalla principal (FR-024): tres pestañas, la tarjeta de operación como hoja sobre la barra de
 * captura, y la barra de captura siempre visible (Principio II).
 */
@Composable
fun MainScreen(capture: CaptureViewModel, main: MainViewModel, voiceAvailable: Boolean, onPlayFile: (String) -> Unit) {
    val cs by capture.state.collectAsStateWithLifecycle()
    val ms by main.state.collectAsStateWithLifecycle()
    val zone = TimeZone.currentSystemDefault()
    val now = Clock.System.now()

    // La tarjeta de una interpretación espera a que termine la grabación o la escritura (FR-015).
    LaunchedEffect(cs.isCapturing, ms.queuedCardId) { main.onCapturingChanged(cs.isCapturing) }

    if (ms.settingsOpen) {
        CatalogSettingsScreen(ms.catalog, main)
        return
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("NotasVoz", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = capture::onOpenLanguagePicker) { Text(stringResource(Res.string.language_button)) }
            TextButton(onClick = main::onOpenSettings) { Text("⚙ " + InterpretationTexts.SETTINGS) }
        }
        PrimaryTabRow(selectedTabIndex = ms.tab.ordinal) {
            Tab(ms.tab == MainTab.INBOX, { main.onSelectTab(MainTab.INBOX) },
                text = { Text(if (cs.inbox.isEmpty()) InterpretationTexts.TAB_INBOX else "${InterpretationTexts.TAB_INBOX} (${cs.inbox.size})") })
            Tab(ms.tab == MainTab.REVIEW, { main.onSelectTab(MainTab.REVIEW) },
                text = { Text(if (ms.reviewCount == 0) InterpretationTexts.TAB_REVIEW else "${InterpretationTexts.TAB_REVIEW} (${ms.reviewCount})") })
            Tab(ms.tab == MainTab.REGISTERED, { main.onSelectTab(MainTab.REGISTERED) },
                text = { Text(InterpretationTexts.TAB_REGISTERED) })
        }
        CaptureBanners(cs, capture)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (ms.tab) {
                MainTab.INBOX -> InboxTab(cs, capture, now, zone)
                MainTab.REVIEW -> ReviewTab(ms, main::openCard)
                MainTab.REGISTERED -> RegisteredTab(ms, main::openCard, main::onToggleNotes)
            }
        }
        ms.card?.let { card ->
            val file = card.operation.captureAudio
            val p = cs.player
            OperationCardSheet(
                card = card,
                accounts = ms.catalog.accounts.map { it.name },
                categories = ms.catalog.categories.map { it.name },
                canPlay = file != null,
                playing = file != null && p == PlayerState.Playing(file),
                onPlay = { file?.let(onPlayFile) },
                onPause = capture::onPause,
                vm = main,
            )
        }
        CaptureBottom(cs, capture, voiceAvailable)
    }
    if (ms.confirmDiscard) {
        ConfirmDiscardDialog(onConfirm = main::onConfirmDiscard, onDismiss = main::onCancelDiscard)
    }
    if (ms.confirmReinterpret != null) {
        ConfirmReinterpretDialog(onConfirm = main::onConfirmReinterpret, onDismiss = main::onCancelReinterpret)
    }
}
