---
description: "Task list for Finanzas y dashboard (feature 3)"
---

# Tasks: Finanzas y dashboard

**Input**: Design documents from `specs/004-finanzas-dashboard/`
**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: obligatorios por la constitución (Principio VII): cada escenario determinista tiene
prueba en `commonTest`, escrita antes que su implementación; integración verificada en el teléfono.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede hacer en paralelo (archivos distintos, sin dependencias pendientes)
- **[Story]**: historia de usuario de spec.md (US1…US6)

## Path Conventions

- Código común: `shared/src/commonMain/kotlin/com/yeferess/notasvoz/`
- Esquema: `shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/`
- Pruebas: `shared/src/commonTest/kotlin/com/yeferess/notasvoz/`
- Prueba de migración: `shared/src/androidHostTest/kotlin/com/yeferess/notasvoz/`

---

## Phase 1: Setup (Shared Infrastructure)

- [ ] T001 Crear el paquete `finance/` y `finance/model/` con `MovementKind` (GASTO, INGRESO, TRANSFERENCIA, AJUSTE), `MovementSource` (NOTE, MANUAL), `Movement`, `Period` (Month/Year) y `BudgetColor` (VERDE, AMARILLO, ROJO, EXCEDIDO) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/finance/model/Finance.kt
- [ ] T002 [P] Crear specs/004-finanzas-dashboard/verificacion-dispositivo.md con una fila por paso de quickstart.md (1–10) y por SC-001 a SC-006, todas en ⏳

---

## Phase 2: Foundational (Blocking Prerequisites)

**⚠️ CRITICAL**: ninguna historia puede empezar antes de terminar esta fase.

- [ ] T003 Agregar columnas a `account` (data-model.md: `account.initial_balance`, `account.archived`, `account.initial_balance_edited`) y a `category` (data-model.md: `category.kind`, `category.color`, `category.archived`) en el esquema de instalación nueva de shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/Catalog.sq; "Salario" con kind INGRESO y colores por `position` (research R9); después ampliar `CatalogEntry` con esos campos en shared/src/commonMain/kotlin/com/yeferess/notasvoz/catalog/CatalogRepository.kt sin romper la 2b
- [ ] T004 Crear shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/Finance.sq con la tabla `manual_movement` (data-model.md: `manual_movement.kind`, `manual_movement.amount`, `manual_movement.account_id`, `manual_movement.target_account_id`, `manual_movement.date`, `manual_movement.description`, `manual_movement.created_at`), la tabla `budget` (data-model.md: `budget.category_id`, `budget.month`, `budget.amount`) con su índice único, los índices nuevos y la vista `movement` (data-model.md §Vista `movement`)
- [ ] T005 Escribir la migración 3→4 en shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/3.sqm: columnas y tablas de T003/T004, kind y color de las categorías existentes, relleno de `operation.date` nulas con la fecha local de su nota (research R3), y paso a PENDING_REVIEW de las operaciones registradas que no cumplan FR-023 (research R1.1)
- [ ] T006 Escribir la prueba de migración en shared/src/androidHostTest/kotlin/com/yeferess/notasvoz/MigrationV4Test.kt: base v3 con notas, interpretaciones y operaciones (válidas, sin fecha y con cuenta inexistente) → v4; mismas filas y contenido salvo estado y fecha esperados (FR-003, SC-004); categorías con kind y color
- [ ] T007 Escribir pruebas de `Currency` (decimales, formato "$15.000", "US$11,00", unidades × 10^decimales; FR-004, FR-019) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/CurrencyTest.kt
- [ ] T008 Implementar `Currency` (lista COP, USD, EUR, MXN, PEN, CLP, ARS y formato propio, research R6) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/finance/Currency.kt hasta que pase T007
- [ ] T009 [P] Escribir pruebas de `Period` (FR-015: bordes de mes y año en fecha local, anterior/siguiente, cruce de año, contracts/money-rules.md §Presupuesto "Periodos") en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/PeriodTest.kt
- [ ] T010 [P] Implementar `Period` en shared/src/commonMain/kotlin/com/yeferess/notasvoz/finance/Period.kt hasta que pase T009
- [ ] T011 Registrar `FinanceRepository`, `BudgetRepository`, `DashboardService` y la moneda (`app_setting` clave `currency`, data-model.md §app_setting) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/AppContainer.kt, con COP por defecto en instalaciones con notas previas (research R6)

**Checkpoint**: la base v4 existe, migra sin perder datos y las piezas puras de moneda y periodo pasan sus pruebas.

---

## Phase 3: User Story 1 - Lo que dicto se refleja en mis saldos (Priority: P1) 🎯 MVP

**Goal**: las operaciones registradas de la 2b son movimientos y mueven saldos exactos.

**Independent Test**: cuentas con saldo inicial conocido + notas de gasto, ingreso y transferencia → saldos exactos; corregir, descartar y reinterpretar los cambian igual.

### Tests for User Story 1 ⚠️

- [ ] T012 [P] [US1] Escribir pruebas de validez de operaciones (FR-023: sin monto, cuenta inexistente o archivada, transferencia sin destino o con destino igual) para `ReviewRules.initialState` y `OperationRepository.validate` en shared/src/commonTest/kotlin/com/yeferess/notasvoz/interpretation/ReviewRulesFinanceTest.kt
- [ ] T013 [P] [US1] Escribir pruebas de saldo con la vista `movement` (US1 escenarios 1–12, FR-001, FR-002, FR-005; contracts/money-rules.md §Signo y §Saldos) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/BalanceTest.kt
- [ ] T014 [P] [US1] Escribir pruebas de transferencias (saldo total sin cambio, excluidas de gastos e ingresos, FR-006) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/TransferTest.kt
- [ ] T015 [P] [US1] Escribir la prueba de referencia de SC-001 (200 movimientos de los cuatro tipos en 3 meses con semilla fija contra un cálculo independiente) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/ReferenceBalanceTest.kt
- [ ] T016 [P] [US1] Escribir pruebas del renombrado en cascada (también solo mayúsculas) de cuentas y categorías hacia `operation` (research R2) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/catalog/CatalogFinanceTest.kt
- [ ] T017 [P] [US1] Escribir la prueba de FR-022 (se envía como "ahora" la hora de la nota y una operación sin fecha recibe la fecha local de la nota) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/interpretation/NoteDateTest.kt

### Implementation for User Story 1

- [ ] T018 [US1] Ampliar `ReviewRules.initialState` y `OperationRepository.validate`/`confirm` con FR-023 usando las cuentas no archivadas (data-model.md: `account.archived`) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/interpretation/ReviewRules.kt y OperationRepository.kt hasta que pase T012
- [ ] T019 [US1] Cambiar `InterpretationRunner` para enviar `created_at` de la nota como "ahora" y rellenar la fecha vacía de cada operación al guardar (research R3) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/interpretation/InterpretationRunner.kt hasta que pase T017
- [ ] T020 [US1] Agregar consultas de saldos por cuenta hasta una fecha, totales de gastos e ingresos por periodo y movimientos por periodo sobre la vista en shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/Finance.sq
- [ ] T021 [US1] Implementar `FinanceRepository` (saldo por cuenta y total al final de un periodo con la regla de archivadas, totales, lista observable de movimientos) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/finance/FinanceRepository.kt hasta que pasen T013–T015
- [ ] T022 [US1] Implementar el renombrado en cascada en la misma transacción en shared/src/commonMain/kotlin/com/yeferess/notasvoz/catalog/CatalogRepository.kt y Catalog.sq hasta que pase T016
- [ ] T023 [US1] Enviar al servicio solo las cuentas y categorías no archivadas (FR-009, data-model.md: `account.archived`, `category.archived`) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/catalog/CatalogRepository.kt
- [ ] T024 [US1] Verificar en el teléfono los pasos 1–4 y 8 de quickstart.md y anotarlos en specs/004-finanzas-dashboard/verificacion-dispositivo.md

**Checkpoint**: los saldos son exactos y siguen a las operaciones; US1 se puede probar sola.

---

## Phase 4: User Story 2 - Ver cómo voy en el dashboard (Priority: P1)

**Goal**: pestaña Inicio con mes y año, bloques del dashboard y Movimientos en lugar de Registradas.

**Independent Test**: movimientos fijos en dos meses → cada bloque muestra cifras exactas al cambiar de periodo.

### Tests for User Story 2 ⚠️

- [ ] T025 [P] [US2] Escribir pruebas de `DashboardService` (saldo total y por cuenta, ingresos y gastos, orden de categorías con y sin tope y "Sin categoría", últimos 10, periodo vacío, vista de año, FR-014) y una prueba de rendimiento que cargue 5.000 movimientos en 3 años y exija que `DashboardService` arme un mes y un año en menos de 1 s (SC-003) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/DashboardServiceTest.kt
- [ ] T026 [P] [US2] Escribir pruebas de la serie de la gráfica (gastos por día en mes, por mes en año) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/SpendingSeriesTest.kt

### Implementation for User Story 2

- [ ] T027 [US2] Implementar `DashboardService` y la serie de la gráfica en shared/src/commonMain/kotlin/com/yeferess/notasvoz/finance/DashboardService.kt hasta que pasen T025–T026
- [ ] T028 [P] [US2] Crear la gráfica de barras con Canvas (research R7) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/SpendingChart.kt
- [ ] T029 [US2] Crear la pestaña Inicio con selector Mes/Año, tarjetas, barra global, categorías, gráfica, últimos movimientos, estado vacío y aviso de saldos iniciales (contracts/ui-finanzas.md §Inicio, data-model.md: `account.initial_balance_edited`) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/DashboardTab.kt
- [ ] T030 [US2] Reemplazar `RegisteredTab` por la pestaña Movimientos (periodo, filtros por cuenta y categoría, filtro Notas, "Sin revisar", tarjeta de la 2b al tocar uno de nota; FR-017) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/MovementsTab.kt y OperationLists.kt
- [ ] T031 [US2] Reorganizar `MainScreen` con las pestañas Inicio · Bandeja · Por revisar · Movimientos, Inicio por defecto, y la barra de captura fija en todas (FR-016, research R10) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/MainScreen.kt y MainViewModel.kt
- [ ] T032 [US2] Hacer que la tarjeta de edición sugiera solo categorías del tipo del movimiento (FR-010, data-model.md: `category.kind`) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/OperationCard.kt
- [ ] T033 [US2] Verificar en el teléfono los pasos 7 y 9 de quickstart.md y medir SC-002, SC-003, SC-005 y SC-006; para SC-003 cargar 5.000 movimientos de prueba con `adb shell run-as` sobre una copia de la base (o una compilación debug con un botón oculto de datos de carga) y medir la apertura y el cambio de periodo; anotarlo en specs/004-finanzas-dashboard/verificacion-dispositivo.md

**Checkpoint**: el dashboard es la pantalla principal y la captura no ganó pasos.

---

## Phase 5: User Story 3 - Presupuestos con semáforo (Priority: P2)

**Goal**: topes global y por categoría, vigentes mes a mes, con colores exactos.

**Independent Test**: tope 100.000 y gastos 69, 70, 90, 90,001, 100 y 101 mil → colores del contrato.

### Tests for User Story 3 ⚠️

- [ ] T034 [P] [US3] Escribir pruebas de `BudgetRules` (FR-004, FR-013: bordes del contrato, excedido, aritmética entera; contracts/money-rules.md §Casos) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/BudgetRulesTest.kt
- [ ] T035 [P] [US3] Escribir pruebas de vigencia (FR-012: tope de diciembre vale en enero, cambio en enero no altera diciembre, 0 = sin tope, vista de año hasta el mes actual, archivar y borrar categoría; research R8) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/BudgetRepositoryTest.kt

### Implementation for User Story 3

- [ ] T036 [US3] Implementar `BudgetRules` en shared/src/commonMain/kotlin/com/yeferess/notasvoz/finance/BudgetRules.kt hasta que pase T034
- [ ] T037 [US3] Implementar consultas y `BudgetRepository` (data-model.md: `budget.category_id`, `budget.month`, `budget.amount`) en Finance.sq y shared/src/commonMain/kotlin/com/yeferess/notasvoz/finance/BudgetRepository.kt hasta que pase T035
- [ ] T038 [US3] Conectar presupuestos y colores al dashboard (barra global y categorías) en DashboardService.kt y DashboardTab.kt
- [ ] T039 [US3] Crear la sección Presupuestos de Ajustes (global y por categoría de gasto) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/FinanceSettingsScreen.kt
- [ ] T040 [US3] Verificar en el teléfono el paso 6 de quickstart.md y anotarlo en specs/004-finanzas-dashboard/verificacion-dispositivo.md

---

## Phase 6: User Story 4 - Mis cuentas, sus saldos iniciales y los ajustes (Priority: P2)

**Goal**: saldo inicial o "Saldo de hoy", archivar, ajustes y transferencias manuales.

**Independent Test**: "Saldo de hoy" → inicial calculado; ajuste → saldo exacto; archivar conserva el historial.

### Tests for User Story 4 ⚠️

- [ ] T041 [P] [US4] Escribir pruebas de ajustes (FR-008: diferencia guardada, no recalculada, sin movimiento si coincide, −10.000 → 0, límites; contracts/money-rules.md §Saldos) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/AdjustmentTest.kt
- [ ] T042 [P] [US4] Escribir pruebas de transferencias manuales (FR-021: validación de cuentas distintas, editar y borrar) y de "Saldo de hoy" (FR-007) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/ManualMovementTest.kt
- [ ] T043 [P] [US4] Escribir pruebas de cuentas (FR-007, FR-009: archivar conserva movimientos y los saca de la IA, borrar solo sin movimientos de nota ni manuales, saldo total con archivadas) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/catalog/AccountLifecycleTest.kt

### Implementation for User Story 4

- [ ] T044 [US4] Implementar ajustes, transferencias manuales y "Saldo de hoy" (data-model.md: `manual_movement.kind`, `manual_movement.amount`, `manual_movement.target_account_id`, `manual_movement.date`, `manual_movement.description`; `account.initial_balance`, `account.initial_balance_edited`) en FinanceRepository.kt y Finance.sq hasta que pasen T041–T042
- [ ] T045 [US4] Implementar archivar, desarchivar y borrado protegido de cuentas (data-model.md: `account.archived`) en CatalogRepository.kt hasta que pase T043
- [ ] T046 [US4] Crear los formularios de ajuste y transferencia, con editar y borrar (contracts/ui-finanzas.md §Formularios) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/ManualMovementSheet.kt, y el botón "+" en MovementsTab.kt
- [ ] T047 [US4] Ampliar Ajustes → Cuentas (saldo inicial o "Saldo de hoy", archivar, ajustar, mensajes de borrado) en FinanceSettingsScreen.kt; esta pantalla reemplaza a CatalogSettingsScreen.kt de la 2b, que se borra al terminar T052 (plan.md)
- [ ] T048 [US4] Verificar en el teléfono el paso 5 de quickstart.md y anotarlo en specs/004-finanzas-dashboard/verificacion-dispositivo.md

---

## Phase 7: User Story 5 - Categorías con color y propuestas de la IA (Priority: P3)

**Goal**: tipo, color y archivado de categorías; las propuestas aceptadas quedan con color.

**Independent Test**: aceptar "Gimnasio" → categoría con tipo y color; borrar con movimientos pide reasignar.

### Tests for User Story 5 ⚠️

- [ ] T049 [P] [US5] Escribir pruebas de categorías (nueva con tipo de la operación y primer color libre, reasignar al borrar con sus topes, archivar quita el tope desde el mes actual; FR-009 a FR-011) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/catalog/CategoryLifecycleTest.kt

### Implementation for User Story 5

- [ ] T050 [US5] Implementar color libre, tipo, archivar y reasignar (data-model.md: `category.kind`, `category.color`, `category.archived`) en CatalogRepository.kt y Catalog.sq hasta que pase T049
- [ ] T051 [US5] Crear la paleta de 12 colores para claro y oscuro (research R9) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/CategoryPalette.kt y usarla en el dashboard y Movimientos
- [ ] T052 [US5] Ampliar Ajustes → Categorías (tipo, color, archivar, reasignar al borrar) en FinanceSettingsScreen.kt

---

## Phase 8: User Story 6 - Elegir la moneda una sola vez (Priority: P3)

**Goal**: moneda fija, preguntada solo en instalaciones nuevas.

**Independent Test**: instalación nueva → diálogo con COP preseleccionado; con movimientos → no editable.

### Tests for User Story 6 ⚠️

- [ ] T053 [P] [US6] Escribir pruebas de la configuración de moneda (sin clave en instalación nueva, COP en instalación con notas, bloqueo con movimientos; FR-018) en shared/src/commonTest/kotlin/com/yeferess/notasvoz/finance/CurrencySettingTest.kt

### Implementation for User Story 6

- [ ] T054 [US6] Implementar la regla de moneda (data-model.md §app_setting `currency`) en shared/src/commonMain/kotlin/com/yeferess/notasvoz/settings/SettingsRepository.kt hasta que pase T053
- [ ] T055 [US6] Crear el diálogo de primera apertura y la sección Moneda de Ajustes en shared/src/commonMain/kotlin/com/yeferess/notasvoz/ui/CurrencyPickerDialog.kt y FinanceSettingsScreen.kt; formatear todos los montos con `Currency` (FR-019), también los de las notificaciones de la 2b en shared/src/commonMain/kotlin/com/yeferess/notasvoz/interpretation/NotificationPlanner.kt, ui/InterpretationTexts.kt y shared/src/androidMain/kotlin/com/yeferess/notasvoz/platform/AndroidOperationNotifier.kt, y borrar MoneyFormat.kt cuando no quede ningún uso

---

## Phase 9: Polish & Cross-Cutting Concerns

- [ ] T056 Correr `./gradlew :shared:testAndroidHostTest :androidApp:assembleDebug` y confirmar que pasan todas las pruebas, incluidas las de la 2b
- [ ] T057 [P] Revisar que los registros del teléfono no incluyan montos, cuentas ni descripciones (Principio III) con `adb logcat -d`, y anotarlo en verificacion-dispositivo.md
- [ ] T058 [P] Actualizar quickstart.md con lo que cambie durante la implementación y marcar la feature 3 en docs/plan-consolidado.md
- [ ] T059 Completar specs/004-finanzas-dashboard/verificacion-dispositivo.md con todas las pruebas en el teléfono (SC-001 a SC-006), incluido el paso 10 de quickstart.md (categorías: aceptar "Gimnasio", color y reasignar al borrar; moneda fija en Ajustes), antes del PR

---

## Dependencies & Execution Order

- **Setup (Phase 1)** → **Foundational (Phase 2)** → historias. T002 no depende de nada; `CatalogEntry` se amplía dentro de T003, después de las columnas.
- **US1** (saldos) es la base de US2, US3 y US4: usan `FinanceRepository` y la vista.
- **US2** depende de US1. **US3** depende de US1 y se conecta al dashboard de US2 (T038).
- **US4** depende de US1; sus formularios usan la pestaña Movimientos de US2 (T046).
- **US5** depende de Foundational; T051 se conecta a US2.
- **US6** depende de Foundational (T008); T055 toca pantallas de US2.
- **Polish** al final.

### Within each story

- Pruebas primero (deben fallar), luego consultas y repositorios, luego UI, luego verificación en el teléfono.

### Parallel Opportunities

- Phase 2: T009–T010 en paralelo con T007–T008.
- US1: T012–T017 en paralelo (archivos de prueba distintos).
- US2: T025, T026 y T028 en paralelo.
- US3: T034 y T035 en paralelo. US4: T041–T043 en paralelo.
- US5 y US6 pueden avanzar en paralelo con US3/US4 una vez hecho US1.

## Parallel Example: User Story 1

```text
T012 ReviewRulesFinanceTest.kt · T013 BalanceTest.kt · T014 TransferTest.kt
T015 ReferenceBalanceTest.kt · T016 CatalogFinanceTest.kt · T017 NoteDateTest.kt
```

## Implementation Strategy

### MVP First (User Story 1)

1. Phases 1 y 2 (base v4, moneda, periodos).
2. US1: saldos exactos que siguen a las operaciones.
3. Validar en el teléfono con quickstart pasos 1–4 y 8.

### Incremental Delivery

1. US1 → US2 (dashboard visible) → US3 (presupuestos) → US4 (ajustes y transferencias manuales) → US5 → US6.
2. Cada historia se prueba sola antes de la siguiente; las pruebas de la 2b deben seguir pasando.
