# Verificación en dispositivo real — 001 Captura de notas

Principio VII: resultados de la lista de `quickstart.md` §3 en un teléfono real.

- **Teléfono**: Xiaomi Redmi 15 (25062RN2DL), Android 16 (API 36)
- **Reconocedor**: Google on-device (SODA, Android System Intelligence), idioma `es-ES` instalado sin
  conexión (también había `en-US`; `es-US` disponible para descargar)
- **Build**: debug, rama `001-captura-notas`

Leyenda: ✅ pasó · ❌ falló · ⏳ pendiente. "adb" = automatizado con `adb shell input`/`am`; "manual"
= hecho por el usuario.

## US1 — Grabar una nota de voz

| Punto | Resultado | Fecha | Cómo | Notas |
|---|---|---|---|---|
| El reconocedor local acepta el audio de la app por la tubería (riesgo R1) | ✅ | 2026-12-15 | adb + logcat | `SodaSpeechRecognizer: Offline recognizer`, parciales y final. Requirió `<queries>` de `RecognitionService` en el manifiesto y no cerrar el extremo de lectura antes de tiempo. |
| Mantener, decir "gasté doce mil en almuerzo", soltar → nota arriba con texto y audio (US1-1) | ✅ | 2026-12-15 | manual | Texto: "gasté 12.000 en almuerzo". |
| Primera grabación pide el permiso; al negarlo aparece el aviso (FR-009) | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| Si falta el español sin conexión aparece "Descargar" sin bloquear (R3) | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| La transcripción aparece en vivo mientras se habla (R1) | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| Modo avión: 20 notas se guardan y se transcriben (US1-3, SC-004) | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| Apagar el teléfono grabando (> 1 s) → nota recuperada (US1-7) | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| Soltar y cerrar a la fuerza enseguida → la nota está al reabrir (US1-2) | ✅ | 2026-12-15 | adb | `am force-stop` justo tras soltar: nota con audio de 1,9 s. |
| Cerrar a la fuerza mientras graba → nota recuperada con su audio (FR-008, R6) | ✅ | 2026-12-15 | adb | Cabecera provisional (0) reparada a 76 800 bytes (2,4 s) al reabrir; conservó el texto parcial "hola hola". |
| Toque < 0,5 s → no se guarda y aparece "Mantén presionado para grabar" (US1-5) | ✅ | 2026-12-15 | adb | Toque de 250 ms: sin archivo ni nota; aviso visible. |
| Deslizar a "Cancelar" y soltar → no se guarda (US1-6) | ✅ | 2026-12-15 | adb | Arrastre de 400 px hacia arriba: sin archivo ni nota. |
| Mantener 60 s → se corta y se guarda sola (FR-007) | ✅ | 2026-12-15 | adb | Presión de 63 s: archivo de 59,9 s guardado. |
| Llamada entrante mientras se graba → la nota se guarda | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| Micrófono ocupado por otra app → aviso y opción de escribir | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| 20 notas en silencio o con ruido → audio y "Sin transcripción" (US1-4, SC-005) | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. Con ruido de fondo el reconocedor a veces escribe palabras sueltas (p. ej. "Candelaria"). |

## US2 — Escribir una nota por teclado

| Punto | Resultado | Fecha | Cómo | Notas |
|---|---|---|---|---|
| Escribir sin guardar, cerrar a la fuerza → el texto sigue en el campo (US2-4, FR-028) | ✅ | 2026-12-15 | adb | "Borrador de prueba" restaurado; sin nota nueva. |
| Guardar y cerrar a la fuerza enseguida → la nota está al reabrir (US2-1) | ✅ | 2026-12-15 | adb | Nota "Nota escrita" en la bandeja; campo vacío. |
| Con permiso de micrófono negado se puede guardar por teclado (US2-3) | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |

## US3 — Bandeja

| Punto | Resultado | Fecha | Cómo | Notas |
|---|---|---|---|---|
| Escuchar el audio (FR-017) | ✅ | 2026-12-15 | adb + usuario | "Pausar" mientras suena; el usuario confirmó de oído que se escucha bien. |
| Descartar → aviso "Nota descartada · Deshacer"; deshacer la devuelve (FR-020) | ✅ | 2026-12-15 | adb | |
| Descarte vencido → se borran nota y audio (FR-024) | ✅ | 2026-12-15 | adb | A los 6,5 s el archivo ya no existía. |
| Pausar, editar el texto y confirmar (FR-018, FR-019) | ✅ | 2026-12-15 | usuario + adb | Pausa verificada por el usuario. Edición por adb: "así caminando caminando vamos" → "caminando gaste 5000 en agua"; persiste tras cierre forzado. |

## Cierre (SC)

| Punto | Resultado | Fecha | Cómo | Notas |
|---|---|---|---|---|
| SC-003: 50 cierres forzados justo después de soltar → 50 notas con audio | ✅ | 2026-12-15 | adb | 50/50 (grabación de 1,5 s + `am force-stop` + reabrir). |
| APK sin permiso `INTERNET` (Principio III) | ✅ | 2026-12-15 | aapt | Solo `RECORD_AUDIO` (más permisos internos de AndroidX). |
| SC-006: 500 notas, la bandeja abre en < 1 s y se desplaza fluida | ✅ | 2026-12-15 | adb (`am start -W`, `gfxinfo`) | 560 notas. **Release** (firmada con llave de depuración solo para medir): arranque en frío 0,64–0,90 s; desplazamiento 0,6 % de cuadros lentos (p50 9 ms, p90 21 ms). Depuración: en frío 1,5–1,9 s, reapertura con proceso vivo 0,18–0,40 s, 20 % de cuadros lentos (la versión de depuración no está optimizada). |
| SC-001: nota completa en < 3 s desde la app abierta | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |

## Ajuste posterior — idioma y migración (FR-030, R15)

| Punto | Resultado | Fecha | Cómo | Notas |
|---|---|---|---|---|
| Actualizar sobre la versión anterior conserva las notas (migración 1 → 2) | ✅ | 2026-12-15 | adb + copia de la base | `user_version` 2, tabla `app_setting` creada, 561 notas `PENDING` intactas. |
| Con es-ES instalado no se usa; se elige el latinoamericano disponible | ✅ | 2026-12-15 | adb + logcat + base | El teléfono informa instalados `[en-US, es-ES]` y de español solo `es-US` descargable; la app guardó `speech_language_last = es-US`. |
| Aparece "Descargar" y, al descargar es-US, las notas se transcriben en es-US | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. |
| "Idioma" muestra los cuatro con su estado; elegir uno y reabrir lo conserva; "Automático" vuelve al orden | ✅ | 2026-12-15 | manual (usuario) | Verificado por el usuario. En este teléfono es-CO, es-MX y es-419 deberían verse "No disponible en este teléfono". |

