package com.yeferess.notasvoz.interpretation.contract

import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.OperationFields
import com.yeferess.notasvoz.interpretation.model.OperationType
import com.yeferess.notasvoz.interpretation.model.ValidInterpretation
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * Revisa en la app la respuesta del servicio antes de guardar nada (Principio V, research R5).
 * Devuelve `null` si no cumple: la nota no se guarda y el intento cuenta como
 * `interpretacion_invalida`.
 */
object ContractValidator {
    const val SUPPORTED_VERSION = 1
    const val MAX_OPERATIONS = 5

    fun validate(body: String, accounts: List<String>, categories: List<String>): ValidInterpretation? {
        val dto = runCatching { ContractJson.decodeFromString(InterpretResponseDto.serializer(), body) }.getOrNull()
            ?: return null
        return validate(dto, accounts, categories)
    }

    fun validate(dto: InterpretResponseDto, accounts: List<String>, categories: List<String>): ValidInterpretation? {
        if (dto.meta.versionContrato != SUPPORTED_VERSION) return null
        val ops = dto.interpretacion.operaciones
        if (ops.isEmpty() || ops.size > MAX_OPERATIONS) return null
        val accountSet = accounts.map { it.lowercase() }.toSet()
        val categorySet = categories.map { it.lowercase() }.toSet()
        val drafts = ops.map { toDraft(it, accountSet, categorySet) ?: return null }
        return ValidInterpretation(
            operations = drafts,
            incomplete = dto.interpretacion.incompleta,
            provider = dto.meta.proveedor,
            model = dto.meta.modelo,
            contractVersion = dto.meta.versionContrato,
        )
    }

    private fun toDraft(op: OperationDto, accounts: Set<String>, categories: Set<String>): OperationDraft? {
        val type = OperationType.entries.firstOrNull { it.name.equals(op.tipo, ignoreCase = true) } ?: return null
        if (op.monto != null && op.monto <= 0) return null
        if (op.cuenta != null && op.cuenta.lowercase() !in accounts) return null
        if (op.cuentaDestino != null) {
            if (type != OperationType.TRANSFERENCIA) return null
            if (op.cuentaDestino.lowercase() !in accounts) return null
            if (op.cuenta != null && op.cuenta.equals(op.cuentaDestino, ignoreCase = true)) return null
        }
        if (op.categoria != null) {
            if (op.categoria.isBlank() || op.categoria.length > NAME_MAX) return null
            if (!op.categoriaNueva && op.categoria.lowercase() !in categories) return null
        }
        if (op.fecha != null && !isRealDate(op.fecha)) return null
        if (op.hora != null && !isTime(op.hora)) return null
        if (op.confianza.isNaN() || op.confianza < 0.0 || op.confianza > 1.0) return null
        if (op.faltantes.any { it !in OperationFields.KNOWN }) return null
        return OperationDraft(
            type = type,
            amount = op.monto,
            account = op.cuenta,
            targetAccount = op.cuentaDestino,
            category = op.categoria,
            categoryIsNew = op.categoria != null && op.categoriaNueva,
            description = op.descripcion,
            date = op.fecha,
            time = op.hora,
            recurrence = op.recurrencia,
            confidence = op.confianza,
            missing = op.faltantes.distinct(),
        )
    }

    private const val NAME_MAX = 40
    private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    private val TIME = Regex("""\d{2}:\d{2}""")

    fun isRealDate(s: String): Boolean = DATE.matches(s) && runCatching { LocalDate.parse(s) }.isSuccess

    fun isTime(s: String): Boolean = TIME.matches(s) && runCatching { LocalTime.parse(s) }.isSuccess
}
