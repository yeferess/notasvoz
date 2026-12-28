package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.finance.model.BudgetColor
import kotlin.test.Test
import kotlin.test.assertEquals

/** T034: colores en los bordes con aritmética entera (FR-013, contracts/money-rules.md §Casos). */
class BudgetRulesTest {
    private val t = 100_000L

    @Test fun edgesOfTheContract() {
        assertEquals(BudgetColor.VERDE, BudgetRules.color(69_999, t))
        assertEquals(BudgetColor.AMARILLO, BudgetRules.color(70_000, t))
        assertEquals(BudgetColor.AMARILLO, BudgetRules.color(90_000, t))
        assertEquals(BudgetColor.ROJO, BudgetRules.color(90_001, t))
        assertEquals(BudgetColor.ROJO, BudgetRules.color(100_000, t))
        assertEquals(BudgetColor.EXCEDIDO, BudgetRules.color(100_001, t))
        assertEquals(BudgetColor.VERDE, BudgetRules.color(0, t))
    }

    @Test fun excessAndPercent() {
        assertEquals(1_000, BudgetRules.excess(101_000, t))
        assertEquals(0, BudgetRules.excess(50_000, t))
        assertEquals(101, BudgetRules.percent(101_000, t))
    }

    @Test fun oddLimitsUseExactIntegers() {
        // 70 % de 3 = 2,1: 2 es verde y 3 (100 %) es rojo; nunca hay redondeo con decimales.
        assertEquals(BudgetColor.VERDE, BudgetRules.color(2, 3))
        assertEquals(BudgetColor.ROJO, BudgetRules.color(3, 3))
        // Montos grandes no se desbordan.
        assertEquals(BudgetColor.AMARILLO, BudgetRules.color(700_000_000_000, 999_999_999_999))
    }
}
