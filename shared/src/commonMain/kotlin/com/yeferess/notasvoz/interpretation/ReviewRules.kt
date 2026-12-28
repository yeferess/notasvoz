package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ReviewState

/** Autoguardado o revisión de cada operación (FR-008, SC-005; feature 3: FR-023). */
object ReviewRules {
    const val AUTO_SAVE_CONFIDENCE = 0.85

    private val MONEY = setOf(OperationType.GASTO, OperationType.INGRESO, OperationType.TRANSFERENCIA)

    /**
     * [accounts] son las cuentas activas; con ellas, una operación de dinero que no puede ser
     * movimiento nunca se autoguarda (FR-023). Nulo = no se comprueba (pruebas de la 2b).
     */
    fun initialState(op: OperationDraft, incomplete: Boolean, accounts: List<String>? = null): ReviewState =
        if (!incomplete && op.confidence >= AUTO_SAVE_CONFIDENCE && op.missing.isEmpty() &&
            (accounts == null || moneyIssue(op, accounts) == null)
        ) {
            ReviewState.AUTO_UNREVIEWED
        } else {
            ReviewState.PENDING_REVIEW
        }

    /** Campo (nombre del contrato) que impide que la operación sea movimiento, o nulo (research R1.1). */
    fun moneyIssue(op: OperationDraft, accounts: List<String>): String? {
        if (op.type !in MONEY) return null
        val active = accounts.map { it.lowercase() }.toSet()
        if (op.amount == null || op.amount <= 0) return "monto"
        if (op.account == null || op.account.lowercase() !in active) return "cuenta"
        if (op.type == OperationType.TRANSFERENCIA) {
            val t = op.targetAccount
            if (t == null || t.lowercase() !in active || t.equals(op.account, ignoreCase = true)) return "cuenta_destino"
        }
        return null
    }
}
