# Implementation Plan: Captura de notas

**Branch**: `001-captura-notas` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-captura-notas/spec.md`

## Summary

El usuario registra notas por voz (mantener presionado, máximo 60 s) o por teclado (máximo 1000
caracteres). Cada nota se guarda en SQLite en el teléfono **en el instante**: la fila de una nota de
voz nace al empezar a grabar, y el audio se escribe como WAV incremental para que sobreviva a un
cierre forzado. La transcripción se hace solo con el reconocedor local de Android, que recibe el
mismo audio que se graba. Las notas pendientes se muestran en una bandeja (escuchar, editar,
descartar con "Deshacer" de 5 s). Un mantenimiento al abrir la app recupera grabaciones
interrumpidas, purga descartes vencidos y borra el audio de notas procesadas hace ≥ 30 días.

**Ajuste del 2026-12-15, posterior a la implementación**:
- El reconocedor usa solo español de Latinoamérica: es-CO, es-US, es-MX y es-419, en ese orden.
  El usuario puede cambiarlo en "Idioma", y la elección se guarda en la tabla `app_setting`, que
  se crea con la primera migración de la base (FR-030; research R3 y R15).
- Se adelanta el intérprete de montos de la feature 2, con sus pruebas (FR-031, R16).

## Technical Context

**Language/Version**: Kotlin 2.5.0 (Kotlin Multiplatform), Compose Multiplatform 1.13.0, AGP 9.3.1,
JVM target 11

**Primary Dependencies**: existentes en el esqueleto (Compose MP, Material 3, lifecycle-viewmodel).
Nuevas: SQLDelight 2.4.1 (+ coroutines-extensions, android/native/sqlite drivers),
kotlinx-coroutines 1.11.0 (core + test), kotlinx-datetime 0.8.0. APIs del sistema Android:
`AudioRecord`, `SpeechRecognizer` (on-device), `MediaPlayer`

**Storage**: SQLite vía SQLDelight (tablas `capture` y `keyboard_draft`); audio WAV en el
almacenamiento privado de la app (`files/audio/`)

**Testing**: `kotlin.test` + `kotlinx-coroutines-test` en `commonTest` (corre en `androidHostTest`
JVM e `iosTest`); lista de verificación en dispositivo real (`quickstart.md` §3)

**Target Platform**: Android 13+ (minSdk 33, sube desde 24 — ver research R2). iOS compila con
implementaciones mínimas; funcionalidad iOS en la feature 6

**Project Type**: mobile-app (KMP: `:shared` + `:androidApp` + `iosApp/`)

**Performance Goals**: nota guardada < 1 s tras soltar/guardar (SC-002); bandeja con 500 notas
abre < 1 s (SC-006); captura completa < 3 s desde la app abierta (SC-001)

**Constraints**: 100 % offline; sin permiso `INTERNET`; el audio nunca sale del teléfono; ninguna
nota se pierde ante cierre forzado, falta de red o fallo del reconocedor

**Scale/Scope**: un usuario; ~300 notas/mes; una pantalla; 1 tabla

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principio | Cómo lo cumple este plan | Estado |
|---|---|---|
| I. Ninguna nota se pierde | Fila creada al empezar a grabar; WAV vaciado a disco cada ~200 ms; recuperación de `RECORDING` al abrir; descarte diferido con purga persistente (R4, R6, R8) | ✅ |
| II. Practicidad en la captura | Una sola pantalla que abre directo en captura; sin confirmaciones; la falta del idioma local o del permiso nunca bloquea (R3). Elegir idioma es opcional y está fuera del flujo de captura (botón "Idioma") | ✅ |
| III. Privacidad | Solo reconocedor on-device; la app no declara `INTERNET`; audio en almacenamiento privado; sin telemetría | ✅ |
| IV. Dinero exacto | El intérprete de montos (FR-031) calcula con `Long` en centésimas y devuelve unidades enteras; nunca `Double`/`Float` (R16). No guarda montos ni saldos en esta feature | ✅ |
| V. IA con contrato | No aplica (sin IA); el modelo deja espacio para que la feature 2 agregue sus columnas por migración | N/A |
| VI. Arquitectura | Lógica, datos y UI en `shared/commonMain`; voz, audio y archivos detrás de interfaces (`contracts/platform-interfaces.md`). Las integraciones del sistema se exponen como interfaces comunes con una implementación por plataforma en `androidMain`/`iosMain`; `expect`/`actual` se usa donde el compilador lo exige (driver de base de datos). Esta es la forma adoptada de "interfaces expect/actual" | ✅ |
| VII. Pruebas obligatorias | Cada criterio determinista mapeado a una prueba de `commonTest`; lista de verificación en dispositivo (`quickstart.md`); evals no aplican | ✅ |
| VIII. Simplicidad | 3 dependencias nuevas justificadas abajo; descartados Koin, navegación, WorkManager, Opus, librería de archivos. El ajuste de idioma y el intérprete de montos no agregan dependencias (R15, R16) | ✅ |

**Justificación de dependencias (Principio VIII)**:

| Dependencia | Por qué es necesaria | Alternativa más simple descartada porque |
|---|---|---|
| SQLDelight 2.4.1 | Persistencia transaccional y consultas ordenadas; ya decidida en el plan consolidado | Archivos JSON: sin atomicidad ni consultas; Room: equivalente pero otro modelo |
| kotlinx-coroutines 1.11.0 (core, test) | `Flow` de la bandeja, temporizadores (60 s, 5 s) y pruebas con tiempo virtual | Ya llega transitivamente con Compose; se declara explícita para fijar versión y usar `-test` |
| kotlinx-datetime 0.8.0 | Mostrar fecha/hora local en la bandeja; se reutiliza en features 3 y 4 | `kotlin.time` no convierte a zona horaria local |

**Desviaciones del plan consolidado** (no violan la constitución; se registran para trazabilidad;
revisadas y aprobadas por el usuario el 2026-12-14):
- Audio en WAV en vez de Opus 16 kbps (R4): robustez ante cierre forzado; Opus pospuesto.
- Sin Koin ni WorkManager en esta feature (R9, R10).
- minSdk 33 (R2).
- La tabla se llama `capture` (identificadores en inglés), no `captura`.

**Re-check tras la revisión de confiabilidad (2026-12-15)**: ✅ El borrador de teclado
(FR-028) refuerza el Principio I sin dependencias nuevas (R13). FR-015 documenta la única
excepción al Principio I (falta física de espacio).

**Re-check post-diseño (Fase 1)**: ✅ sin cambios. El diseño de `data-model.md` y los contratos no
introduce dependencias ni abstracciones nuevas fuera de las listadas.

## Project Structure

### Documentation (this feature)

```text
specs/001-captura-notas/
├── plan.md              # Este archivo
├── research.md          # Fase 0
├── data-model.md        # Fase 1
├── quickstart.md        # Fase 1
├── contracts/
│   ├── platform-interfaces.md
│   └── ui-capture-screen.md
├── checklists/
│   ├── requirements.md
│   └── confiabilidad.md
├── verificacion-dispositivo.md   # resultados en el teléfono (Principio VII)
└── tasks.md             # Fase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
gradle/libs.versions.toml                      # + sqldelight, coroutines, datetime; minSdk 33
shared/build.gradle.kts                        # + plugin SQLDelight y dependencias
shared/src/
├── commonMain/
│   ├── sqldelight/com/yeferess/notasvoz/db/
│   │   ├── Capture.sq                         # tabla, índice y consultas
│   │   ├── KeyboardDraft.sq                   # borrador de teclado (FR-028)
│   │   ├── Settings.sq                        # ajustes clave-valor (FR-030)
│   │   └── 1.sqm                              # migración 1 → 2: crea app_setting (R15)
│   ├── composeResources/values/strings.xml    # textos de la UI en español
│   └── kotlin/com/yeferess/notasvoz/
│       ├── App.kt                             # raíz Compose (reemplaza la demo)
│       ├── AppContainer.kt                    # armado manual de dependencias
│       ├── capture/
│       │   ├── model/                         # Capture, CaptureSource, CaptureStatus
│       │   ├── rules/                         # TextRules, RecordingRules, RetentionPolicy
│       │   ├── CaptureRepository.kt           # acceso SQLDelight
│       │   ├── DraftRepository.kt             # borrador de teclado (FR-028)
│       │   ├── CaptureService.kt              # grabar, guardar, editar, descartar, deshacer
│       │   └── MaintenanceService.kt          # recuperación, purga, limpieza de audio, huérfanos
│       ├── audio/
│       │   └── WavHeader.kt                   # cabecera y duración (Kotlin puro)
│       ├── speech/
│       │   ├── SpeechLanguages.kt             # orden es-CO/es-US/es-MX/es-419 y regla de elección
│       │   └── SpeechLanguageService.kt       # consulta, elección guardada, descarga (FR-030)
│       ├── settings/
│       │   └── SettingsRepository.kt          # tabla app_setting
│       ├── money/
│       │   └── AmountParser.kt                # "120.000", "120 mil", "ciento veinte mil" (FR-031)
│       ├── platform/                          # VoiceRecorder, SpeechModelStatus, AudioFileStore,
│       │                                      # AudioPlayer, DatabaseDriverFactory (expect)
│       └── ui/
│           ├── CaptureViewModel.kt
│           ├── CaptureScreen.kt               # bandeja + barra de captura
│           ├── CaptureBar.kt                  # campo de texto + Guardar + RecordButton
│           ├── RecordButton.kt                # mantener presionado / cancelar
│           ├── InboxItem.kt                   # ítem de la bandeja
│           ├── EditNoteDialog.kt              # edición del texto
│           ├── LanguagePickerDialog.kt        # elegir el español del reconocedor (FR-030)
│           └── DateLabels.kt                  # "hoy 10:42" / "12 dic 18:05"
├── commonTest/kotlin/com/yeferess/notasvoz/
│   ├── fakes/                                 # FakeClock, FakeVoiceRecorder, FakeAudioFileStore...
│   ├── TestDriver.kt                          # expect fun createTestDriver()
│   ├── capture/                               # pruebas de servicio, reglas, mantenimiento
│   ├── audio/WavHeaderTest.kt
│   ├── speech/                                # elección de idioma y servicio (FR-030)
│   ├── settings/SettingsRepositoryTest.kt
│   ├── money/AmountParserTest.kt              # FR-031
│   └── ui/CaptureViewModelTest.kt
├── androidMain/kotlin/com/yeferess/notasvoz/platform/
│   ├── AndroidVoiceRecorder.kt                # AudioRecord + WAV + SpeechRecognizer on-device
│   ├── AndroidSpeechModelStatus.kt            # checkRecognitionSupport / triggerModelDownload
│   ├── AndroidAudioFileStore.kt
│   ├── AndroidAudioPlayer.kt                  # MediaPlayer
│   └── DatabaseDriverFactory.android.kt
├── androidHostTest/kotlin/.../TestDriver.jvm.kt   # sqlite-driver en memoria
├── iosMain/kotlin/com/yeferess/notasvoz/platform/ # implementaciones mínimas (feature 6)
└── iosTest/kotlin/.../TestDriver.ios.kt           # native-driver en memoria
androidApp/
├── src/main/AndroidManifest.xml               # + RECORD_AUDIO; sin INTERNET
├── src/main/kotlin/com/yeferess/notasvoz/MainActivity.kt   # crea AppContainer, permisos, ciclo de vida
└── src/debug/kotlin/com/yeferess/notasvoz/DebugSeed.kt     # carga de 500 notas, solo depuración (SC-006)
```

**Structure Decision**: se mantiene la estructura KMP del esqueleto (`:shared` + `:androidApp` +
`iosApp/`). Todo lo testeable vive en `shared/commonMain` organizado por área (`capture`, `audio`,
`platform`, `ui`); el código nativo se limita a `shared/androidMain/platform` y `MainActivity`. Los
archivos de demostración del esqueleto (`Greeting*.kt`, la demo de `App.kt` y sus pruebas) se
reemplazan.

## Complexity Tracking

Sin violaciones de la constitución que justificar.
