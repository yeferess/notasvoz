# Contrato: interfaces de plataforma (commonMain ↔ nativo)

Principio VI: el núcleo (`shared/commonMain`) solo conoce estas interfaces. Android las implementa
en `androidMain`; iOS tiene implementaciones mínimas en `iosMain` hasta la feature 6. En
`commonTest` se usan dobles falsos. Firmas orientativas: el nombre y la semántica son el contrato,
no la sintaxis exacta.

## `VoiceRecorder`

Graba del micrófono a un archivo WAV y, a la vez, entrega texto del reconocedor local.

```kotlin
interface VoiceRecorder {
    val isAvailable: Boolean                       // false en iOS (por ahora) o sin micrófono
    // Empieza a escribir el WAV y transcribe en `language` (p. ej. "es-CO"); null = sin transcribir
    fun start(audioFile: String, language: String?, listener: VoiceRecorderListener)
    fun stop(): RecordingResult                    // cierra el WAV; devuelve la duración real
    fun cancel()                                   // detiene y borra el archivo
}

interface VoiceRecorderListener {
    fun onTranscript(text: String, isFinal: Boolean)   // parciales y final; puede llegar tras stop()
    fun onTranscriptionUnavailable(reason: TranscriptionIssue)  // sin idioma local, error, etc.
    fun onInterrupted(cause: InterruptionCause)    // llamada, foco de audio perdido, micrófono
                                                   // tomado, permiso revocado, almacenamiento lleno
}

data class RecordingResult(val durationMs: Long)
```

Garantías que debe cumplir la implementación Android:
- Escribe el PCM al archivo y lo vacía a disco al menos cada 200 ms (R4).
- Usa **solo** `SpeechRecognizer.createOnDeviceSpeechRecognizer` (R1). Nunca abre conexiones de red.
- Un fallo del reconocedor **no** detiene la grabación: solo dispara `onTranscriptionUnavailable`.
- `stop()` retorna en < 200 ms; el texto final puede llegar hasta 5 s después vía `onTranscript`.
- `start()` lanza un error tipado (`MicrophoneUnavailable`, `PermissionDenied`, `StorageFull`) que
  el núcleo traduce a mensajes de la UI.

## `SpeechModelStatus`

```kotlin
interface SpeechModelStatus {
    // Estado de cada idioma pedido: INSTALLED, DOWNLOADING, DOWNLOADABLE o UNSUPPORTED.
    // Mapa vacío = no se pudo consultar (el núcleo conserva el último idioma conocido).
    suspend fun availability(languages: List<String>): Map<String, LanguageAvailability>
    fun requestDownload(language: String)          // pide la descarga (no bloquea)
}
```

Qué idioma se usa lo decide el núcleo (`SpeechLanguages` y `SpeechLanguageService`, FR-030 y
research R3), no la plataforma. En Android la implementación usa `checkRecognitionSupport`
(instalados, `pending` y `supported`) y `triggerModelDownload`; en iOS responde `UNSUPPORTED`
hasta la feature 6.

## `AudioFileStore`

Operaciones de archivo que el núcleo necesita sin depender de una librería de E/S.

```kotlin
interface AudioFileStore {
    fun newFileName(captureId: Long): String       // "capture_<id>.wav"
    fun exists(fileName: String): Boolean
    fun sizeBytes(fileName: String): Long
    fun repairWavHeader(fileName: String)          // usa WavHeader (commonMain) para reescribir tamaños
    fun delete(fileName: String)                   // idempotente
    fun listAll(): List<String>                    // para borrar huérfanos
}
```

La lógica de la cabecera WAV (`WavHeader.build(dataBytes)`, `WavHeader.durationMs(fileBytes)`) es
Kotlin puro en `commonMain`; la implementación nativa solo lee y escribe bytes.

## `AudioPlayer`

```kotlin
interface AudioPlayer {
    val state: StateFlow<PlayerState>              // Idle, Playing(fileName), Paused(fileName)
    fun play(fileName: String): Boolean            // false si el archivo falta o no se puede abrir
                                                   // → la UI muestra "Audio no disponible"
    fun pause()
    fun stop()
}
```

## `MicPermission`

Agregada al implementar: el ViewModel necesita saber si hay permiso de micrófono y pedirlo al
primer intento de grabar (FR-009) sin depender de Android.

```kotlin
interface MicPermission {
    fun isGranted(): Boolean
    fun request()          // muestra el diálogo del sistema; el usuario vuelve a presionar
}
```

En Android la implementa `MainActivity.ActivityMicPermission` con `RequestPermission`; en iOS
responde `false` hasta la feature 6.

## `Clock`

Se usa `kotlin.time.Clock` (stdlib). En pruebas, un reloj falso que se avanza a mano.

## Base de datos

`expect class DatabaseDriverFactory { fun create(): SqlDriver }` con `actual` en `androidMain`
(`AndroidSqliteDriver`) e `iosMain` (`NativeSqliteDriver`). En pruebas,
`expect fun createTestDriver(): SqlDriver` (en memoria).
