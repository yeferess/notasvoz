# Implementation Plan: Interpretación con IA en la app (feature 2b)

**Branch**: `003-ia-integracion-app` | **Date**: 2026-12-16 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/003-ia-integracion-app/spec.md`

## Summary

La app envía cada nota de la bandeja al Worker de la feature 2a y guarda la interpretación en el
teléfono. Las operaciones claras se autoguardan y las dudosas van a "Por revisar".

- **Cola:** vive en la base local. Es la única fuente de verdad, así que sobrevive a cierres y
  reinicios.
- **Trabajo en segundo plano:** un trabajo de WorkManager, con la condición "hay red", vacía la
  cola.
- **Lógica en `commonMain`, probada con dobles:** cola, reintentos, validación del contrato,
  reglas de autoguardado y agrupación de notificaciones.
- **Piezas de Android detrás de interfaces:** la llamada HTTP (`HttpURLConnection`), la
  programación del trabajo y las notificaciones.
- **Pantalla principal:** tres pestañas (Bandeja, Por revisar, Registradas), una tarjeta de
  operación y Ajustes de cuentas y categorías.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (Multiplatform), igual que la feature 1.

**Primary Dependencies**:
- **Existentes:** Compose Multiplatform 1.13, SQLDelight 2.4.1, kotlinx-coroutines 1.11,
  kotlinx-datetime 0.8.
- **Nuevas (ver la tabla de justificación):** `kotlinx-serialization-json` 1.13.0 con su plugin,
  y `androidx.work:work-runtime` 2.12.0, solo en `androidMain`.

**Storage**: SQLite con SQLDelight. Migración `2.sqm` (versión 2 → 3) con las tablas
`interpretation`, `operation`, `interpretation_job`, `account` y `category`, y la lista inicial
precargada (data-model.md).

**Testing**:
- `commonTest` con `kotlin-test` y `kotlinx-coroutines-test`: dobles del transporte HTTP, del
  reloj y del notificador.
- `androidHostTest` con el driver SQLite de JVM para la migración.
- Lista de verificación en el teléfono (Principio VII).

**Target Platform**: Android 13+ (minSdk 33). iOS compila con implementaciones vacías hasta la
feature 6.

**Project Type**: app móvil KMP (`shared` + `androidApp`), más el Worker ya publicado en `proxy/`.

**Performance Goals**:
- 95 % de las notas interpretadas en < 10 s con red (SC-001).
- La cola pendiente se vacía en < 1 min al volver la red (SC-002).
- La captura sigue en < 3 s (SC-004).

**Constraints**:
- La cola sobrevive al cierre de la app y al reinicio del teléfono.
- Se respetan `reintentable` y `retry_after_s`.
- Como máximo 3 intentos que gastan cupo por nota, y como máximo 1 intento por nota cada 30 s.
- Solo HTTPS; el audio nunca sale del teléfono.
- El token se mete al compilar, desde `local.properties` o un secreto del CI.
- Sin contenido en los registros de la app.

**Scale/Scope**:
- Un usuario y unas 350 notas al mes.
- Hasta 5 operaciones por nota.
- Listas de hasta 50 cuentas y 100 categorías.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principio | Cómo se cumple | Estado |
|---|---|---|
| I. Ninguna nota se pierde | La nota ya está guardada antes de entrar a la cola (feature 1). La cola es una tabla, no memoria. Una respuesta que llega tarde o con el texto cambiado se descarta sin tocar la nota. Al reiniciar el teléfono, WorkManager reprograma el trabajo | ✅ |
| II. Practicidad | La interpretación corre en segundo plano y no agrega pasos. La captura sigue en las tres pestañas. Las notificaciones y la tarjeta son opcionales | ✅ |
| III. Privacidad | Solo salen la transcripción, la fecha y hora y las listas. El audio no sale. El token se compila desde un archivo ignorado por git y la clave del LLM no está en la app. Los registros no tienen contenido. Se agrega el permiso `INTERNET`, solo hacia el Worker | ✅ |
| IV. Dinero exacto | Los montos se guardan como `Long` (pesos). La confianza es `Double`, pero no es dinero. No se calculan saldos | ✅ |
| V. IA con contrato | El JSON se valida en la app contra el contrato v1 antes de guardarlo. Confianza < 0,85, faltantes o `incompleta` van a "Por revisar" | ✅ |
| VI. Arquitectura | Cola, reglas, validación, estados y UI en `commonMain`. HTTP, WorkManager y notificaciones detrás de interfaces con implementación por plataforma | ✅ |
| VII. Pruebas | Cada criterio determinista tiene prueba en `commonTest`. Los evals de la IA ya se cubrieron en la 2a. Hay lista de verificación en el teléfono (quickstart) | ✅ |
| VIII. Simplicidad | 2 dependencias nuevas, justificadas abajo. Sin librería de navegación ni de inyección | ✅ |

### Dependencias nuevas (Principio VIII)

| Dependencia | Para qué | Alternativa descartada |
|---|---|---|
| `kotlinx-serialization-json` + plugin | Leer y escribir el contrato v1 en `commonMain` con tipos, y probarlo en `commonTest` | `org.json` (solo Android: dejaría la validación fuera de `commonMain`); parser a mano (frágil) |
| `androidx.work:work-runtime` (`androidMain`) | Trabajo con condición de red, reintento y persistencia tras reiniciar el teléfono, sin servicio en primer plano | `JobScheduler` directo (más código para lo mismo); servicio en primer plano (notificación permanente, viola el Principio II) |

Se descarta **Ktor** para HTTP: una sola llamada `POST` no justifica cliente, motor y negociación
de contenido. Se usa `HttpURLConnection` detrás de la interfaz `InterpretationTransport`.

## Project Structure

### Documentation (this feature)

```text
specs/003-ia-integracion-app/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── platform-interfaces.md   # Transporte, programador y notificador
│   └── ui-tabs.md               # Pestañas, tarjeta, notificaciones y Ajustes
├── checklists/requirements.md
└── tasks.md                     # /speckit-tasks
```

### Source Code (repository root)

```text
shared/src/commonMain/
├── sqldelight/com/yeferess/notasvoz/db/
│   ├── 2.sqm                         # migración 2 → 3, lista inicial y capture.legacy
│   ├── Interpretation.sq             # interpretation + operation
│   ├── InterpretationJob.sq          # cola
│   └── Catalog.sq                    # account + category
└── kotlin/com/yeferess/notasvoz/
    ├── interpretation/
    │   ├── contract/                 # DTO v1 (serializable) y ContractValidator
    │   ├── model/                    # Interpretation, Operation y sus estados
    │   ├── InterpretationConfig.kt   # URL, token e isConfigured
    │   ├── RequestBuilder.kt         # arma la petición (research R6)
    │   ├── InterpretationQueue.kt    # encolar, siguiente, resultado del intento
    │   ├── RetryPolicy.kt            # esperas, tope de 3, errores que gastan cupo
    │   ├── InterpretationRunner.kt   # vacía la cola (lo llama el trabajo en segundo plano)
    │   ├── ReviewRules.kt            # autoguardada o por revisar (FR-008)
    │   ├── OperationRepository.kt    # estados de revisión, Deshacer, confirmar, corregir
    │   └── NotificationPlanner.kt    # individual o agrupada (FR-013, FR-025)
    ├── catalog/CatalogRepository.kt  # cuentas y categorías (FR-022, FR-023)
    ├── platform/
    │   ├── InterpretationTransport.kt
    │   ├── InterpretationScheduler.kt
    │   └── OperationNotifier.kt
    └── ui/
        ├── MainScreen.kt             # tres pestañas + barra de captura
        ├── MainViewModel.kt          # pestaña y tarjeta abiertas (research R12)
        ├── OperationLists.kt         # ReviewTab y RegisteredTab
        ├── OperationCard.kt          # hoja inferior y diálogo de reemplazo
        ├── InterpretationTexts.kt    # textos en español de la feature
        └── CatalogSettingsScreen.kt
shared/src/androidMain/kotlin/com/yeferess/notasvoz/platform/
├── HttpInterpretationTransport.kt    # HttpURLConnection, HTTPS, 15 s + margen
├── WorkManagerScheduler.kt + InterpretationWorker.kt
└── AndroidOperationNotifier.kt + NotificationActionReceiver.kt
shared/src/iosMain/.../platform/        # implementaciones vacías hasta la feature 6
shared/src/commonTest/kotlin/com/yeferess/notasvoz/interpretation/   # pruebas + fakes
shared/src/androidHostTest/kotlin/com/yeferess/notasvoz/MigrationV3Test.kt
androidApp/
├── build.gradle.kts                  # BuildConfig PROXY_URL y APP_TOKEN desde local.properties / env
└── src/main/AndroidManifest.xml      # INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, receiver
.github/workflows/ci.yml              # compila sin token (valores vacíos)
```

**Structure Decision**: se mantiene la estructura de la feature 1. El paquete nuevo
`interpretation/` agrupa la cola y la revisión, y `catalog/` las listas. Las piezas de Android van
en `androidMain/platform/`, como el grabador y el reproductor de la feature 1.

## Complexity Tracking

Sin violaciones de la constitución.
