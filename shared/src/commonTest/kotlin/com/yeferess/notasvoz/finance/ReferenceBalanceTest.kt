package com.yeferess.notasvoz.finance

import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * T015 / SC-001: 200 movimientos de los cuatro tipos en 3 meses, con semilla fija, comparados con un
 * cálculo independiente hecho aquí mismo (sin `Ledger`).
 */
class ReferenceBalanceTest {
    @Test fun balancesMatchIndependentCalculation() {
        val e = FinanceEnv()
        val names = listOf("Nequi", "Bancolombia", "Davivienda", "Daviplata", "Efectivo")
        val expected = names.associateWith { 0L }.toMutableMap()
        val expectedExpenses = mutableMapOf<Int, Long>()
        val expectedIncome = mutableMapOf<Int, Long>()
        val rnd = Random(20261228)
        names.forEach {
            val initial = rnd.nextLong(0, 1_000_000)
            e.finance.setInitialBalance(e.acc(it), initial)
            expected[it] = initial
        }
        repeat(200) { i ->
            val month = 10 + i % 3
            val date = LocalDate(2025, month, 1 + rnd.nextInt(28))
            val amount = rnd.nextLong(1, 500_000)
            val a = names[rnd.nextInt(names.size)]
            when (i % 4) {
                0 -> {
                    e.op("GASTO", amount, a, date = date.toString())
                    expected[a] = expected.getValue(a) - amount
                    expectedExpenses[month] = (expectedExpenses[month] ?: 0) + amount
                }
                1 -> {
                    e.op("INGRESO", amount, a, date = date.toString(), category = "Salario")
                    expected[a] = expected.getValue(a) + amount
                    expectedIncome[month] = (expectedIncome[month] ?: 0) + amount
                }
                2 -> {
                    val b = names.filter { it != a }[rnd.nextInt(names.size - 1)]
                    if (rnd.nextBoolean()) e.op("TRANSFERENCIA", amount, a, date = date.toString(), target = b, category = null)
                    else e.finance.transfer(amount, e.acc(a), e.acc(b), date, null, e.now)
                    expected[a] = expected.getValue(a) - amount
                    expected[b] = expected.getValue(b) + amount
                }
                else -> {
                    val signed = if (rnd.nextBoolean()) amount else -amount
                    e.db.financeQueries.insertManual("AJUSTE", signed, e.acc(a), null, date.toString(), null, 0)
                    expected[a] = expected.getValue(a) + signed
                }
            }
        }
        val end = LocalDate(2025, 12, 31)
        names.forEach { assertEquals(expected.getValue(it), e.balance(it, end), it) }
        assertEquals(expected.values.sum(), e.total(end))
        val m = e.finance.movementsUpTo(end)
        (10..12).forEach { month ->
            assertEquals(expectedExpenses[month] ?: 0, Ledger.expenses(m, Period.Month(2025, month)))
            assertEquals(expectedIncome[month] ?: 0, Ledger.income(m, Period.Month(2025, month)))
        }
    }
}
