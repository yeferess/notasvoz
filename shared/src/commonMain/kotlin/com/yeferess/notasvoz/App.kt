package com.yeferess.notasvoz

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yeferess.notasvoz.ui.CaptureScreen

@Composable
fun App(container: AppContainer) {
    MaterialTheme {
        val vm = viewModel { container.createViewModel() }
        // Primer plano → mantenimiento (research R9); segundo plano → guardar la grabación (FR-008).
        LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppForeground() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onAppBackground() }
        CaptureScreen(vm, voiceAvailable = container.recorder.isAvailable)
    }
}
