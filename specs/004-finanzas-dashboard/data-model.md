# Data Model: Finanzas y dashboard

Base de datos versión 3 → 4 (`3.sqm`). Solo se agregan columnas, tablas, índices y una vista.

## account (existente, columnas nuevas)

| Campo | Tipo | Regla |
|---|---|---|
| `initial_balance` | INTEGER NOT NULL DEFAULT 0 | Saldo antes del primer movimiento, unidad mínima; \|valor\| ≤ 999.999.999.999 |
| `archived` | INTEGER NOT NULL DEFAULT 0 | 1 = no se envía a la IA ni se ofrece en operaciones nuevas (FR-009) |
| `initial_balance_edited` | INTEGER NOT NULL DEFAULT 0 | 1 cuando el usuario lo fijó; apaga el aviso del dashboard |

Una cuenta con movimientos de nota o manuales (vista `movement`) no se borra: solo se archiva
(FR-007).

## category (existente, columnas nuevas)

| Campo | Tipo | Regla |
|---|---|---|
| `kind` | TEXT NOT NULL DEFAULT 'GASTO' CHECK IN ('GASTO','INGRESO') | Migración: "Salario" → INGRESO (FR-010) |
| `color` | INTEGER NOT NULL DEFAULT 0 CHECK 0..11 | Índice de la paleta (research R9) |
| `archived` | INTEGER NOT NULL DEFAULT 0 | Igual que en cuentas |

Borrar una categoría con movimientos exige reasignarlos a otra (actualiza `operation.category`) o
archivarla.

## manual_movement (nueva)

| Campo | Tipo | Regla |
|---|---|---|
| `id` | INTEGER PK | |
| `kind` | TEXT CHECK IN ('AJUSTE','TRANSFERENCIA') | FR-021 |
| `amount` | INTEGER NOT NULL | AJUSTE: ≠ 0, con signo; TRANSFERENCIA: > 0; \|amount\| ≤ 999.999.999.999 |
| `account_id` | INTEGER NOT NULL → account | Origen en transferencias |
| `target_account_id` | INTEGER NULL → account | Obligatorio y ≠ `account_id` en transferencias; nulo en ajustes |
| `date` | TEXT NOT NULL 'AAAA-MM-DD' | |
| `description` | TEXT NULL | ≤ 200 caracteres |
| `created_at` | INTEGER NOT NULL | |

## budget (nueva)

| Campo | Tipo | Regla |
|---|---|---|
| `id` | INTEGER PK | |
| `category_id` | INTEGER NULL → category | Nulo = presupuesto global; solo categorías GASTO |
| `month` | TEXT NOT NULL 'AAAA-MM' | Desde qué mes rige |
| `amount` | INTEGER NOT NULL ≥ 0 | 0 = sin tope |

Índice único `(coalesce(category_id, 0), month)`. Regla de vigencia en research R8.

## app_setting (existente, claves nuevas)

- `currency`: código ISO 4217 (research R6). Ausente = no elegida.

## operation (existente, sin columnas nuevas)

- La migración rellena `date` nula con la fecha local de su nota (research R3).
- La migración pasa a `PENDING_REVIEW` las operaciones GASTO/INGRESO/TRANSFERENCIA registradas que
  no cumplan FR-023 (research R1.1).
- La migración corre en una sola transacción: si falla, la base queda en la versión 3 intacta.

## Vista `movement`

Columnas: `source` ('NOTE' o 'MANUAL'), `source_id`, `kind` (GASTO, INGRESO, TRANSFERENCIA,
AJUSTE), `amount`, `account_id`, `target_account_id`, `category_id` (nulo = sin categoría),
`description`, `date`, `unreviewed` (1 si la operación está en AUTO_UNREVIEWED), `capture_id`.

- Filas de notas: toda `operation` con `type` IN (GASTO, INGRESO, TRANSFERENCIA) y `review_state`
  IN (AUTO_UNREVIEWED, ACCEPTED). FR-023 garantiza monto, cuenta y destino válidos, así que la
  vista no filtra filas por esos campos.
- Filas manuales: todas las de `manual_movement`.

Índices nuevos: `operation(review_state, date)`, `manual_movement(date)`,
`manual_movement(account_id)`.

## Transiciones que afectan movimientos

| Acción (feature 2b) | Efecto en la vista |
|---|---|
| Operación autoguardada o confirmada | Aparece el movimiento |
| Corregir la operación | El movimiento cambia en el mismo paso |
| Devolver a revisión, descartar | Desaparece |
| Reinterpretar la nota | Las operaciones viejas se reemplazan en una transacción; los movimientos con ellas |
| Renombrar cuenta o categoría | Cascada a `operation` en la misma transacción (research R2) |
