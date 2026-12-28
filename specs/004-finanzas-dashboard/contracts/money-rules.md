# Contrato: reglas del dinero

Todas las cifras en `Long`, unidad mínima de la moneda. Fuente: vista `movement` (data-model.md).

## Signo por movimiento y cuenta

| Tipo | Cuenta origen | Cuenta destino |
|---|---|---|
| GASTO | −amount | — |
| INGRESO | +amount | — |
| TRANSFERENCIA | −amount | +amount |
| AJUSTE | ±amount (con su signo) | — |

## Saldos

- Saldo de una cuenta al final del periodo P = `initial_balance` + Σ signo × monto de sus
  movimientos con `date` ≤ último día de P.
- Saldo total = Σ saldos de las cuentas no archivadas + las archivadas con saldo ≠ 0.
- Ajuste a un saldo real S en la fecha F: monto = S − saldo calculado a F; si es 0, no se crea.
  Se guarda la diferencia y no se recalcula.
- "Saldo de hoy" S de una cuenta: `initial_balance` = S − Σ signo × monto de sus movimientos con
  fecha ≤ hoy.
- Límite: \|monto\|, \|saldo inicial\| y \|ajuste\| ≤ 999.999.999.999.

## Totales del periodo

- Gastos = Σ GASTO con `date` en P. Ingresos = Σ INGRESO con `date` en P.
- TRANSFERENCIA y AJUSTE no cuentan en gastos, ingresos ni presupuestos (FR-006).
- Gasto sin categoría: cuenta en el total y en la fila "Sin categoría".

## Presupuesto

- Tope vigente de una categoría (o global) en el mes M: fila de `budget` con mayor `month` ≤ M;
  `amount = 0` o ninguna fila = sin tope.
- Color, con g = gastado y t = tope > 0:

| Color | Condición entera |
|---|---|
| VERDE | g × 100 < t × 70 |
| AMARILLO | t × 70 ≤ g × 100 ≤ t × 90 |
| ROJO | t × 90 < g × 100 y g ≤ t |
| EXCEDIDO | g > t (se muestra g − t) |

- Vista de año: g = gastos del año; t = Σ topes vigentes de sus 12 meses; en el año en curso,
  ambos solo hasta el mes actual.
- Periodos: fechas del calendario local, primer y último día inclusive.

## Casos de prueba obligatorios (commonTest)

- Tope 100.000: g = 69.000 → VERDE; 70.000 → AMARILLO; 90.000 → AMARILLO; 90.001 → ROJO;
  100.000 → ROJO; 100.001 → EXCEDIDO (1).
- Transferencia de 50.000 de A a B: saldo total sin cambio; gastos e ingresos sin cambio.
- 200 movimientos aleatorios de los cuatro tipos en 3 meses, con semilla fija: saldos, totales y
  porcentajes iguales a un cálculo de referencia independiente (SC-001).
- Ajuste de −$10.000 a $0 → +10.000. "Saldo de hoy" $85.000 con −$15.000 → inicial $100.000.
