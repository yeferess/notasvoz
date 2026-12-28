package com.yeferess.notasvoz.finance

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertTrue

/** Hallazgo del teléfono (2026-12-28): un movimiento autoguardado nuevo debe refrescar Inicio y Movimientos. */
@OptIn(ExperimentalCoroutinesApi::class)
class FinanceChangesTest {
    @Test fun autoSavedOperationEmitsChange() = runTest {
        val e = FinanceEnv()
        var count = 0
        e.finance.changes().onEach { count++ }.launchIn(kotlinx.coroutines.CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        val before = count
        e.op("GASTO", 80_000, "Nequi", state = "AUTO_UNREVIEWED")
        assertTrue(count > before, "changes() no emitió al guardar una operación autoguardada (antes=$before, después=$count)")
    }
}
