package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ValidInterpretation
import com.yeferess.notasvoz.settings.SettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** T053: moneda al primer uso, COP en instalaciones con notas, fija con movimientos (FR-018). */
class CurrencySettingTest {
    @Test fun freshInstallHasNoCurrency() {
        val s = SettingsRepository(FinanceEnv().db)
        s.ensureDefaultCurrency(hasNotes = false)
        assertNull(s.currency())
    }

    @Test fun installWithNotesDefaultsToCop() {
        val s = SettingsRepository(FinanceEnv().db)
        s.ensureDefaultCurrency(hasNotes = true)
        assertEquals(Currency.COP, s.currency())
    }

    @Test fun lockedOnceThereAreMovements() {
        val e = FinanceEnv()
        val s = SettingsRepository(e.db)
        assertTrue(s.setCurrency(Currency.USD, e.finance.hasMovements()))
        e.op("GASTO", 1_100, "Nequi")
        assertTrue(e.finance.hasMovements())
        assertFalse(s.setCurrency(Currency.COP, e.finance.hasMovements()))
        assertEquals(Currency.USD, s.currency())
    }

    @Test fun aiUnitsAreStoredInMinorUnits() {
        val e = FinanceEnv()
        val c = e.captures.insert(com.yeferess.notasvoz.capture.model.CaptureSource.KEYBOARD,
            com.yeferess.notasvoz.capture.model.CaptureStatus.PROCESSED, "11 dólares", createdAt = e.now)
        val op = OperationDraft(OperationType.GASTO, 11, "Nequi", null, "Comida", false, null, "2025-12-10", null, null, 0.95, emptyList())
        e.operations.replaceInterpretation(c, ValidInterpretation(listOf(op), false, "p", "m", 1), e.now,
            unitFactor = Currency.USD.fromUnits(1))
        assertEquals(1_100, e.operations.forCapture(c).single().draft.amount)
    }
}
