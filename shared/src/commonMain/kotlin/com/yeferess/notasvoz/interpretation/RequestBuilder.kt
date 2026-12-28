package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.contract.ContractJson
import com.yeferess.notasvoz.interpretation.contract.InterpretRequestDto
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Arma la petición (research R6): solo el texto, la hora del teléfono con su desfase, la zona y
 * las listas. El audio nunca se envía (FR-006).
 */
object RequestBuilder {
    fun build(text: String, now: Instant, zone: TimeZone, accounts: List<String>, categories: List<String>): String =
        ContractJson.encodeToString(
            InterpretRequestDto.serializer(),
            InterpretRequestDto(
                transcripcion = text.trim(),
                ahora = isoWithOffset(now, zone),
                zonaHoraria = zone.id,
                cuentas = accounts,
                categorias = categories,
            ),
        )

    fun isoWithOffset(now: Instant, zone: TimeZone): String {
        val t = now.toLocalDateTime(zone)
        val date = t.date.toString()
        return "${date}T${t.hour.pad()}:${t.minute.pad()}:${t.second.pad()}${zone.offsetAt(now)}"
            .replace("Z", "+00:00")
    }

    private fun Int.pad() = toString().padStart(2, '0')
}
