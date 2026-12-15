# Research — Captura de notas (feature 001)

Fase 0 de `/speckit-plan`. Resuelve las incógnitas técnicas de la spec y del Technical Context.
Insumo base: `docs/plan-consolidado.md`. Si algo aquí contradice la constitución, manda la
constitución.

## R1. Grabar audio y transcribir en el dispositivo al mismo tiempo (Android)

- **Decision**: una sola fuente de micrófono (`AudioRecord`, PCM 16 kHz mono 16 bit). Cada bloque
  leído se escribe en el archivo de audio de la nota y se reenvía al reconocedor por una tubería
  (`ParcelFileDescriptor.createPipe()`) usando `RecognizerIntent.EXTRA_AUDIO_SOURCE` (+
  `EXTRA_AUDIO_SOURCE_ENCODING/SAMPLING_RATE/CHANNEL_COUNT`). El reconocedor se crea **solo** con
  `SpeechRecognizer.createOnDeviceSpeechRecognizer(...)`, en el idioma que decide R3 (FR-030), con
  `EXTRA_PARTIAL_RESULTS = true`.
- **Rationale**: Android no deja que dos componentes abran el micrófono a la vez de forma fiable.
  Si el reconocedor abre el micrófono, la app no obtiene el audio, y FR-002 exige guardarlo. Pasar
  el mismo PCM al reconocedor cumple a la vez FR-002 (audio) y FR-003 (transcripción local), y el
  reconocedor local garantiza que el audio no salga del teléfono (Principio III).
- **Alternatives considered**:
  - `SpeechRecognizer` normal + `MediaRecorder` en paralelo: conflicto de micrófono; además el
    reconocedor por defecto puede usar la nube (viola el Principio III).
  - `EXTRA_PREFER_OFFLINE`: es solo una sugerencia; no garantiza que el audio no salga.
  - `EXTRA_GET_AUDIO` (devolver el audio desde el reconocedor): no documentado ni estable.
  - Whisper local: fuera de alcance; feature futura (ver Assumptions de la spec).
- **Riesgo a verificar en dispositivo real** (lista de verificación, quickstart §3): que el
  reconocedor local de tu teléfono acepte `EXTRA_AUDIO_SOURCE` con PCM 16 kHz y entregue resultados
  parciales. Si no lo hace, la nota se guarda igual con audio y "sin transcripción" (FR-004): la
  captura nunca se bloquea.
- **Resultado (2026-12-15, Redmi 15, Android 16)**: verificado. El reconocedor local de Google
  (SODA, `es-ES` sin conexión) acepta el PCM por la tubería y entrega parciales y final. Hizo falta:
  (1) declarar `<queries>` para `android.speech.RecognitionService` en el manifiesto (sin eso
  Android 11+ oculta el servicio a la app); (2) mantener abierto el extremo de lectura de la tubería
  hasta destruir el reconocedor, porque `startListening()` empaqueta el descriptor de forma
  asíncrona; (3) `EXTRA_SEGMENTED_SESSION = EXTRA_AUDIO_SOURCE` para que reconozca todo el audio y
  no solo hasta el primer silencio. Ver `verificacion-dispositivo.md`.

## R2. Versión mínima de Android

- **Decision**: subir `minSdk` de 24 a **33 (Android 13)**. Confirmado por el usuario el 2026-12-14.
- **Rationale**: `EXTRA_AUDIO_SOURCE`, `SpeechRecognizer.checkRecognitionSupport(...)` y
  `triggerModelDownload(...)` existen desde API 33; `createOnDeviceSpeechRecognizer` desde API 31.
  Sin ellos no se puede garantizar FR-003 ni el Principio III. El alcance actual es uso propio; la
  publicación (feature 7) puede revisar este piso.
- **Alternatives considered**: mantener 24 con ramas por versión (en < 33 grabar sin transcribir):
  más código y más casos de prueba para teléfonos que hoy no se usan (Principio VIII).

## R3. Paquete de idioma sin conexión

- **Decision** (revisada el 2026-12-15, FR-030): solo español de Latinoamérica, en el orden
  es-CO, es-US, es-MX, es-419. Al abrir la app y al volver a primer plano se llama a
  `SpeechRecognizer.checkRecognitionSupport` (Android 13+) una vez y se clasifica cada idioma de
  la lista: instalado, descargándose (`pending`), descargable (`supported`) o no disponible.
  - La regla de elección es código común puro (`SpeechLanguages.choose`): la elección del usuario
    si su teléfono la admite; si no, el primero instalado, luego el que se descarga, luego el
    primero descargable. es-ES y cualquier otro idioma se ignoran aunque estén instalados.
  - Si el idioma en uso es descargable, aviso no bloqueante con "Descargar", que llama a
    `triggerModelDownload` para ese idioma. Elegir en ajustes un idioma no instalado también
    pide su descarga.
  - La elección del usuario (`speech_language`) y el último idioma usado
    (`speech_language_last`) se guardan en la tabla `app_setting`. El segundo sirve para no grabar
    sin transcripción mientras la consulta al teléfono responde (tarda hasta 3 s) o si no
    responde.
  - Sin ningún idioma de la lista, el grabador recibe `language = null` y graba sin reconocedor:
    la nota queda "sin transcripción" (FR-004).
- **Rationale**: Principio II (ningún paso obligatorio) + Principio III (nunca la nube). El
  usuario pidió español latinoamericano; en el Redmi 15 de desarrollo el reconocedor tenía
  instalados `en-US` y `es-ES`, y de español solo ofrecía descargar `es-US`.
- **Alternatives considered**:
  - Usar es-ES mientras se descarga el latinoamericano: rechazado por el usuario.
  - Guardar el idioma en `SharedPreferences` de Android: rechazado porque los ajustes son lógica
    del núcleo (Principio VI) y la tabla en la base común se prueba en `commonTest`.

## R4. Formato y escritura del audio

- **Decision**: **WAV PCM 16 kHz mono 16 bit**, escrito de forma incremental. Al iniciar se escribe
  la cabecera con tamaños provisionales; cada bloque de PCM se agrega y se vacía a disco (`flush`)
  aproximadamente cada 200 ms; al terminar se corrigen los tamaños de la cabecera. Si la app muere a
  mitad de grabación, al reabrir se repara la cabecera a partir del tamaño real del archivo.
  Archivos en el almacenamiento privado de la app: `files/audio/capture_<id>.wav`. Confirmado por
  el usuario el 2026-12-14.
- **Rationale**: Principio I. Un WAV parcial sigue siendo recuperable; un contenedor comprimido
  (Ogg/Opus con `MediaMuxer`) queda inservible si el proceso muere antes de cerrarlo. La lógica de
  cabecera y reparación es Kotlin puro (`commonMain`) y se prueba en `commonTest`.
- **Costo**: 32 KB/s → ~256 KB por nota de 8 s; 300 notas ≈ 77 MB mientras conserven audio. Es
  aceptable para uso propio. La regla de 30 días (FR-023) acota el crecimiento una vez exista el
  procesamiento (feature 2).
- **Alternatives considered**: Opus 16 kbps (del plan consolidado), codificado en vivo o
  transcodificado después. Se **pospone**: agrega `MediaCodec` + `MediaMuxer`, un paso en segundo
  plano y más modos de fallo. Se revisará en la feature 7 (copia y publicación) o antes si el
  espacio molesta.

## R5. Persistencia

- **Decision**: **SQLDelight 2.4.1** (`app.cash.sqldelight`), una tabla `capture` (ver
  `data-model.md`), extensiones de corrutinas para observar la bandeja como `Flow`. Drivers:
  `android-driver` (app), `native-driver` (iOS), `sqlite-driver` (pruebas JVM en
  `androidHostTest`).
- **Rationale**: ya decidido en el plan consolidado; SQL tipado, migraciones versionadas y soporte
  KMP. Escrituras atómicas en SQLite: la nota existe o no existe, sin estados a medias.
- **Alternatives considered**: Room KMP (otra dependencia y otro modelo, sin ventaja aquí);
  archivos JSON (sin transacciones ni consultas ordenadas).

## R6. Cuándo nace la fila de una nota de voz

- **Decision**: la fila se crea **al empezar a grabar**, con estado `RECORDING` y la ruta del audio.
  Al soltar (≥ 0,5 s), al cortarse a los 60 s o al interrumpirse, pasa a `PENDING`. Si se cancela o
  dura < 0,5 s, se borran fila y archivo. Al abrir la app, toda fila `RECORDING` (proceso muerto a
  mitad de grabación) se recupera: si el audio dura ≥ 0,5 s se repara y pasa a `PENDING`; si no, se
  borra.
- **Rationale**: FR-008 incluso si el sistema mata el proceso sin aviso (batería, cierre forzado).
  Guardar al soltar se reduce a cerrar el archivo y actualizar un campo: muy por debajo de 1 s
  (SC-002).

## R7. Transcripción que llega tarde y ediciones

- **Decision**: los resultados parciales y el final se escriben en `text` de la nota mientras la
  sesión de reconocimiento esté viva (hasta 5 s después de soltar). Si el usuario edita la nota
  antes, la sesión deja de escribir (la edición manda). Si no llega texto, `text` queda `NULL` =
  "sin transcripción". Sin reintentos (Clarifications Q2).

## R8. Borrado diferido al descartar ("Deshacer" de 5 s)

- **Decision**: descartar pone `status = DISCARDED` y `status_changed_at = ahora`; la nota sale de
  la bandeja. "Deshacer" la devuelve a `PENDING`. Una purga borra fila + audio cuando
  `ahora ≥ status_changed_at + 5 s`. La purga corre al vencer el plazo (temporizador en memoria) y
  también al abrir la app.
- **Rationale**: si la app se cierra dentro de los 5 s, el borrado definitivo igual ocurre en la
  próxima apertura: nunca queda una nota descartada "zombie".

## R9. Limpieza diaria del audio (FR-023, FR-026)

- **Decision**: rutina de mantenimiento en `commonMain` que corre **cada vez que la app se abre o
  vuelve al primer plano** (sin grabación en curso). Hace: (1) recuperar `RECORDING`, (2) purgar
  `DISCARDED` vencidas, (3) borrar el audio de `PROCESSED` con `status_changed_at + 30 días ≤
  ahora`. Es idempotente y son consultas indexadas sobre una tabla pequeña, así que no hace falta
  limitarla a una vez al día ni guardar la fecha de la última ejecución.
- **Rationale**: FR-026 dice "al menos una vez al día mientras la app se use"; no hace falta
  despertar la app en segundo plano. Todo es lógica común testeable con reloj falso.
- **Alternatives considered**: WorkManager (dependencia nueva y código solo Android, sin beneficio
  para esta regla; Principio VIII).

## R10. Inyección de dependencias, navegación y fechas

- **Decision**:
  - Sin Koin en esta feature: un `AppContainer` manual creado en `MainActivity` (y en
    `MainViewController` para iOS) que arma repositorio, servicios y ViewModel.
  - Sin librería de navegación: una sola pantalla (captura + bandeja).
  - Tiempo: `kotlin.time.Clock`/`Instant` de la librería estándar para marcas de tiempo (epoch ms en
    la base). **kotlinx-datetime 0.8.0** solo para mostrar fecha y hora local en la bandeja
    (zona del dispositivo, por defecto America/Bogota).
  - **kotlinx-coroutines 1.11.0** explícito (`core` y `test`) para el ViewModel y sus pruebas.
- **Rationale**: Principio VIII. Koin y la navegación se justificarán cuando haya varias pantallas
  (feature 3).

## R11. iOS en esta feature

- **Decision**: el código común compila para iOS; las interfaces de plataforma tienen en `iosMain`
  implementaciones mínimas (grabar no disponible → la UI solo ofrece teclado). Las reales llegan en
  la feature 6.
- **Rationale**: Principio VI (mismo núcleo) sin adelantar trabajo de la feature 6. Las pruebas de
  `commonTest` corren también en iOS (`iosTest`) cuando haya Mac.

## R13. Borrador de teclado (FR-028)

- **Decision**: tabla `keyboard_draft` de una sola fila en la misma base SQLite. El ViewModel
  guarda el texto ~300 ms después de la última tecla y, sin esperar, cuando la app pasa a segundo
  plano. Al guardar la nota, en una misma transacción se inserta la nota y se vacía el borrador.
- **Rationale**: Principio I con cero dependencias nuevas; la transacción evita que el texto quede
  a la vez como nota y como borrador. Un cierre forzado puede perder como máximo las últimas
  teclas de esos ~300 ms.
- **Alternatives considered**: `SharedPreferences`/DataStore (otra vía de persistencia y otra
  dependencia); guardar en cada tecla (escrituras innecesarias).

## R14. Audio faltante o dañado (FR-017)

- **Decision**: la bandeja muestra "Escuchar original" si `audio_file` no es nulo y el archivo
  existe. Si el archivo no existe, o el reproductor falla al abrirlo, se muestra "Audio no
  disponible". La nota nunca se modifica ni se borra por esto.

## R12. Estrategia de pruebas

- **Decision**:
  - `commonTest`: reglas de texto, umbral de 0,5 s, corte a 60 s, máquina de estados, orden de la
    bandeja, edición, descarte + deshacer + purga, recuperación de `RECORDING`, limpieza de 30 días,
    cabecera WAV y su reparación. Con reloj falso, almacén de archivos falso y grabador falso.
  - Base de datos en pruebas: `expect fun createTestDriver()` en `commonTest`, con `actual` en
    `androidHostTest` (driver JDBC en memoria) e `iosTest` (driver nativo en memoria).
  - Dispositivo real: lista de verificación en `quickstart.md` §3 (micrófono, cierre forzado,
    modo avión, reconocedor local, permiso negado, llamada entrante).
  - Evals de IA: no aplican (no hay IA en esta feature).

## R15. Ajustes y migración de la base (FR-030)

- **Decision**: tabla `app_setting(key, value)` en la misma base SQLDelight y primera migración
  (`1.sqm`, versión 1 → 2) que solo crea esa tabla. Android aplica la migración al abrir la base
  (`AndroidSqliteDriver`), sin tocar las notas.
- **Rationale**: la feature ya estaba instalada con datos reales; un cambio de esquema sin
  migración obligaba a borrar los datos de la app. Verificado en el teléfono: 561 notas intactas
  tras pasar a la versión 2.
- **Alternatives considered**: una tabla por ajuste (más esquema sin beneficio con un solo
  ajuste); `SharedPreferences` (ver R3).

## R16. Intérprete de montos (FR-031)

- **Decision**: `money/AmountParser.parse(texto): Long?` en código común, sin dependencias.
  - Cifras con separador de miles `.` o `,` en grupos de tres ("120.000", "120,000",
    "1.250.000"), o sin separador.
  - Palabras en español hasta "millones" (incluye "veintiún", "doscientas", "y").
  - "mil" y "millón/millones" como multiplicadores; los decimales ("1,5", "2.5") se aceptan solo
    antes de ellos.
  - Ignora "$", "peso(s)", "cop", "de", mayúsculas y tildes.
  - Calcula en centésimas con `Long` (nunca `Double`, Principio IV) y devuelve unidades enteras;
    `null` si no es un monto entero positivo.
- **Rationale**: el usuario pidió adelantar las pruebas de los formatos que produce el
  reconocedor ("12.000") y los que se dicen ("120 mil", "ciento veinte mil"). En la feature 2 el
  LLM devolverá montos y este intérprete servirá para validarlos y para normalizar frases.
- **Ambigüedad conocida**: "120,000" se lee como miles (formato de EE. UU.) y "12,50" se rechaza,
  porque en pesos colombianos no se usan centavos. Si la feature 2 configura otra moneda, la regla
  se revisa allí.
- **Alternatives considered**: una librería de números en palabras (dependencia nueva sin
  justificación, Principio VIII); `Double` (prohibido por el Principio IV).

