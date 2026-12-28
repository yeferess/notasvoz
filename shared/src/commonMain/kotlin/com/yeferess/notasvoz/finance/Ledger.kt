package com.yeferess.notasvoz.finance

import com.yeferess.notasvoz.finance.model.AccountInfo
import com.yeferess.notasvoz.finance.model.Movement
import com.yeferess.notasvoz.finance.model.MovementKind
import kotlinx.datetime.LocalDate

/** Saldos y totales calculados desde los movimientos; nada se guarda (FR-005, contracts/money-rules.md). */
object Ledger {
    /** Efecto con signo de un movimiento sobre una cuenta. */
    fun effect(m: Movement, accountId: Long): Long {
        var e = 0L
        if (m.accountId == accountId) {
            e += when (m.kind) {
                MovementKind.GASTO -> -m.amount
                MovementKind.INGRESO -> m.amount
                MovementKind.TRANSFERENCIA -> -m.amount
                MovementKind.AJUSTE -> m.amount
            }
        }
        if (m.kind == MovementKind.TRANSFERENCIA && m.targetAccountId == accountId) e += m.amount
        return e
    }

    fun balance(account: AccountInfo, movements: List<Movement>, upTo: LocalDate): Long =
        account.initialBalance + movements.filter { it.date <= upTo }.sumOf { effect(it, account.id) }

    /** Saldo total: no archivadas + archivadas con saldo ≠ 0 (FR-014). */
    fun total(accounts: List<AccountInfo>, movements: List<Movement>, upTo: LocalDate): Long =
        accounts.sumOf { balance(it, movements, upTo) }

    fun expenses(movements: List<Movement>, period: Period, accountId: Long? = null): Long =
        movements.filter { it.kind == MovementKind.GASTO && it.date in period && (accountId == null || it.accountId == accountId) }
            .sumOf { it.amount }

    fun income(movements: List<Movement>, period: Period, accountId: Long? = null): Long =
        movements.filter { it.kind == MovementKind.INGRESO && it.date in period && (accountId == null || it.accountId == accountId) }
            .sumOf { it.amount }

    /** "Saldo de hoy" → saldo inicial (FR-007). */
    fun initialFromToday(accountId: Long, today: Long, movements: List<Movement>, upTo: LocalDate): Long =
        today - movements.filter { it.date <= upTo }.sumOf { effect(it, accountId) }
}
