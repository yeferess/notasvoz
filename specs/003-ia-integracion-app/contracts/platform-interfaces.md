# Contrato: interfaces de plataforma (feature 2b)

Viven en `commonMain/platform/`. La implementación de Android está en `androidMain`; la de iOS es
vacía hasta la feature 6. Cada una tiene un doble en `commonTest/fakes/`.

## InterpretationTransport

```kotlin
interface InterpretationTransport {
    suspend fun post(body: String): TransportResult
}
sealed interface TransportResult {
    data class Http(val status: Int, val body: String, val retryAfterS: Long?) : TransportResult
    data object NoNetwork : TransportResult   // sin red, DNS o tiempo agotado antes de enviar
    data object TimedOutAfterSend : TransportResult // se envió y no llegó respuesta en 20 s: gasta cupo (R3)
}
```

- **URL y token:** los recibe al construirse, desde `BuildConfig`. Rechaza lo que no sea
  `https://`.
- **Plazo:** 20 s (research R3).
- **Registros:** nunca escribe en ellos el cuerpo ni el token (FR-020).

## InterpretationScheduler

```kotlin
interface InterpretationScheduler {
    fun schedule(delay: Duration)   // trabajo único "interpretation-queue", condición: hay red
}
```

- En Android, `WorkManagerScheduler` encola un `OneTimeWorkRequest` con `KEEP`.
- Si ya hay uno con un retraso mayor, se reemplaza (`REPLACE`).

## OperationNotifier

```kotlin
interface OperationNotifier {
    fun showSingle(captureId: Long, title: String, text: String, firstOperationId: Long)  // "Gasto registrado" / "$20.000 · Nequi · Comida"
    fun showGrouped(count: Int, totalAmount: Long)
    fun cancel(captureIds: List<Long>)
    val isAppInForeground: Boolean
}
```

- `NotificationPlanner` decide cuál llamar (research R9).
- En Android:
  - crea los canales `ops_single` y `ops_summary`;
  - Deshacer envía un broadcast a `NotificationActionReceiver`, que llama a
    `OperationRepository.undo`;
  - Editar abre `MainActivity` con `operationId`.
- Sin el permiso `POST_NOTIFICATIONS`, no hace nada.
