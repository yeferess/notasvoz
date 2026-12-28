package com.yeferess.notasvoz.interpretation.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Contrato v1 de `POST /v1/interpretar` (specs/002-ia-contrato-proxy/contracts/api-interpretar.md,
 * research R5). Los nombres JSON son los del contrato, en español.
 */
@Serializable
data class InterpretRequestDto(
    val transcripcion: String,
    val ahora: String,
    @SerialName("zona_horaria") val zonaHoraria: String,
    val cuentas: List<String>,
    val categorias: List<String>,
)

@Serializable
data class InterpretResponseDto(
    val interpretacion: InterpretationDto,
    val meta: MetaDto,
)

@Serializable
data class InterpretationDto(
    val operaciones: List<OperationDto>,
    val incompleta: Boolean,
)

@Serializable
data class OperationDto(
    val tipo: String,
    val monto: Long? = null,
    val cuenta: String? = null,
    @SerialName("cuenta_destino") val cuentaDestino: String? = null,
    val categoria: String? = null,
    @SerialName("categoria_nueva") val categoriaNueva: Boolean = false,
    val descripcion: String? = null,
    val fecha: String? = null,
    val hora: String? = null,
    val recurrencia: String? = null,
    val confianza: Double,
    val faltantes: List<String> = emptyList(),
)

@Serializable
data class MetaDto(
    val proveedor: String,
    val modelo: String,
    @SerialName("version_contrato") val versionContrato: Int,
)

@Serializable
data class ErrorEnvelopeDto(val error: ErrorDto)

@Serializable
data class ErrorDto(
    val codigo: String,
    val reintentable: Boolean = false,
    @SerialName("retry_after_s") val retryAfterS: Long? = null,
)

/** Tolera campos nuevos del servicio (research R5). */
val ContractJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
