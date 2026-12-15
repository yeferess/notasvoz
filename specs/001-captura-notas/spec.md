# Feature Specification: Captura de notas

**Feature Branch**: `001-captura-notas`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "Captura de notas (feature 1 de docs/plan-consolidado.md). El usuario
registra una nota por voz (manteniendo presionado un botón de grabar) o por teclado. Al soltar el
botón, la nota (audio y transcripción, o el texto escrito) queda guardada al instante en el
teléfono, aunque la app se cierre justo después, no haya internet o falle el reconocimiento de voz.
Todas las notas sin procesar aparecen en una bandeja de entrada, de la más reciente a la más
antigua, donde el usuario puede escuchar el audio, leer y editar la transcripción, o descartar la
nota. El audio de una nota se conserva mientras esté en la bandeja y 30 días después de procesarla;
la transcripción se conserva siempre. Fuera de alcance en esta feature: interpretación con IA,
finanzas, recordatorios y accesos rápidos."

## Clarifications

### Session 2026-12-14

- Q: Al descartar una nota y vencer el "Deshacer", ¿qué pasa con su texto? → A: Se borra la nota
  por completo (texto y audio).
- Q: Si la transcripción falla, ¿se reintenta desde el audio guardado? → A: No; la nota queda "sin
  transcripción" y el usuario escribe el texto a mano mientras escucha el audio.
- Q: Al corregir el texto de una nota de voz, ¿se guarda también la transcripción original? → A: No;
  hay un solo texto y la edición lo reemplaza.
- Q: ¿El botón de grabar funciona solo manteniéndolo presionado o también con toque para
  empezar/terminar? → A: Solo manteniéndolo presionado.
- Q: ¿Cuánto dura como máximo una grabación antes de detenerse y guardarse sola? → A: 1 minuto
  (inicialmente 30 segundos; ajustado por el usuario).
- Q: ¿Cuántos segundos queda visible "Deshacer" tras descartar una nota? → A: 5 segundos.
- Q: ¿Cuánto dura como mínimo una pulsación de grabar para guardarse como nota? → A: 0,5 segundos.
- Q: ¿Cuántos caracteres puede tener como máximo una nota escrita por teclado? → A: 1000.

### Session 2026-12-15

Revisión con la checklist `checklists/confiabilidad.md` (CHK001–CHK034).

- Q: ¿Qué pasa con un texto escrito pero no guardado si la app se cierra? → A: Se conserva como
  borrador y reaparece en el campo al reabrir; solo se vuelve nota al pulsar "Guardar".
- Q: Si hubo texto parcial pero el reconocimiento falló antes del resultado final, ¿qué texto
  queda? → A: El último texto parcial; "sin transcripción" solo si no llegó ningún texto.
- Q: ¿Se avisa que una nota fue recuperada de una grabación interrumpida? → A: No; aparece en la
  bandeja como cualquier otra, en su lugar por fecha.
- Los demás puntos de la checklist se cerraron con las propuestas aprobadas por el usuario (ver
  FR-002, FR-004, FR-005, FR-008, FR-015, FR-018, FR-020, FR-023, FR-025–FR-029, SC-002–SC-005 y
  Assumptions).

### Session 2026-12-15 (ajuste posterior a la implementación)

Pedido del usuario tras verificar la feature en el teléfono, donde el reconocedor usaba `es-ES`.

- Q: ¿Qué español usa el reconocedor? → A: Solo español de Latinoamérica, en este orden: es-CO,
  es-US, es-MX, es-419. Se usa el primero instalado sin conexión; si ninguno lo está, el primero
  que el teléfono pueda descargar, y se ofrece descargarlo. Nunca es-ES (FR-030).
- Q: ¿Se puede cambiar? → A: Sí. El idioma elegido se guarda en ajustes; "Automático" vuelve al
  orden anterior (FR-030).
- Q: ¿Qué formatos de monto se deben entender? → A: "120.000", "120,000", "120 mil" y "ciento
  veinte mil" valen 120000. Se adelanta el intérprete de montos de la feature 2, con sus pruebas
  (FR-031); en esta feature no se muestra en la interfaz.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Grabar una nota de voz sin perderla (Priority: P1)

El usuario abre la app, mantiene presionado el botón de grabar, dice algo como "gasté 12 mil en
almuerzo con Nequi" y suelta. La nota queda guardada en el teléfono en ese instante, con su audio y
la transcripción que haya producido el reconocimiento de voz. El usuario puede cerrar la app o
bloquear el teléfono enseguida sin perder nada.

**Why this priority**: es el corazón de la app (Principios I y II de la constitución). Sin una
captura de voz confiable y rápida, ninguna feature posterior tiene datos que procesar.

**Independent Test**: grabar una nota, cerrar la app a la fuerza inmediatamente después de soltar
el botón, volver a abrirla y comprobar que la nota está en la bandeja con su audio.

**Acceptance Scenarios**:

1. **Given** la app abierta en la pantalla de captura y el permiso de micrófono concedido,
   **When** el usuario mantiene presionado el botón de grabar, habla y suelta,
   **Then** la nota queda guardada con su audio y su transcripción, y aparece de primera en la
   bandeja.
2. **Given** el usuario acaba de soltar el botón de grabar,
   **When** la app se cierra a la fuerza en cualquier momento después de soltar, incluso de
   inmediato,
   **Then** al reabrir la app la nota está en la bandeja con su audio reproducible.
3. **Given** el teléfono sin conexión a internet,
   **When** el usuario graba una nota,
   **Then** la nota se guarda igual que con conexión y aparece en la bandeja.
4. **Given** el reconocimiento de voz no produce ningún texto (falla, silencio, ruido o idioma sin
   conexión no instalado),
   **When** el usuario suelta el botón,
   **Then** la nota se guarda con su audio, aparece en la bandeja marcada "sin transcripción" y el
   usuario puede escribirle el texto a mano.
5. **Given** el usuario está grabando,
   **When** mantiene presionado menos de 0,5 segundos,
   **Then** no se guarda ninguna nota y la app muestra la indicación "Mantén presionado para
   grabar".
6. **Given** el usuario está grabando,
   **When** desliza el dedo fuera del botón hacia la zona "cancelar" y suelta,
   **Then** la grabación se descarta y no se guarda ninguna nota.
7. **Given** el usuario lleva más de 0,5 segundos grabando,
   **When** la app se cierra a la fuerza o el teléfono se apaga antes de soltar el botón,
   **Then** al reabrir la app la nota está en la bandeja con el audio grabado hasta ese momento.
8. **Given** una nota recuperada de una grabación interrumpida,
   **When** el usuario abre la bandeja,
   **Then** la nota aparece como cualquier otra, sin aviso especial, con la fecha y hora en que
   empezó a grabarse.
9. **Given** un teléfono con es-ES instalado y es-US disponible para descargar,
   **When** el usuario abre la app,
   **Then** no se usa es-ES: se ofrece descargar es-US y, una vez instalado, las notas se
   transcriben en es-US. Si el usuario elige otro de los idiomas de FR-030 en "Idioma", la
   siguiente grabación lo usa y la elección se conserva al reabrir la app.

---

### User Story 2 - Escribir una nota por teclado (Priority: P1)

El usuario, en un lugar donde no puede hablar, escribe "transferí 50 mil de banco a nequi" en el
campo de texto de la pantalla de captura y la guarda. La nota queda guardada al instante y aparece
en la bandeja igual que una nota de voz, pero sin audio.

**Why this priority**: es la alternativa obligatoria cuando la voz no es posible (reuniones,
ruido, permiso de micrófono negado). Comparte el mismo flujo de guardado.

**Independent Test**: escribir una nota, guardarla, cerrar la app a la fuerza y comprobar al
reabrir que la nota está en la bandeja con el texto exacto.

**Acceptance Scenarios**:

1. **Given** la pantalla de captura,
   **When** el usuario escribe un texto y pulsa "Guardar",
   **Then** la nota queda guardada con ese texto, sin audio, y aparece de primera en la bandeja.
2. **Given** el campo de texto vacío o con solo espacios,
   **When** el usuario intenta guardar,
   **Then** no se guarda ninguna nota y el botón "Guardar" está deshabilitado.
3. **Given** el permiso de micrófono negado,
   **When** el usuario abre la pantalla de captura,
   **Then** puede escribir y guardar notas por teclado sin ningún paso adicional, y el botón de
   grabar explica cómo conceder el permiso.
4. **Given** el usuario escribió un texto en el campo pero no pulsó "Guardar",
   **When** la app se cierra (incluso a la fuerza) y se vuelve a abrir,
   **Then** el texto reaparece en el campo como borrador y no se creó ninguna nota.

---

### User Story 3 - Revisar notas en la bandeja de entrada (Priority: P2)

El usuario abre la bandeja y ve todas sus notas sin procesar, de la más reciente a la más antigua.
En cada una puede escuchar el audio original, leer la transcripción, corregirla si el
reconocimiento se equivocó, o descartar la nota si no sirve.

**Why this priority**: da control al usuario sobre lo capturado y es la base del flujo "guardar
primero, revisar después". Sin ella las notas se guardan pero no se pueden ver.

**Independent Test**: crear tres notas (dos de voz, una de texto), abrir la bandeja y comprobar el
orden, reproducir un audio, editar una transcripción y descartar una nota.

**Acceptance Scenarios**:

1. **Given** varias notas sin procesar,
   **When** el usuario abre la bandeja,
   **Then** ve todas ordenadas de la más reciente a la más antigua, cada una con su fecha y hora de
   captura, su origen (voz o teclado) y su texto.
2. **Given** una nota de voz con audio conservado,
   **When** el usuario pulsa "Escuchar original",
   **Then** se reproduce el audio y puede pausarlo.
3. **Given** una nota en la bandeja,
   **When** el usuario edita el texto y confirma,
   **Then** el nuevo texto queda guardado y se muestra en la bandeja, y el audio se mantiene.
4. **Given** una nota en la bandeja,
   **When** el usuario la descarta,
   **Then** desaparece de la bandeja y la app ofrece "Deshacer" durante 5 segundos; si lo pulsa, la
   nota vuelve a la bandeja intacta.
5. **Given** la bandeja sin notas,
   **When** el usuario la abre,
   **Then** ve un mensaje que indica que no hay notas pendientes.
6. **Given** una nota de voz cuyo archivo de audio falta o está dañado,
   **When** el usuario la ve en la bandeja o intenta escucharla,
   **Then** la nota sigue en la bandeja con su texto y muestra "Audio no disponible" en lugar de
   "Escuchar original"; la nota no se borra.

---

### User Story 4 - Conservación del audio (Priority: P3)

El audio ocupa espacio, así que la app lo conserva solo mientras sirve: mientras la nota está en la
bandeja y durante 30 días después de procesada. La transcripción (o el texto escrito) no se borra
nunca, salvo que el usuario descarte la nota.

**Why this priority**: evita que el almacenamiento crezca sin límite, pero no bloquea el uso diario
en las primeras semanas.

**Independent Test**: con el reloj del sistema de pruebas, marcar una nota como procesada, avanzar
31 días, ejecutar la limpieza y comprobar que el audio se borró y el texto sigue.

**Acceptance Scenarios**:

1. **Given** una nota de voz en la bandeja desde hace 90 días,
   **When** se ejecuta la limpieza de audio,
   **Then** su audio se conserva.
2. **Given** una nota procesada hace 29 días,
   **When** se ejecuta la limpieza,
   **Then** su audio se conserva.
3. **Given** una nota procesada hace 31 días,
   **When** se ejecuta la limpieza,
   **Then** su audio se borra, su transcripción se conserva y la opción "Escuchar original" ya no
   aparece.
4. **Given** una nota procesada hace exactamente 30 días (30 × 24 horas),
   **When** se ejecuta la limpieza,
   **Then** su audio se borra y su transcripción se conserva.
5. **Given** una nota descartada y ya pasado el plazo de "Deshacer",
   **When** se ejecuta la limpieza,
   **Then** la nota se borra por completo: no queda en el teléfono ni la nota ni su archivo de
   audio, y no puede recuperarse.
6. **Given** el usuario descartó una nota y la app se cerró antes de que vencieran los 5 segundos
   de "Deshacer",
   **When** el usuario vuelve a abrir la app,
   **Then** el descarte es definitivo: la nota no vuelve a la bandeja y se borra por completo.

---

### Edge Cases

- **Interrupción durante la grabación**: ver FR-008.
- **Grabación muy larga**: al minuto la grabación se detiene sola y la nota se guarda como si el
  usuario hubiera soltado el botón.
- **Transcripción que llega tarde**: ver FR-004 y FR-029.
- **Almacenamiento lleno**: ver FR-015 y FR-008.
- **Audio faltante o dañado**: la nota se conserva con su texto y muestra "Audio no disponible".
- **Grabar mientras suena un audio**: empezar a grabar detiene la reproducción.
- **Micrófono ocupado por otra app**: la app avisa que no puede grabar y ofrece escribir la nota.
- **Texto muy largo por teclado**: se acepta hasta 1000 caracteres; el campo no permite escribir
  más.
- **Editar una nota hasta dejarla vacía**: no se permite confirmar un texto vacío en una nota de
  teclado; en una nota de voz, un texto vacío la deja "sin transcripción".
- **Muchas notas en la bandeja** (cientos): la bandeja sigue abriendo y desplazándose con fluidez.
- **Idioma descargándose**: mientras el español elegido se descarga, las notas se guardan igual;
  pueden quedar "sin transcripción" hasta que termine (FR-004, FR-030).
- **El teléfono solo tiene es-ES**: no se usa; se ofrece descargar el primero de FR-030 que el
  teléfono admita, o las notas quedan "sin transcripción" si no admite ninguno.

## Requirements *(mandatory)*

### Functional Requirements

**Captura por voz**

- **FR-001**: La pantalla de captura DEBE ofrecer un botón que graba mientras el usuario lo
  mantiene presionado y termina al soltarlo. Es el único gesto de grabación: no existe modo de
  "tocar para empezar, tocar para terminar".
- **FR-002**: Al soltar el botón, el sistema DEBE persistir la nota (audio + transcripción
  disponible) en el almacenamiento local del teléfono antes de cualquier otro procesamiento. Entre
  soltar el botón y que la nota quede guardada y visible en la bandeja DEBE pasar menos de
  1 segundo; la llegada de la transcripción final no cuenta en ese tiempo.
- **FR-003**: El sistema DEBE transcribir la voz en el propio dispositivo, en español de
  Latinoamérica (FR-030), sin requerir conexión a internet.
- **FR-004**: El sistema DEBE guardar la nota con su audio aunque la transcripción falle. Si llegó
  algún texto parcial, la nota conserva el último recibido; si no llegó ningún texto (fallo del
  reconocedor, silencio, idioma sin conexión no instalado o teléfono sin reconocedor local), la
  nota queda marcada "sin transcripción". El sistema NO reintenta transcribir desde el audio
  guardado; el usuario puede escribir el texto a mano (FR-019). Si falta el idioma sin conexión,
  el sistema DEBE ofrecer descargarlo sin bloquear la grabación.
- **FR-005**: Grabaciones cuyo audio dure menos de 0,5 segundos NO DEBEN crear nota; el sistema
  DEBE mostrar una indicación de cómo grabar.
- **FR-006**: El usuario DEBE poder cancelar una grabación en curso deslizando fuera del botón
  hacia la zona "cancelar"; una grabación cancelada no se guarda.
- **FR-007**: El sistema DEBE detener la grabación automáticamente al minuto (60 segundos) y guardar la
  nota, aunque el usuario siga presionando el botón.
- **FR-008**: Si la grabación se interrumpe, el sistema DEBE guardar lo grabado hasta ese momento
  cuando dure al menos 0,5 segundos. Cuentan como interrupción: llamada entrante, la app pasa a
  segundo plano, pérdida del audio a favor de otra app, micrófono tomado por otra app, permiso de
  micrófono revocado, almacenamiento lleno, cierre forzado, batería agotada y apagado o reinicio
  del teléfono. Si el proceso de la app murió, la nota DEBE recuperarse al reabrir la app, con la
  fecha y hora en que empezó a grabarse. Ante un corte abrupto se puede perder como máximo el
  último medio segundo de audio.
- **FR-009**: La primera vez que el usuario intenta grabar, el sistema DEBE pedir el permiso de
  micrófono; si se niega, el botón de grabar DEBE explicar cómo concederlo y la captura por teclado
  DEBE seguir disponible.

**Captura por teclado**

- **FR-010**: La pantalla de captura DEBE ofrecer un campo de texto y un botón "Guardar" que
  persiste la nota al instante, sin audio.
- **FR-011**: El sistema NO DEBE guardar notas de texto vacías o con solo espacios.
- **FR-012**: Las notas de teclado DEBEN limitarse a 1000 caracteres, tanto al crearlas como al
  editarlas en la bandeja. El texto de las notas de voz no tiene límite de caracteres: lo acota la
  duración máxima de la grabación (FR-007).

**Persistencia**

- **FR-013**: Toda nota guardada DEBE sobrevivir al cierre de la app (incluido el cierre forzado),
  al reinicio del teléfono y a la falta de conexión.
- **FR-014**: La captura NO DEBE requerir conexión a internet ni pasos de confirmación.
- **FR-015**: Si no hay espacio para guardar, el sistema DEBE avisar al usuario sin afectar las
  notas ya guardadas; si ocurre durante una grabación, aplica FR-008. Es la única excepción
  aceptada al Principio I: lo que no cabe físicamente en el teléfono no se puede guardar.

**Bandeja de entrada**

- **FR-016**: El sistema DEBE mostrar en la bandeja todas las notas sin procesar, ordenadas de la
  más reciente a la más antigua.
- **FR-017**: Cada nota en la bandeja DEBE mostrar fecha y hora de captura, origen (voz o teclado),
  su texto (o la marca "sin transcripción") y la opción "Escuchar original" si tiene audio
  conservado. Si el archivo de audio falta o está dañado, DEBE mostrar "Audio no disponible" y la
  nota NO DEBE borrarse por ese motivo.
- **FR-018**: El usuario DEBE poder reproducir y pausar el audio original de una nota. Empezar a
  grabar o descartar la nota que suena DEBE detener la reproducción; editar el texto no la
  detiene.
- **FR-019**: El usuario DEBE poder editar el texto de una nota en la bandeja; el texto editado
  reemplaza al anterior y el audio se mantiene.
- **FR-020**: El usuario DEBE poder descartar una nota; la nota sale de la bandeja y el sistema
  DEBE ofrecer "Deshacer" durante 5 segundos. Si la app se cierra dentro de ese plazo, el descarte
  es definitivo y la nota se borra al reabrir la app.
- **FR-021**: Con la bandeja vacía, el sistema DEBE mostrar un mensaje de "no hay notas
  pendientes".

**Conservación del audio**

- **FR-022**: El sistema DEBE conservar el audio de una nota mientras esté en la bandeja, sin
  límite de tiempo.
- **FR-023**: El sistema DEBE borrar el audio de una nota procesada cuando se cumplan 30 días
  completos (30 × 24 horas) desde que se marcó como procesada.
- **FR-024**: El sistema DEBE borrar por completo una nota descartada (texto y audio) una vez
  vencido el plazo de "Deshacer"; el borrado es definitivo.
- **FR-025**: El sistema NUNCA DEBE borrar por sí solo la transcripción ni el texto de una nota.
  Solo se pierde por acción del usuario: al descartar la nota (FR-024) o al vaciar el texto de una
  nota de voz al editarla.
- **FR-026**: La limpieza (audio vencido, descartes vencidos y recuperación de grabaciones
  interrumpidas) DEBE ejecutarse automáticamente cada vez que la app se abre o vuelve a primer
  plano, sin intervención del usuario.
- **FR-027**: La limpieza DEBE borrar los archivos de audio que no pertenezcan a ninguna nota.

**Borrador y transcripción tardía**

- **FR-028**: El texto escrito en el campo de teclado y aún no guardado DEBE conservarse como
  borrador si la app se cierra (incluido el cierre forzado) y reaparecer en el campo al reabrirla.
  El borrador no es una nota: no aparece en la bandeja hasta que el usuario pulsa "Guardar".
- **FR-029**: Si el usuario edita el texto de una nota de voz, el texto que el reconocimiento
  entregue después NO DEBE reemplazar esa edición.
- **FR-030**: El reconocedor DEBE usar español de Latinoamérica, con este orden de preferencia:
  es-CO, es-US, es-MX, es-419. En modo "Automático" el sistema DEBE usar el primero de la lista
  instalado sin conexión; si ninguno está instalado, el que se esté descargando, y si no, el primero
  descargable, ofreciendo descargarlo sin bloquear la grabación (FR-004). NUNCA DEBE usar es-ES ni
  otro idioma fuera de la lista; si el teléfono no admite ninguno, las notas de voz se guardan con
  audio y "sin transcripción". El usuario DEBE poder elegir uno de los cuatro (los que su teléfono
  no admite se ven deshabilitados) o volver a "Automático"; la elección se guarda en ajustes,
  sobrevive al cierre de la app y aplica desde la siguiente grabación. Elegir un idioma no
  instalado pide su descarga.
- **FR-031**: El sistema DEBE interpretar montos en español como un número entero de unidades de la
  moneda: "120.000", "120,000", "120 mil" y "ciento veinte mil" valen 120000. También cifras sin
  separador, "$" y "pesos", y decimales solo antes de "mil"/"millones" ("1,5 millones" = 1500000).
  Lo que no sea un monto entero positivo ("12,50", "hola", "0") no es un monto. En esta feature el
  intérprete no se muestra en la interfaz; lo usará la feature 2.

### Key Entities

- **Nota (captura)**: entrada cruda del usuario. Atributos: origen (voz o teclado), texto
  (transcripción o texto escrito, puede faltar en una nota de voz), referencia al audio (solo voz,
  puede haberse borrado), estado (grabando, pendiente, procesada, descartada), fecha y hora de
  captura (para voz, el momento en que empezó la grabación), fecha en que pasó a procesada o
  descartada. "Grabando" es un estado interno mientras dura la grabación y nunca aparece en la
  bandeja. El estado "descartada" solo dura el plazo de "Deshacer"; después la nota deja de
  existir. Es la fuente de verdad que las features siguientes interpretarán.
- **Audio de la nota**: grabación original asociada a una nota de voz. Su vida útil la determina
  el estado de la nota (FR-022 a FR-024); los archivos sin nota se borran (FR-027).
- **Borrador de teclado**: texto escrito y aún no guardado. Hay uno solo; se conserva entre
  aperturas de la app (FR-028) y se vacía al guardar la nota.
- **Ajustes**: preferencias del usuario guardadas en el teléfono. Hoy solo el idioma del
  reconocedor ("Automático" o uno de los cuatro de FR-030).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Desde la pantalla de captura abierta, el usuario completa una nota de voz o de texto
  corta en menos de 3 segundos (sin contar el tiempo que habla o escribe más allá de una frase
  corta).
- **SC-002**: La nota queda guardada y visible en la bandeja en menos de 1 segundo después de
  soltar el botón o pulsar "Guardar", medido en el teléfono de desarrollo (Android 13 o superior)
  con notas de voz de hasta 60 segundos.
- **SC-003**: En 50 pruebas de cierre forzado en cualquier momento después de soltar o guardar
  (incluido de inmediato), el 100 % de las notas aparece en la bandeja al reabrir la app.
- **SC-004**: En 20 notas capturadas en modo avión, el 100 % se guarda correctamente.
- **SC-005**: En 20 notas grabadas en condiciones en que el reconocimiento no produce texto
  (silencio, ruido fuerte), el 100 % se guarda con su audio reproducible.
- **SC-006**: Con 500 notas en la bandeja, la bandeja se abre en menos de 1 segundo.
- **SC-007**: Tras la limpieza, ninguna nota procesada hace 30 días o más conserva su audio, y el
  100 % de las notas no descartadas conserva su texto.

## Assumptions

- En esta feature ninguna acción del usuario marca una nota como "procesada": ese paso lo hará la
  interpretación con IA (feature 2). La regla de 30 días se implementa y prueba ahora usando el
  estado "procesada" directamente.
- La captura se inicia desde la pantalla principal de la app; los accesos rápidos (mosaico,
  widget, atajos de hardware, pantalla de bloqueo, burbuja) son de la feature 5.
- Cada nota tiene un solo texto: editarlo reemplaza la versión anterior y no se guarda la
  transcripción original ni un historial de ediciones. Mientras exista, el audio es la referencia
  de lo que se dijo. Los evals de IA (feature 2) se arman con frases preparadas para ese fin.
- "La transcripción se conserva siempre" aplica a las notas que el usuario no descartó; descartar
  es la única vía para borrar una nota y no hay papelera.
- La transcripción usa el reconocedor de voz del sistema en español de Latinoamérica (FR-030); su
  calidad depende del dispositivo y no es criterio de aceptación de esta feature. Qué variantes
  ofrece cada teléfono depende del fabricante: el Redmi 15 de desarrollo solo ofrece es-US.
- Los montos se expresan en unidades enteras de la moneda única (pesos colombianos, sin
  centavos). La conversión a la unidad mínima configurada y la moneda se definen en la feature 2.
- Riesgo para el plan: en muchos Android el reconocedor envía el audio a la nube por defecto. El
  plan debe garantizar FR-003 (y el Principio III): usar solo reconocimiento en el dispositivo,
  verificar que el paquete de español sin conexión esté instalado y ofrecer descargarlo si falta.
- Fuera de alcance (feature futura): transcripción local con Whisper como respaldo, para
  retranscribir desde el audio guardado las notas "sin transcripción". Antes se hará un prototipo
  (modelo *base* en un teléfono real: tiempo, calidad en español, batería, frases inventadas ante
  silencio). Si se adopta, cambia la respuesta a la pregunta 2 de Clarifications (habría
  reintento) y debe justificarse como dependencia en su plan (Principio VIII). Las notas que aún
  conserven su audio podrán retranscribirse.
- Riesgo a verificar en el teléfono real: que el reconocedor local acepte el audio que graba la
  app. Si no lo hace, aplica FR-004 (la nota se guarda con audio y "sin transcripción").
- Plataforma de esta feature: Android **13 o superior** (requisito para transcribir solo en el
  dispositivo; ver `research.md` R2). iOS se construye después sobre el mismo núcleo (feature 6).
- Sin copia de seguridad hasta la feature 7: desinstalar la app o borrar sus datos borra todas las
  notas.
- Las reglas de tiempo (5 segundos de "Deshacer", 30 días de audio) usan el reloj del teléfono. Un
  cambio manual de fecha u hora puede adelantar o atrasar la limpieza, y se acepta. Las fechas se
  guardan en hora universal, así que un cambio de zona horaria no las altera.
- Detalles técnicos (formato del audio, base de datos, limpieza) están decididos en `plan.md` y
  `research.md` de esta feature.
