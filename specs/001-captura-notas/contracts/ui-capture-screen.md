# Contrato: pantalla de captura y bandeja

Una sola pantalla, la primera al abrir la app (SC-001). Textos de la interfaz en español.

## Distribución

```text
┌──────────────────────────────────────┐
│ Bandeja (N)                          │  ← título con número de notas pendientes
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
| `draft: String` | Texto del campo de teclado (máx. 1000) |
| `canSave: Boolean` | `draft.trim().isNotEmpty()` |
| `banner: Banner?` | `MicPermissionNeeded`, `SpeechModelMissing`, `MicUnavailable`, `StorageFull`, `HoldToRecord` |
| `undo: UndoUi?` | Nota recién descartada, visible 5 s |
| `editing: EditUi?` | Nota abierta para editar, con su límite (1000 si es teclado; sin límite si es voz) |
| `player: PlayerState` | Qué audio suena |

`InboxItem`: `id`, `source` (ícono 🎤/⌨), `createdAtLocal` (texto "hoy 10:42" / "12 dic 18:05"),
`text` o la marca "Sin transcripción", `hasAudio`.

## Eventos de la UI → ViewModel

| Evento | Efecto | Requisito |
|---|---|---|
| `onRecordPress` | Pide permiso si falta; si no, empieza a grabar | FR-001, FR-009 |
| `onRecordDrag(overCancel)` | Resalta la zona "Cancelar" | FR-006 |
| `onRecordRelease` | Guarda si ≥ 0,5 s (o cancela si está sobre la zona); si < 0,5 s muestra "Mantén presionado para grabar" | FR-002, FR-005, FR-006 |
| (60 s de grabación) | Corte automático y guardado | FR-007 |
| `onAppBackground` durante grabación | Detener y guardar (regla de 0,5 s) | FR-008 |
| `onDraftChange` / `onSaveDraft` | Guarda nota de teclado y limpia el campo | FR-010–FR-012 |
| `onPlay(id)` / `onPause` | Reproduce / pausa el audio | FR-018 |
| `onEdit(id)` / `onConfirmEdit(text)` | Reemplaza el texto | FR-019 |
| `onDiscard(id)` / `onUndo` | Descarta / deshace en 5 s | FR-020 |
| `onDownloadSpeechModel` | Abre la descarga del idioma | R3 |

## Textos de la interfaz (español)

| Clave | Texto |
|---|---|
| `inbox_title` | Bandeja |
| `inbox_empty` | No hay notas pendientes |
| `no_transcript` | Sin transcripción |
| `listen_original` | Escuchar original |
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
