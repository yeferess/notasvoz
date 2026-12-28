# Verificación en el teléfono: Finanzas y dashboard (feature 3)

Lista de verificación en dispositivo real (Principio VII). Pasos de [quickstart.md](quickstart.md).

| # | Prueba | Tarea | Estado | Fecha |
|---|--------|-------|--------|-------|
| 1 | Migración: lo registrado antes aparece en Movimientos; Bandeja y Por revisar intactas | T024 | ✅ | 2026-12-28 |
| 2 | Saldos iniciales y gasto dictado | T024 | ✅ | 2026-12-28 |
| 3 | Corregir y descartar un gasto | T024 | ✅ | 2026-12-28 |
| 4 | Transferencia dictada: total sin cambio, fuera de gastos e ingresos | T024 | ✅ | 2026-12-28 |
| 5 | Ajuste de saldo desde el formulario | T048 | ✅ | 2026-12-28 |
| 6 | Presupuesto: verde, amarillo, rojo, excedido | T040 | ✅ | 2026-12-28 |
| 7 | Periodos: mes anterior y vista Año | T033 | ✅ | 2026-12-28 |
| 8 | Fecha de la nota (FR-022) sin red | T024 | ⏳ el dueño la confirma en la siguiente sesión (cruza la medianoche) | |
| 9 | Barra de captura en las cuatro pestañas, captura < 3 s | T033 | ⏳ | |
| 10 | Categoría nueva, reasignar al borrar, moneda fija | T059 | ✅ | 2026-12-28 |

## Criterios de éxito

| Criterio | Cómo se mide | Tarea | Estado | Fecha |
|----------|--------------|-------|--------|-------|
| SC-001 | Prueba de referencia de 200 movimientos (automática) | T015 | ✅ | 2026-12-28 |
| SC-002 | Saldos y dashboard al día al volver de una nota (< 1 s) | T033 | ✅ | 2026-12-28 |
| SC-003 | Dashboard de un mes y un año con 5.000 movimientos (< 1 s) | T025, T033 | ⏳ | |
| SC-004 | Migración sin pérdida (automática + paso 1) | T006, T024 | ✅ | 2026-12-28 |
| SC-005 | Captura < 3 s con la barra fija | T033 | ⏳ | |
| SC-006 | Presupuestos y colores correctos en los bordes | T034, T040 | ✅ | 2026-12-28 |

## Hallazgos

- **2026-12-28 · Pago de tarjeta de crédito**: "pago a tarjeta de crédito nu de 100.000" se registraba como gasto
  de Nu y aumentaba la deuda. Corregido en el prompt del Worker (pagar la tarjeta = transferencia hacia ella),
  con 4 casos nuevos de evals (99,4 % de aciertos, 0 % de autoguardados incorrectos). Worker desplegado por el
  dueño; en el teléfono la deuda de Nu bajó correctamente. ✅
- **2026-12-28 · Hora de la nota**: las operaciones quedaban sin hora. Ahora toman la hora de la nota si son del
  mismo día (no los recordatorios); migración v4→v5 aplicada en el teléfono: 73 de 83 operaciones recibieron hora,
  quedaron sin hora 8 de otro día y 2 recordatorios. ⏳ confirmar en el teléfono.
- **Pasos 1 a 7 del quickstart**: aprobados por el dueño el 2026-12-28. ✅
- **2026-12-28 · Paso 10, hecho desde la PC sobre el teléfono** (3 notas reales, luego descartadas):
  - "pagué 80 mil del gimnasio con Nequi": la IA eligió la categoría existente Entretenimiento (correcto
    según el prompt), así que el paso usa una frase sin categoría que encaje.
  - "vendí unos audífonos en 120 mil…": la categoría nueva "Ventas" va a Por revisar y abre la tarjeta
    ("Categoría (nueva)"); al confirmar se crea como ingreso con el color 11 (siguiente libre). ✅
  - Borrar "Ventas" con movimientos pide a qué categoría pasarlos; tras elegir Salario, la categoría
    desaparece y los movimientos quedan en Salario. ✅
  - Ajustes → Moneda: "Peso colombiano (COP) · La moneda es fija". ✅
  - La hora por defecto quedó confirmada: 13:36, 13:37 y 13:42, la hora de cada nota. ✅
- **2026-12-28 · Categoría nueva autoguardada**: con confianza ≥ 0,85, "Ventas" se autoguardaba sin que el
  usuario la aceptara y no se creaba en Ajustes (la spec 2b, US3 escenario 4, pide revisión). Corregido: una
  categoría nueva que no existe va a Por revisar; si ya existe (sin importar mayúsculas) se usa tal cual. Al
  aceptarla, deja de marcarse como "nueva" en todas las operaciones. ✅
- **2026-12-28 · Lista de Movimientos anclada**: los movimientos nuevos entraban por encima del primero
  visible y quedaban fuera de la pantalla hasta cambiar de pestaña. Corregido: la lista vuelve arriba al
  llegar uno nuevo. ✅

## Registros del teléfono

2026-12-28 (T057): 8 líneas de la app; sin montos, cuentas, descripciones, categorías ni el token. Las
coincidencias con "Nequi" o "300000" eran del sistema (MIUI y el volcado de pantalla usado en las pruebas),
no de NotasVoz. Sin cierres inesperados. ✅
