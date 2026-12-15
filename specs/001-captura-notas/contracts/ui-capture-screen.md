# Contrato: pantalla de captura y bandeja

Una sola pantalla, la primera al abrir la app (SC-001). Textos de la interfaz en español.

## Distribución

```text
┌──────────────────────────────────────┐
│ Bandeja (N)                 [Idioma] │  ← título con número de notas pendientes; selector de idioma
│ [aviso no bloqueante de voz/permisos]│
│ ┌──────────────────────────────────┐ │
│ │ 🎤 hoy 10:42 · "gasté 12 mil..."  │ │  ← más reciente arriba
│ │ [▶ Escuchar original] [✎] [🗑]    │ │
│ └──────────────────────────────────┘ │
│ ┌──────────────────────────────────┐ │
│ │ ⌨ ayer 18:05 · "transferí 50..."  │ │
│ └──────────────────────────────────┘ │
│              …                       │
├──────────────────────────────────────┤
│ [ Escribe una nota…       ][Guardar] │  ← barra de captura fija abajo
│                (  🎤  )              │  ← mantener presionado para grabar
└──────────────────────────────────────┘
```

## Estado expuesto por `CaptureViewModel`

| Campo | Significado |
|---|---|
| `inbox: List<InboxItem>` | Notas `PENDING`, orden `created_at DESC` |
| `recording: RecordingUi` | `Idle`, `Recording(elapsedMs, liveText, overCancelZone)` |
| `draft: String` | Texto del campo de teclado (máx. 1000); se restaura desde `keyboard_draft` al abrir (FR-028) |
| `canSave: Boolean` | `draft.trim().isNotEmpty()` |
| `banner: Banner?` | `MicPermissionNeeded`, `SpeechModelMissing`, `MicUnavailable`, `StorageFull`, `HoldToRecord` |
| `undo: UndoUi?` | Nota recién descartada, visible 5 s |
| `editing: EditUi?` | Nota abierta para editar, con su límite (1000 si es teclado; sin límite si es voz) |
| `player: PlayerState` | Qué audio suena |
| `languagePicker: LanguagePickerUi?` | Selector de idioma abierto: elección guardada (`null` = Automático), idioma en uso y las cuatro opciones de FR-030 con su estado; las no disponibles en el teléfono se ven deshabilitadas |

`InboxItem`: `id`, `source` (ícono 🎤/⌨), `createdAtLocal` (texto "hoy 10:42" / "12 dic 18:05"),
`text` o la marca "Sin transcripción", `audio`: `None` (teclado o audio vencido), `Available` o
`Unavailable` (archivo faltante o dañado → "Audio no disponible").

## Eventos de la UI → ViewModel

| Evento | Efecto | Requisito |
|---|---|---|
| `onRecordPress` | Pide permiso si falta; si no, detiene cualquier reproducción y empieza a grabar | FR-001, FR-009, FR-018 |
| `onRecordDrag(overCancel)` | Resalta la zona "Cancelar" | FR-006 |
| `onRecordRelease` | Guarda si ≥ 0,5 s (o cancela si está sobre la zona); si < 0,5 s muestra "Mantén presionado para grabar" | FR-002, FR-005, FR-006 |
| (60 s de grabación) | Corte automático y guardado | FR-007 |
| `onAppBackground` durante grabación | Detener y guardar (regla de 0,5 s) | FR-008 |
| `onDraftChange` | Persiste el borrador (~300 ms después de la última tecla) | FR-028 |
| `onSaveDraft` | Guarda nota de teclado y vacía el borrador en una transacción | FR-010–FR-012, FR-028 |
| `onAppBackground` sin grabación | Persiste el borrador de inmediato | FR-028 |
| `onPlay(id)` / `onPause` | Reproduce / pausa el audio; si falla → "Audio no disponible" | FR-017, FR-018 |
| `onEdit(id)` / `onConfirmEdit(text)` | Reemplaza el texto; el texto tardío del reconocedor ya no la pisa | FR-019, FR-029 |
| `onDiscard(id)` / `onUndo` | Descarta (detiene el audio si es la nota que suena) / deshace en 5 s | FR-018, FR-020 |
| `onDownloadSpeechModel` | Pide la descarga del idioma en uso | R3, FR-030 |
| `onOpenLanguagePicker` / `onCloseLanguagePicker` | Abre o cierra el selector de idioma; al abrir vuelve a consultar al teléfono | FR-030 |
| `onSelectLanguage(code?)` | Guarda la elección (`null` = Automático), pide la descarga si falta y la usa desde la siguiente grabación | FR-030 |

## Textos de la interfaz (español)

| Clave | Texto |
|---|---|
| `inbox_title` | Bandeja |
| `inbox_empty` | No hay notas pendientes |
| `no_transcript` | Sin transcripción |
| `listen_original` | Escuchar original |
| `audio_unavailable` | Audio no disponible |
| `hold_to_record` | Mantén presionado para grabar |
| `release_to_cancel` | Suelta aquí para cancelar |
| `draft_hint` | Escribe una nota… |
| `save` | Guardar |
| `discarded` | Nota descartada |
| `undo` | Deshacer |
| `mic_permission_needed` | Para grabar, permite el uso del micrófono en Ajustes. Puedes escribir la nota. |
| `speech_model_missing` | Descarga la voz en español para transcribir sin internet. |
| `download` | Descargar |
| `mic_unavailable` | El micrófono está ocupado. Puedes escribir la nota. |
| `storage_full` | No hay espacio para guardar la nota. |
| `language_button` | Idioma |
| `language_title` | Idioma de la voz |
| `language_auto` | Automático |
| `language_auto_detail` | Usa el primero disponible: Colombia, Estados Unidos, México, Latinoamérica |
| `language_in_use` | En uso: %1$s |
| `language_none` | ninguno (las notas se guardan sin transcripción) |
| `lang_es_co` / `lang_es_us` / `lang_es_mx` / `lang_es_419` | Español (Colombia) / (Estados Unidos) / (México) / (Latinoamérica) |
| `availability_installed` / `_downloading` / `_downloadable` / `_unsupported` | Instalado / Descargando… / Se descarga al elegirlo / No disponible en este teléfono |
