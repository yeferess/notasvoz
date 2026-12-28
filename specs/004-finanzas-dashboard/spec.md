# Feature Specification: Finanzas y dashboard

**Feature Branch**: `004-finanzas-dashboard`
**Created**: 2026-12-28
**Status**: Draft
**Input**: User description: "Finanzas y dashboard (feature 3 de docs/plan-consolidado.md). Las operaciones interpretadas por la IA en la feature 2b (aceptadas y autoguardadas) se convierten en movimientos financieros. Moneda única elegida al primer uso; montos enteros en la unidad mínima, nunca decimales. Cuentas con saldo inicial; el saldo se calcula desde los movimientos y nunca se guarda. Movimientos: gasto, ingreso, transferencia entre cuentas y ajuste de saldo. Categorías con color (las de la 2b más las nuevas que propone la IA). Presupuestos por categoría y periodo, y un dashboard con selector de mes. Fuera de alcance: recordatorios y alarmas (feature 4), accesos rápidos (5), iOS (6) y exportar CSV (7)."

## Clarifications

### Session 2026-12-28

- Q: ¿Qué periodos tiene el selector del dashboard? → A: Mes y año (FR-015).
- Q: ¿Se pueden registrar movimientos a mano, sin nota? → A: Solo ajustes y transferencias, con
  formulario; gastos e ingresos siempre por nota (FR-021).
- Q: ¿Qué pasa con la pestaña "Registradas" ahora que existe la lista de movimientos? → A: Se
  convierte en "Movimientos": lista por periodo con filtros por cuenta y categoría, marca "sin
  revisar" y filtro "Notas" para notas y recordatorios; tocar un movimiento de una nota abre la
  tarjeta de edición de la 2b (FR-016, FR-017).
- Q: ¿Dónde queda el botón para grabar o escribir una nota cuando el dashboard pasa a ser la
  pantalla principal? → A: La barra de captura (micrófono + texto) queda fija abajo en todas las
  pestañas, incluido el dashboard (FR-016).
- Q: Cuando una nota de gasto no dice la fecha, ¿en qué fecha queda el movimiento? → A: La fecha y
  hora en que se grabó o escribió la nota; si la nota dice una fecha ("ayer", "el lunes"), se usa
  esa, contada desde el momento de la nota (FR-022).
- Q: ¿Qué pasa con una operación de dinero que no puede ser movimiento (sin monto, cuenta
  inexistente, transferencia sin destino o con destino igual al origen)? → A: Nunca se autoguarda
  ni se puede confirmar; va a "Por revisar" con el campo marcado, también las ya registradas al
  actualizar (FR-001, FR-023).
- Q: ¿Qué guarda un ajuste de saldo? → A: La diferencia; editarlo cambia la diferencia y muestra el
  saldo que deja (FR-008).
- Q: ¿A qué fecha corresponde el saldo inicial? → A: Antes del primer movimiento; en Ajustes se
  escribe "Saldo de hoy" y la app calcula el inicial (FR-007).
- Q: ¿Cómo se registran centavos en monedas con decimales? → A: Por voz solo unidades enteras;
  los centavos se ponen al editar o en los formularios; el contrato de la IA no cambia (FR-004).
- Q: ¿Se permite un gasto con una categoría de tipo ingreso? → A: Sí, cuenta según el tipo del
  movimiento; la tarjeta solo sugiere categorías del tipo correcto (FR-010).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Lo que dicto se refleja en mis saldos (Priority: P1)

El usuario dicta "pagué 15 mil de taxi con Nequi". Cuando la operación queda registrada
(autoguardada o confirmada en la feature 2b), se convierte en un movimiento: el saldo de Nequi baja
$15.000 y el gasto cuenta en la categoría Transporte del mes. Si después corrige, descarta o
reinterpreta la operación, el movimiento y los saldos cambian igual.

**Why this priority**: es el puente entre la captura por voz (features 1 y 2b) y la utilidad
financiera de la app. Sin esto, nada de lo demás tiene datos.

**Independent Test**: con cuentas de saldo inicial conocido, registrar notas de gasto, ingreso y
transferencia y comprobar que cada saldo es exactamente el esperado.

**Acceptance Scenarios**:

1. **Given** Nequi con saldo inicial $100.000, **When** se autoguarda "pagué 15 mil de taxi con
   Nequi", **Then** el saldo de Nequi es $85.000 y el movimiento aparece con la marca "sin revisar".
2. **Given** una operación en "Por revisar", **When** el usuario aún no la confirma, **Then** no
   existe movimiento y ningún saldo cambia.
3. **Given** un movimiento creado desde una operación, **When** el usuario corrige el monto de la
   operación a $20.000, **Then** el saldo refleja $20.000 y no $15.000.
4. **Given** un movimiento creado desde una operación, **When** el usuario descarta la operación o
   la devuelve a revisión, **Then** el movimiento desaparece y el saldo vuelve al valor anterior.
5. **Given** "le pasé 50 mil de Bancolombia a Nequi", **When** se registra, **Then** Bancolombia
   baja $50.000, Nequi sube $50.000 y el saldo total no cambia.
6. **Given** operaciones de tipo recordatorio o nota, **When** se registran, **Then** no generan
   movimientos.
7. **Given** operaciones aceptadas o autoguardadas antes de esta feature, **When** el usuario
   actualiza la app, **Then** se convierten en movimientos sin que tenga que hacer nada.
8. **Given** un gasto registrado el 30 de diciembre, **When** el usuario corrige su fecha al 2 de
   enero, **Then** sale de los totales de diciembre y entra en los de enero.
9. **Given** un gasto de $15.000 registrado con Nequi, **When** el usuario cambia la cuenta a
   Efectivo, **Then** Nequi sube $15.000 y Efectivo baja $15.000.
10. **Given** un gasto registrado, **When** el usuario reinterpreta la nota y ahora sale de tipo
    nota, **Then** el gasto deja de contar; y al revés, una nota que se reinterpreta como gasto
    pasa a contar.
11. **Given** la cuenta "nequi", **When** el usuario la renombra a "Nequi", **Then** sus
    movimientos y operaciones siguen enlazados a ella.
12. **Given** una operación autoguardada sin monto o con una cuenta que no existe, **When** se
    guarda la interpretación, **Then** va a "Por revisar" con ese campo marcado y no afecta saldos.

---

### User Story 2 - Ver cómo voy en el dashboard (Priority: P1)

Al abrir la app, el usuario ve en una pantalla su saldo total, una tarjeta por cuenta con lo que
entró y salió en el periodo, la barra del presupuesto global del mes, las categorías ordenadas por
porcentaje consumido, una gráfica de gastos y los últimos movimientos. Cambia de periodo con
flechas anterior y siguiente.

**Why this priority**: es la razón para registrar gastos: saber cuánto queda y en qué se va.

**Independent Test**: con un conjunto fijo de movimientos en dos meses, comprobar que cada bloque
del dashboard muestra las cifras exactas al cambiar de periodo.

**Acceptance Scenarios**:

1. **Given** movimientos en noviembre y diciembre, **When** el usuario ve diciembre y pulsa
   "anterior", **Then** todas las cifras pasan a ser las de noviembre.
2. **Given** un periodo sin movimientos, **When** se muestra, **Then** aparecen ceros y un mensaje
   "Sin movimientos en este periodo", nunca una pantalla vacía o un error.
3. **Given** movimientos autoguardados, **When** aparecen en "Últimos movimientos", **Then** llevan
   la marca "sin revisar".
4. **Given** transferencias entre cuentas, **When** se calculan los gastos e ingresos del periodo,
   **Then** las transferencias no cuentan como gasto ni como ingreso.
5. **Given** el selector de periodo, **When** el usuario lo usa, **Then** puede elegir entre vista de mes y vista de año; la de año resume
   los 12 meses (gráfica de gastos por mes) y mide los presupuestos mes a mes.

---

### User Story 3 - Presupuestos con semáforo (Priority: P2)

El usuario fija un tope mensual global y topes por categoría ("Comida: $600.000 al mes"). Cada
barra se pinta verde, amarilla, roja o "excedido" según cuánto lleva consumido.

**Why this priority**: convierte los datos en una alerta útil, pero el dashboard ya aporta sin ella.

**Independent Test**: con un tope de $100.000 y gastos de $69.000, $70.000, $90.000, $91.000 y
$101.000, comprobar el color en cada caso.

**Acceptance Scenarios**:

1. **Given** un tope de $100.000, **When** el consumo es menor al 70 %, **Then** la barra es verde;
   del 70 % al 90 %, amarilla; más del 90 % y hasta el 100 %, roja; más del 100 %, "excedido" con
   el monto que sobra (con gastos de $101.000: "excedido por $1.000").
2. **Given** un tope fijado en diciembre, **When** llega enero, **Then** el mismo tope sigue
   vigente sin volver a escribirlo.
3. **Given** el usuario cambia el tope de Comida en enero, **When** mira diciembre, **Then**
   diciembre se sigue midiendo con el tope que tenía en diciembre.
4. **Given** una categoría sin tope, **When** aparece en el dashboard, **Then** muestra lo gastado
   sin barra de color.

---

### User Story 4 - Mis cuentas, sus saldos iniciales y los ajustes (Priority: P2)

En Ajustes → Cuentas, el usuario pone el saldo inicial de cada cuenta, crea o archiva cuentas y,
cuando el saldo de la app no coincide con el del banco, hace un ajuste: escribe el saldo real y la
app registra la diferencia como un movimiento de ajuste.

**Why this priority**: sin saldos iniciales correctos los saldos no sirven; el ajuste corrige
olvidos sin tener que buscar el movimiento perdido.

**Independent Test**: crear una cuenta con saldo inicial, registrar movimientos, ajustar al saldo
real y comprobar que el saldo final es el escrito y que el ajuste aparece como movimiento.

**Acceptance Scenarios**:

1. **Given** Nequi con saldo calculado $85.000, **When** el usuario ajusta a $80.000, **Then** se
   crea un ajuste de −$5.000 y el saldo es $80.000.
2. **Given** una cuenta con movimientos, **When** el usuario la archiva, **Then** deja de aparecer
   en el dashboard y en la lista que se envía a la IA, pero sus movimientos se conservan y cuentan
   en los periodos pasados.
3. **Given** una cuenta con movimientos, **When** el usuario intenta borrarla, **Then** la app
   solo le ofrece archivarla.
4. **Given** Nequi con movimientos que suman −$15.000 hasta hoy, **When** el usuario escribe
   "Saldo de hoy: $85.000", **Then** la app guarda saldo inicial $100.000 y el saldo de hoy es
   $85.000.
5. **Given** el usuario cambia el saldo inicial de una cuenta, **When** vuelve al dashboard,
   **Then** el saldo de la cuenta y el total cambian en la misma diferencia.
6. **Given** el usuario abre la lista de movimientos, **When** quiere registrar algo sin dictarlo,
   **Then** puede crear a mano un ajuste o una transferencia entre cuentas con
   un formulario; los gastos e ingresos se registran siempre con una nota (voz o teclado).

---

### User Story 5 - Categorías con color y propuestas de la IA (Priority: P3)

Cada categoría tiene un color y un tipo (gasto o ingreso). Cuando la IA propone una categoría
nueva ("Gimnasio") y el usuario la acepta en la tarjeta de revisión, queda en la lista con un color
asignado que puede cambiar.

**Why this priority**: mejora la lectura del dashboard; la app funciona con un color por defecto.

**Independent Test**: aceptar una operación con categoría nueva y comprobar que la categoría queda
en Ajustes con color y tipo, y que el gasto aparece en el dashboard con ese color.

**Acceptance Scenarios**:

1. **Given** una operación con la categoría nueva "Gimnasio", **When** el usuario la confirma,
   **Then** "Gimnasio" queda en Ajustes → Categorías, tipo gasto, con un color asignado.
2. **Given** una categoría con movimientos, **When** el usuario la renombra, **Then** todos sus
   movimientos muestran el nombre nuevo.
3. **Given** una categoría con movimientos, **When** el usuario intenta borrarla, **Then** la app
   le pide elegir otra categoría a la que pasar esos movimientos, o archivarla.

---

### User Story 6 - Elegir la moneda una sola vez (Priority: P3)

La primera vez que se abre la app con esta feature, el usuario confirma su moneda (preseleccionada:
peso colombiano). Desde entonces todos los montos se muestran con su formato.

**Why this priority**: el usuario actual ya usa pesos; la elección importa para quien instale
después.

**Independent Test**: en una instalación nueva, elegir dólar estadounidense y comprobar que "15"
se muestra como US$15,00; en la actual, comprobar que todo sigue en pesos.

**Acceptance Scenarios**:

1. **Given** la app sin moneda configurada, **When** se abre por primera vez, **Then** pide la
   moneda con peso colombiano preseleccionado.
2. **Given** la moneda ya elegida y movimientos registrados, **When** el usuario busca cambiarla,
   **Then** la app no lo permite y explica que la moneda es fija.

---

### Edge Cases

- Una operación nueva cuya cuenta no existe o está archivada va a "Por revisar" marcando la cuenta
  (FR-023). Las operaciones ya registradas con una cuenta que después se archiva siguen contando.
- Una transferencia con la misma cuenta de origen y destino se rechaza al confirmar.
- Un gasto sin categoría cuenta en el total del mes y aparece como "Sin categoría" en el dashboard.
- Saldos negativos se permiten (tarjetas, sobregiros) y se muestran en rojo con signo menos;
  ajustar de −$10.000 a $0 crea un ajuste de +$10.000.
- Un ajuste que deja el saldo igual no crea movimiento.
- Montos: hasta ±999.999.999.999 por movimiento, saldo inicial y ajuste, en todos los formularios;
  sumas sin desbordar ni redondear.
- Fechas antiguas (otro año, antes de crear la cuenta) se aceptan sin restricción.
- La fecha de un movimiento se fija al registrarlo; cambiar la zona horaria del teléfono después no
  lo mueve de día.
- Los movimientos de una categoría o cuenta archivada se siguen mostrando con su nombre en todos
  los periodos.
- Movimientos con fecha futura (una nota de "pagaré el arriendo el 5") cuentan en el mes de su
  fecha, no en el de la nota.
- Una nota grabada el 31 a las 11:58 p. m. sin red e interpretada el 1.º cuenta en el mes del 31
  (FR-022).
- Cambio de mes a medianoche con la app abierta: el dashboard pasa al mes nuevo al volver a la app.
- Reinterpretar una nota reemplaza sus movimientos por los de la nueva interpretación, en un solo
  paso: nunca quedan los dos ni ninguno a medias.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Cada operación de tipo gasto, ingreso o transferencia en estado autoguardado ("sin
  revisar") o aceptado MUST tener exactamente un movimiento asociado; las demás operaciones no
  MUST tenerlo. FR-023 garantiza que toda operación registrada pueda serlo.
- **FR-023**: Una operación de gasto, ingreso o transferencia MUST quedar en "Por revisar", con el
  campo marcado, si no tiene monto, si su cuenta (o la de destino) no existe o está archivada, o si
  es una transferencia sin destino o con el mismo origen y destino; no MUST poder autoguardarse ni
  confirmarse así. Al actualizar, las operaciones registradas que no cumplan MUST volver a "Por
  revisar".
- **FR-002**: Los cambios de una operación (corregir, confirmar, devolver a revisión, descartar,
  reinterpretar) MUST reflejarse en su movimiento en el mismo paso, sin dejar estados intermedios.
- **FR-003**: Al actualizar la app, las operaciones ya autoguardadas o aceptadas MUST convertirse en
  movimientos, conservando todas las notas, interpretaciones y operaciones existentes.
- **FR-004**: Los montos MUST guardarse como enteros en la unidad mínima de la moneda; ningún
  cálculo de saldos, totales o porcentajes de presupuesto MUST usar decimales para el dinero. El
  monto que da la IA son unidades enteras de la moneda; en monedas con decimales, los centavos solo
  se ingresan al editar o en los formularios.
- **FR-005**: El saldo de una cuenta MUST calcularse como saldo inicial + ingresos + transferencias
  entrantes − gastos − transferencias salientes ± ajustes; ningún saldo MUST guardarse.
- **FR-006**: Las transferencias MUST excluirse de los totales de gasto e ingreso y de los
  presupuestos.
- **FR-007**: El usuario MUST poder fijar el saldo inicial de cada cuenta, crear, renombrar y
  archivar cuentas; una cuenta con movimientos (de nota o manuales) no MUST poder borrarse. El
  saldo inicial es el saldo antes del primer movimiento; el usuario MUST poder escribir en su lugar
  el "Saldo de hoy", y la app calcula el inicial restando los movimientos hasta hoy.
- **FR-008**: El usuario MUST poder ajustar el saldo de una cuenta escribiendo el saldo real; la app
  MUST registrar la diferencia como un movimiento de tipo ajuste, con fecha de hoy por defecto. El
  ajuste guarda la diferencia: si después cambian movimientos anteriores, el ajuste no cambia; al
  editarlo se ve la diferencia y el saldo que deja.
- **FR-009**: Las cuentas y categorías archivadas no MUST enviarse a la IA ni ofrecerse al
  confirmar operaciones nuevas, pero sus movimientos y operaciones ya registradas MUST seguir
  contando en todos los periodos. Archivar una categoría MUST quitar su tope desde el mes actual;
  borrarla reasignando sus movimientos MUST borrar también sus topes.
- **FR-010**: Cada categoría MUST tener nombre, tipo (gasto o ingreso) y color; las categorías
  existentes MUST recibir tipo y color automáticamente al actualizar ("Salario" como ingreso, las
  demás como gasto). Un movimiento puede usar una categoría de otro tipo y cuenta según su propio
  tipo; la tarjeta de edición solo sugiere categorías del tipo del movimiento.
- **FR-011**: Al confirmar una operación con categoría nueva, la categoría MUST crearse con el tipo
  de la operación y el siguiente color libre de una paleta fija.
- **FR-012**: El usuario MUST poder fijar un presupuesto mensual global y uno por categoría de
  gasto; cada tope MUST seguir vigente en los meses siguientes hasta que lo cambie, y un cambio no
  MUST alterar cómo se miden los meses anteriores.
- **FR-013**: El color de un presupuesto MUST ser verde (menos del 70 %), amarillo (del 70 % al
  90 %, ambos inclusive), rojo (más del 90 % y hasta el 100 % inclusive) o "excedido" (más del
  100 %, con el monto excedido). En la vista del año en curso, gastos y topes cuentan solo hasta el
  mes actual.
- **FR-014**: El dashboard MUST mostrar, para el periodo elegido: saldo total y por cuenta al final
  del periodo (último día del mes o del año, incluidos los movimientos con fecha futura dentro de
  él), ingresos y gastos por cuenta, barra del presupuesto global, categorías con su consumo,
  gráfica de gastos y los últimos 10 movimientos. El saldo total suma las cuentas no archivadas y
  las archivadas con saldo distinto de 0. Las categorías se ordenan: primero las que tienen tope
  (por porcentaje y luego por monto), después las que no (por monto) y al final "Sin categoría".
- **FR-015**: El dashboard MUST tener un selector de periodo con dos vistas, mes y año, y flechas
  anterior y siguiente. En la vista de mes la gráfica muestra gastos por día; en la de año, por mes.
  Los periodos usan fechas del calendario local, del primer día al último inclusive.
- **FR-022**: La fecha de un movimiento que viene de una nota MUST ser la fecha que dice la nota o,
  si no dice ninguna, la fecha en que se grabó o escribió la nota, nunca la del momento en que se
  interpretó. Para eso, la app MUST enviar al servicio como "ahora" la fecha y hora de la nota, de
  modo que "ayer" o "el lunes" se cuenten desde ese momento (cambia lo que envía la feature 2b; el
  contrato del servicio no cambia).
- **FR-021**: El usuario MUST poder crear a mano, con un formulario, ajustes de saldo y
  transferencias entre cuentas (monto, cuentas, fecha —hoy por defecto, pasada o futura— y
  descripción opcional), y editarlos o
  borrarlos después. Los gastos e ingresos MUST registrarse solo mediante notas.
- **FR-016**: El dashboard MUST ser la pantalla principal de la app, y las pestañas Bandeja, Por
  revisar y Movimientos MUST seguir a un toque. La barra de captura (micrófono y texto) MUST
  quedar fija abajo en todas las pestañas, incluido el dashboard, para que grabar no requiera
  cambiar de pestaña (Principio II).
- **FR-017**: La pestaña "Registradas" de la feature 2b MUST convertirse en "Movimientos": la lista
  completa de movimientos del periodo elegido, con filtros por cuenta y categoría y la marca "sin
  revisar". Tocar un movimiento que vino de una nota MUST abrir la tarjeta de edición de la 2b
  (confirmar, editar, devolver a revisión, descartar); tocar uno manual MUST abrir su formulario
  (FR-021). El filtro "Notas" MUST seguir mostrando las operaciones de tipo nota y recordatorio,
  que no son movimientos.
- **FR-018**: La moneda MUST elegirse una vez (ISO 4217, peso colombiano preseleccionado) y no MUST
  poder cambiarse después de registrar movimientos.
- **FR-019**: Los montos MUST mostrarse con el formato de la moneda elegida (por ejemplo, $15.000
  para pesos).
- **FR-020**: Ningún dato financiero MUST salir del teléfono; lo único que se envía al servicio de
  interpretación sigue siendo lo definido en la feature 2b (Principio III).

### Key Entities

- **Movimiento**: dinero que entra, sale o se mueve. Tipo (gasto, ingreso, transferencia, ajuste),
  monto, cuenta, cuenta destino (transferencias), categoría, descripción, fecha, marca "sin
  revisar", y su origen: la operación de una nota, o "manual" (ajustes y transferencias del
  formulario).
- **Cuenta**: nombre, saldo inicial, archivada. Ya existe desde la 2b; se le agregan saldo inicial
  y archivado.
- **Categoría**: nombre, tipo (gasto o ingreso), color, archivada. Ya existe desde la 2b.
- **Presupuesto**: categoría (o ninguna = global), monto mensual y mes desde el que rige.
- **Moneda**: código ISO 4217 elegido una vez, guardado en los ajustes.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: En un conjunto de prueba de al menos 200 movimientos de los cuatro tipos repartidos
  en 3 meses, cada saldo, total y porcentaje coincide exactamente (al peso) con un cálculo de
  referencia independiente.
- **SC-002**: Tras registrar o corregir una nota, el dashboard muestra el saldo nuevo en menos de
  1 segundo al volver a él.
- **SC-003**: Con 5.000 movimientos (unos 3 años de uso), el dashboard abre y cambia de periodo en
  menos de 1 segundo.
- **SC-004**: Al actualizar desde la versión 0.3.0, el 100 % de las operaciones autoguardadas o
  aceptadas tiene su movimiento, y las notas, interpretaciones y operaciones quedan iguales en número
  y contenido antes y después (salvo el estado de las que vuelven a revisión por FR-023 y las
  fechas rellenadas por FR-022). La actualización es todo o nada: si falla, los datos quedan como
  estaban.
- **SC-005**: Registrar una nota sigue tomando menos de 3 segundos desde el atajo (Principio II).
- **SC-006**: El usuario puede responder "¿cuánto llevo gastado en Comida este mes y cuánto me
  queda?" en menos de 5 segundos desde que abre la app.

## Assumptions

- **Hora por defecto** (hallazgo en el teléfono, 2026-12-28): una operación sin hora toma la hora en que se grabó o escribió la nota, si es del mismo día de la nota; se puede cambiar en la tarjeta. Si la nota dice otro día ("ayer") la hora queda vacía, y los recordatorios no se tocan (su hora es la del aviso, feature 4). Al actualizar, las operaciones existentes reciben la hora con la misma regla.

- **Tarjetas de crédito** (hallazgo en el teléfono, 2026-12-28): una tarjeta es una cuenta más, con saldo negativo = deuda. Comprar con ella es un gasto de la tarjeta (la deuda sube); pagarla o abonarle es una transferencia desde la cuenta con que se paga hacia la tarjeta (la deuda baja y no cuenta como gasto del mes). Si la nota no dice desde qué cuenta, va a "Por revisar" con "Falta: cuenta". Regla agregada al prompt del Worker y a 4 casos de evals (56 en total; ronda con Claude Haiku 5.5: 99,4 % de aciertos, 0 % de autoguardados incorrectos).

- **Cuándo nace un movimiento**: al quedar la operación autoguardada o aceptada, como dice el plan
  consolidado ("afecta saldo y presupuesto de inmediato con marca 'sin revisar'"). Una operación en
  "Por revisar" no afecta saldos.
- **La IA no cambia**: el contrato y el servicio de la feature 2a siguen iguales; solo cambia qué
  cuentas y categorías se envían (sin las archivadas) y que "ahora" es la hora de la nota (FR-022).
- **Presupuestos solo mensuales**: los topes son por mes; en la vista de año cada mes se mide con
  su propio tope y el color del año compara la suma de gastos con la suma de topes de sus meses.
- **Saldos iniciales**: las cuentas existentes empiezan con saldo inicial 0 hasta que el usuario lo
  cambie; la app lo sugiere con un aviso en el dashboard.
- **Gastos recurrentes, recordatorios y copia de seguridad** quedan para las features 4 y 7.
- **Moneda del usuario actual**: peso colombiano, porque así se interpretan las notas desde la
  feature 1.
- **Relleno de fechas**: al actualizar, las operaciones sin fecha toman la fecha de su nota según la
  zona del teléfono en ese momento; se acepta esa aproximación.
- **Las notas de prueba** de la verificación de la 2b son de tipo nota y no generan movimientos.
