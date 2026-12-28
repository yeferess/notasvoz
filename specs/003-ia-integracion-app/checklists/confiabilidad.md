# Checklist de confiabilidad: cola de interpretación y reintentos (feature 2b)

**Purpose**: Revisar que los requisitos de la cola, los reintentos y la recuperación estén
completos, claros y coherentes entre spec y plan antes de `/speckit-tasks`.
**Created**: 2026-12-16
**Feature**: [spec.md](../spec.md) · [plan.md](../plan.md) · [research.md](../research.md) ·
[data-model.md](../data-model.md)

**Nota de propiedad**: esta lista es del revisor. `[x]` significa que el revisor considera que el
requisito está bien escrito, no que esté implementado. `/speckit-implement` lee estas marcas pero
no las cambia.

## Completitud de los requisitos

- [x] CHK001 ¿Está definido qué pasa con las notas que ya estaban en la bandeja antes de instalar esta versión? ¿Entran a la cola al actualizar la app? [Gap, Spec §FR-001]
- [x] CHK002 ¿Está definido qué pasa con las notas guardadas mientras la app no tenía token o URL ("Interpretación no configurada") cuando después se instala una versión configurada? [Gap, Research R10]
- [x] CHK003 ¿La spec exige recuperar una nota que quedó "interpretando" cuando el proceso murió a mitad del intento, o esa regla solo está en el plan? [Gap, Data-model §interpretation_job]
- [x] CHK004 ¿Está definido qué pasa si el servicio respondió bien pero falla el guardado local de la interpretación (por ejemplo, almacenamiento lleno)? Ese intento ya gastó cupo. [Gap, Exception Flow]
- [x] CHK005 ¿Está definido qué pasa al editar la transcripción de una nota que está esperando en la cola, no en vuelo? [Gap, Spec §Edge Cases]
- [x] CHK006 ¿Está definido si editar la transcripción de una nota ya procesada la devuelve a la Bandeja o la deja procesada hasta que el usuario pida "Volver a interpretar"? [Gap, Spec §FR-017]
- [x] CHK007 ¿Está definido qué pasa con la interpretación anterior si "Volver a interpretar" falla? ¿Se conserva o se pierde? [Gap, Spec §US5]
- [x] CHK008 ¿Está definido qué pasa con las operaciones ya aceptadas o corregidas a mano cuando "Volver a interpretar" reemplaza la interpretación? [Gap, Spec §FR-017]
- [x] CHK009 ¿Está definido si "Volver a interpretar" reinicia el contador de 3 intentos que gastan cupo? [Gap, Spec §FR-005]
- [x] CHK010 ¿Está definido el comportamiento ante una respuesta con una versión del contrato distinta de 1? [Gap, Spec §FR-007]

## Claridad de los requisitos

- [x] CHK011 ¿Está claro si un "tiempo agotado" después de enviar la petición gasta cupo? El Worker pudo haberla procesado, y el plan lo trata como "sin red" y sin tope. [Ambiguity, Spec §FR-005, Research R3]
- [x] CHK012 ¿Están cuantificadas las "esperas crecientes" en la spec, o solo en el plan (30 s × 4ⁿ con tope de 1 h)? [Clarity, Spec §FR-005]
- [x] CHK013 ¿Está definido cuándo una nota con esperas pendientes se muestra como "Pendiente" y cuándo como "Se interpretará más tarde"? [Clarity, Spec §FR-016, Research R8]
- [x] CHK014 ¿Está claro qué cuenta como "olvidada" en SC-003 (por ejemplo, una nota que sigue pendiente X minutos después de volver la red)? [Measurability, Spec §SC-003]
- [x] CHK015 ¿Está claro el orden de proceso cuando una nota más antigua tiene un turno futuro y otra más nueva ya puede enviarse? ¿Bloquea o se salta? [Ambiguity, Spec §FR-003]
- [x] CHK016 ¿Está definido el plazo máximo de una petición desde el lado de la app (el plan dice 20 s) y si ese plazo cuenta para los 10 s de SC-001? [Clarity, Spec §SC-001, Research R3]

## Coherencia entre requisitos

- [x] CHK017 ¿Coinciden las dos filas de research R3 sobre la respuesta que no cumple el contrato? Una la marca `FAILED` sin reintento y otra la cuenta como `interpretacion_invalida` reintentable. [Conflict, Research R3, Spec §Edge Cases]
- [x] CHK018 ¿Es coherente "Volver a interpretar se envía una sola vez" (US5-3) con el tope de 3 reintentos automáticos (FR-005)? Tras pedirlo a mano, ¿reintenta solo o no? [Consistency, Spec §US5, §FR-005]
- [x] CHK019 ¿Es coherente la lista de errores que gastan cupo entre FR-005, la sección Clarifications y R3, incluido `configuracion_invalida`? [Consistency]
- [x] CHK020 ¿Es coherente "como máximo 1 intento por nota cada 30 s" con el reintento inmediato que el plan lanza al guardar una nota con la app abierta? [Consistency, Spec §FR-005, Research R2]
- [x] CHK021 ¿Es coherente que la nota pase a "procesada" al guardar la interpretación (FR-012) con que el trabajo se borre en la misma transacción (data-model)? ¿Está explícito en la spec que ambas cosas son atómicas? [Consistency, Spec §FR-012]

## Calidad de los criterios de aceptación

- [x] CHK022 ¿SC-002 define qué pasa con más de 8 notas pendientes (por ejemplo, 20 al volver la red, que superan el límite por minuto)? [Measurability, Spec §SC-002]
- [x] CHK023 ¿Se pueden verificar FR-004 y SC-006 sin depender del servicio real, con respuestas simuladas para cada código del contrato? [Measurability, Spec §SC-006]
- [x] CHK024 ¿Tiene SC-003 un procedimiento repetible: cuántas notas, en qué momento se fuerza el cierre o el reinicio, y cuánto se espera? [Measurability, Spec §SC-003]

## Cobertura de escenarios

- [x] CHK025 ¿Cubren los requisitos el cierre forzado de la app desde Ajustes de Android, que detiene los trabajos en segundo plano hasta abrir la app otra vez? [Coverage, Gap, Spec §FR-002]
- [x] CHK026 ¿Cubren los requisitos el cupo **mensual** agotado (350), en el que la espera puede ser de días, y lo que ve el usuario? [Coverage, Spec §Edge Cases]
- [x] CHK027 ¿Cubren los requisitos un servicio caído por horas, donde muchas notas agotan sus 3 intentos? ¿Hay una forma de reintentar todas a la vez o solo una por una? [Coverage, Gap]
- [x] CHK028 ¿Cubren los requisitos el descarte de una nota que ya agotó sus intentos (`FAILED`)? [Coverage, Spec §Edge Cases]

## Casos límite

- [x] CHK029 ¿Está definido el efecto de cambiar la hora del teléfono sobre los turnos de reintento ya programados? [Edge Case, Gap]
- [x] CHK030 ¿Está definido qué pasa si la misma nota se intenta procesar dos veces a la vez (la app abierta y el trabajo en segundo plano)? ¿La spec lo exige o solo el plan (Mutex)? [Edge Case, Research R2]
- [x] CHK031 ¿Está definido qué pasa si se quita una cuenta mientras su nota está en vuelo y la respuesta la usa? [Edge Case, Spec §FR-023]

## Dependencias y supuestos

- [x] CHK032 ¿Está documentado como supuesto que el sistema puede retrasar el trabajo en segundo plano (ahorro de batería, Doze) y cuánto retraso se acepta frente a SC-002? [Assumption, Spec §Edge Cases]
- [x] CHK033 ¿Está documentado que la cola depende de que el Worker no cambie el contrato v1 sin aviso, y cómo se detectaría? [Dependency, Spec §Assumptions]

## Notes

- Generada a partir de spec.md, plan.md, research.md y data-model.md.
- Se marca con `[x]` solo lo que el revisor considere bien escrito.
- 2026-12-16: los 33 puntos se cerraron con las decisiones D1–D3 (opción A) y los cambios aprobados por el dueño; se marcaron a pedido suyo tras comprobar que cada cambio está en spec.md, research.md (R3, R8, R14) o data-model.md.
