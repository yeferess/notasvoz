# Quickstart — validar la captura de notas (feature 001)

Cómo comprobar que la feature está terminada (Principio VII). Detalles del modelo en
[data-model.md](data-model.md); interfaces en [contracts/](contracts/).

## 1. Requisitos previos

- Windows con Git Bash, Android Studio y SDK (`ANDROID_HOME` configurado, `adb` en el PATH).
- Teléfono Android **13 o superior** (minSdk 33, ver `research.md` R2) con depuración USB.
- En el teléfono: voz en español disponible sin conexión (la app ofrece descargarla).

## 2. Pruebas automáticas (`commonTest`)

```bash
./gradlew :shared:allTests          # o, solo JVM: ./gradlew :shared:testAndroidHostTest
```

Resultado esperado: todas pasan. Cobertura mínima, una prueba por criterio determinista:

| Área | Casos | Requisitos |
|---|---|---|
| Grabación | < 500 ms no guarda; ≥ 500 ms guarda; cancelar no guarda; corte a 60 s; interrupción ≥ 500 ms guarda | FR-005–FR-008 |
| Transcripción | parcial y final se guardan; fallo tras parcial conserva el parcial; sin ningún texto → "sin transcripción"; texto tardío no pisa una edición | FR-004, FR-029 |
| Teclado | vacío/espacios no guarda; 1000 caracteres sí; 1001 no | FR-010–FR-012 |
| Borrador | se persiste y se restaura; guardar la nota lo vacía en la misma transacción | FR-028 |
| Interrupciones | cada causa (incl. almacenamiento lleno) guarda si ≥ 500 ms | FR-008, FR-015 |
| Audio no disponible | archivo faltante → estado `Unavailable`; la nota no cambia | FR-017 |
| Reproducción | grabar detiene la reproducción; descartar la nota que suena la detiene | FR-018 |
| Bandeja | solo `PENDING`; orden más reciente primero; desempate por id | FR-016, FR-017 |
| Edición | reemplaza texto y conserva audio; teclado vacío rechazado; voz vacía → sin transcripción; voz sin límite | FR-019, FR-012 |
| Descarte | sale de la bandeja; deshacer < 5 s la devuelve; purga ≥ 5 s borra fila y archivo; cierre dentro del plazo → borrada al reabrir | FR-020, FR-024 |
| Recuperación | `RECORDING` ≥ 500 ms → `PENDING` con cabecera reparada; < 500 ms → borrada | FR-008, FR-013 |
| Limpieza de audio | `PENDING` de 90 días conserva audio; `PROCESSED` de 29 días conserva; de 30 y 31 días borra audio y conserva texto; huérfanos borrados | FR-022–FR-026, SC-007 |
| WAV | cabecera correcta para N bytes; duración desde tamaño; reparación de cabecera provisional | R4 |
| Rendimiento | consulta de bandeja con 500 notas (driver en memoria) | SC-006 (referencial) |
| Idioma | orden es-CO, es-US, es-MX, es-419; primero instalado, luego descargándose, luego descargable; es-ES nunca; elección del usuario guardada y respetada si el teléfono la admite; "Automático" la borra; elegir uno descargable pide la descarga; sin respuesta del teléfono se usa el último; sin ninguno se graba sin transcribir | FR-030 |
| Ajustes | guardar, reemplazar y borrar una clave | FR-030 |
| Montos | "120.000", "120,000", "120 mil" y "ciento veinte mil" = 120000; cifras, palabras, "$"/"pesos", decimales solo con mil/millones; "12,50", "hola" y "0" no son montos | FR-031 |

## 3. Lista de verificación en dispositivo real

Instalar: `./gradlew :androidApp:installDebug`. Marcar cada punto en el teléfono:

- [ ] Primera grabación pide el permiso de micrófono; al negarlo aparece el aviso y se puede
      guardar una nota por teclado (FR-009, US2-3).
- [ ] Si falta la voz en español sin conexión, aparece "Descargar" sin bloquear la grabación (R3).
- [ ] Con es-ES instalado, la app **no** lo usa: "Idioma" muestra el español latinoamericano en
  uso (o el que se descarga) y cada opción con su estado (FR-030).
- [ ] Elegir otro idioma en "Idioma" → la siguiente grabación lo usa; sigue elegido al reabrir la
  app; "Automático" vuelve al orden es-CO, es-US, es-MX, es-419 (FR-030).
- [ ] Actualizar la app sobre una versión anterior conserva todas las notas (migración, R15).
- [ ] Mantener, decir "gasté doce mil en almuerzo", soltar → nota arriba en la bandeja con texto y
      audio en < 1 s (US1-1, SC-002).
- [ ] La transcripción aparece en vivo mientras se habla (R1).
- [ ] **Modo avión**: 20 notas → todas se guardan y se transcriben (US1-3, SC-004, FR-003).
- [ ] Escribir un texto sin guardar, cerrar la app a la fuerza → al reabrir el texto sigue en el
      campo y no hay nota nueva (US2-4, FR-028).
- [ ] Apagar el teléfono mientras se graba (> 1 s) → al encenderlo y abrir la app, la nota está
      con su audio (US1-7, FR-008).
- [ ] Soltar y cerrar la app a la fuerza enseguida (desde Recientes) → al reabrir, la nota está y
      el audio suena (US1-2). Repetir 50 veces para SC-003 (registrar resultado).
- [ ] Cerrar la app a la fuerza **mientras se graba** (> 1 s) → al reabrir, la nota está con el
      audio recuperado (FR-008, R6).
- [ ] Toque < 0,5 s → no se guarda y aparece "Mantén presionado para grabar" (US1-5).
- [ ] Deslizar a "Cancelar" y soltar → no se guarda (US1-6).
- [ ] Mantener 60 s → se corta y se guarda sola (FR-007).
- [ ] Recibir una llamada mientras se graba → la nota se guarda (Edge Cases).
- [ ] Micrófono ocupado por otra app (p. ej. grabadora) → aviso y opción de escribir.
- [ ] 20 notas en silencio o con ruido fuerte → todas con audio y "Sin transcripción"; se puede
      escribir el texto escuchando el audio (US1-4, SC-005).
- [ ] Escuchar, pausar, editar y descartar + deshacer funcionan en la bandeja (US3).
- [ ] Con 500 notas (script de carga de depuración) la bandeja abre en < 1 s y se desplaza fluida
      (SC-006).
- [ ] Desde la app abierta, nota completa en < 3 s (SC-001).
- [ ] La app **no** declara el permiso `INTERNET` en esta feature (Principio III):
      `aapt dump permissions androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

## 4. Hecho cuando

- Sección 2 en verde.
- Sección 3 completa y registrada en `verificacion-dispositivo.md` (fecha, modelo de teléfono,
  versión de Android).
- Evals de IA: no aplican en esta feature.
