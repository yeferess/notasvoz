---

description: "Lista de tareas de la feature 003 — Interpretación con IA en la app (feature 2b)"
---

# Tasks: Interpretación con IA en la app (feature 2b)

**Input**: Documentos de diseño en `specs/003-ia-integracion-app/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: OBLIGATORIAS (constitución, Principio VII).
- Cada criterio determinista tiene una prueba en `commonTest`, y la migración se prueba en
  `androidHostTest`.
- Dentro de cada historia, las pruebas van primero y deben fallar antes de implementar.
- Las integraciones nativas (WorkManager, HTTP, notificaciones) se verifican en el teléfono con
  `quickstart.md` §4.

**Organization**: tareas agrupadas por historia de usuario.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede hacer en paralelo (archivos distintos, sin dependencias pendientes)
- **[Story]**: historia a la que pertenece (US1 a US5)

## Path Conventions

Abreviaturas, relativas a la raíz del repositorio:

- `C/` = `shared/src/commonMain/kotlin/com/yeferess/notasvoz/`
- `SQ/` = `shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/`
- `T/` = `shared/src/commonTest/kotlin/com/yeferess/notasvoz/`
- `AM/` = `shared/src/androidMain/kotlin/com/yeferess/notasvoz/`
- `IM/` = `shared/src/iosMain/kotlin/com/yeferess/notasvoz/`
- `APP/` = `androidApp/src/main/`

Las restricciones de los campos se citan como `data-model.md` + `Entidad.campo`; la definición
canónica está allí.

Ningún código, prueba ni registro puede contener el valor del token, ni la transcripción o los
montos en los registros (FR-018, FR-020).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: dependencias, configuración al compilar y permisos.

- [ ] T001 Agregar al catálogo `gradle/libs.versions.toml` `kotlinx-serialization-json` 1.13.0 (con el plugin `org.jetbrains.kotlin.plugin.serialization`, ligado a la versión de Kotlin) y `androidx.work:work-runtime` 2.12.0 (plan, dependencias nuevas)
- [ ] T002 En `shared/build.gradle.kts`, aplicar el plugin de serialización, agregar `kotlinx-serialization-json` a `commonMain` y `work-runtime` a `androidMain`
- [ ] T003 En `androidApp/build.gradle.kts`, activar `buildConfig` y crear `PROXY_URL` y `APP_TOKEN`, leídos de `local.properties` (`notasvoz.proxyUrl`, `notasvoz.appToken`) o de las variables de entorno `NOTASVOZ_PROXY_URL` y `NOTASVOZ_APP_TOKEN`, con cadena vacía si faltan (research R10). Nunca imprimir el valor en la salida de Gradle
- [ ] T004 [P] En `APP/AndroidManifest.xml`, agregar `INTERNET`, `ACCESS_NETWORK_STATE` y `POST_NOTIFICATIONS`, y actualizar el comentario de privacidad: la red se usa solo para el servicio de interpretación y el audio no sale del teléfono (Principio III)
- [ ] T005 Compilar `./gradlew :shared:testAndroidHostTest :androidApp:assembleDebug` sin `local.properties` configurado y confirmar que pasa, como en el CI

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: base de datos, contrato, interfaces de plataforma y catálogo mínimo que usan todas
las historias.

**⚠️ CRITICAL**: ninguna historia empieza antes de terminar esta fase.

- [ ] T006 Crear la migración `SQ/2.sqm` (versión 2 → 3) con las tablas `interpretation`, `operation`, `interpretation_job`, `account` y `category`, la columna `capture.legacy` puesta en 1 para todas las notas existentes, y la lista inicial de cuentas y categorías (data-model.md: `interpretation.*`, `operation.*`, `interpretation_job.*`, `account.name`, `account.position`, `category.name`, `category.position`, `capture.legacy`; FR-022, FR-026)
- [ ] T007 [P] Crear `SQ/Interpretation.sq` con las tablas `interpretation` y `operation` y sus consultas: insertar, reemplazar por nota, listar por `review_state`, cambiar estado, marcar `notified` (data-model.md: `operation.review_state`, `operation.notified`)
- [ ] T008 [P] Crear `SQ/InterpretationJob.sq` con la tabla `interpretation_job` y sus consultas: encolar, siguiente con turno vencido por antigüedad, paso atómico `QUEUED → RUNNING` (`UPDATE … WHERE state = 'QUEUED'`), recuperar `RUNNING`, programar el siguiente intento, `FAILED` y borrar (data-model.md: `interpretation_job.state`, `interpretation_job.next_attempt_at`, `interpretation_job.enqueued_at`; research R14)
- [ ] T009 [P] Crear `SQ/Catalog.sq` con las tablas `account` y `category`, el índice único sobre `lower(name)` y las consultas de listar, insertar, renombrar, borrar y contar (data-model.md: `account.name`, `category.name`)
- [ ] T010 Agregar a `SQ/Capture.sq` la columna `legacy` y las consultas que la usan (data-model.md: `capture.legacy`)
- [ ] T011 Prueba de migración en `shared/src/androidHostTest/kotlin/com/yeferess/notasvoz/MigrationV3Test.kt`: una base versión 2 con notas migra a la 3; las notas quedan con `legacy = 1`, están las 5 cuentas y las 11 categorías iniciales, y no se pierde ninguna nota (Principio I). La base versión 2 se crea aplicando el esquema original y `1.sqm`, o con la tarea `verifyMigrations` de SQLDelight; se elige la que funcione con el proyecto actual
- [ ] T012 [P] Modelos de dominio en `C/interpretation/model/` (`Interpretation`, `Operation`, `OperationType`, `ReviewState`, `JobState`, `InterpretationStatus` de cara al usuario), según data-model.md y research R8
- [ ] T013 [P] DTO `@Serializable` de la petición y la respuesta v1 (incluido `meta` y el cuerpo de error con `retry_after_s`) en `C/interpretation/contract/ContractDto.kt`, con `ignoreUnknownKeys` (research R5, `specs/002-ia-contrato-proxy/contracts/api-interpretar.md`)
- [ ] T014 [P] Pruebas de `ContractValidator` en `T/interpretation/contract/ContractValidatorTest.kt`: de 1 a 5 operaciones; tipo válido; monto entero > 0 o null; cuenta y categoría en las listas enviadas sin importar mayúsculas (salvo `categoria_nueva`); fecha real; confianza entre 0 y 1; `faltantes` con campos conocidos; `version_contrato` ≠ 1 rechazada (data-model.md: `operation.amount`, `operation.account`, `operation.target_account`, `operation.category`, `operation.date`, `operation.time`, `operation.confidence`, `operation.missing`, `interpretation.contract_version`)
- [ ] T015 Implementar `C/interpretation/contract/ContractValidator.kt` hasta que pase T014
- [ ] T016 [P] Interfaces `C/platform/InterpretationTransport.kt`, `C/platform/InterpretationScheduler.kt` y `C/platform/OperationNotifier.kt` según `contracts/platform-interfaces.md`
- [ ] T017 [P] Dobles `T/fakes/FakeTransport.kt` (respuestas en guion por código HTTP o `NoNetwork`), `T/fakes/FakeScheduler.kt` y `T/fakes/FakeNotifier.kt`
- [ ] T018 [P] Implementaciones vacías para iOS en `IM/platform/` (el transporte devuelve `NoNetwork`, el programador y el notificador no hacen nada) para que compile hasta la feature 6
- [ ] T019 `C/catalog/CatalogRepository.kt` mínimo: listar cuentas y categorías en orden (lo usa US1 para la petición); la edición llega en US4
- [ ] T020 Configuración en `C/interpretation/InterpretationConfig.kt` (URL, token y `isConfigured`), y en `C/AppContainer.kt` sus parámetros nuevos y las dependencias de interpretación; `APP/kotlin/com/yeferess/notasvoz/MainActivity.kt` pasa los valores de `BuildConfig` (research R10)

**Checkpoint**: la base migra, el contrato se valida y las interfaces existen; empiezan las historias.

---

## Phase 3: User Story 1 - Las notas se interpretan solas, con o sin red (Priority: P1) 🎯 MVP

**Goal**: toda nota nueva con texto se envía al Worker, y su interpretación válida queda guardada
aunque no haya red, la app se cierre o el teléfono se reinicie.

**Independent Test**: en modo avión, dictar 3 notas; al quitar el modo avión, con la app cerrada,
quedan interpretadas en menos de 1 minuto (quickstart §4).

### Tests for User Story 1 ⚠️

- [ ] T021 [P] [US1] Pruebas de `RetryPolicy` en `T/interpretation/RetryPolicyTest.kt`, una por fila de research R3: esperas de 30 s, 2 min y 10 min para los errores que gastan cupo, y `FAILED` al tercero; sin red, esperas de 30 s × 4ⁿ con tope de 1 h y sin tope de intentos; `limite_alcanzado` respeta `retry_after_s` (mínimo 30 s) y no gasta cupo; 400, 401 y `configuracion_invalida` van a `FAILED` sin reintento; tiempo agotado después de enviar gasta cupo (FR-004, FR-005, SC-006; data-model.md: `interpretation_job.costly_attempts`, `interpretation_job.backoff_step`, `interpretation_job.last_error`)
- [ ] T022 [P] [US1] Pruebas de `InterpretationQueue` en `T/interpretation/InterpretationQueueTest.kt`: una nota nueva con texto se encola si la interpretación está configurada; sin texto, no (FR-021); sin configuración se guarda con `legacy = 1` (FR-026); las notas `legacy` no se encolan solas; una nota en espera no bloquea a las demás (FR-003)
- [ ] T023 [P] [US1] Pruebas de `InterpretationRunner` en `T/interpretation/InterpretationRunnerTest.kt` con `FakeTransport`:
  - una respuesta 200 válida guarda la interpretación, pasa la nota a `PROCESSED` y borra el trabajo en una sola transacción (FR-012);
  - una respuesta inválida o con otra versión se reintenta como `interpretacion_invalida`;
  - si el texto cambió durante el intento, se descarta la respuesta y se reencola (research R7, data-model.md: `interpretation_job.sent_text`);
  - una nota descartada mientras se interpreta no se guarda;
  - un trabajo en `RUNNING` se recupera como `QUEUED` con un intento más (FR-027);
  - dos vueltas simultáneas no envían la misma nota dos veces (FR-027);
  - un fallo al guardar (disco lleno) deja la nota en la cola y cuenta el intento;
  - la petición contiene solo la transcripción, `ahora` con desfase, `zona_horaria` y las listas, sin audio (FR-006, research R6)
- [ ] T024 [P] [US1] Prueba en `T/interpretation/InterpretationLoggingTest.kt`: los registros del runner no contienen la transcripción, los montos ni el token (FR-020, SC-007)

### Implementation for User Story 1

- [ ] T025 [US1] Implementar `C/interpretation/RetryPolicy.kt` hasta que pase T021
- [ ] T026 [US1] Implementar `C/interpretation/InterpretationQueue.kt` (encolar, siguiente con turno, programar, marcar `FAILED`, recuperar `RUNNING`) hasta que pase T022
- [ ] T027 [US1] Implementar `C/interpretation/RequestBuilder.kt` (research R6) y `C/interpretation/InterpretationRunner.kt` (`drain()` con `Mutex`, validación con `ContractValidator`, guardado transaccional; por ahora todas las operaciones quedan en `PENDING_REVIEW` hasta US2) hasta que pasen T023 y T024. Al guardar, cada operación conserva su orden dentro de la interpretación y su recurrencia tal como la normalizó el Worker (FR-007; data-model.md: `operation.position`, `operation.recurrence`)
- [ ] T028 [US1] Encolar al guardar y al editar el texto: en `C/capture/CaptureService.kt` (`saveKeyboard`, cierre de la transcripción de voz y `editText` de una nota `PENDING`), llamar a la cola y a `InterpretationScheduler.schedule(0)`; con la app abierta, lanzar `drain()` de inmediato (FR-001, research R2)
- [ ] T029 [P] [US1] Implementar `AM/platform/HttpInterpretationTransport.kt` con `HttpURLConnection`: solo HTTPS, `Authorization: Bearer`, plazo de 20 s, lectura de `Retry-After` y `NoNetwork` ante un fallo de conexión antes de enviar; sin registrar el cuerpo ni el token (FR-019, research R4)
- [ ] T030 [P] [US1] Implementar `AM/platform/InterpretationWorker.kt` (llama a `drain()` y reprograma con el `next_attempt_at` más cercano) y `AM/platform/WorkManagerScheduler.kt` (trabajo único `interpretation-queue`, `NetworkType.CONNECTED`) (FR-002, research R2)
- [ ] T031 [US1] Al abrir la app (`C/capture/MaintenanceService.kt` o `AppContainer`), recuperar los trabajos en `RUNNING` y programar la cola (FR-027)
- [ ] T032 [US1] Etiquetas de estado en la Bandeja: `C/ui/InboxItem.kt` muestra "Pendiente", "Interpretando…", "Se interpretará más tarde" (con hora o fecha), "Sin transcripción", "No se pudo interpretar" o "Sin interpretar" con el botón "Interpretar", incluido "Pendiente · reintento en …" (research R8); `C/ui/CaptureScreen.kt` muestra "Interpretación no configurada" (FR-016, FR-026, `contracts/ui-tabs.md`)
- [ ] T033 [US1] Exponer en `C/ui/CaptureViewModel.kt` el estado derivado de cada nota y la acción "Interpretar" (crea el trabajo de una nota `legacy`)
- [ ] T034 [US1] Verificación en el teléfono: con red, sin red, cierre forzado, reinicio (SC-001, SC-002, SC-003) y notas anteriores (FR-026), según quickstart §4; anotar los resultados en `specs/003-ia-integracion-app/verificacion-dispositivo.md`

**Checkpoint**: las notas se interpretan solas y la interpretación queda guardada.

---

## Phase 4: User Story 2 - Autoguardado de lo claro y "por revisar" de lo dudoso (Priority: P1)

**Goal**: cada operación se autoguarda o va a revisión; tres pestañas y la tarjeta de operación.

**Independent Test**: una nota clara aparece en "Registradas" con "Sin revisar" y una dudosa en
"Por revisar", con el campo faltante resaltado.

### Tests for User Story 2 ⚠️

- [ ] T035 [P] [US2] Pruebas de `ReviewRules` en `T/interpretation/ReviewRulesTest.kt`: una operación con confianza ≥ 0,85, `faltantes` vacío y sin `incompleta` queda `AUTO_UNREVIEWED`; cualquier otra, `PENDING_REVIEW`; cada operación se decide por separado; con `incompleta`, todas van a revisión (FR-008, SC-005; data-model.md: `operation.confidence`, `operation.missing`, `interpretation.incomplete`, `operation.review_state`)
- [ ] T036 [P] [US2] Pruebas de `OperationRepository` en `T/interpretation/OperationRepositoryTest.kt`: las transiciones de data-model.md (confirmar, descartar, devolver a revisión, Deshacer); confirmar exige pasar FR-011 (monto entero > 0 con `AmountParser`, cuenta de la lista, fecha real, cuenta destino solo en transferencias); un nombre que ya no está en la lista se marca para corregir (FR-023; data-model.md: `operation.amount`, `operation.account`, `operation.target_account`, `operation.category`, `operation.category_is_new`, `operation.date`)

### Implementation for User Story 2

- [ ] T037 [US2] Implementar `C/interpretation/ReviewRules.kt` y aplicarlo en el guardado de `InterpretationRunner` hasta que pase T035
- [ ] T038 [US2] Implementar `C/interpretation/OperationRepository.kt` (consultas por pestaña, transiciones y validación de correcciones reutilizando `C/money/AmountParser.kt`) hasta que pase T036
- [ ] T039 [US2] `C/ui/MainScreen.kt`: tres pestañas (Bandeja, Por revisar con contador, Registradas) y la barra de captura visible en todas (FR-024); `C/App.kt` usa `MainScreen`
- [ ] T040 [P] [US2] `C/ui/ReviewTab.kt`: lista de `PENDING_REVIEW` con la transcripción, el resumen y los faltantes resaltados (`contracts/ui-tabs.md`)
- [ ] T041 [P] [US2] `C/ui/RegisteredTab.kt`: `AUTO_UNREVIEWED` (con el sello "Sin revisar") y `ACCEPTED`, de la más reciente a la más antigua, con el filtro "Notas" apagado (FR-009, FR-024, FR-025)
- [ ] T042 [US2] `C/ui/OperationCard.kt`: transcripción, reproducción del audio mientras exista (FR-012), campos editables con selectores de cuenta y categoría, y las acciones Confirmar, Descartar y Devolver a revisión (FR-010, FR-011, FR-014)
- [ ] T043 [US2] Con la app en pantalla, abrir la tarjeta de la primera operación al terminar una interpretación, como hoja inferior, sin abrirse durante una grabación o con el teclado abierto, y sin tapar la barra de captura (FR-015); el estado de la pestaña y de la tarjeta vive en un ViewModel `C/ui/MainViewModel.kt` (research R12)
- [ ] T044 [US2] Verificación en el teléfono: nota clara → "Registradas"; nota dudosa → "Por revisar" → completar → confirmar (quickstart §4), en `verificacion-dispositivo.md`

**Checkpoint**: MVP útil, porque las notas se interpretan y se revisan dentro de la app.

---

## Phase 5: User Story 3 - Notificación con Deshacer y Editar (Priority: P2)

**Goal**: avisos en segundo plano, individuales o agrupados, sin notificar las notas de tipo `nota`.

**Independent Test**: con la app en segundo plano, una nota clara genera la notificación; Deshacer
la manda a "Por revisar".

### Tests for User Story 3 ⚠️

- [ ] T045 [P] [US3] Pruebas de `NotificationPlanner` en `T/interpretation/NotificationPlannerTest.kt`, con `FakeNotifier` y `FakeClock`:
  - una nota da una notificación individual;
  - operaciones de 2 o más notas en 60 s dan una agrupada con la cantidad y la suma, y cancelan las individuales;
  - las operaciones de tipo `NOTA` se excluyen;
  - con la app en primer plano no se notifica;
  - cada operación se notifica una sola vez (FR-013, FR-015, FR-025; data-model.md: `operation.notified`, `operation.type`)

### Implementation for User Story 3

- [ ] T046 [US3] Implementar `C/interpretation/NotificationPlanner.kt` y llamarlo al terminar cada guardado en `InterpretationRunner`, hasta que pase T045
- [ ] T047 [P] [US3] `AM/platform/AndroidOperationNotifier.kt`: canales "Operaciones registradas" (`ops_single`) y "Resúmenes" (`ops_summary`), textos según `contracts/ui-tabs.md`, sin hacer nada si no hay permiso (research R9)
- [ ] T048 [P] [US3] `AM/platform/NotificationActionReceiver.kt` (Deshacer → `OperationRepository.undo`), registrado en `APP/AndroidManifest.xml`
- [ ] T049 [US3] En `MainActivity.kt`: detectar el primer plano (`onStart`/`onStop`) para `isAppInForeground`; abrir la tarjeta con el `operationId` de Editar y "Registradas" desde la agrupada; pedir `POST_NOTIFICATIONS` al abrir la app si ya hay operaciones autoguardadas y nunca se ha pedido, guardando en `app_setting` que ya se pidió (research R9)
- [ ] T050 [US3] Verificación en el teléfono: individual, agrupada, tipo nota y permiso negado (quickstart §4), en `verificacion-dispositivo.md`

---

## Phase 6: User Story 4 - Ajustar lo que la IA conoce: cuentas y categorías (Priority: P2)

**Goal**: editar las listas que se envían al servicio.

**Independent Test**: agregar la cuenta "Lulo"; "pagué 30 mil con lulo" sale con la cuenta Lulo.

### Tests for User Story 4 ⚠️

- [ ] T051 [P] [US4] Pruebas de edición en `T/catalog/CatalogRepositoryTest.kt`: agregar, renombrar y quitar; rechazar un nombre repetido sin importar mayúsculas; de 1 a 40 caracteres recortados; topes de 50 cuentas y 100 categorías; renombrar o quitar no cambia las interpretaciones guardadas (FR-022, FR-023; data-model.md: `account.name`, `category.name`, `account.position`, `category.position`)

### Implementation for User Story 4

- [ ] T052 [US4] Completar `C/catalog/CatalogRepository.kt` (agregar, renombrar, quitar y mover) hasta que pase T051
- [ ] T053 [US4] `C/ui/CatalogSettingsScreen.kt` (dos listas, Agregar, renombrar al tocar, quitar con confirmación, errores "Ya existe" y "Máximo 40 caracteres") y el ícono de Ajustes en `MainScreen` (`contracts/ui-tabs.md`)
- [ ] T054 [US4] Verificación en el teléfono: agregar "Lulo" y rechazar "nequi" (quickstart §4), en `verificacion-dispositivo.md`

---

## Phase 7: User Story 5 - Volver a interpretar una nota (Priority: P3)

**Goal**: reinterpretar a pedido, sin perder lo anterior si falla, y reintentar en bloque.

**Independent Test**: editar la transcripción de una nota procesada → "Volver a interpretar" →
la interpretación nueva reemplaza a la anterior.

### Tests for User Story 5 ⚠️

- [ ] T055 [P] [US5] Pruebas en `T/interpretation/ReinterpretTest.kt`:
  - editar una nota procesada no la devuelve a la Bandeja;
  - "Volver a interpretar" reinicia `costly_attempts` a 0;
  - si falla, se conserva la interpretación anterior;
  - si llega una válida, reemplaza a la anterior en una sola transacción;
  - con operaciones aceptadas o corregidas se exige confirmación;
  - "Reintentar todas" reencola todas las `FAILED` (FR-017; data-model.md: `interpretation_job.costly_attempts`)

### Implementation for User Story 5

- [ ] T056 [US5] Implementar el reintento manual en `C/interpretation/InterpretationQueue.kt` y el reemplazo transaccional en `InterpretationRunner` hasta que pase T055
- [ ] T057 [US5] UI: "Volver a interpretar" en el menú de la nota, con el diálogo de confirmación cuando corresponde, y "Reintentar todas" en la Bandeja con 2 o más fallidas (`C/ui/CaptureScreen.kt`, `C/ui/OperationCard.kt`, `contracts/ui-tabs.md`)
- [ ] T058 [US5] Verificación en el teléfono: volver a interpretar y reintentar todas (quickstart §4), en `verificacion-dispositivo.md`

---

## Phase 8: Polish & Cross-Cutting Concerns

- [ ] T059 [P] En `.github/workflows/ci.yml`, confirmar que el job "Pruebas y APK" compila sin `NOTASVOZ_APP_TOKEN` (valores vacíos) y no imprime variables de entorno
- [ ] T060 [P] Búsqueda de secretos antes del pull request: el valor del token no aparece en `git log -p --all` ni en el árbol, y `local.properties` sigue ignorado (SC-007)
- [ ] T061 [P] Revisar los registros del teléfono (`adb logcat`) tras la verificación: sin transcripciones, montos ni el token (SC-007, quickstart §4)
- [ ] T062 Verificar la captura en menos de 3 s con la app abierta en cada pestaña, incluido el caso de terminar una interpretación mientras se graba otra nota (SC-004) y completar `verificacion-dispositivo.md`
- [ ] T063 Actualizar `docs/plan-consolidado.md` (feature 2b terminada) y repasar quickstart.md contra los comandos reales

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Fase 1)**: sin dependencias.
- **Foundational (Fase 2)**: depende de Setup y bloquea todas las historias.
- **US1 (Fase 3)**: depende de Foundational. Es la base de las demás, porque sin interpretaciones
  guardadas no hay nada que revisar.
- **US2 (Fase 4)**: depende de US1 (el runner guarda y US2 decide el estado).
- **US3 (Fase 5)**: depende de US2 (necesita `AUTO_UNREVIEWED` y `OperationRepository.undo`).
- **US4 (Fase 6)**: depende solo de Foundational (T019); puede ir en paralelo con US1 a US3.
- **US5 (Fase 7)**: depende de US1 y US2.
- **Polish (Fase 8)**: al final.

### Within Each User Story

- Las pruebas se escriben primero y deben fallar.
- Luego la lógica en `commonMain`, después las piezas de Android y la UI, y al final la
  verificación en el teléfono.

### Parallel Opportunities

- T007, T008 y T009 (archivos `.sq` distintos); T012, T013, T016, T017 y T018.
- En US1: T021 a T024 (pruebas) en paralelo; T029 y T030 (Android) en paralelo con T032.
- En US2: T040 y T041.
- En US3: T047 y T048.
- US4 completa en paralelo con US2 y US3.

---

## Parallel Example: User Story 1

```text
Tarea: "Pruebas de RetryPolicy en T/interpretation/RetryPolicyTest.kt"
Tarea: "Pruebas de InterpretationQueue en T/interpretation/InterpretationQueueTest.kt"
Tarea: "Pruebas de InterpretationRunner en T/interpretation/InterpretationRunnerTest.kt"
Tarea: "Prueba de registros sin contenido en T/interpretation/InterpretationLoggingTest.kt"
```

## Parallel Example: User Story 2

```text
Tarea: "ReviewTab en C/ui/ReviewTab.kt"
Tarea: "RegisteredTab en C/ui/RegisteredTab.kt"
```

---

## Implementation Strategy

### MVP First (US1 + US2)

1. Fases 1 y 2.
2. US1: las notas se interpretan solas. Verificar en el teléfono.
3. US2: se ven y se revisan en tres pestañas. **Detenerse y validar: ya es útil a diario.**

### Incremental Delivery

1. US1 + US2 → MVP.
2. US4 (cuentas propias) → mejora los aciertos con tus cuentas reales.
3. US3 (notificaciones) → comodidad.
4. US5 (volver a interpretar) → recuperación de errores.
5. Polish → pull request, CI en verde, merge y etiqueta `v0.3.0`.

---

## Notes

- La verificación en el teléfono gasta cupo real del Worker (unas 25 de 60 notas diarias); se
  reparte en varios días si hace falta.
- El dueño copia `APP_TOKEN_PRODUCCION` a `local.properties` en su editor, nunca por el chat.
- Hacer commit al cerrar cada fase o grupo lógico.
