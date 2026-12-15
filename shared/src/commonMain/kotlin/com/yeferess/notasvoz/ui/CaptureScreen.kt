package com.yeferess.notasvoz.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.download
import notasvoz.shared.generated.resources.undo
import notasvoz.shared.generated.resources.discarded
import notasvoz.shared.generated.resources.hold_to_record
import notasvoz.shared.generated.resources.inbox_empty
import notasvoz.shared.generated.resources.inbox_title
import notasvoz.shared.generated.resources.inbox_title_count
import notasvoz.shared.generated.resources.language_button
import notasvoz.shared.generated.resources.mic_permission_needed
import notasvoz.shared.generated.resources.mic_unavailable
import notasvoz.shared.generated.resources.speech_model_missing
import notasvoz.shared.generated.resources.storage_full
import org.jetbrains.compose.resources.stringResource

@Composable
fun CaptureScreen(viewModel: CaptureViewModel, voiceAvailable: Boolean) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (state.inbox.isEmpty()) stringResource(Res.string.inbox_title)
                else stringResource(Res.string.inbox_title_count, state.inbox.size),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::onOpenLanguagePicker) { Text(stringResource(Res.string.language_button)) }
        }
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
                        InboxItemCard(
                            item = item,
                            onPlay = { viewModel.onPlay(item.id) },
                            onPause = viewModel::onPause,
                            onEdit = { viewModel.onEdit(item.id) },
                            onDiscard = { viewModel.onDiscard(item.id) },
                        )
                    }
                }
            }
        }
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
    }
    state.editing?.let { editing ->
        EditNoteDialog(editing, onConfirm = viewModel::onConfirmEdit, onDismiss = viewModel::onCancelEdit)
    }
    state.languagePicker?.let { picker ->
        LanguagePickerDialog(picker, onSelect = viewModel::onSelectLanguage, onDismiss = viewModel::onCloseLanguagePicker)
    }
}
