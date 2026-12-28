package com.yeferess.notasvoz.ui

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yeferess.notasvoz.interpretation.model.InterpretationStatus
import kotlinx.datetime.TimeZone
import kotlin.time.Instant
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.download
import notasvoz.shared.generated.resources.undo
import notasvoz.shared.generated.resources.discarded
import notasvoz.shared.generated.resources.hold_to_record
import notasvoz.shared.generated.resources.inbox_empty
import notasvoz.shared.generated.resources.mic_permission_needed
import notasvoz.shared.generated.resources.mic_unavailable
import notasvoz.shared.generated.resources.speech_model_missing
import notasvoz.shared.generated.resources.storage_full
import org.jetbrains.compose.resources.stringResource

/** Avisos de captura (micrófono, idioma, disco) arriba del contenido. */
@Composable
fun CaptureBanners(state: CaptureUiState, viewModel: CaptureViewModel) {
    state.banner?.let { banner ->
        BannerRow(
            text = stringResource(
                when (banner) {
                    Banner.MicPermissionNeeded -> Res.string.mic_permission_needed
                    Banner.SpeechModelMissing -> Res.string.speech_model_missing
                    Banner.MicUnavailable -> Res.string.mic_unavailable
                    Banner.StorageFull -> Res.string.storage_full
                    Banner.HoldToRecord -> Res.string.hold_to_record
                },
            ),
            action = if (banner == Banner.SpeechModelMissing) stringResource(Res.string.download) else null,
            onAction = viewModel::onDownloadSpeechModel,
            onDismiss = viewModel::onDismissBanner,
        )
    }
}

/** Pestaña Bandeja: notas sin interpretar con su estado (FR-016, FR-024). */
@Composable
fun InboxTab(state: CaptureUiState, viewModel: CaptureViewModel, now: Instant, zone: TimeZone) {
    Column(Modifier.fillMaxSize()) {
        if (!state.interpretationConfigured) {
            Text(
                InterpretationTexts.NOT_CONFIGURED,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (state.failedCount >= 2) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = viewModel::onRetryAllFailed) { Text("${InterpretationTexts.RETRY_ALL} (${state.failedCount})") }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.inbox.isEmpty()) {
                Text(
                    stringResource(Res.string.inbox_empty),
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.inbox, key = { it.id }) { item ->
                        val canInterpret = state.interpretationConfigured && item.text != null &&
                            (item.status == InterpretationStatus.NotInterpreted || item.status == InterpretationStatus.Failed)
                        InboxItemCard(
                            item = item,
                            onPlay = { viewModel.onPlay(item.id) },
                            onPause = viewModel::onPause,
                            onEdit = { viewModel.onEdit(item.id) },
                            onDiscard = { viewModel.onDiscard(item.id) },
                            statusLabel = if (item.text == null && item.status == InterpretationStatus.NoTranscript) null
                            else InterpretationTexts.status(item.status, now, zone),
                            onInterpret = if (canInterpret) ({ viewModel.onInterpret(item.id) }) else null,
                            interpretLabel = if (item.status == InterpretationStatus.Failed) InterpretationTexts.REINTERPRET
                            else InterpretationTexts.INTERPRET,
                        )
                    }
                }
            }
        }
    }
}

/** "Deshacer" del descarte, la barra de captura y los diálogos de la feature 1. */
@Composable
fun CaptureBottom(state: CaptureUiState, viewModel: CaptureViewModel, voiceAvailable: Boolean) {
    if (state.undo != null) {
        BannerRow(
            text = stringResource(Res.string.discarded),
            action = stringResource(Res.string.undo),
            onAction = viewModel::onUndo,
            onDismiss = null,
        )
    }
    HorizontalDivider()
    CaptureBar(
        state = state,
        voiceAvailable = voiceAvailable,
        onDraftChange = viewModel::onDraftChange,
        onSave = viewModel::onSaveDraft,
        onRecordPress = viewModel::onRecordPress,
        onRecordDrag = viewModel::onRecordDrag,
        onRecordRelease = viewModel::onRecordRelease,
    )
    state.editing?.let { editing ->
        EditNoteDialog(editing, onConfirm = viewModel::onConfirmEdit, onDismiss = viewModel::onCancelEdit)
    }
    state.languagePicker?.let { picker ->
        LanguagePickerDialog(picker, onSelect = viewModel::onSelectLanguage, onDismiss = viewModel::onCloseLanguagePicker)
    }
}
