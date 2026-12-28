# Checklist de requisitos: exactitud del dinero

**Purpose**: Revisar que los requisitos de saldos, movimientos, presupuestos, fechas y migración
estén completos, claros y sin contradicciones antes de `/speckit-tasks`.
**Created**: 2026-12-28
**Feature**: [spec.md](../spec.md) · [plan.md](../plan.md)
**Alcance**: spec + plan (research, data-model, contracts/money-rules.md). Nivel estándar.

> Un `[x]` significa que el revisor considera el requisito bien escrito, no que esté implementado.
> `/speckit-implement` lee estas marcas pero no las cambia.

## Completitud

- [x] CHK001 ¿Está definido qué pasa con una operación autoguardada cuyo monto es nulo o cero (no puede ser movimiento, pero tampoco está "Por revisar")? [Gap, Spec §FR-001, data-model §Vista]
- [x] CHK002 ¿Está definido qué pasa con una transferencia de nota sin cuenta destino o con destino igual al origen, si llega autoguardada? [Gap, Spec §Edge Cases, data-model §Vista]
- [x] CHK003 ¿Se especifica qué fecha recibe un ajuste o transferencia manual cuando el usuario no la cambia, y si puede ser futura? [Completeness, Spec §FR-008, §FR-021]
- [x] CHK004 ¿Está definido si un ajuste manual puede editarse después y cómo se recalcula su monto (¿guarda la diferencia o el saldo objetivo?)? [Gap, Spec §FR-021, contracts/money-rules §Saldos]
- [x] CHK005 ¿Está definido el saldo inicial "a qué fecha" corresponde (¿antes de todo movimiento, o desde una fecha elegida?)? [Gap, Spec §FR-005, research R5]
- [x] CHK006 ¿Se especifica cómo cuenta un movimiento de una categoría archivada en el dashboard de un periodo pasado y en el actual? [Completeness, Spec §FR-009]
- [x] CHK007 ¿Están definidos los requisitos para borrar una cuenta sin movimientos pero con presupuestos o movimientos manuales que la referencian? [Gap, Spec §FR-007, data-model §manual_movement]
- [x] CHK008 ¿Se define qué ocurre con los presupuestos de una categoría que se borra reasignando sus movimientos o que se archiva? [Gap, Spec US5, data-model §budget]

## Claridad

- [x] CHK009 ¿Está claro si "saldo al final del periodo" para el mes actual incluye movimientos con fecha futura dentro del mes, y es coherente con la vista de año? [Clarity, research R5, Spec §FR-014]
- [x] CHK010 ¿Está cuantificada la regla del saldo total con cuentas archivadas ("archivadas con saldo ≠ 0") y figura en la spec, no solo en el contrato? [Clarity, contracts/money-rules §Saldos, Spec §FR-014]
- [x] CHK011 ¿Está definido el límite superior e inferior de los montos (máximo 999.999.999.999) en la spec y en todos los formularios, incluidos saldo inicial y ajustes negativos? [Clarity, Spec §Edge Cases, data-model]
- [x] CHK012 ¿Está claro cómo se convierte el monto de la IA a la unidad mínima en monedas con decimales y qué pasa con "11,50 dólares"? [Ambiguity, research R6, Spec §FR-004]
- [x] CHK013 ¿Están definidos los bordes de un mes y un año en hora local (primer y último día inclusive) para filtrar movimientos? [Clarity, Spec §FR-015]
- [x] CHK014 ¿Está claro cómo se ordenan las categorías con el mismo porcentaje, las que no tienen tope y "Sin categoría"? [Clarity, Spec §FR-014, contracts/ui-finanzas §Inicio]

## Consistencia

- [x] CHK015 ¿Coinciden los umbrales de color de la spec (FR-013, "70 % a 90 %") con las condiciones enteras del contrato en los bordes exactos de 70 % y 90 %? [Consistency, Spec §FR-013, contracts/money-rules §Presupuesto]
- [x] CHK016 ¿Es coherente FR-001 ("exactamente un movimiento por operación") con la vista que excluye operaciones cuya cuenta no existe? [Conflict, Spec §FR-001, data-model §Vista]
- [x] CHK017 ¿Es coherente "las archivadas no se ofrecen al confirmar" (FR-009) con el caso límite "cuenta archivada → Por revisar" y con la tarjeta de edición de la 2b? [Consistency, Spec §FR-009, §Edge Cases]
- [x] CHK018 ¿Es coherente la vista de año del presupuesto (suma de 12 topes) entre la spec (Assumptions) y research R8, incluido un año en curso con meses futuros? [Consistency, Spec §Assumptions, research R8]
- [x] CHK019 ¿Coinciden las reglas de tipo de categoría (gasto/ingreso) con lo que pasa si un gasto usa una categoría de tipo ingreso? [Conflict, Spec §FR-010, §FR-011]

## Calidad de los criterios de aceptación

- [x] CHK020 ¿Es verificable SC-001 sin ambigüedad (qué tipos, qué fechas y qué cálculo de referencia)? [Measurability, Spec §SC-001, contracts/money-rules §Casos]
- [x] CHK021 ¿SC-004 define qué se compara para declarar que "no se pierde ninguna nota, interpretación ni operación"? [Measurability, Spec §SC-004]
- [x] CHK022 ¿Tienen los escenarios de US3 montos y topes concretos que cubran los cuatro colores y el monto excedido? [Acceptance Criteria, Spec US3]

## Cobertura de escenarios

- [x] CHK023 ¿Están cubiertos los cambios de una operación que mueve el movimiento de mes (por ejemplo, corregir la fecha de diciembre a enero)? [Coverage, Spec §FR-002]
- [x] CHK024 ¿Está cubierto el caso de cambiar la cuenta de una operación ya registrada (el saldo de la vieja sube y el de la nueva baja)? [Coverage, Spec §FR-002]
- [x] CHK025 ¿Está cubierta la reinterpretación que cambia el tipo (de gasto a nota o al revés) y su efecto en los saldos? [Coverage, Spec §Edge Cases]
- [x] CHK026 ¿Está cubierto el renombrado de una cuenta a un nombre que difiere solo en mayúsculas y su cascada a las operaciones? [Coverage, research R2]

## Casos de borde

- [x] CHK027 ¿Se definen requisitos para saldos negativos en el saldo total y en el ajuste (ajustar de −$10.000 a $0)? [Edge Case, Spec §Edge Cases]
- [x] CHK028 ¿Se especifica qué pasa con movimientos con fecha anterior a la creación de la cuenta o muy antiguos (otro año)? [Edge Case, Gap]
- [x] CHK029 ¿Se define el comportamiento si el usuario cambia la zona horaria del teléfono y una nota queda en otro día? [Edge Case, research R3]

## Migración y supuestos

- [x] CHK030 ¿Está definido qué pasa si la migración 3→4 falla a mitad (¿se revierte completa?) y que las notas no se tocan? [Gap, Spec §FR-003, plan §Constitution I]
- [x] CHK031 ¿Está validado el supuesto de que las operaciones existentes tienen nombres de cuenta que coinciden con el catálogo, y qué pasa con las que no? [Assumption, data-model §Vista, research R2]
- [x] CHK032 ¿Está documentado que el relleno de fechas nulas usa la zona del teléfono en el momento de migrar, y que se acepta esa aproximación? [Assumption, research R3]

## Notes

- Revisado el 2026-12-28 con el dueño: decisiones D1–D5 (opciones recomendadas) y el resto
  aprobado; los 32 puntos quedan resueltos en spec.md (FR-001, FR-004, FR-007 a FR-010, FR-013 a
  FR-015, FR-021, FR-023, SC-001, SC-004, casos límite, supuestos), research.md (R1.1, R5, R6, R8),
  data-model.md y contracts/.
