package com.yeferess.notasvoz.interpretation

/**
 * Dirección y token del servicio, metidos al compilar (research R10). Sin ellos la app funciona,
 * pero no interpreta: las notas se guardan como `legacy` y la Bandeja muestra "Interpretación no
 * configurada". `toString` nunca muestra el token.
 */
class InterpretationConfig(val proxyUrl: String, val appToken: String) {
    val isConfigured: Boolean get() = proxyUrl.startsWith("https://") && appToken.isNotBlank()

    override fun toString() = "InterpretationConfig(configured=$isConfigured)"

    companion object {
        val NONE = InterpretationConfig("", "")
    }
}
