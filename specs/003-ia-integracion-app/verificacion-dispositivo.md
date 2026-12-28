# Verificación en el teléfono: integración de la IA en la app (feature 2b)

**Teléfono**: Xiaomi 25062RN2DL (Android 13+), APK debug con token de producción
**Servicio**: `https://notasvoz-proxy.notasflash.workers.dev` (Claude Haiku 5.5)
**Instalación**: sobre la versión de la feature 1, conservando las notas (migración 2 → 3)

| Prueba | Tarea | Resultado | Fecha |
|---|---|---|---|
| Notas anteriores: "Sin interpretar" con botón Interpretar, no se envían solas (FR-026) | T034 | ✅ | 2026-12-16 |
| Con red: nota clara → sale de la Bandeja, tarjeta abajo, "Registradas" con "Sin revisar" (SC-001) | T034, T044 | ✅ | 2026-12-16 |
| Sin cuenta → "Por revisar" con contador y "Falta: cuenta" | T044 | ✅ | 2026-12-16 |
| Nota de voz interpretada | T034 | ✅ | 2026-12-16 |
| Sin red → "Pendiente"; al volver la red se interpreta sola (SC-003) | T034 | ✅ | 2026-12-16 |
| Cierre forzado con notas pendientes → se interpretan al abrir: **10 de 10** ciclos (2 notas cada uno, Wi-Fi apagado por adb, detención, Wi-Fi encendido, 45 s sin abrir, se abre la app); las 20 notas se interpretaron entre 14 y 16 s después de abrirla | T034 | ✅ | 2026-12-27 |
| Reinicio del teléfono con notas pendientes → interpretada en segundo plano sin abrir la app. 1 repetición manual; el dueño la aceptó como pasada el 2026-12-27 en lugar de las 10 de SC-003 | T034 | ✅ | 2026-12-16 |
| Completar faltantes y confirmar → "Registradas"; validación del monto ("20 mil"); devolver a revisión; filtro Notas; nota clara sin tarjeta | T044 | ✅ | 2026-12-16 |
| Notificación individual (Deshacer y Editar), agrupada, tipo nota y permiso negado | T050 | ✅ | 2026-12-27 |
| Ajustes: agregar "Lulo", rechazar "nequi" | T054 | ✅ | 2026-12-27 |
| Volver a interpretar (sin confirmación y con confirmación tras corregir); "Reintentar todas" cubierto por pruebas automáticas | T058 | ✅ | 2026-12-27 |
| Registros sin transcripciones, montos ni token (SC-007): 3.620 líneas del proceso, 0 coincidencias de token, `Bearer`, textos ni montos; 0 cierres inesperados | T061 | ✅ | 2026-12-27 |
| Captura en menos de 3 s en cada pestaña, también con otra nota interpretándose | T062 | ✅ | 2026-12-27 |

Registros durante la primera prueba: 3 líneas "interpretación: nota=N guardada operaciones=1", sin
cierres inesperados ni contenido.

**Hallazgo (2026-12-16):** la tarjeta se abría también con notas autoguardadas completas, como pedía
FR-015. El dueño lo consideró innecesario; se cambió FR-015 para abrirla solo si queda algo por
revisar.

**Hallazgos (2026-12-27):** el filtro "Notas" sumaba las notas a la lista en vez de mostrar solo las
notas, y faltaba descartar una operación ya registrada. Se corrigieron (FR-025 y FR-014) y se
agregó una prueba de descarte desde "Registradas". Verificado en el teléfono el 2026-12-27.

**Nota (2026-12-27):** en este teléfono el modo avión deja el Wi-Fi conectado; las pruebas
automáticas apagan el Wi-Fi directamente (`svc wifi disable`). Los datos móviles ya estaban apagados.
