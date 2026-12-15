# Data Model — Captura de notas (feature 001)

Identificadores en inglés (gobernanza de la constitución). El plan consolidado llama a esta tabla
`captura`; en código se llama `capture`. Las columnas de la IA (`ai_json`, `confidence`, estado
"por revisar") **no** se crean ahora: las agrega la feature 2 con una migración (Principio VIII).

## Entidad `capture` (tabla SQLite, SQLDelight)

| Columna | Tipo | Nulo | Descripción |
|---|---|---|---|
| `id` | INTEGER PK AUTOINCREMENT | no | Identificador de la nota |
| `source` | TEXT | no | `VOICE` o `KEYBOARD` |
| `status` | TEXT | no | `RECORDING`, `PENDING`, `PROCESSED`, `DISCARDED` |
| `text` | TEXT | sí | Transcripción o texto escrito. `NULL` en una nota de voz = "sin transcripción" |
| `audio_file` | TEXT | sí | Nombre del archivo dentro de `files/audio/` (p. ej. `capture_42.wav`). `NULL` en notas de teclado o cuando el audio ya se borró |
| `audio_duration_ms` | INTEGER | sí | Duración del audio grabado (solo voz) |
| `created_at` | INTEGER | no | Momento de captura, epoch en milisegundos (UTC) |
| `status_changed_at` | INTEGER | sí | Momento en que pasó a `PROCESSED` o `DISCARDED` |

Índice: `capture_status_created ON capture(status, created_at DESC)` para la bandeja y la limpieza.

Modelo de dominio en `commonMain`: `Capture`, `CaptureSource`, `CaptureStatus` (enums), con las
marcas de tiempo como `kotlin.time.Instant`.

## Entidad `keyboard_draft` (tabla SQLite, una sola fila)

| Columna | Tipo | Nulo | Descripción |
|---|---|---|---|
| `id` | INTEGER PK | no | Siempre `1` (`CHECK (id = 1)`) |
| `text` | TEXT | no | Borrador actual (puede ser `""`) |
| `updated_at` | INTEGER | no | Última escritura, epoch ms |

Guardar una nota de teclado = una transacción: `INSERT` en `capture` + `text = ''` en
`keyboard_draft` (FR-028, `research.md` R13).

## Entidad `app_setting` (tabla SQLite, clave-valor)

Creada por la migración `1.sqm` (versión 1 → 2, `research.md` R15).

| Columna | Tipo | Nulo | Descripción |
|---|---|---|---|
| `key` | TEXT PK | no | Nombre del ajuste |
| `value` | TEXT | no | Valor; borrar la fila = valor por defecto |

Claves en uso (FR-030, `research.md` R3):

| Clave | Valores | Significado |
|---|---|---|
| `speech_language` | `es-CO`, `es-US`, `es-MX`, `es-419`; sin fila = Automático | Idioma elegido por el usuario. Un valor fuera de la lista se ignora |
| `speech_language_last` | Los mismos cuatro; sin fila = ninguno | Último idioma usado, para la primera grabación antes de que responda el teléfono. No se muestra al usuario |

## Reglas de validación

| Regla | Origen |
|---|---|
| Nota de teclado: `text.trim()` no vacío y `text.length ≤ 1000` | FR-011, FR-012 |
| Editar nota de teclado: mismas reglas; no se acepta texto vacío | FR-012, Edge Cases |
| Editar nota de voz: sin límite de caracteres; texto vacío o solo espacios → `text = NULL` ("sin transcripción") | FR-012, Edge Cases |
| Nota de voz con `audio_duration_ms < 500` no se guarda (se borran fila y archivo) | FR-005, FR-008 |
| Grabación se corta a `60 000` ms | FR-007 |
| `KEYBOARD` ⇒ `audio_file = NULL` | FR-010 |
| El texto nunca se borra salvo con el descarte definitivo | FR-025 |

## Bandeja de entrada

`status = PENDING`, ordenada por `created_at DESC, id DESC`. Las notas `RECORDING` (grabación en
curso), `DISCARDED` (dentro del plazo de deshacer) y `PROCESSED` no aparecen.

## Transiciones de estado

```text
                 soltar ≥ 0,5 s / corte a 60 s / interrupción ≥ 0,5 s / recuperación ≥ 0,5 s
 (inicio voz) ─► RECORDING ───────────────────────────────────────────────► PENDING
                     │  soltar < 0,5 s / cancelar / recuperación < 0,5 s        ▲  │
                     └──────────────► [borrada: fila + archivo]                  │  │ descartar
                                                                       deshacer │  ▼
 (guardar teclado) ──────────────────────────────────────────► PENDING    DISCARDED
                                                                               │ ahora ≥ status_changed_at + 5 s
                                                                               ▼
                                                              [borrada: fila + archivo]

 PENDING ──(feature 2; en esta feature solo en pruebas)──► PROCESSED
 PROCESSED ── ahora ≥ status_changed_at + 30 días ──► audio_file = NULL (archivo borrado; texto intacto)
```

| Desde | Evento | Hacia | Efectos |
|---|---|---|---|
| — | Empieza a grabar | `RECORDING` | Fila nueva, `audio_file` asignado, WAV abierto |
| `RECORDING` | Soltar / 60 s / interrupción, duración ≥ 500 ms | `PENDING` | Cabecera WAV cerrada, `audio_duration_ms` guardado |
| `RECORDING` | Soltar < 500 ms o cancelar | (borrada) | Fila y archivo eliminados |
| `RECORDING` | Al abrir la app (proceso murió) | `PENDING` o (borrada) | Cabecera reparada según tamaño real; misma regla de 500 ms |
| — | Guardar texto válido | `PENDING` | Fila nueva `KEYBOARD` |
| `PENDING` | Editar texto | `PENDING` | `text` reemplazado (validación según `source`) |
| `PENDING` | Descartar | `DISCARDED` | `status_changed_at = ahora` |
| `DISCARDED` | Deshacer (< 5 s) | `PENDING` | `status_changed_at = NULL` |
| `DISCARDED` | Purga (≥ 5 s) | (borrada) | Fila y archivo eliminados |
| `PENDING` | Procesar (feature 2) | `PROCESSED` | `status_changed_at = ahora` |
| `PROCESSED` | Limpieza (≥ 30 × 24 h) | `PROCESSED` | Archivo borrado, `audio_file = NULL` |
| `RECORDING`/`PENDING` | Texto del reconocedor (parcial o final) | sin cambio | `text` = último texto recibido, salvo que el usuario ya haya editado la nota (FR-029) |

## Audio en disco

- Carpeta: almacenamiento privado de la app, `files/audio/`. No requiere permisos de
  almacenamiento y no es visible para otras apps (Principio III).
- Formato: WAV PCM 16 kHz, mono, 16 bit (ver `research.md` R4). Cabecera de 44 bytes.
- Un archivo de audio sin fila que lo referencie (huérfano) se borra en el mantenimiento.

## Montos (sin tabla en esta feature)

`AmountParser.parse(texto): Long?` devuelve unidades enteras de la moneda (pesos), calculadas con
`Long` en centésimas; nunca `Double`/`Float` (Principio IV, FR-031, `research.md` R16). La feature 2
define dónde y cómo se guardan los montos.

