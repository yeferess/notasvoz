# Feature Specification: Interpretación con IA en la app (feature 2b)

**Feature Branch**: `003-ia-integracion-app`

**Created**: 2026-12-16

**Status**: Draft

**Input**: User description: "Feature 2b de docs/plan-consolidado.md: la app envía cada nota de la
bandeja al servicio de interpretación (feature 2a) en segundo plano, con reintento al volver la
red; guarda la interpretación junto a la nota (la IA solo interpreta, no crea movimientos);
autoguarda las operaciones con confianza ≥ 0,85 y sin faltantes y manda las demás a 'por
revisar'; tarjeta de confirmación y notificación con Deshacer y Editar. El token de la app se mete
al compilar y nunca va en el repositorio. Fuera de alcance: movimientos y saldos (feature 3),
recordatorios (feature 4) y accesos rápidos (feature 5)."

## Clarifications

### Session 2026-12-16

- Q: ¿De dónde salen las cuentas y categorías antes de la feature 3? → A: Lista inicial que el
  usuario puede editar en Ajustes (agregar, renombrar y quitar nombres).
- Q: ¿Cuándo pasa una nota a "procesada" (inicio de los 30 días del audio)? → A: Cuando se guarda
  su interpretación, aunque tenga operaciones por revisar.
- Q: ¿Cuántos reintentos automáticos tiene una nota con errores que gastan cupo? → A: Hasta 3
  intentos automáticos con errores que gastan cupo (interpretación inválida, proveedor no
  disponible, error interno); después, "no se pudo interpretar" con reintento manual. Sin red,
  tiempo agotado antes de llegar al servicio o "límite alcanzado" no cuentan para el tope.
- Q: ¿Dónde se ven las operaciones interpretadas? → A: Tres pestañas en la pantalla principal:
  "Bandeja" (notas aún sin interpretar), "Por revisar" (operaciones con faltantes o confianza
  baja) y "Registradas" (autoguardadas "sin revisar" y aceptadas).
- Q: ¿Cómo llegan las notificaciones cuando se interpretan varias notas seguidas? → A: Si en 1
  minuto se autoguardan operaciones de 2 o más notas, se agrupan en una sola notificación con el
  total ("4 operaciones registradas · $85.000") que abre "Registradas"; una sola nota mantiene
  Deshacer y Editar.
- Q: ¿Dónde quedan las operaciones de tipo "nota" (ni dinero ni recordatorio)? → A: Se guardan sin
  notificación y se ven en "Registradas" con un filtro "Notas" que viene apagado; no cuentan en
  las sumas de las notificaciones agrupadas.
- Q: ¿Entran solas a la cola las notas que ya estaban en la bandeja al actualizar la app? → A: No;
  muestran un botón "Interpretar" y se envían una por una. Solo las notas nuevas se interpretan
  solas.
- Q: ¿Qué pasa con las correcciones a mano al "Volver a interpretar"? → A: La app avisa que se
  reemplazarán todas las operaciones de la nota, incluidas las corregidas, y pide confirmar.
- Q: ¿Cómo se reintentan varias notas fallidas? → A: Con 2 o más en "No se pudo interpretar", la
  Bandeja muestra "Reintentar todas".
- Q: ¿La tarjeta se abre sola también cuando la nota se autoguardó completa? → A: No; solo si quedó algo por revisar (ajuste tras la verificación en el teléfono, FR-015).
- Q: ¿El filtro "Notas" suma las notas a la lista o muestra solo las notas? → A: Solo las notas (ajuste tras la verificación en el teléfono, FR-025).
- Q: ¿Se puede descartar una operación ya registrada? → A: Sí, desde su tarjeta en "Registradas", con confirmación (FR-014).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Las notas se interpretan solas, con o sin red (Priority: P1)

El usuario graba o escribe una nota, como en la feature 1. Sin hacer nada más, la app la envía al
servicio de interpretación y guarda junto a la nota lo que entendió la IA: una lista de
operaciones (gasto, ingreso, transferencia, recordatorio o nota), cada una con sus datos y su
confianza. Si no hay internet, o el servicio está ocupado o caído, la nota espera y se interpreta
sola más tarde, sin que el usuario la reenvíe.

**Why this priority**: es la razón de ser de la feature y la base de la 3. Sin interpretación
automática, el usuario tendría que registrar todo a mano.

**Independent Test**: con el teléfono en modo avión, dictar 3 notas; comprobar que quedan
"pendientes de interpretar". Quitar el modo avión y, sin abrir nada más, comprobar que las 3
quedan interpretadas en menos de 1 minuto.

**Acceptance Scenarios**:

1. **Given** hay red, **When** el usuario guarda "gasté 20 mil en almuerzo con Nequi", **Then** en
   menos de 10 s la nota tiene una interpretación con un gasto de 20.000 en la cuenta Nequi.
2. **Given** no hay red, **When** el usuario guarda una nota, **Then** la nota queda guardada como
   siempre (feature 1) y marcada "pendiente de interpretar", sin mensajes de error que bloqueen.
3. **Given** hay notas pendientes, **When** vuelve la red, **Then** se interpretan solas, en orden
   de antigüedad, aunque la app esté cerrada.
4. **Given** el servicio responde "límite alcanzado" con un tiempo de espera, **When** pasa ese
   tiempo, **Then** la app reintenta sola, sin reintentar antes.
5. **Given** la app se cierra o el teléfono se reinicia con notas pendientes, **When** se vuelve a
   tener red, **Then** esas notas también se interpretan (ninguna se pierde ni queda olvidada).
6. **Given** una nota de voz sin transcripción, **When** llega su turno, **Then** no se envía:
   queda en la bandeja marcada "sin transcripción" hasta que el usuario escriba su texto.

---

### User Story 2 - Autoguardado de lo claro y "por revisar" de lo dudoso (Priority: P1)

Cada operación con confianza de 0,85 o más y sin campos faltantes se **autoguarda**: queda
registrada como interpretación aceptada, con la marca "sin revisar", en la pestaña "Registradas".
Las demás van a la pestaña "Por revisar", donde el usuario ve la transcripción junto a lo que entendió la IA y puede
completar, corregir, confirmar o descartar cada operación.

**Why this priority**: es lo que hace la app práctica (Principio II: guardar primero, revisar
después) sin dejar pasar datos dudosos (Principio V).

**Independent Test**: enviar 2 notas: una clara ("pagué 15 mil de taxi con Nequi") y una dudosa
("gasté 20 mil", sin cuenta). Comprobar que la primera aparece en "Registradas" con "sin revisar"
y la segunda en "Por revisar" con "cuenta" señalada como faltante.

**Acceptance Scenarios**:

1. **Given** una interpretación con dos operaciones, una clara y otra con faltantes, **When** se
   guarda, **Then** la clara se autoguarda y la otra va a "por revisar"; cada operación se decide
   por separado.
2. **Given** una operación en "por revisar", **When** el usuario completa el campo faltante y
   confirma, **Then** la operación queda aceptada y sale de "por revisar".
3. **Given** una operación en "por revisar", **When** el usuario la descarta, **Then** desaparece
   de "por revisar" y la nota conserva su transcripción.
4. **Given** una operación autoguardada "sin revisar", **When** el usuario la abre y confirma,
   **Then** pierde la marca "sin revisar".
5. **Given** el servicio devuelve una interpretación marcada `incompleta` (más de 5 operaciones),
   **When** se guarda, **Then** todas sus operaciones van a "por revisar".

---

### User Story 3 - Notificación con Deshacer y Editar (Priority: P2)

Cuando una nota se interpreta mientras la app no está en pantalla, el usuario recibe una
notificación con el resumen ("Gasto: $20.000 · Nequi · Comida") y dos acciones: **Deshacer** y
**Editar**. Si la app está abierta, aparece en su lugar la tarjeta de confirmación.

**Why this priority**: da confianza en el autoguardado sin obligar a abrir la app, pero la
feature sirve sin ella (el usuario puede revisar en la bandeja).

**Independent Test**: con la app en segundo plano, dictar una nota clara desde la feature 1;
comprobar que llega la notificación y que "Deshacer" manda la operación a "por revisar".

**Acceptance Scenarios**:

1. **Given** la app en segundo plano, **When** se autoguarda una operación, **Then** llega una
   notificación con su resumen, Deshacer y Editar.
2. **Given** la notificación, **When** el usuario toca Deshacer, **Then** la operación deja de
   estar aceptada y vuelve a "por revisar".
3. **Given** la notificación, **When** el usuario toca Editar, **Then** se abre la tarjeta de esa
   operación para corregirla.
4. **Given** la app abierta, **When** termina una interpretación, **Then** aparece la tarjeta de
   confirmación de inmediato, sin notificación.
5. **Given** la app en segundo plano, **When** se autoguardan operaciones de 3 notas en menos de
   1 minuto, **Then** llega una sola notificación agrupada con el total, y al tocarla se abre
   "Registradas".
6. **Given** el usuario negó el permiso de notificaciones, **When** se autoguarda una operación,
   **Then** no pasa nada más: la operación sigue en la app con la marca "sin revisar". La app
   pide el permiso al abrirse la primera vez que haya una operación autoguardada, una sola vez.

---

### User Story 4 - Ajustar lo que la IA conoce: cuentas y categorías (Priority: P2)

El servicio necesita la lista de cuentas y categorías del usuario para interpretar ("con Nequi" →
cuenta Nequi). Antes de la feature 3, la app trae una lista inicial que el usuario edita en
Ajustes: puede agregar, renombrar y quitar cuentas y categorías. La feature 3 les sumará saldos,
colores y presupuestos.

**Why this priority**: sin listas, la IA no puede asignar cuentas y casi todo iría a "por
revisar".

**Independent Test**: agregar la cuenta "Davivienda", dictar "pagué 30 mil con davivienda" y
comprobar que la operación sale con la cuenta Davivienda.

**Acceptance Scenarios**:

1. **Given** una lista de cuentas y categorías, **When** se envía una nota, **Then** se envían las
   listas vigentes en ese momento.
2. **Given** la primera vez que se abre la app con esta feature, **When** el usuario entra a
   Ajustes, **Then** ve la lista inicial y puede agregar, renombrar o quitar elementos.
3. **Given** el usuario intenta agregar un nombre que ya existe (sin importar mayúsculas), **When**
   guarda, **Then** la app lo rechaza con un aviso.
4. **Given** la IA propone una categoría nueva, **When** se guarda la interpretación, **Then** la
   operación muestra la categoría propuesta como "nueva" y va a "por revisar" si el usuario no la
   ha aceptado antes.

---

### User Story 5 - Volver a interpretar una nota (Priority: P3)

Si el usuario corrige la transcripción de una nota ya interpretada, o una nota quedó con error,
puede pedir "Volver a interpretar". La interpretación anterior se reemplaza.

**Why this priority**: útil para errores del reconocedor de voz, pero no imprescindible.

**Acceptance Scenarios**:

1. **Given** una nota interpretada, **When** el usuario edita su transcripción, **Then** la app
   ofrece "Volver a interpretar" (no lo hace sola, para no gastar cupo sin permiso).
2. **Given** el usuario confirma "Volver a interpretar", **When** termina, **Then** la nueva
   interpretación reemplaza a la anterior y se aplican de nuevo las reglas de autoguardado.
3. **Given** una nota en "No se pudo interpretar", **When** el usuario elige "Volver a
   interpretar", **Then** vuelve a la cola con 3 intentos automáticos nuevos.
4. **Given** una nota con operaciones aceptadas o corregidas a mano, **When** el usuario pide
   "Volver a interpretar", **Then** la app avisa "Se reemplazarán las operaciones de esta nota,
   incluidas tus correcciones" y solo continúa si el usuario confirma.
5. **Given** "Volver a interpretar" falla, **When** se agotan sus intentos, **Then** la nota
   conserva su interpretación anterior.
6. **Given** 2 o más notas en "No se pudo interpretar", **When** el usuario toca "Reintentar
   todas", **Then** todas vuelven a la cola con 3 intentos nuevos cada una, respetando los
   límites del servicio.

---

### Edge Cases

- **Error no reintentable** (petición inválida, no autorizado, configuración inválida): la nota no
  se reintenta sola; queda marcada "no se pudo interpretar" y su transcripción sigue intacta.
- **Error reintentable** (límite alcanzado, proveedor no disponible, interpretación inválida,
  error interno, sin red, tiempo agotado): se reintenta con las esperas de FR-005; si el servicio
  da un tiempo de espera, se respeta. Los que gastan cupo tienen un tope de 3 intentos.
- **Tiempo agotado después de enviar la petición**: cuenta como intento que gasta cupo, porque el
  servicio pudo haber consultado a la IA. Solo el fallo de conexión antes de enviar se trata como
  "sin red".
- **Notas anteriores a esta versión** (y las guardadas sin token configurado): no entran solas a
  la cola; muestran "Interpretar" para enviarlas a mano (FR-026).
- **Nota que quedó "interpretando"** porque el proceso se cerró a mitad del intento: vuelve a la
  cola al abrir la app o al arrancar el trabajo en segundo plano; ese intento cuenta para el tope
  (FR-027).
- **Respuesta válida que no se puede guardar** (almacenamiento lleno): la nota sigue en la cola, el
  intento cuenta para el tope y se avisa "No hay espacio", como en la feature 1.
- **Edición de una nota que espera en la cola** (no en vuelo): se envía con el texto vigente en el
  momento de enviarla.
- **Cupo mensual agotado** (350): la Bandeja muestra "Se interpretará más tarde" con la fecha
  estimada ("desde el 1 de enero").
- **Nota en "No se pudo interpretar"**: se puede descartar como cualquier otra y se borra por
  completo.
- **Se quita una cuenta mientras su nota se interpreta**: si la respuesta usa esa cuenta, el campo
  queda marcado para corregir (FR-023).
- **Cupo diario agotado** (60 al día): las notas siguen guardándose y esperan al día siguiente; la
  Bandeja muestra "Se interpretará más tarde".
- **La nota se descarta mientras espera o mientras se interpreta**: no se envía o se ignora la
  respuesta; nada reaparece.
- **El usuario edita la transcripción mientras se interpreta**: se descarta la respuesta y la nota
  vuelve a la cola con el texto nuevo.
- **Respuesta que no cumple el contrato** (aunque el servicio ya la valida), incluida una versión
  de contrato distinta de 1: se trata como `interpretacion_invalida` (reintentable, gasta cupo) y
  nunca se guarda una interpretación inválida (Principio V).
- **Monto con formato inesperado**: la app no reinterpreta montos; usa el entero del contrato.
- **Operación de tipo "nota"**: se guarda sin notificación y solo se ve en "Registradas" al activar
  el filtro "Notas" (FR-025).
- **Operación de tipo "recordatorio"**: se guarda y notifica como las demás, pero no crea alarmas
  en esta feature (feature 4).
- **Cambio de fecha u hora del teléfono**: se envía la fecha y hora del teléfono en el momento de
  interpretar, con su zona horaria.
- **Ahorro de batería o datos restringidos**: la interpretación puede retrasarse, pero no perderse.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Toda nota con texto guardada a partir de esta versión, con la interpretación
  configurada, MUST quedar en la cola de interpretación automáticamente, sin acción del usuario.
  El primer envío MUST ser inmediato si hay red.
- **FR-002**: La interpretación MUST ocurrir en segundo plano, también con la app cerrada, y la
  cola MUST sobrevivir al cierre de la app y al reinicio del teléfono.
- **FR-003**: Sin red, la app MUST esperar a que vuelva y entonces procesar la cola en orden de
  antigüedad, sin interacción del usuario. Una nota que espera su turno de reintento MUST NOT
  bloquear a las demás: se procesan por antigüedad las que ya tienen turno.
- **FR-004**: La app MUST respetar el campo `reintentable` y el tiempo de espera
  (`retry_after_s`) que devuelve el servicio; los errores no reintentables MUST NOT reintentarse
  solos.
- **FR-005**: Los reintentos automáticos MUST NOT superar 1 intento por nota cada 30 s (el primer
  envío es inmediato, FR-001).
  - **Gastan cupo y se reintentan:** `interpretacion_invalida` (incluida una respuesta 200 que la
    app no puede validar o de otra versión del contrato), `proveedor_no_disponible`,
    `error_interno` y el tiempo agotado después de enviar. Esperas: 30 s, 2 min y 10 min. Una nota
    MUST tener como máximo 3 intentos de este tipo; al tercero queda "No se pudo interpretar" y
    solo se reintenta a mano (FR-017).
  - **No se reintentan:** `peticion_invalida`, `no_autorizado` y `configuracion_invalida` (esta
    última sí gasta cupo).
  - **No gastan cupo y esperan sin tope:** sin red (fallo de conexión antes de enviar), con esperas
    crecientes de 30 s a 1 h como máximo, y `limite_alcanzado`, con el `retry_after_s` del
    servicio.
- **FR-006**: Cada petición MUST enviar solo: la transcripción, la fecha y hora actuales con su
  zona horaria, y las listas de cuentas y categorías. El audio MUST NOT salir del teléfono
  (Principio III).
- **FR-007**: La app MUST guardar la interpretación completa junto a la nota, en el teléfono,
  solo si cumple el contrato de la feature 2a (versión 1).
- **FR-008**: Cada operación MUST decidirse por separado: autoguardada si confianza ≥ 0,85,
  `faltantes` vacío y la interpretación no está `incompleta`; si no, "por revisar".
- **FR-009**: Las operaciones autoguardadas MUST llevar la marca "sin revisar" hasta que el
  usuario las confirme o edite.
- **FR-024**: La pantalla principal MUST tener tres pestañas:
  - **Bandeja:** notas aún sin interpretar (pendientes, interpretando, se interpretará más tarde,
    sin transcripción, no se pudo interpretar), de la más reciente a la más antigua, como en la
    feature 1.
  - **Por revisar:** operaciones con faltantes, confianza < 0,85 o de una interpretación
    incompleta, con un contador visible en la pestaña.
  - **Registradas:** operaciones autoguardadas (con la marca "sin revisar") y aceptadas, de la
    más reciente a la más antigua. Las descartadas no aparecen en ninguna pestaña.
  La captura (botón de grabar y teclado) MUST seguir disponible en las tres sin pasos extra
  (Principio II).
- **FR-025**: Las operaciones de tipo `nota` autoguardadas MUST NOT generar notificación ni
  contar en las notificaciones agrupadas, y en "Registradas" MUST verse solo al activar el filtro
  "Notas", que viene apagado. Con el filtro encendido, "Registradas" muestra solo las notas; apagado,
  solo dinero y recordatorios. Si una operación `nota` va a "Por revisar", se muestra ahí como las
  demás.
- **FR-010**: En "Por revisar", el usuario MUST poder ver la transcripción junto a cada
  operación, completar o corregir sus campos, y confirmarla o descartarla.
- **FR-011**: Al corregir una operación, la app MUST validar los campos con las mismas reglas del
  contrato (tipo, monto entero positivo, cuenta de la lista, fecha real) antes de aceptarla.
- **FR-012**: Una nota MUST pasar a procesada (y salir de la bandeja de entrada de la feature 1)
  cuando se guarda su interpretación, aunque tenga operaciones por revisar; desde ese momento
  corren los 30 días de conservación del audio. Mientras exista el audio, MUST poder escucharse
  desde la tarjeta de cada operación. Volver a interpretar no reinicia el plazo. Guardar la
  interpretación, pasar la nota a procesada y sacarla de la cola MUST ocurrir todo o nada.
- **FR-013**: Con la app en segundo plano, cada interpretación con al menos una operación
  autoguardada MUST generar una notificación con el resumen y las acciones Deshacer y Editar. Una
  nota con varias operaciones MUST generar una sola notificación. Si en 1 minuto se autoguardan
  operaciones de 2 o más notas, MUST reemplazarse por una sola notificación agrupada con la
  cantidad de operaciones y la suma de sus montos ("4 operaciones registradas · $85.000"), sin
  Deshacer ni Editar, que abre la pestaña "Registradas".
- **FR-014**: Deshacer MUST mover la operación autoguardada de "Registradas" a "Por revisar";
  Editar MUST abrir su tarjeta. En "Registradas", el usuario MUST poder abrir cualquier operación
  para confirmarla (quitar "sin revisar"), editarla, devolverla a "Por revisar" o descartarla
  (con confirmación; desaparece de "Registradas").
- **FR-015**: Con la app en pantalla, la tarjeta de confirmación MUST abrirse sola solo si la nota
  dejó alguna operación en "Por revisar" (la primera de ellas); si todo se autoguardó, MUST NOT
  abrirse y la operación queda en "Registradas" sin interrumpir. La tarjeta es una hoja inferior
  que se cierra deslizándola. La tarjeta MUST NOT abrirse
  mientras el usuario graba o escribe (se muestra al terminar) y MUST NOT tapar la barra de
  captura (Principio II).
- **FR-016**: El usuario MUST poder ver el estado de interpretación de cada nota en la Bandeja:
  "Pendiente" (puede enviarse ya, espera red, o espera un reintento, en cuyo caso muestra
  "reintento en …"), "Interpretando…", "Se interpretará más tarde"
  (espera por un límite del servicio, con la hora o fecha estimada), "Sin transcripción", "No se
  pudo interpretar" o "Sin interpretar" (anterior a esta versión, con botón "Interpretar").
- **FR-017**: El usuario MUST poder pedir "Volver a interpretar" en una nota; la nota vuelve a la
  cola con 3 intentos automáticos nuevos y la nueva interpretación reemplaza a la anterior solo
  cuando llega una válida (si falla, se conserva la anterior). Si la nota tiene operaciones
  aceptadas o corregidas a mano, la app MUST pedir confirmación antes. Editar la transcripción de
  una nota procesada MUST NOT devolverla a la Bandeja: solo ofrece "Volver a interpretar". Con 2 o
  más notas en "No se pudo interpretar", la Bandeja MUST ofrecer "Reintentar todas".
- **FR-018**: El token de acceso al servicio MUST incluirse en la app al compilar, desde un
  archivo local o un secreto del CI, y MUST NOT estar en el repositorio. La clave del proveedor de
  IA MUST NOT estar en la app.
- **FR-019**: La dirección del servicio MUST ser configurable al compilar y MUST usar HTTPS.
- **FR-020**: La app MUST NOT registrar en sus propios registros la transcripción, la
  interpretación ni el token.
- **FR-021**: Una nota sin transcripción MUST NOT enviarse; se envía cuando el usuario escriba su
  texto.
- **FR-026**: Las notas guardadas antes de esta versión, o mientras la interpretación no estaba
  configurada, MUST NOT entrar solas a la cola; MUST mostrar "Interpretar" para enviarlas a mano,
  una por una.
- **FR-027**: Una nota MUST NOT enviarse dos veces a la vez. Una nota que quedó "interpretando"
  porque el proceso terminó a mitad del intento MUST volver a la cola al abrir la app o al
  arrancar el trabajo en segundo plano, y ese intento cuenta como uno que gastó cupo.
- **FR-022**: La app MUST traer una lista inicial de cuentas (Nequi, Bancolombia, Davivienda,
  Daviplata, Efectivo) y de categorías (Comida, Mercado, Transporte, Servicios, Arriendo, Salud,
  Ropa, Entretenimiento, Mascotas, Universidad, Salario), y el usuario MUST poder agregar,
  renombrar y quitar elementos en Ajustes. Los nombres MUST ser únicos sin importar mayúsculas,
  de 1 a 40 caracteres, con un máximo de 50 cuentas y 100 categorías (límites del contrato).
- **FR-023**: Renombrar o quitar una cuenta o categoría MUST NOT cambiar las interpretaciones ya
  guardadas; las operaciones por revisar que usen un nombre que ya no existe MUST marcar ese
  campo para corregir.

### Key Entities

- **Nota (captura)**: la misma de la feature 1. Gana un estado de interpretación y una relación
  con su interpretación.
- **Interpretación**: lo que devolvió el servicio para una nota: versión del contrato, proveedor y
  modelo, fecha, si está incompleta y su lista de operaciones. Una por nota (la última).
- **Operación**: un elemento de la interpretación (tipo, monto, cuenta, cuenta destino,
  categoría, categoría nueva, descripción, fecha, hora, recurrencia, confianza, faltantes) más su
  estado de revisión: autoguardada sin revisar, por revisar, aceptada o descartada. En la feature
  3, cada operación financiera aceptada se convertirá en un movimiento.
- **Intento de interpretación**: cuántas veces se intentó, cuándo toca el próximo y el último
  código de error, sin contenido.
- **Cuenta y categoría** (mínimas): nombre único editable en Ajustes, con lista inicial (FR-022).
  La feature 3 les agrega saldos, colores y presupuestos.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Con red, el 95 % de las notas muestra su interpretación en la app en menos de 10 s
  desde que se guardan; la app espera cada respuesta como máximo 20 s.
- **SC-002**: Tras volver la red, con el ahorro de batería apagado, el 100 % de las notas
  pendientes queda interpretado en menos de 1 minuto por cada bloque de 8 notas (el límite por
  minuto del servicio): 8 notas en menos de 1 min, 20 notas en menos de 3 min.
- **SC-003**: 0 notas perdidas y 0 notas "olvidadas" en 20 pruebas: 10 de cierre forzado y 10 de
  reinicio del teléfono, cada una con 2 notas dictadas en modo avión y el modo avión quitado
  después. "Olvidada" es una nota que sigue pendiente 5 minutos después de volver la red sin un
  límite del servicio activo.
- **SC-004**: Registrar una nota sigue tomando menos de 3 s (Principio II): la interpretación no
  agrega ningún paso obligatorio.
- **SC-005**: El 100 % de las operaciones con confianza < 0,85, con faltantes o de una
  interpretación incompleta queda en "por revisar" (prueba automática).
- **SC-006**: Ningún reintento automático ocurre antes del tiempo de espera indicado por el
  servicio ni ante un error no reintentable, y ninguna nota supera 3 intentos que gastan cupo
  (prueba automática con respuestas simuladas de cada código del contrato).
- **SC-007**: El token no aparece en el repositorio ni en los registros de la app (búsqueda en
  `git log -p --all` y en los registros del teléfono).

## Assumptions

- **Servicio**: se usa el Worker publicado en la feature 2a, contrato versión 1, con sus límites
  (8 por minuto, 60 por día, 350 por mes). La dirección y el token se configuran al compilar.
- **Un solo usuario y un solo teléfono Android** (Android 13 o superior); iOS llega en la feature 6.
- **Lista inicial**: son las cuentas y categorías usadas en los evals de la feature 2a, que el
  servicio ya interpreta bien; el usuario la ajusta a su caso.
- **Moneda**: los montos son enteros en pesos, como en el contrato; la feature 3 formaliza la
  moneda única.
- **Sin movimientos**: aceptar una operación no cambia saldos; los movimientos y saldos llegan en
  la feature 3, que leerá las operaciones aceptadas.
- **Recordatorios**: se guardan como operación; las alarmas llegan en la feature 4.
- **Token compartido**: el riesgo de extraerlo del APK se acepta hasta la feature 7 (Play
  Integrity), como en la feature 2a.
- **Cierre forzado**: tras "Forzar detención" en Ajustes de Android, el sistema pausa el trabajo
  en segundo plano hasta que el usuario abre la app; al abrirla, la cola sigue intacta.
- **Ahorro de batería**: Android puede retrasar el trabajo en segundo plano; las metas de tiempo
  se miden sin ahorro de batería.
- **Reloj del teléfono**: los turnos de reintento usan el reloj del teléfono; cambiarlo a mano
  puede adelantar o atrasar reintentos, y se acepta (el servicio protege el cupo de todos modos).
- **Contrato estable**: el Worker solo cambia de versión de contrato con una feature nueva; la
  app rechaza versiones distintas de 1.
- **Costo**: el gasto está acotado por los límites del servicio (unos US$0,17 al mes con 350
  notas).
