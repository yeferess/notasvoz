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
   **When** la app se cierra a la fuerza antes de 1 segundo,
   **Then** al reabrir la app la nota está en la bandeja con su audio reproducible.
3. **Given** el teléfono sin conexión a internet,
   **When** el usuario graba una nota,
   **Then** la nota se guarda igual que con conexión y aparece en la bandeja.
4. **Given** el reconocimiento de voz falla o no produce texto,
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
4. **Given** una nota descartada y ya pasado el plazo de "Deshacer",
   **When** se ejecuta la limpieza,
   **Then** la nota se borra por completo (texto y audio) y no puede recuperarse.

---

### Edge Cases

- **Cierre durante la grabación** (llamada entrante, batería agotada, la app pasa a segundo plano):
  se guarda la nota con el audio grabado hasta ese momento si dura al menos 0,5 segundos.
- **Grabación muy larga**: al minuto la grabación se detiene sola y la nota se guarda como si el
  usuario hubiera soltado el botón.
- **Transcripción que llega tarde**: si el reconocimiento entrega el texto después de soltar el
  botón, la nota ya está guardada con su audio y el texto se agrega cuando llega; si la app se
  cierra antes, la nota queda "sin transcripción".
- **Almacenamiento lleno**: la app avisa que no pudo guardar la nota nueva; las notas anteriores no
  se ven afectadas.
- **Micrófono ocupado por otra app**: la app avisa que no puede grabar y ofrece escribir la nota.
- **Texto muy largo por teclado**: se acepta hasta 1000 caracteres; el campo no permite escribir
  más.
- **Editar una nota hasta dejarla vacía**: no se permite confirmar un texto vacío en una nota de
  teclado; en una nota de voz, un texto vacío la deja "sin transcripción".
- **Muchas notas en la bandeja** (cientos): la bandeja sigue abriendo y desplazándose con fluidez.

## Requirements *(mandatory)*

### Functional Requirements

**Captura por voz**

- **FR-001**: La pantalla de captura DEBE ofrecer un botón que graba mientras el usuario lo
  mantiene presionado y termina al soltarlo. Es el único gesto de grabación: no existe modo de
  "tocar para empezar, tocar para terminar".
- **FR-002**: Al soltar el botón, el sistema DEBE persistir la nota (audio + transcripción
  disponible) en el almacenamiento local del teléfono antes de cualquier otro procesamiento y en
  menos de 1 segundo.
- **FR-003**: El sistema DEBE transcribir la voz en el propio dispositivo, en español, sin requerir
  conexión a internet.
- **FR-004**: Si la transcripción falla o está vacía, el sistema DEBE guardar igualmente la nota con
  su audio y marcarla "sin transcripción". El sistema NO reintenta transcribir desde el audio
  guardado; el usuario puede escribir el texto a mano (FR-019).
- **FR-005**: Pulsaciones de menos de 0,5 segundos NO DEBEN crear nota; el sistema DEBE mostrar una
  indicación de cómo grabar.
- **FR-006**: El usuario DEBE poder cancelar una grabación en curso deslizando fuera del botón
  hacia la zona "cancelar"; una grabación cancelada no se guarda.
- **FR-007**: El sistema DEBE detener la grabación automáticamente al minuto (60 segundos) y guardar la
  nota, aunque el usuario siga presionando el botón.
- **FR-008**: Si la grabación se interrumpe (llamada, app en segundo plano, cierre), el sistema
  DEBE guardar lo grabado hasta ese momento cuando dure al menos 0,5 segundos.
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
  notas ya guardadas.

**Bandeja de entrada**

- **FR-016**: El sistema DEBE mostrar en la bandeja todas las notas sin procesar, ordenadas de la
  más reciente a la más antigua.
- **FR-017**: Cada nota en la bandeja DEBE mostrar fecha y hora de captura, origen (voz o teclado),
  su texto (o la marca "sin transcripción") y la opción "Escuchar original" si tiene audio
  conservado.
- **FR-018**: El usuario DEBE poder reproducir y pausar el audio original de una nota.
- **FR-019**: El usuario DEBE poder editar el texto de una nota en la bandeja; el texto editado
  reemplaza al anterior y el audio se mantiene.
- **FR-020**: El usuario DEBE poder descartar una nota; la nota sale de la bandeja y el sistema
  DEBE ofrecer "Deshacer" durante 5 segundos.
- **FR-021**: Con la bandeja vacía, el sistema DEBE mostrar un mensaje de "no hay notas
  pendientes".

**Conservación del audio**

- **FR-022**: El sistema DEBE conservar el audio de una nota mientras esté en la bandeja, sin
  límite de tiempo.
- **FR-023**: El sistema DEBE borrar el audio de una nota 30 días después de marcada como
  procesada.
- **FR-024**: El sistema DEBE borrar por completo una nota descartada (texto y audio) una vez
  vencido el plazo de "Deshacer"; el borrado es definitivo.
- **FR-025**: Salvo el descarte explícito del usuario (FR-024), el sistema NUNCA DEBE borrar la
  transcripción ni el texto de una nota.
- **FR-026**: La limpieza de audio DEBE ejecutarse automáticamente al menos una vez al día mientras
  la app se use, sin intervención del usuario.

### Key Entities

- **Nota (captura)**: entrada cruda del usuario. Atributos: origen (voz o teclado), texto
  (transcripción o texto escrito, puede faltar en una nota de voz), referencia al audio (solo voz,
  puede haberse borrado), estado (pendiente, procesada, descartada), fecha y hora de captura, fecha
  en que pasó a procesada o descartada. El estado "descartada" solo dura el plazo de "Deshacer";
  después la nota deja de existir. Es la fuente de verdad que las features siguientes
  interpretarán.
- **Audio de la nota**: grabación original asociada a una nota de voz. Su vida útil la determina
  el estado de la nota (FR-022 a FR-024).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Desde la pantalla de captura abierta, el usuario completa una nota de voz o de texto
  corta en menos de 3 segundos (sin contar el tiempo que habla o escribe más allá de una frase
  corta).
- **SC-002**: La nota queda guardada en menos de 1 segundo después de soltar el botón o pulsar
  "Guardar".
- **SC-003**: En 50 pruebas de cierre forzado inmediatamente después de guardar, el 100 % de las
  notas aparece en la bandeja al reabrir la app.
- **SC-004**: El 100 % de las notas capturadas sin conexión a internet se guarda correctamente.
- **SC-005**: El 100 % de las notas cuyo reconocimiento de voz falla se guarda con su audio
  reproducible.
- **SC-006**: Con 500 notas en la bandeja, la bandeja se abre en menos de 1 segundo.
- **SC-007**: Tras la limpieza, ninguna nota procesada hace más de 30 días conserva su audio, y el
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
- La transcripción usa el reconocedor de voz del sistema en español (es-CO); su calidad depende del
  dispositivo y no es criterio de aceptación de esta feature.
- Riesgo para el plan: en muchos Android el reconocedor envía el audio a la nube por defecto. El
  plan debe garantizar FR-003 (y el Principio III): usar solo reconocimiento en el dispositivo,
  verificar que el paquete de español sin conexión esté instalado y ofrecer descargarlo si falta.
- Fuera de alcance (feature futura): transcripción local con Whisper como respaldo, para
  retranscribir desde el audio guardado las notas "sin transcripción". Antes se hará un prototipo
  (modelo *base* en un teléfono real: tiempo, calidad en español, batería, frases inventadas ante
  silencio). Si se adopta, cambia la respuesta a la pregunta 2 de Clarifications (habría
  reintento) y debe justificarse como dependencia en su plan (Principio VIII). Las notas que aún
  conserven su audio podrán retranscribirse.
- Plataforma de esta feature: Android. iOS se construye después sobre el mismo núcleo (feature 6).
- Detalles técnicos (formato y bitrate del audio, base de datos, tareas en segundo plano) están en
  `docs/plan-consolidado.md` y se deciden en `/speckit-plan`.
