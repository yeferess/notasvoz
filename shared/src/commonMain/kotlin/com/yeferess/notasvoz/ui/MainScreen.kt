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
import com.yeferess.notasvoz.finance.model.Movement
import com.yeferess.notasvoz.finance.model.MovementSource
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.platform.PlayerState
import kotlinx.datetime.TimeZone
import notasvoz.shared.generated.resources.Res
import notasvoz.shared.generated.resources.language_button
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * Pantalla principal (feature 3, FR-016): Inicio · Bandeja · Por revisar · Movimientos, la tarjeta de operación como hoja sobre la barra de
 * captura, y la barra de captura siempre visible (Principio II).
 */
@Composable
fun MainScreen(
    capture: CaptureViewModel,
    main: MainViewModel,
    finance: FinanceViewModel,
    voiceAvailable: Boolean,
    onPlayFile: (String) -> Unit,
) {
    val cs by capture.state.collectAsStateWithLifecycle()
    val ms by main.state.collectAsStateWithLifecycle()
    val fs by finance.state.collectAsStateWithLifecycle()
    val openMovement: (Movement) -> Unit = { m ->
        if (m.source == MovementSource.NOTE) main.openCard(m.sourceId) else finance.onOpenManual(m.sourceId)
    }
    val zone = TimeZone.currentSystemDefault()
    val now = Clock.System.now()

    // La tarjeta de una interpretación espera a que termine la grabación o la escritura (FR-015).
    LaunchedEffect(cs.isCapturing, ms.queuedCardId) { main.onCapturingChanged(cs.isCapturing) }

    if (ms.settingsOpen) {
        FinanceSettingsScreen(fs, finance, main::onCloseSettings)
        fs.manual?.let { ManualMovementSheet(it, fs, finance) }
        return
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("NotasVoz", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = capture::onOpenLanguagePicker) { Text(stringResource(Res.string.language_button)) }
            TextButton(onClick = main::onOpenSettings) { Text("⚙ " + InterpretationTexts.SETTINGS) }
        }
        PrimaryTabRow(selectedTabIndex = ms.tab.ordinal) {
            Tab(ms.tab == MainTab.HOME, { main.onSelectTab(MainTab.HOME) }, text = { Text(InterpretationTexts.TAB_HOME) })
            Tab(ms.tab == MainTab.INBOX, { main.onSelectTab(MainTab.INBOX) },
                text = { Text(if (cs.inbox.isEmpty()) InterpretationTexts.TAB_INBOX else "${InterpretationTexts.TAB_INBOX} (${cs.inbox.size})") })
            Tab(ms.tab == MainTab.REVIEW, { main.onSelectTab(MainTab.REVIEW) },
                text = { Text(if (ms.reviewCount == 0) InterpretationTexts.TAB_REVIEW else "${InterpretationTexts.TAB_REVIEW} (${ms.reviewCount})") })
            Tab(ms.tab == MainTab.MOVEMENTS, { main.onSelectTab(MainTab.MOVEMENTS) },
                text = { Text(InterpretationTexts.TAB_MOVEMENTS) })
        }
        CaptureBanners(cs, capture)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (ms.tab) {
                MainTab.HOME -> DashboardTab(fs, finance, onSeeAll = { main.onSelectTab(MainTab.MOVEMENTS) },
                    onOpenSettings = main::onOpenSettings, onOpenMovement = openMovement)
                MainTab.INBOX -> InboxTab(cs, capture, now, zone)
                MainTab.REVIEW -> ReviewTab(ms, main::openCard, fs.currency)
                MainTab.MOVEMENTS -> MovementsTab(fs, ms, finance, main::openCard, main::onToggleNotes, openMovement)
            }
        }
        ms.card?.let { card ->
            val file = card.operation.captureAudio
            val p = cs.player
            // Solo cuentas activas, y categorías del tipo del movimiento (FR-010, D5).
            val kind = card.form.type.name.takeIf { card.form.type == OperationType.GASTO || card.form.type == OperationType.INGRESO }
            OperationCardSheet(
                card = card,
                accounts = ms.catalog.accounts.filterNot { it.archived }.map { it.name },
                categories = ms.catalog.categories.filter { !it.archived && (kind == null || it.kind == kind) }.map { it.name },
                canPlay = file != null,
                playing = file != null && p == PlayerState.Playing(file),
                onPlay = { file?.let(onPlayFile) },
                onPause = capture::onPause,
                vm = main,
            )
        }
        CaptureBottom(cs, capture, voiceAvailable)
    }
    fs.manual?.let { ManualMovementSheet(it, fs, finance) }
    if (fs.askCurrency) {
        // Instalación nueva: se elige la moneda antes de registrar (FR-018).
        CurrencyPickerDialog(fs.currency, onSelect = finance::onChooseCurrency, onDismiss = null)
    }
    if (ms.confirmDiscard) {
        ConfirmDiscardDialog(onConfirm = main::onConfirmDiscard, onDismiss = main::onCancelDiscard)
    }
    if (ms.confirmReinterpret != null) {
        ConfirmReinterpretDialog(onConfirm = main::onConfirmReinterpret, onDismiss = main::onCancelReinterpret)
    }
}
