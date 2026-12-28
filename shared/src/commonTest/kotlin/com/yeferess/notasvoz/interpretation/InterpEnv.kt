package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.catalog.CatalogRepository
import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.createTestDriver
import com.yeferess.notasvoz.fakes.FailingDriver
import com.yeferess.notasvoz.fakes.FakeClock
import com.yeferess.notasvoz.fakes.FakeNotifier
import com.yeferess.notasvoz.fakes.FakeScheduler
import com.yeferess.notasvoz.fakes.FakeTransport
import com.yeferess.notasvoz.platform.TransportResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.TimeZone

/** Cola, runner y coordinador con dobles de prueba. */
class InterpEnv(test: TestScope, configured: Boolean = true) {
    val dispatcher = UnconfinedTestDispatcher(test.testScheduler)
    val scope = CoroutineScope(test.backgroundScope.coroutineContext + dispatcher)
    val driver = FailingDriver(createTestDriver())
    val db = createTestDatabase(driver)
    val clock = FakeClock()
    val captures = CaptureRepository(db)
    val queue = InterpretationQueue(db)
    val operations = OperationRepository(db)
    val catalog = CatalogRepository(db)
    val transport = FakeTransport()
    val scheduler = FakeScheduler()
    val notifier = FakeNotifier()
    val logs = mutableListOf<String>()
    val config = if (configured) InterpretationConfig("https://proxy.example/v1/interpretar", "token-secreto-123") else InterpretationConfig.NONE
    val planner = NotificationPlanner(operations, notifier, clock)
    val runner = InterpretationRunner(
        captures, queue, operations, catalog, transport, scheduler, config, clock,
        zone = { TimeZone.of("America/Bogota") }, io = dispatcher, log = { logs += it },
        afterSave = { planner.onSaved(it) },
    )
    val coordinator = InterpretationCoordinator(captures, queue, operations, runner, config, clock, scope, dispatcher)

    fun note(text: String?, source: CaptureSource = CaptureSource.KEYBOARD, legacy: Boolean = false): Long =
        captures.insert(source, CaptureStatus.PENDING, text, createdAt = clock.now(), legacy = legacy)

    companion object {
        fun op(
            tipo: String = "gasto", monto: Long? = 20000, cuenta: String? = "Nequi", categoria: String? = "Comida",
            confianza: Double = 0.95, faltantes: List<String> = emptyList(), destino: String? = null,
        ): String {
            fun q(s: String?) = s?.let { "\"$it\"" } ?: "null"
            return """{"tipo":"$tipo","monto":${monto ?: "null"},"cuenta":${q(cuenta)},"cuenta_destino":${q(destino)},
                |"categoria":${q(categoria)},"categoria_nueva":false,"descripcion":"almuerzo","fecha":"2025-12-15","hora":null,
                |"recurrencia":null,"confianza":$confianza,"faltantes":[${faltantes.joinToString(",") { "\"$it\"" }}]}""".trimMargin()
        }

        fun ok(vararg ops: String = arrayOf(op()), incompleta: Boolean = false, version: Int = 1) = TransportResult.Http(
            200,
            """{"interpretacion":{"operaciones":[${ops.joinToString(",")}],"incompleta":$incompleta},
            |"meta":{"proveedor":"anthropic","modelo":"claude-haiku-5-5","version_contrato":$version,"tokens_entrada":10,"tokens_salida":5}}""".trimMargin(),
            null,
        )

        fun error(status: Int, codigo: String, retryAfter: Long? = null) = TransportResult.Http(
            status,
            """{"error":{"codigo":"$codigo","mensaje":"x","reintentable":true${retryAfter?.let { ",\"retry_after_s\":$it" } ?: ""}}}""",
            retryAfter,
        )
    }
}
