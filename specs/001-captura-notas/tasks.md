---

description: "Lista de tareas de la feature 001 — Captura de notas"
---

# Tasks: Captura de notas

**Input**: Documentos de diseño en `specs/001-captura-notas/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: OBLIGATORIAS (constitución, Principio VII): cada criterio de aceptación determinista
tiene una prueba en `commonTest`. Dentro de cada historia las pruebas van primero y deben fallar
antes de implementar. Las integraciones nativas se validan con la lista de verificación en
dispositivo real (`quickstart.md` §3). Evals de IA: no aplican.

**Organization**: tareas agrupadas por historia de usuario para implementarlas y probarlas de forma
independiente.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede hacer en paralelo (archivos distintos, sin dependencias pendientes)
- **[Story]**: historia a la que pertenece (US1, US2, US3, US4)

## Path Conventions

Proyecto KMP. Abreviaturas usadas en las descripciones (siempre relativas a la raíz del repo):

- `CM/` = `shared/src/commonMain/kotlin/com/yeferess/notasvoz/`
- `CT/` = `shared/src/commonTest/kotlin/com/yeferess/notasvoz/`
- `AM/` = `shared/src/androidMain/kotlin/com/yeferess/notasvoz/`
- `IM/` = `shared/src/iosMain/kotlin/com/yeferess/notasvoz/`
- `SQ/` = `shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/`

Las restricciones de campos se citan como `data-model.md` + `Entidad.campo`; la definición canónica
está allí.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: dependencias, versión mínima de Android y limpieza del esqueleto

- [X] T001 Actualizar `gradle/libs.versions.toml`: `android-minSdk = "33"` (research R2); versiones `sqldelight = "2.4.1"`, `kotlinx-coroutines = "1.11.0"`, `kotlinx-datetime = "0.8.0"`; librerías `sqldelight-runtime`, `sqldelight-coroutines`, `sqldelight-android-driver`, `sqldelight-native-driver`, `sqldelight-sqlite-driver`, `kotlinx-coroutines-core`, `kotlinx-coroutines-test`, `kotlinx-datetime`; plugin `sqldelight` (`app.cash.sqldelight`)
- [X] T002 Configurar `shared/build.gradle.kts` y `build.gradle.kts` (raíz): aplicar el plugin SQLDelight (`apply false` en la raíz), base `NotasVozDatabase` con paquete `com.yeferess.notasvoz.db`; dependencias: commonMain (runtime, coroutines-extensions, coroutines-core, datetime), androidMain (android-driver), iosMain (native-driver), commonTest (coroutines-test), androidHostTest (sqlite-driver)
- [X] T003 [P] Declarar `android.permission.RECORD_AUDIO` en `androidApp/src/main/AndroidManifest.xml` y asegurar que NO se declare `INTERNET` (Principio III)
- [X] T004 [P] Eliminar la demo del esqueleto: `CM/Greeting.kt`, `CM/GreetingUtil.kt`, `CM/Platform.kt`, `AM/Platform.android.kt`, `IM/Platform.ios.kt`, `shared/src/commonMain/composeResources/drawable/compose-multiplatform.xml`, `CT/SharedCommonTest.kt`, `shared/src/androidHostTest/kotlin/com/yeferess/notasvoz/SharedLogicAndroidHostTest.kt`, `shared/src/iosTest/kotlin/com/yeferess/notasvoz/SharedLogicIOSTest.kt`; dejar `CM/App.kt` con un `MaterialTheme` vacío
- [X] T005 Compilar con `./gradlew :androidApp:assembleDebug` y `./gradlew :shared:testAndroidHostTest` (depende de T001–T004) y corregir versiones si alguna no es compatible con Kotlin 2.5.0

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: modelo, base de datos, interfaces de plataforma, dobles de prueba y la pantalla base
con la bandeja de solo lectura

**⚠️ CRITICAL**: ninguna historia empieza hasta terminar esta fase

- [X] T006 [P] Crear el modelo de dominio `Capture`, `CaptureSource` y `CaptureStatus` en `CM/capture/model/Capture.kt` según data-model.md `capture.id`, `capture.source`, `capture.status`, `capture.text`, `capture.audio_file`, `capture.audio_duration_ms`, `capture.created_at`, `capture.status_changed_at` (marcas de tiempo como `kotlin.time.Instant`)
- [X] T007 [P] Crear `SQ/Capture.sq`: tabla `capture` (data-model.md `capture.*`, todas las columnas), índice `capture_status_created`, y consultas `insert`, `selectById`, `selectInbox` (`status = 'PENDING'` ordenado `created_at DESC, id DESC`), `selectByStatus`, `updateText`, `updateStatus`, `finishRecording`, `clearAudio`, `deleteById`, `selectAudioFiles`, `lastInsertRowId`
- [X] T008 [P] Crear `expect class DatabaseDriverFactory` en `CM/platform/DatabaseDriverFactory.kt` con `actual` en `AM/platform/DatabaseDriverFactory.android.kt` (`AndroidSqliteDriver`) e `IM/platform/DatabaseDriverFactory.ios.kt` (`NativeSqliteDriver`)
- [X] T009 [P] Crear `expect fun createTestDriver(): SqlDriver` en `CT/TestDriver.kt` con `actual` en memoria en `shared/src/androidHostTest/kotlin/com/yeferess/notasvoz/TestDriver.jvm.kt` (JDBC) y `shared/src/iosTest/kotlin/com/yeferess/notasvoz/TestDriver.ios.kt` (nativo)
- [X] T010 [P] Crear las interfaces de plataforma según `contracts/platform-interfaces.md`: `CM/platform/VoiceRecorder.kt` (con `VoiceRecorderListener`, `RecordingResult`, `InterruptionCause`, `TranscriptionIssue` y errores tipados `MicrophoneUnavailable`, `PermissionDenied`, `StorageFull`), `CM/platform/SpeechModelStatus.kt`, `CM/platform/AudioFileStore.kt`, `CM/platform/AudioPlayer.kt` (con `PlayerState`)
- [X] T011 [P] Escribir `CT/audio/WavHeaderTest.kt`: cabecera de 44 bytes correcta para N bytes de PCM 16 kHz mono 16 bit, duración en ms a partir del tamaño del archivo, y reescritura de una cabecera provisional (research R4)
- [X] T012 Implementar `CM/audio/WavHeader.kt` (`build(dataBytes)`, `durationMs(fileBytes)`, valores provisionales) hasta que pase T011
- [X] T013 Crear (depende de T010) dobles de prueba en `CT/fakes/`: `FakeClock.kt` (avance manual), `FakeVoiceRecorder.kt` (emite parciales/finales, interrupciones y errores a demanda), `FakeAudioFileStore.kt` (mapa en memoria de nombre → bytes), `FakeAudioPlayer.kt` (puede simular fallo al abrir), `FakeSpeechModelStatus.kt`
- [X] T014 Escribir `CT/capture/CaptureRepositoryTest.kt`: la bandeja solo devuelve `PENDING`, ordenadas de la más reciente a la más antigua y con desempate por `id` (FR-016); el `Flow` emite al insertar o actualizar
- [X] T015 Implementar `CM/capture/CaptureRepository.kt` sobre `NotasVozDatabase` (mapeo fila ↔ `Capture`, `observeInbox(): Flow<List<Capture>>`, inserción, lectura y actualizaciones) hasta que pase T014
- [X] T016 Implementar (depende de T010 y T012) `AM/platform/AndroidAudioFileStore.kt` sobre `context.filesDir/audio/` (`newFileName`, `exists`, `sizeBytes`, `repairWavHeader` usando `WavHeader`, `delete` idempotente, `listAll`)
- [X] T017 Implementar (depende de T010) las versiones mínimas de iOS en `IM/platform/IosPlatform.kt`: `VoiceRecorder` con `isAvailable = false`, `SpeechModelStatus` que responde `UNSUPPORTED`, `AudioPlayer` y `AudioFileStore` sobre el directorio de documentos (research R11)
- [X] T018 [P] Crear `shared/src/commonMain/composeResources/values/strings.xml` con todas las claves de la tabla "Textos de la interfaz" de `contracts/ui-capture-screen.md`
- [X] T019 [P] Escribir `CT/ui/DateLabelsTest.kt`: "hoy 10:42" para hoy, "12 dic 18:05" para otro día, en una zona horaria fija (America/Bogota)
- [X] T020 Implementar `CM/ui/DateLabels.kt` con kotlinx-datetime hasta que pase T019
- [X] T021 Crear `CM/ui/CaptureViewModel.kt` con el estado de `contracts/ui-capture-screen.md` y, por ahora, solo `inbox` (mapeo `Capture` → `InboxItem`: ícono por `source`, `createdAtLocal`, texto o "Sin transcripción")
- [X] T022 Crear `CM/ui/CaptureScreen.kt` (lista de la bandeja de solo lectura + espacio reservado para la barra de captura abajo) y conectarla en `CM/App.kt`
- [X] T023 Crear `CM/AppContainer.kt` (armado manual: driver, base, repositorio, implementaciones de plataforma, servicios, ViewModel) y usarlo en `androidApp/src/main/kotlin/com/yeferess/notasvoz/MainActivity.kt` y en `IM/MainViewController.kt`. Mientras no existan las implementaciones Android de T033, T034 y T053, usar versiones mínimas en `AM/platform/PlaceholderPlatform.kt` (`VoiceRecorder` con `isAvailable = false`, `SpeechModelStatus` que responde `UNSUPPORTED`, `AudioPlayer` sin efecto); esas tareas las reemplazan y T068 borra el archivo

**Checkpoint**: la app abre en la pantalla con la bandeja vacía; pasan T011, T014 y T019

---

## Phase 3: User Story 1 - Grabar una nota de voz sin perderla (Priority: P1) 🎯 MVP

**Goal**: mantener presionado, hablar y soltar guarda la nota con audio y transcripción local, y
la nota sobrevive a cierres forzados, a la falta de red, a fallos del reconocedor y a
interrupciones.

**Independent Test**: grabar una nota, cerrar la app a la fuerza enseguida, reabrir y encontrar la
nota en la bandeja con su audio (US1-2). También: matar la app a mitad de grabación y recuperarla
(US1-7).

### Tests for User Story 1 ⚠️

> Escribir primero y comprobar que fallan antes de implementar

- [X] T024 [P] [US1] Escribir `CT/capture/rules/RecordingRulesTest.kt`: audio de 499 ms no crea nota; de 500 ms sí (FR-005); corte en 60 000 ms (FR-007)
- [X] T025 [P] [US1] Escribir `CT/capture/CaptureServiceVoiceTest.kt`: empezar crea la fila en `RECORDING` con `audio_file` asignado y `created_at` = inicio; soltar con ≥ 500 ms → `PENDING` con `audio_duration_ms`; < 500 ms o cancelar → fila y archivo borrados (FR-005, FR-006); cada `InterruptionCause`, incluido almacenamiento lleno, con ≥ 500 ms guarda (FR-008, FR-015); parciales y final se escriben en `text`; fallo tras un parcial conserva el último parcial; sin ningún texto → `text` nulo (FR-004)
- [X] T026 [P] [US1] Escribir `CT/capture/MaintenanceRecoveryTest.kt`: al abrir, fila `RECORDING` con audio ≥ 500 ms → cabecera reparada, `PENDING`, `created_at` intacto (US1-7, US1-8); con < 500 ms → fila y archivo borrados; con una grabación activa en el servicio, `run()` no modifica su fila `RECORDING` ni su archivo
- [X] T027 [P] [US1] Escribir `CT/ui/CaptureViewModelVoiceTest.kt` con tiempo virtual: sin permiso → `MicPermissionNeeded`; soltar antes de 0,5 s → `HoldToRecord`; soltar sobre la zona de cancelar → sin nota; corte automático a los 60 s; pasar a segundo plano grabando → nota guardada; idioma local faltante → `SpeechModelMissing` sin bloquear la grabación (FR-004); micrófono ocupado al empezar → `MicUnavailable` y el teclado sigue disponible (Edge Cases); empezar a grabar detiene la reproducción (FR-018); la nota queda visible en `inbox` al soltar (FR-002)

### Implementation for User Story 1

- [X] T028 [P] [US1] Implementar `CM/capture/rules/RecordingRules.kt` (mínimo 500 ms, máximo 60 000 ms, decisión guardar/borrar según data-model.md `capture.audio_duration_ms`) hasta que pase T024
- [X] T029 [US1] Implementar la parte de voz de `CM/capture/CaptureService.kt`: `startVoice`, `finishVoice`, `cancelVoice`, manejo de `onInterrupted` y sesión de transcripción (escribe data-model.md `capture.text` con cada parcial y el final hasta 5 s después de soltar; research R6–R7), usando data-model.md `capture.status`, `capture.audio_file`, `capture.audio_duration_ms` y `capture.created_at`, hasta que pase T025
- [X] T030 [US1] Crear `CM/capture/MaintenanceService.kt` con `recoverRecordings()` (repara el WAV vía `AudioFileStore.repairWavHeader` y aplica `RecordingRules`; ignora la nota de la grabación activa, research R9) y `run()`, que por ahora solo recupera, hasta que pase T026
- [X] T031 [US1] Agregar a `CM/ui/CaptureViewModel.kt` los eventos de grabación (`onRecordPress`, `onRecordDrag`, `onRecordRelease`, temporizador de 60 s, `onAppBackground`, `onAppForeground` → `MaintenanceService.run()` solo si no hay grabación en curso, `onDownloadSpeechModel`), el estado `recording` y los avisos `MicPermissionNeeded`, `SpeechModelMissing`, `MicUnavailable`, `StorageFull` y `HoldToRecord`, hasta que pase T027
- [X] T032 [US1] Crear `CM/ui/RecordButton.kt` (gesto de mantener presionado, arrastre hacia "Suelta aquí para cancelar", tiempo transcurrido y texto en vivo) e integrarlo en `CM/ui/CaptureScreen.kt` junto con los avisos
- [X] T033 [P] [US1] Implementar `AM/platform/AndroidVoiceRecorder.kt`: `AudioRecord` PCM 16 kHz mono 16 bit; escribe el WAV con cabecera provisional y vacía a disco cada ≤ 200 ms; reenvía el PCM por `ParcelFileDescriptor.createPipe()` a `SpeechRecognizer.createOnDeviceSpeechRecognizer` con `EXTRA_AUDIO_SOURCE*`, idioma `es-CO` con respaldo `es` (revisado en T078: el idioma que decide FR-030) y parciales activados; un error del reconocedor no detiene la grabación; el foco de audio, las llamadas y `IOException` de disco llegan como `onInterrupted`; `stop()` retorna en < 200 ms (contracts/platform-interfaces.md, research R1, R4)
- [X] T034 [P] [US1] Implementar `AM/platform/AndroidSpeechModelStatus.kt` con `checkRecognitionSupport` y `triggerModelDownload` para `es-CO`/`es` (research R3; revisado en T078: es-CO, es-US, es-MX, es-419 según FR-030)
- [X] T035 [US1] En `androidApp/src/main/kotlin/com/yeferess/notasvoz/MainActivity.kt`: pedir `RECORD_AUDIO` en tiempo de ejecución al primer intento de grabar y conectar `ON_START` → `onAppForeground` y `ON_STOP` → `onAppBackground`
- [X] T036 [US1] Ejecutar en el teléfono los puntos de US1 de `quickstart.md` §3 (permiso, idioma, grabar, modo avión con 20 notas, cierre forzado tras soltar y a mitad de grabación, apagar grabando, < 0,5 s, cancelar, 60 s, llamada, micrófono ocupado, 20 notas en silencio) y anotar los resultados en `specs/001-captura-notas/verificacion-dispositivo.md`

**Checkpoint**: US1 funciona y se prueba sola: MVP de captura por voz

---

## Phase 4: User Story 2 - Escribir una nota por teclado (Priority: P1)

**Goal**: escribir y guardar una nota sin audio, con un borrador que sobrevive al cierre de la app.

**Independent Test**: escribir y guardar una nota, cerrar la app a la fuerza y encontrarla al
reabrir (US2-1). Escribir sin guardar, cerrar y encontrar el borrador en el campo (US2-4).

### Tests for User Story 2 ⚠️

- [X] T037 [P] [US2] Escribir `CT/capture/rules/TextRulesTest.kt`: vacío o solo espacios no es válido (FR-011); 1000 caracteres es válido y 1001 no para notas de teclado (FR-012); una nota de voz no tiene límite
- [X] T038 [P] [US2] Escribir `CT/capture/CaptureServiceKeyboardTest.kt`: guardar crea una nota `PENDING` de origen `KEYBOARD` sin `audio_file` y vacía el borrador en la misma transacción; un texto inválido no crea nota ni toca el borrador (FR-010, FR-011, FR-028); si guardar falla por falta de espacio, no se crea la nota y el borrador queda intacto (FR-015)
- [X] T039 [P] [US2] Escribir `CT/capture/DraftRepositoryTest.kt`: guardar y leer el borrador; la tabla nunca tiene más de una fila (FR-028)
- [X] T040 [P] [US2] Escribir `CT/ui/CaptureViewModelKeyboardTest.kt` con tiempo virtual: `canSave` según el texto; el borrador se persiste ~300 ms después de la última tecla y de inmediato en `onAppBackground`; al crear el ViewModel se restaura el borrador; guardar vacía el campo; con el micrófono no disponible o sin permiso, guardar por teclado sigue habilitado (US2-3); un fallo por falta de espacio al guardar muestra `StorageFull` y conserva el texto en el campo (FR-015)

### Implementation for User Story 2

- [X] T041 [P] [US2] Implementar `CM/capture/rules/TextRules.kt` según data-model.md `capture.text` y `capture.source` (reglas de validación) hasta que pase T037
- [X] T042 [P] [US2] Crear `SQ/KeyboardDraft.sq` según data-model.md `keyboard_draft.id`, `keyboard_draft.text` y `keyboard_draft.updated_at` (fila única con `CHECK (id = 1)`; consultas `select`, `upsert` y `clear`)
- [X] T043 [US2] Implementar `CM/capture/DraftRepository.kt` hasta que pase T039
- [X] T044 [US2] Agregar `saveKeyboard(text)` a `CM/capture/CaptureService.kt`: inserta la nota con data-model.md `capture.source` = `KEYBOARD` y `capture.audio_file` nulo, y vacía `keyboard_draft.text` en una sola transacción (research R13); convierte el error de disco lleno de SQLite en `StorageFull` sin cambiar nada; hasta que pase T038
- [X] T045 [US2] Agregar a `CM/ui/CaptureViewModel.kt` `draft`, `canSave`, `onDraftChange` (persistencia con espera de ~300 ms), `onSaveDraft`, la restauración inicial la persistencia inmediata en `onAppBackground` y el aviso `StorageFull` si falla el guardado, hasta que pase T040
- [X] T046 [US2] Crear `CM/ui/CaptureBar.kt` (campo "Escribe una nota…" con máximo de 1000 caracteres, botón "Guardar" deshabilitado cuando `canSave` es falso, y `RecordButton`) e integrarlo en `CM/ui/CaptureScreen.kt`
- [X] T047 [US2] Ejecutar en el teléfono los puntos de US2 de `quickstart.md` §3 (guardar con permiso negado, borrador tras cierre forzado) y anotar los resultados en `specs/001-captura-notas/verificacion-dispositivo.md`

**Checkpoint**: US1 y US2 funcionan cada una por su lado

---

## Phase 5: User Story 3 - Revisar notas en la bandeja de entrada (Priority: P2)

**Goal**: escuchar, editar y descartar (con deshacer) desde la bandeja; estado vacío y "Audio no
disponible".

**Independent Test**: crear dos notas de voz y una de texto; comprobar el orden, reproducir un
audio, editar un texto, descartar y deshacer, y dejar vencer un descarte (US3).

### Tests for User Story 3 ⚠️

- [X] T048 [P] [US3] Escribir `CT/capture/CaptureServiceEditTest.kt`: editar reemplaza el texto y conserva el audio (FR-019); en una nota de teclado se rechaza el vacío y más de 1000 caracteres; en una de voz no hay límite y el vacío deja `text` nulo (FR-012, FR-025); el texto del reconocedor que llega después de una edición no la reemplaza (FR-029)
- [X] T049 [P] [US3] Escribir `CT/capture/DiscardTest.kt`: descartar → `DISCARDED` con `status_changed_at`, fuera de la bandeja; deshacer antes de 5 s → `PENDING` con `status_changed_at` nulo; la purga a los ≥ 5 s borra la fila y el archivo (FR-020, FR-024); un descarte que venció con la app cerrada se purga en `MaintenanceService.run()` al reabrir (US4-6)
- [X] T050 [P] [US3] Escribir `CT/ui/CaptureViewModelInboxTest.kt` con tiempo virtual: `audio` de cada ítem es `Available`, `Unavailable` (archivo faltante o `play()` devuelve false) o `None` (FR-017); descartar la nota que suena detiene el audio y editar no (FR-018); `undo` desaparece a los 5 s y entonces se purga; bandeja vacía → estado vacío (FR-021); cada ítem expone el ícono de su origen y la marca "Sin transcripción" cuando no tiene texto (FR-017)

### Implementation for User Story 3

- [X] T051 [US3] Agregar `editText`, `discard` y `undoDiscard` a `CM/capture/CaptureService.kt` usando `TextRules` y data-model.md `capture.text`, `capture.status` y `capture.status_changed_at`; marcar la nota como editada para cortar la sesión de transcripción (research R7), hasta que pase T048
- [X] T052 [US3] Agregar `purgeDiscarded()` a `CM/capture/MaintenanceService.kt` (borra la fila y el archivo cuando data-model.md `capture.status_changed_at` + 5 s ≤ ahora) e incluirlo en `run()`, hasta que pase T049
- [X] T053 [P] [US3] Implementar `AM/platform/AndroidAudioPlayer.kt` con `MediaPlayer`: `play()` devuelve false si el archivo falta o no se puede abrir; expone `state` como `StateFlow`
- [X] T054 [US3] Agregar a `CM/ui/CaptureViewModel.kt` `onPlay`, `onPause`, `onEdit`, `onConfirmEdit`, `onDiscard` y `onUndo`, el temporizador de 5 s que llama a la purga, y los estados `editing`, `undo` y `player`, hasta que pase T050
- [X] T055 [P] [US3] Crear `CM/ui/InboxItem.kt` (ícono de origen, fecha, texto o "Sin transcripción", botón "Escuchar original"/pausa o "Audio no disponible", editar, descartar)
- [X] T056 [P] [US3] Crear `CM/ui/EditNoteDialog.kt` (límite de 1000 caracteres solo para notas de teclado; confirmar deshabilitado con texto vacío en notas de teclado)
- [X] T057 [US3] Integrar en `CM/ui/CaptureScreen.kt` `InboxItem`, `EditNoteDialog`, el snackbar "Nota descartada · Deshacer", el título "Bandeja (N)" y el estado vacío "No hay notas pendientes"
- [X] T058 [US3] Ejecutar en el teléfono el punto de bandeja de `quickstart.md` §3 (escuchar, pausar, editar, descartar y deshacer) y anotar los resultados en `specs/001-captura-notas/verificacion-dispositivo.md`

**Checkpoint**: US1, US2 y US3 funcionan cada una por su lado

---

## Phase 6: User Story 4 - Conservación del audio (Priority: P3)

**Goal**: borrar el audio 30 días después de procesada la nota y borrar los archivos huérfanos, sin
tocar nunca el texto.

**Independent Test**: con el reloj falso, marcar una nota como procesada, avanzar 29, 30 y 31 días
y ejecutar el mantenimiento (US4).

### Tests for User Story 4 ⚠️

- [X] T059 [P] [US4] Escribir `CT/capture/rules/RetentionPolicyTest.kt`: `PENDING` de 90 días conserva el audio (FR-022); `PROCESSED` de 29 días lo conserva; de exactamente 30 × 24 h y de 31 días lo borra (FR-023)
- [X] T060 [P] [US4] Escribir `CT/capture/MaintenanceCleanupTest.kt`: `run()` borra el archivo y deja `audio_file` nulo sin tocar `text` (FR-025, SC-007); borra los archivos que no pertenecen a ninguna nota pero no el de una nota `RECORDING` (FR-027); ejecutar `run()` dos veces da el mismo resultado

### Implementation for User Story 4

- [X] T061 [P] [US4] Implementar `CM/capture/rules/RetentionPolicy.kt` sobre data-model.md `capture.status` y `capture.status_changed_at` hasta que pase T059
- [X] T062 [US4] Agregar a `CM/capture/CaptureRepository.kt` `markProcessed(id, at)` (lo usan las pruebas y la feature 2) y la consulta de notas `PROCESSED` con audio
- [X] T063 [US4] Agregar `cleanExpiredAudio()` y `deleteOrphanFiles()` a `CM/capture/MaintenanceService.kt` (borran el archivo y dejan data-model.md `capture.audio_file` nulo) y completar `run()` en este orden: recuperar, purgar descartes, limpiar audio y borrar huérfanos (FR-026), hasta que pase T060

**Checkpoint**: las cuatro historias funcionan cada una por su lado

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T064 [P] Escribir `CT/capture/InboxPerformanceTest.kt`: con 500 notas en el driver en memoria, `selectInbox` responde en < 1 s (SC-006, como referencia)
- [X] T065 [P] Crear la carga de 500 notas de prueba, solo en builds de depuración, en `androidApp/src/debug/kotlin/com/yeferess/notasvoz/DebugSeed.kt`, activada con un extra del intent (`adb shell am start ... --ez seed_notes true`)
- [X] T066 Ejecutar `./gradlew :shared:testAndroidHostTest :androidApp:assembleDebug` con todo en verde; comprobar con `aapt dump permissions` que el APK no declara `INTERNET`
- [X] T067 Ejecutar los puntos restantes de `quickstart.md` §3 (500 notas fluidas, nota en < 3 s, 50 cierres forzados para SC-003) y completar `specs/001-captura-notas/verificacion-dispositivo.md` con fecha, modelo del teléfono y versión de Android
- [X] T068 [P] Borrar `AM/platform/PlaceholderPlatform.kt` si ya no se usa y revisar que no quede código de la demo ni dependencias sin uso en `shared/build.gradle.kts` y `gradle/libs.versions.toml` (Principio VIII)

---

## Phase 8: Ajuste posterior — idioma latinoamericano y montos (FR-030, FR-031)

**Purpose**: pedido del usuario del 2026-12-15, tras la verificación en el teléfono, donde el
reconocedor usaba es-ES. Ver spec (Clarifications, FR-030, FR-031) y research R3, R15 y R16.

**Independent Test**: con es-ES instalado, la app no lo usa; "Idioma" permite elegir es-CO,
es-US, es-MX o es-419 y la elección se conserva; "120.000", "120,000", "120 mil" y "ciento
veinte mil" se interpretan como 120000.

### Tests ⚠️

- [X] T069 [P] Pruebas del intérprete de montos (FR-031) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/money/AmountParserTest.kt
- [X] T070 [P] Pruebas de la regla de elección de idioma (orden, es-ES nunca, elección del usuario) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/speech/SpeechLanguagesTest.kt
- [X] T071 [P] Pruebas del servicio de idioma (guardar, Automático, descarga, sin respuesta, sin idioma) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/speech/SpeechLanguageServiceTest.kt
- [X] T072 [P] Prueba de ajustes clave-valor (`data-model.md` `app_setting.key`, `app_setting.value`) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/settings/SettingsRepositoryTest.kt
- [X] T073 [P] Pruebas del selector de idioma en el ViewModel y del idioma pasado al grabador en shared/src/commonTest/kotlin/com/yeferess/notasvoz/ui/CaptureViewModelLanguageTest.kt; adaptar `FakeSpeechModelStatus`, `FakeVoiceRecorder` y `VmEnv`

### Implementation

- [X] T074 [P] Intérprete de montos con `Long` en centésimas (R16) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/money/AmountParser.kt
- [X] T075 Tabla de ajustes y migración 1 → 2 (`data-model.md` `app_setting.key`, `app_setting.value`; R15) en shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/Settings.sq y shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/1.sqm; repositorio en shared/src/commonMain/kotlin/com/yeferess/notasvoz/settings/SettingsRepository.kt
- [X] T076 Regla de elección y servicio de idioma en shared/src/commonMain/kotlin/com/yeferess/notasvoz/speech/SpeechLanguages.kt y shared/src/commonMain/kotlin/com/yeferess/notasvoz/speech/SpeechLanguageService.kt
- [X] T077 Contratos nuevos: `SpeechModelStatus.availability`/`requestDownload(language)` y `VoiceRecorder.start(audioFile, language, listener)` en shared/src/commonMain/kotlin/com/yeferess/notasvoz/platform/; `CaptureService` recibe el idioma; iOS en shared/src/iosMain/kotlin/com/yeferess/notasvoz/platform/IosPlatform.kt
- [X] T078 Android: `checkRecognitionSupport` por idioma y `triggerModelDownload(language)` en shared/src/androidMain/kotlin/com/yeferess/notasvoz/platform/AndroidSpeechModelStatus.kt; el grabador usa el idioma recibido (o no crea reconocedor si es `null`) en shared/src/androidMain/kotlin/com/yeferess/notasvoz/platform/AndroidVoiceRecorder.kt
- [X] T079 ViewModel y UI: botón "Idioma", selector y textos en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/CaptureViewModel.kt, shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/CaptureScreen.kt, shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/LanguagePickerDialog.kt y shared/src/commonMain/composeResources/values/strings.xml; armado en shared/src/commonMain/kotlin/com/yeferess/notasvoz/AppContainer.kt
- [X] T080 Verificación en el teléfono (quickstart §3, puntos de FR-030 y migración) registrada en specs/001-captura-notas/verificacion-dispositivo.md

---

## Dependencies & Execution Order

### Phase Dependencies

- **Fase 8 (ajuste posterior)**: depende de la feature completa (fases 1–7). Sus pruebas (T069–T073) van antes de su implementación (T074–T079); T080 al final.

- **Setup (Phase 1)**: sin dependencias. T005 depende de T001–T004.
- **Foundational (Phase 2)**: depende de Setup; bloquea todas las historias.
- **US1 (Phase 3)** y **US2 (Phase 4)**: dependen solo de Foundational y no dependen entre sí. Si
  se hacen en paralelo, comparten `CaptureService.kt`, `CaptureViewModel.kt` y `CaptureScreen.kt`:
  hay que coordinar esos archivos.
- **US3 (Phase 5)**: depende de Foundational. Para probarla en el teléfono hace falta crear notas,
  así que conviene tener US1 o US2. Usa `MaintenanceService.kt`, que crea T030 (US1); si se hace
  antes que US1, T052 crea ese archivo.
- **US4 (Phase 6)**: depende de Foundational y de `MaintenanceService.kt`, que crea T030 (US1).
  Si se hace antes de US1, T063 crea ese archivo.
- **Polish (Phase 7)**: depende de las historias que se quieran entregar.

### User Story Dependencies

```text
Setup ─► Foundational ─┬─► US1 (P1) 🎯 ─┐
                       ├─► US2 (P1) ────┼─► US3 (P2) ─► Polish
                       └────────────────┴─► US4 (P3) ─┘
```

### Within Each User Story

- Las pruebas primero (deben fallar), luego reglas → servicio → ViewModel → UI → nativo → verificación
  en el teléfono.
- Una tarea "hasta que pase Txxx" termina cuando esa prueba está en verde.

### Parallel Opportunities

- Setup: T003 y T004.
- Foundational: T006–T011, T018 y T019 (archivos distintos); cuando terminen T010 y T012, T013,
  T016 y T017 entre sí.
- US1: T024–T027 (pruebas); T028, T033 y T034 junto con el resto.
- US2: T037–T040 (pruebas); T041 y T042.
- US3: T048–T050 (pruebas); T053, T055 y T056.
- US4: T059 y T060 (pruebas); T061.
- Polish: T064, T065 y T068.

---

## Parallel Example: User Story 1

```bash
# Pruebas de US1 en paralelo:
Task: "RecordingRulesTest en CT/capture/rules/RecordingRulesTest.kt"
Task: "CaptureServiceVoiceTest en CT/capture/CaptureServiceVoiceTest.kt"
Task: "MaintenanceRecoveryTest en CT/capture/MaintenanceRecoveryTest.kt"
Task: "CaptureViewModelVoiceTest en CT/ui/CaptureViewModelVoiceTest.kt"

# Código nativo en paralelo con el núcleo común:
Task: "AndroidVoiceRecorder en AM/platform/AndroidVoiceRecorder.kt"
Task: "AndroidSpeechModelStatus en AM/platform/AndroidSpeechModelStatus.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 (Setup) y Phase 2 (Foundational).
2. Phase 3 (US1), empezando por T033 en el teléfono lo antes posible: es el riesgo principal
   (que el reconocedor local acepte el audio, research R1).
3. **Parar y validar**: T036 en el teléfono real.

### Incremental Delivery

1. Setup + Foundational → la app abre con la bandeja.
2. US1 → captura por voz confiable (MVP).
3. US2 → captura por teclado con borrador.
4. US3 → escuchar, editar, descartar.
5. US4 → limpieza del audio.
6. Polish → rendimiento, verificación completa y limpieza.

### Notes

- [P] = archivos distintos y sin dependencias pendientes.
- Hacer un commit después de cada tarea o grupo lógico.
- La feature está terminada solo con `commonTest` en verde **y** `verificacion-dispositivo.md`
  completo (Principio VII).
- Las pruebas de `iosTest` se ejecutarán cuando haya Mac (feature 6); hoy basta con que el código
  común compile para iOS.
