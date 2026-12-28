# Research: Finanzas y dashboard

## R1 · Movimiento como vista, no como tabla copiada

- **Decision**: una vista SQL `movement` une (a) las operaciones `GASTO`, `INGRESO` y
  `TRANSFERENCIA` en estado `AUTO_UNREVIEWED` o `ACCEPTED` y (b) la tabla nueva
  `manual_movement` (ajustes y transferencias del formulario). Todas las consultas de saldos,
  totales, presupuestos y la pestaña Movimientos leen la vista.
- **Rationale**: FR-001 y FR-002 se cumplen por construcción. Corregir, confirmar, devolver,
  descartar o reinterpretar una operación ya ocurre en una transacción de la 2b, y la vista lo
  refleja sin código extra. La migración 3→4 no tiene que "convertir" nada (FR-003, SC-004).
- **Alternatives considered**: tabla `movement` con `operation_id` y escritura sincronizada en cada
  cambio de estado: duplica datos y abre la puerta a movimientos huérfanos o faltantes; habría que
  tocar todos los caminos de `OperationRepository`.

### R1.1 · Toda operación registrada es un movimiento válido (FR-023)

- **Decision**: `ReviewRules.initialState` y la validación de `confirm` exigen, para GASTO,
  INGRESO y TRANSFERENCIA: monto, cuenta existente y no archivada, y en transferencias un destino
  existente, no archivado y distinto del origen. Si falta algo, la operación queda en
  `PENDING_REVIEW` con el campo en `missing`. La migración 3→4 pasa a `PENDING_REVIEW` las
  registradas que no cumplan.
- **Rationale**: así la vista no necesita descartar filas y FR-001 es exacto.

## R2 · Cuentas y categorías: enlace por nombre y renombrado en cascada

- **Decision**: las operaciones guardan el nombre de la cuenta y la categoría (así funciona la 2b).
  La vista enlaza con `account` y `category` por `lower(name)`. Renombrar una cuenta o categoría
  actualiza en la misma transacción `operation.account`, `operation.target_account` y
  `operation.category` que coincidan (sin importar mayúsculas). Los movimientos manuales y los
  presupuestos usan `id`.
- **Rationale**: no cambia el contrato ni el modelo de la 2b; los nombres ya son únicos sin
  importar mayúsculas (índice `lower(name)`).
- **Alternatives considered**: migrar `operation` a ids: cambio grande en la 2b y en la tarjeta de
  edición, sin beneficio para el usuario.

## R3 · Fecha del movimiento y hora de la nota (FR-022)

- **Decision**:
  - `InterpretationRunner` envía como `ahora` la `created_at` de la nota (con la zona del
    teléfono), no `clock.now()`.
  - Al guardar una interpretación, una operación sin `date` recibe la fecha local de la nota.
  - La migración 3→4 rellena `operation.date` nulas con `date(capture.created_at / 1000,
    'unixepoch', 'localtime')`.
- **Rationale**: la vista y los periodos usan siempre `operation.date`, sin cálculos de zona en
  SQL al consultar.
- **Alternatives considered**: calcular la fecha en cada consulta: repetiría la lógica de zona
  en cada lugar.

## R4 · Aritmética del dinero

- **Decision**: `SUM` de enteros en SQLite y `Long` en Kotlin. El porcentaje de presupuesto se
  calcula como `gastado * 100 / tope` en `Long` (sin `Double`); los umbrales comparan
  `gastado * 100` con `tope * 70` y `tope * 90` para no redondear. Monto máximo por movimiento
  999.999.999.999; con 5.000 movimientos la suma cabe holgada en `Long`.
- **Rationale**: Principio IV; el color sale exacto en los bordes (69 %, 70 %, 90 %, 91 %).

## R5 · Saldo por cuenta y periodo

- **Decision**: saldo al final del periodo = `initial_balance` + suma con signo de todos los
  movimientos de la cuenta con fecha ≤ último día del periodo (contracts/money-rules.md), incluidos
  los de fecha futura dentro del periodo. El saldo inicial es el de antes del primer movimiento;
  "Saldo de hoy" S se guarda como `initial_balance = S − Σ movimientos con fecha ≤ hoy`.
- **Ajustes**: guardan la diferencia con signo; no se recalculan.
- **Rationale**: un periodo pasado muestra el saldo que había entonces.

## R6 · Moneda

- **Decision**: una lista corta de monedas ISO 4217 con sus decimales (COP 0, USD 2, EUR 2, MXN 2,
  PEN 2, CLP 0, ARS 2). Se guarda en `app_setting` (`currency`). El monto de la IA está en
  unidades enteras de la moneda; se guarda como `monto × 10^decimales` (para COP, igual). Los
  centavos solo se escriben al editar o en los formularios; el contrato de la IA no cambia. El
  formato es propio: separador de miles "." y decimal "," (es-CO), con el símbolo de la moneda.
  Instalaciones con notas previas quedan en COP sin preguntar; instalaciones nuevas preguntan al
  primer uso con COP preseleccionado.
- **Alternatives considered**: `java.util.Currency`/`NumberFormat`: no existen en `commonMain`.

## R7 · Gráfica sin dependencias

- **Decision**: barras con `Canvas` de Compose: gastos por día (mes) o por mes (año), sin ejes
  interactivos; el número exacto aparece al tocar una barra.
- **Alternatives considered**: librerías de gráficas para Compose Multiplatform: dependencia
  nueva para dibujar barras simples (Principio VIII).

## R8 · Presupuestos vigentes por mes

- **Decision**: tabla `budget(category_id NULL = global, month TEXT 'AAAA-MM', amount)`. El tope
  de una categoría en un mes es la fila con el `month` más reciente ≤ ese mes. Cambiar un tope
  inserta o reemplaza la fila del mes actual, así los meses anteriores no cambian. Quitar un tope
  guarda `amount = 0`, que se lee como "sin tope".
- **Vista de año**: suma de gastos del año contra la suma de los topes vigentes de sus 12 meses;
  en el año en curso, solo hasta el mes actual.
- **Archivar** una categoría guarda `amount = 0` desde el mes actual; **borrarla** reasignando sus
  movimientos borra sus filas de `budget`.

## R9 · Colores de categoría

- **Decision**: paleta fija de 12 colores accesibles en claro y oscuro; cada categoría guarda el
  índice. Al crear una categoría se usa el primer índice libre (o el menos usado). La migración
  asigna índices en orden de `position`.

## R10 · Navegación

- **Decision**: cuatro pestañas — Inicio (dashboard), Bandeja, Por revisar (con contador) y
  Movimientos — sobre la barra de captura fija. Ajustes se abre desde el ícono de la barra
  superior, como hoy. La app abre en Inicio, salvo cuando una notificación pide abrir una
  operación (comportamiento de la 2b).
