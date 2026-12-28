# Implementation Plan: Finanzas y dashboard

**Branch**: `004-finanzas-dashboard` | **Date**: 2026-12-28 | **Spec**: [spec.md](spec.md)
**Input**: Feature specification from `specs/004-finanzas-dashboard/spec.md`

## Summary

Las operaciones de gasto, ingreso y transferencia que ya registra la feature 2b (autoguardadas o
aceptadas) se leen como movimientos mediante una **vista SQL** que las une con los movimientos
manuales (ajustes y transferencias del formulario). Así un movimiento no se puede desincronizar
de su operación: no existe una copia que mantener (FR-001, FR-002). Los saldos, totales y
presupuestos se calculan con consultas sobre esa vista, en enteros (`Long`), y nunca se guardan.
La UI agrega el dashboard como pestaña principal (mes y año), convierte "Registradas" en
"Movimientos", deja la barra de captura fija en todas las pestañas y amplía Ajustes con cuentas
(saldo inicial, archivar, ajustar), categorías (tipo, color, archivar), presupuestos y moneda.

## Technical Context

**Language/Version**: Kotlin 2.5.0 (Kotlin Multiplatform), Compose Multiplatform 1.13
**Primary Dependencies**: las existentes (SQLDelight 2.4.1, coroutines, kotlinx-datetime,
kotlinx-serialization, WorkManager). **Ninguna dependencia nueva**: la gráfica se dibuja con
`Canvas` de Compose y el formato de moneda es propio (research R6, R7).
**Storage**: SQLite vía SQLDelight; base versión 3 → 4 con la migración `3.sqm`.
**Testing**: `commonTest` (`kotlin.test`) con el driver JDBC en memoria que ya usan las features 1
y 2b; prueba de migración `MigrationV4Test`; verificación en el teléfono.
**Target Platform**: Android 13+ (minSdk 33). iOS compila con el mismo núcleo, sin piezas nuevas.
**Project Type**: app móvil (módulo `:shared` + `:androidApp`).
**Performance Goals**: dashboard y cambio de periodo < 1 s con 5.000 movimientos (SC-003); saldo
actualizado < 1 s tras registrar una nota (SC-002).
**Constraints**: dinero solo en `Long` (Principio IV); nada sale del teléfono salvo lo de la 2b
(Principio III); la captura no gana pasos (Principio II).
**Scale/Scope**: un usuario; ~5.000 movimientos en 3 años; hasta 50 cuentas y 100 categorías.

## Constitution Check

| Principio | Cómo se cumple |
|---|---|
| I. Ninguna nota se pierde | La migración 3→4 solo agrega columnas y tablas; `MigrationV4Test` comprueba que notas, interpretaciones y operaciones quedan iguales (SC-004) |
| II. Practicidad en la captura | La barra de captura queda fija en todas las pestañas (FR-016); los gastos siguen entrando solo por nota; ninguna confirmación nueva |
| III. Privacidad | Los datos financieros no salen del teléfono; al servicio solo van las cuentas y categorías no archivadas y la hora de la nota (FR-020, FR-022) |
| IV. Dinero exacto | Montos `Long` en la unidad mínima; saldos calculados con `SUM` de enteros; porcentajes de presupuesto con aritmética entera (research R4) |
| V. IA con contrato | El contrato no cambia; un movimiento solo nace de una operación ya validada |
| VI. Arquitectura | Todo en `commonMain`; no hay integraciones nativas nuevas |
| VII. Pruebas | Cada escenario determinista tiene prueba en `commonTest` (saldos, transferencias, ajustes, presupuestos, colores, periodos, migración); lista de verificación en el teléfono |
| VIII. Simplicidad | Sin dependencias nuevas; la vista SQL evita una tabla duplicada y su sincronización |

**Resultado**: pasa, antes y después del diseño. Sin violaciones.

## Project Structure

### Documentation (this feature)

```text
specs/004-finanzas-dashboard/
├── plan.md
├── research.md          # R1–R10
├── data-model.md        # tablas, vista y migración 3→4
├── quickstart.md        # verificación en PC y en el teléfono
├── verificacion-dispositivo.md  # resultados en el teléfono (T002, T059)
├── contracts/
│   ├── money-rules.md   # fórmulas de saldo, totales, presupuesto y colores
│   └── ui-finanzas.md   # pestañas, dashboard, Movimientos, formularios y Ajustes
└── checklists/requirements.md
```

### Source Code (repository root)

```text
shared/src/commonMain/sqldelight/com/yeferess/notasvoz/db/
├── Catalog.sq           # + initial_balance, archived, kind, color; renombrado en cascada
├── Finance.sq           # nuevo: manual_movement, budget, vista movement, consultas de saldos
└── 3.sqm                # migración 3 → 4
shared/src/commonMain/kotlin/com/yeferess/notasvoz/
├── finance/
│   ├── model/                   # Movement, MovementKind, Period, BudgetStatus, Currency
│   ├── Currency.kt              # tabla ISO 4217 reducida y formato (research R6)
│   ├── Period.kt                # mes y año, anterior/siguiente, límites de fechas
│   ├── BudgetRules.kt           # porcentaje entero y color (contracts/money-rules.md)
│   ├── FinanceRepository.kt     # saldos, totales, movimientos por periodo, ajustes, transferencias
│   ├── BudgetRepository.kt      # topes vigentes por mes
│   └── DashboardService.kt      # arma el estado del dashboard para un periodo
├── catalog/CatalogRepository.kt # + saldo inicial, archivar, tipo, color, reasignar
├── interpretation/InterpretationRunner.kt # "ahora" = hora de la nota (FR-022)
└── ui/
    ├── DashboardTab.kt          # bloques del dashboard
    ├── SpendingChart.kt         # barras con Canvas
    ├── MovementsTab.kt          # reemplaza RegisteredTab
    ├── ManualMovementSheet.kt   # ajuste y transferencia
    ├── FinanceSettingsScreen.kt # cuentas, categorías, presupuestos, moneda; reemplaza a
    │                            # CatalogSettingsScreen.kt de la 2b, que se borra
    ├── CurrencyPickerDialog.kt
    └── MainScreen.kt            # pestañas nuevas y barra de captura fija
shared/src/commonTest/kotlin/com/yeferess/notasvoz/
├── finance/                     # BalanceTest, TransferTest, ReferenceBalanceTest, AdjustmentTest,
│                                # ManualMovementTest, BudgetRulesTest, BudgetRepositoryTest,
│                                # PeriodTest, DashboardServiceTest, SpendingSeriesTest,
│                                # CurrencyTest, CurrencySettingTest
├── interpretation/              # ReviewRulesFinanceTest, NoteDateTest
├── catalog/                     # CatalogFinanceTest, AccountLifecycleTest, CategoryLifecycleTest
└── MigrationV4Test.kt           # en androidHostTest, como MigrationV3Test
```

**Structure Decision**: un paquete nuevo `finance/` en `commonMain`, con la misma forma que
`interpretation/` (repositorios sobre SQLDelight + servicios puros probados en `commonTest`).

## Complexity Tracking

Sin violaciones de la constitución.
