# Contrato: pantallas de finanzas

## Estructura

- Pestañas: **Inicio** (dashboard, la que abre la app) · **Bandeja** · **Por revisar (n)** ·
  **Movimientos**. La barra de captura (micrófono y texto) queda fija abajo en todas (FR-016).
- Ajustes (ícono arriba): Cuentas · Categorías · Presupuestos · Moneda · Idioma de voz (2b).

## Inicio (dashboard)

1. Selector: **Mes** / **Año**, con ‹ y ›; título "diciembre de 2026" o "2026".
2. Saldo total y una tarjeta por cuenta: saldo al final del periodo, ingresos y gastos del periodo.
   Saldo negativo en rojo con signo menos.
3. Barra del presupuesto global con su color, "gastado de tope", y "excedido por $X" si aplica.
4. Categorías de gasto con lo gastado, barra y color si tienen tope; ordenadas por porcentaje
   consumido y después por monto; "Sin categoría" al final.
5. Gráfica de barras: gastos por día (mes) o por mes (año); al tocar una barra, su monto.
6. Últimos 10 movimientos; los autoguardados con "Sin revisar"; "Ver todos" abre Movimientos con
   el mismo periodo.
- Periodo sin movimientos: ceros y "Sin movimientos en este periodo".
- La tarjeta de edición sugiere solo categorías del tipo del movimiento (gasto o ingreso).
- Si alguna cuenta tiene saldo inicial 0 y nunca se editó: aviso "Pon el saldo inicial de tus
  cuentas" que abre Ajustes → Cuentas, y se puede cerrar.

## Movimientos (reemplaza Registradas)

- Lista del periodo elegido (mismo selector), más reciente primero; filtros por cuenta y
  categoría; filtro "Notas" que muestra solo operaciones de tipo nota y recordatorio (como en la
  2b).
- Fila: tipo, monto con signo, cuenta (→ destino), categoría con su color, fecha, "Sin revisar".
- Tocar uno de nota → tarjeta de edición de la 2b. Tocar uno manual → formulario (abajo).
- Botón "+" con dos opciones: **Ajustar saldo** y **Transferencia**.

## Formularios manuales (FR-021)

- **Ajustar saldo**: cuenta, saldo real (muestra el calculado), fecha (hoy por defecto, pasada o
  futura), descripción opcional. Editarlo muestra la diferencia guardada y el saldo que deja. Si el saldo real es igual al calculado: "El saldo ya coincide", sin crear nada.
- **Transferencia**: monto, de, a, fecha (hoy), descripción opcional. Misma cuenta en "de" y "a"
  → error "Elige dos cuentas distintas".
- Editar y borrar desde el mismo formulario; borrar pide confirmación.

## Ajustes

- **Cuentas**: nombre, saldo inicial o "Saldo de hoy" (la app calcula el inicial), archivar o
  desarchivar, ajustar saldo; borrar solo si no tiene movimientos, si no "Tiene movimientos: puedes
  archivarla".
- **Categorías**: nombre, tipo (gasto/ingreso), color (paleta de 12), archivar; borrar con
  movimientos pide la categoría a la que pasarlos.
- **Presupuestos**: tope global y por categoría de gasto, para el mes actual en adelante.
- **Moneda**: muestra la elegida; no editable si hay movimientos ("La moneda es fija").
- Primera apertura sin moneda en una instalación nueva: diálogo con COP preseleccionado.
