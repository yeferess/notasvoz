package com.yeferess.notasvoz.interpretation.contract

import com.yeferess.notasvoz.interpretation.model.OperationType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** T014: la app solo guarda respuestas que cumplen el contrato (Principio V, research R5). */
class ContractValidatorTest {
    private val accounts = listOf("Nequi", "Bancolombia", "Efectivo")
    private val categories = listOf("Comida", "Transporte")

    private fun op(
        tipo: String = "gasto",
        monto: String = "20000",
        cuenta: String = "\"Nequi\"",
        destino: String = "null",
        categoria: String = "\"Comida\"",
        nueva: Boolean = false,
        fecha: String = "\"2026-12-16\"",
        hora: String = "null",
        confianza: String = "0.95",
        faltantes: String = "[]",
    ) = """{"tipo":"$tipo","monto":$monto,"cuenta":$cuenta,"cuenta_destino":$destino,"categoria":$categoria,
        |"categoria_nueva":$nueva,"descripcion":"almuerzo","fecha":$fecha,"hora":$hora,"recurrencia":null,
        |"confianza":$confianza,"faltantes":$faltantes}""".trimMargin()

    private fun body(vararg ops: String, version: Int = 1, incompleta: Boolean = false) =
        """{"interpretacion":{"operaciones":[${ops.joinToString(",")}],"incompleta":$incompleta},
        |"meta":{"proveedor":"anthropic","modelo":"claude-haiku-5-5","version_contrato":$version,"tokens_entrada":1,"tokens_salida":1}}""".trimMargin()

    private fun v(b: String) = ContractValidator.validate(b, accounts, categories)

    @Test fun acceptsValidResponse() {
        val r = assertNotNull(v(body(op())))
        assertEquals(1, r.operations.size)
        val o = r.operations.single()
        assertEquals(OperationType.GASTO, o.type)
        assertEquals(20000L, o.amount)
        assertEquals("Nequi", o.account)
        assertEquals("anthropic", r.provider)
    }

    @Test fun oneToFiveOperations() {
        assertNull(v(body()))
        assertNotNull(v(body(*Array(5) { op() })))
        assertNull(v(body(*Array(6) { op() })))
    }

    @Test fun typeMustExist() {
        assertNull(v(body(op(tipo = "prestamo"))))
        listOf("ingreso", "recordatorio", "nota").forEach { assertNotNull(v(body(op(tipo = it))), it) }
    }

    @Test fun amountIsPositiveIntegerOrNull() {
        assertNull(v(body(op(monto = "0"))))
        assertNull(v(body(op(monto = "-5"))))
        assertNull(v(body(op(monto = "12.5"))))
        assertNotNull(v(body(op(monto = "null"))))
    }

    @Test fun accountsAndCategoriesFromListsIgnoringCase() {
        assertNotNull(v(body(op(cuenta = "\"NEQUI\"", categoria = "\"comida\""))))
        assertNull(v(body(op(cuenta = "\"Lulo\""))))
        assertNull(v(body(op(categoria = "\"Viajes\""))))
        assertNotNull(v(body(op(categoria = "\"Viajes\"", nueva = true))))
    }

    @Test fun targetAccountOnlyInTransfersAndDifferent() {
        assertNotNull(v(body(op(tipo = "transferencia", destino = "\"Efectivo\"", categoria = "null"))))
        assertNull(v(body(op(tipo = "gasto", destino = "\"Efectivo\""))))
        assertNull(v(body(op(tipo = "transferencia", destino = "\"nequi\"", categoria = "null"))))
        assertNull(v(body(op(tipo = "transferencia", destino = "\"Lulo\"", categoria = "null"))))
    }

    @Test fun dateMustBeReal() {
        assertNull(v(body(op(fecha = "\"2026-02-30\""))))
        assertNull(v(body(op(fecha = "\"16/12/2026\""))))
        assertNotNull(v(body(op(fecha = "null"))))
        assertNull(v(body(op(hora = "\"25:00\""))))
        assertNotNull(v(body(op(hora = "\"07:30\""))))
    }

    @Test fun confidenceBetweenZeroAndOne() {
        assertNull(v(body(op(confianza = "1.2"))))
        assertNull(v(body(op(confianza = "-0.1"))))
        assertNotNull(v(body(op(confianza = "0"))))
        assertNotNull(v(body(op(confianza = "1"))))
    }

    @Test fun missingNamesKnownFields() {
        assertNotNull(v(body(op(cuenta = "null", faltantes = "[\"cuenta\"]"))))
        assertNull(v(body(op(faltantes = "[\"color\"]"))))
    }

    @Test fun otherContractVersionRejected() {
        assertNull(v(body(op(), version = 2)))
    }

    @Test fun malformedJsonRejected() {
        assertNull(v("no es json"))
        assertNull(v("""{"error":{"codigo":"limite_alcanzado"}}"""))
    }

    @Test fun unknownFieldsTolerated() {
        val b = body(op()).replace("\"incompleta\":false", "\"incompleta\":true,\"nuevo\":1")
        assertTrue(assertNotNull(v(b)).incomplete)
    }
}
