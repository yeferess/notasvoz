package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.catalog.CatalogRepository
import com.yeferess.notasvoz.interpretation.contract.ContractValidator
import com.yeferess.notasvoz.interpretation.model.ValidInterpretation
import com.yeferess.notasvoz.platform.InterpretationScheduler
import com.yeferess.notasvoz.platform.InterpretationTransport
import com.yeferess.notasvoz.platform.TransportResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * Vacía la cola: envía cada nota cuyo turno llegó, de la más antigua a la más reciente, y guarda
 * la interpretación válida (research R1, R2). Un [Mutex] y el paso atómico a `RUNNING` evitan
 * enviar una nota dos veces (FR-027).
 *
 * [log] solo recibe códigos e identificadores: nunca la transcripción, montos ni el token (FR-020).
 */
class InterpretationRunner(
    private val captures: CaptureRepository,
    private val queue: InterpretationQueue,
    private val operations: OperationRepository,
    private val catalog: CatalogRepository,
    private val transport: InterpretationTransport,
    private val scheduler: InterpretationScheduler,
    private val config: InterpretationConfig,
    private val clock: Clock,
    private val zone: () -> TimeZone,
    private val io: CoroutineContext,
    private val log: (String) -> Unit = {},
    /** Se llama tras guardar cada interpretación, fuera de la transacción (notificaciones, US3). */
    private val afterSave: suspend (captureId: Long) -> Unit = {},
    /** Moneda vigente: los montos de la IA llegan en unidades enteras (feature 3, research R6). */
    private val currency: () -> com.yeferess.notasvoz.finance.Currency = { com.yeferess.notasvoz.finance.Currency.DEFAULT },
) {
    private val mutex = Mutex()
    private var recovered = false

    private val _interpreted = MutableSharedFlow<Long>(extraBufferCapacity = 16)

    /** Id de cada nota recién interpretada, para abrir su tarjeta con la app en pantalla (FR-015). */
    val interpreted: SharedFlow<Long> = _interpreted.asSharedFlow()

    /** Recupera los trabajos interrumpidos (FR-027). Idempotente por proceso. */
    suspend fun recover() = withContext(io) { mutex.withLock { recoverLocked() } }

    private fun recoverLocked() {
        if (recovered) return
        queue.recoverRunning()
        recovered = true
    }

    /** Procesa todo lo que ya tiene turno y programa la siguiente vuelta. */
    suspend fun drain() = withContext(io) {
        mutex.withLock {
            recoverLocked()
            if (!config.isConfigured) return@withLock
            while (true) {
                val job = queue.nextDue(clock.now()) ?: break
                if (!processOne(job)) break
            }
        }
        scheduleNext()
    }

    /** Programa la vuelta en segundo plano para el turno más cercano. */
    fun scheduleNext() {
        if (!config.isConfigured) return
        val next = queue.nextAttemptAt() ?: return
        scheduler.schedule(maxOf(next - clock.now(), Duration.ZERO))
    }

    /** `false` = detener la vuelta (sin red o límite del servicio). */
    private suspend fun processOne(job: InterpretationJob): Boolean {
        val id = job.captureId
        val capture = captures.get(id)
        val text = capture?.text?.trim()
        if (capture == null || capture.status !in SENDABLE || text.isNullOrEmpty()) {
            queue.delete(id)
            return true
        }
        if (!queue.claim(id, text)) return true

        val accounts = catalog.accounts()
        val categories = catalog.categories()
        // "Ahora" es la hora de la nota: "ayer" se cuenta desde que se grabó (FR-022).
        val body = RequestBuilder.build(text, capture.createdAt, zone(), accounts, categories)
        val result = try {
            transport.post(body)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            TransportResult.NoNetwork
        }

        val valid = (result as? TransportResult.Http)
            ?.takeIf { it.status == 200 }
            ?.let { ContractValidator.validate(it.body, accounts, categories) }
        if (valid != null) {
            save(job, text, valid)
            return true
        }
        val outcome = RetryPolicy.classify(result)
        apply(job, outcome)
        log("interpretación: nota=$id resultado=${outcomeCode(outcome)}")
        return when (outcome) {
            AttemptOutcome.NoNetwork -> false
            is AttemptOutcome.RateLimited -> {
                queue.deferQueuedUntil(clock.now() + outcome.retryAfter)
                false
            }
            else -> true
        }
    }

    private fun apply(job: InterpretationJob, outcome: AttemptOutcome) {
        when (val d = RetryPolicy.decide(outcome, job.costlyAttempts, job.backoffStep, clock.now())) {
            is RetryDecision.Reschedule -> queue.reschedule(job.captureId, d)
            is RetryDecision.Fail -> queue.fail(job.captureId, d)
        }
    }

    /**
     * Guarda todo o nada (FR-012): la interpretación, la nota en `PROCESSED` y el trabajo fuera de
     * la cola. Si la nota cambió de texto o se descartó mientras tanto, la respuesta no se usa (R7).
     */
    private suspend fun save(job: InterpretationJob, sentText: String, valid: ValidInterpretation) {
        val id = job.captureId
        val now = clock.now()
        val outcome = try {
            captures.transaction {
                val c = captures.get(id)
                when {
                    c == null || c.status !in SENDABLE -> {
                        queue.delete(id)
                        SaveOutcome.Ignored
                    }
                    c.text?.trim() != sentText -> SaveOutcome.TextChanged
                    else -> {
                        val local = c.createdAt.toLocalDateTime(zone())
                        operations.replaceInterpretation(
                            id, valid, now,
                            noteDate = local.date,
                            noteTime = "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}",
                            accounts = catalog.accounts(),
                            categories = catalog.categories(),
                            unitFactor = currency().fromUnits(1),
                        )
                        if (c.status == CaptureStatus.PENDING) captures.markProcessed(id, now)
                        queue.delete(id)
                        SaveOutcome.Saved
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            SaveOutcome.Failed
        }
        when (outcome) {
            SaveOutcome.Saved -> {
                log("interpretación: nota=$id guardada operaciones=${valid.operations.size}")
                _interpreted.tryEmit(id)
                afterSave(id)
            }
            SaveOutcome.TextChanged -> {
                // Gastó cupo: cuenta para el tope, pero vuelve a la cola de inmediato con el texto nuevo.
                queue.reschedule(id, RetryDecision.Reschedule(now, job.costlyAttempts + 1, 0, RetryPolicy.TEXT_CHANGED))
                log("interpretación: nota=$id texto_cambiado")
            }
            SaveOutcome.Failed -> {
                // Si tampoco se puede escribir el reintento, el trabajo queda RUNNING y se recupera
                // al arrancar con un intento más (FR-027). La nota nunca se pierde (Principio I).
                runCatching { apply(job, AttemptOutcome.Costly(RetryPolicy.SAVE_FAILED)) }
                log("interpretación: nota=$id error_al_guardar")
            }
            SaveOutcome.Ignored -> Unit
        }
    }

    private enum class SaveOutcome { Saved, TextChanged, Failed, Ignored }

    private fun outcomeCode(o: AttemptOutcome) = when (o) {
        AttemptOutcome.NoNetwork -> RetryPolicy.NO_NETWORK
        is AttemptOutcome.Costly -> o.code
        is AttemptOutcome.RateLimited -> RetryPolicy.RATE_LIMITED
        is AttemptOutcome.Fatal -> o.code
    }

    private companion object {
        /** `PENDING` (Bandeja) o `PROCESSED` (Volver a interpretar). */
        val SENDABLE = setOf(CaptureStatus.PENDING, CaptureStatus.PROCESSED)
    }
}
