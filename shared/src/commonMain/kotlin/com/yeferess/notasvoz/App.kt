package com.yeferess.notasvoz

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yeferess.notasvoz.ui.MainScreen

@Composable
fun App(container: AppContainer) {
    MaterialTheme {
        val vm = viewModel(key = "capture") { container.createViewModel() }
        val main = viewModel(key = "main") { container.createMainViewModel() }
        val finance = viewModel(key = "finance") { container.createFinanceViewModel() }
        // Primer plano → mantenimiento (research R9); segundo plano → guardar la grabación (FR-008).
        LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppForeground() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onAppBackground() }

        // Editar o la agrupada desde una notificación (FR-013, FR-014).
        val openOp by container.openOperationRequest.collectAsState()
        val openRegistered by container.openRegisteredRequest.collectAsState()
        LaunchedEffect(openOp) {
            openOp?.let {
                main.openCard(it)
                container.openOperationRequest.value = null
            }
        }
        LaunchedEffect(openRegistered) {
            if (openRegistered) {
                main.onOpenRegistered()
                container.openRegisteredRequest.value = false
            }
        }
        MainScreen(vm, main, finance, voiceAvailable = container.recorder.isAvailable, onPlayFile = vm::onPlayFile)
    }
}
