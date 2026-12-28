package com.yeferess.notasvoz.ui

import com.yeferess.notasvoz.catalog.CatalogError
import com.yeferess.notasvoz.finance.model.BudgetColor
import com.yeferess.notasvoz.finance.model.MovementKind

/** Textos en español de finanzas (feature 3, contracts/ui-finanzas.md). */
object FinanceTexts {
    const val MONTH = "Mes"
    const val YEAR = "Año"
    const val TOTAL = "Saldo total"
    const val INCOME = "Ingresos"
    const val EXPENSES = "Gastos"
    const val BUDGET = "Presupuesto del periodo"
    const val SPENDING_BY_CATEGORY = "Gastos por categoría"
    const val UNCATEGORIZED = "Sin categoría"
    const val CHART_MONTH = "Gastos por día"
    const val CHART_YEAR = "Gastos por mes"
    const val RECENT = "Últimos movimientos"
    const val SEE_ALL = "Ver todos"
    const val EMPTY_PERIOD = "Sin movimientos en este periodo"
    const val SET_INITIAL = "Pon el saldo inicial de tus cuentas"
    const val SET = "Ponerlo"
    const val DISMISS = "Cerrar"
    const val ALL = "Todas"
    const val ADJUST = "Ajustar saldo"
    const val TRANSFER = "Transferencia"
    const val AMOUNT = "Monto"
    const val REAL_BALANCE = "Saldo real"
    const val DIFFERENCE = "Diferencia guardada"
    const val FROM = "De"
    const val TO = "A"
    const val ACCOUNT = "Cuenta"
    const val DATE = "Fecha (AAAA-MM-DD)"
    const val DESCRIPTION = "Descripción (opcional)"
    const val DELETE = "Borrar"
    const val DELETE_MANUAL = "¿Borrar este movimiento? No se puede deshacer"
    const val BAD_DATE = "Escribe la fecha como AAAA-MM-DD"
    const val BAD_AMOUNT = "Monto no válido"
    const val PICK_ACCOUNT = "Elige una cuenta"
    const val SAME_ACCOUNT = "Elige dos cuentas distintas"
    const val ALREADY_MATCHES = "El saldo ya coincide"
    const val DESCRIPTION_TOO_LONG = "Máximo 200 caracteres"
    const val BUDGETS = "Presupuestos"
    const val GLOBAL_BUDGET = "Tope global del mes"
    const val BUDGET_HINT = "Desde este mes en adelante. Vacío = sin tope."
    const val CURRENCY = "Moneda"
    const val CURRENCY_LOCKED = "La moneda es fija"
    const val CHOOSE_CURRENCY = "Elige tu moneda"
    const val CURRENCY_HINT = "Se usa para todos los montos y no se puede cambiar después de registrar movimientos."
    const val CHANGE = "Cambiar"
    const val TODAY_BALANCE = "Saldo de hoy"
    const val INITIAL_BALANCE = "Saldo inicial"
    const val ARCHIVE = "Archivar"
    const val UNARCHIVE = "Desarchivar"
    const val ARCHIVED = "archivada"
    const val KIND_EXPENSE = "Gasto"
    const val KIND_INCOME = "Ingreso"
    const val COLOR = "Color"
    const val NAME = "Nombre"
    const val REASSIGN = "Esta categoría tiene operaciones. ¿A qué categoría las paso?"
    const val OK = "Aceptar"

    fun kind(k: MovementKind) = when (k) {
        MovementKind.GASTO -> "Gasto"
        MovementKind.INGRESO -> "Ingreso"
        MovementKind.TRANSFERENCIA -> "Transferencia"
        MovementKind.AJUSTE -> "Ajuste"
    }

    fun budget(c: BudgetColor) = when (c) {
        BudgetColor.VERDE -> "En orden"
        BudgetColor.AMARILLO -> "Atención"
        BudgetColor.ROJO -> "Casi al tope"
        BudgetColor.EXCEDIDO -> "Excedido"
    }

    fun spentOf(spent: String, limit: String) = "$spent de $limit"

    fun excess(amount: String) = "excedido por $amount"

    fun catalogError(e: CatalogError) = when (e) {
        CatalogError.DUPLICATE -> InterpretationTexts.EXISTS
        CatalogError.TOO_LONG -> InterpretationTexts.TOO_LONG
        CatalogError.EMPTY -> InterpretationTexts.EMPTY_NAME
        CatalogError.LIMIT_REACHED -> InterpretationTexts.LIMIT
        CatalogError.NOT_FOUND -> "Ya no existe"
        CatalogError.HAS_MOVEMENTS -> "Tiene movimientos: puedes archivarla"
        CatalogError.NEEDS_REASSIGN -> REASSIGN
    }
}
