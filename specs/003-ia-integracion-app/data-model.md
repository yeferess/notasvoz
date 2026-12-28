# Data Model: Interpretación con IA en la app (feature 2b)

Migración `2.sqm` (versión de base 2 → 3). No modifica la tabla `capture` de la feature 1. Las
marcas de tiempo van en epoch ms UTC, como en la feature 1.

## interpretation

La última interpretación válida de una nota. Hay una por nota; volver a interpretar la reemplaza.

| Campo | Tipo | Reglas |
|---|---|---|
| `capture_id` | INTEGER PK | FK a `capture.id`, borrado en cascada |
| `contract_version` | INTEGER | Siempre 1 en esta feature |
| `provider` | TEXT | `meta.proveedor` |
| `model` | TEXT | `meta.modelo` |
| `incomplete` | INTEGER (0/1) | `incompleta` del contrato |
| `interpreted_at` | INTEGER | Cuándo se guardó |

## operation

| Campo | Tipo | Reglas |
|---|---|---|
| `id` | INTEGER PK | |
| `capture_id` | INTEGER | FK a `interpretation.capture_id`, borrado en cascada |
| `position` | INTEGER | Orden dentro de la interpretación, de 0 a 4 |
| `type` | TEXT | `GASTO`, `INGRESO`, `TRANSFERENCIA`, `RECORDATORIO` o `NOTA` |
| `amount` | INTEGER NULL | Pesos (Long), mayor que 0. Nunca decimal (Principio IV) |
| `account` | TEXT NULL | Nombre tal como se guardó, de 1 a 40 caracteres |
| `target_account` | TEXT NULL | Solo en `TRANSFERENCIA` y distinta de `account` |
| `category` | TEXT NULL | De 1 a 40 caracteres |
| `category_is_new` | INTEGER (0/1) | `categoria_nueva` |
| `description` | TEXT NULL | |
| `date` | TEXT NULL | `AAAA-MM-DD` real |
| `time` | TEXT NULL | `HH:MM` |
| `recurrence` | TEXT NULL | RRULE normalizada por el Worker |
| `confidence` | REAL | Entre 0 y 1. No es dinero |
| `missing` | TEXT | Campos faltantes separados por comas; vacío si no falta nada |
| `review_state` | TEXT | `AUTO_UNREVIEWED`, `PENDING_REVIEW`, `ACCEPTED` o `DISCARDED` |
| `review_changed_at` | INTEGER | |
| `notified` | INTEGER (0/1) | Si ya se incluyó en una notificación (R9) |

### Transiciones de `review_state`

```text
(al guardar) ── confianza ≥ 0,85, missing vacío y no incomplete ──► AUTO_UNREVIEWED
(al guardar) ── en otro caso ─────────────────────────────────────► PENDING_REVIEW
AUTO_UNREVIEWED ── Confirmar o Editar+guardar ──► ACCEPTED
AUTO_UNREVIEWED ── Deshacer / Devolver ─────────► PENDING_REVIEW
PENDING_REVIEW  ── completar + Confirmar ───────► ACCEPTED   (valida FR-011)
PENDING_REVIEW  ── Descartar ───────────────────► DISCARDED
ACCEPTED        ── Devolver a revisión ──────────► PENDING_REVIEW
AUTO_UNREVIEWED / ACCEPTED ── Descartar (confirmado) ► DISCARDED
```

**Pestañas:**
- **Por revisar:** `PENDING_REVIEW`.
- **Registradas:** `AUTO_UNREVIEWED` y `ACCEPTED`. Las de tipo `NOTA` se ven solo con el filtro
  "Notas".

## interpretation_job

La cola: hay una fila por nota que espera o falló.

| Campo | Tipo | Reglas |
|---|---|---|
| `capture_id` | INTEGER PK | FK a `capture.id`, borrado en cascada |
| `state` | TEXT | `QUEUED`, `RUNNING` o `FAILED` |
| `sent_text` | TEXT NULL | El texto enviado en el intento en curso (R7). Se borra al terminar |
| `costly_attempts` | INTEGER | Intentos que gastaron cupo. Máximo 3 (FR-005) |
| `backoff_step` | INTEGER | Para las esperas crecientes sin red |
| `next_attempt_at` | INTEGER | Cuándo se puede intentar |
| `last_error` | TEXT NULL | Código del contrato o `sin_red`. Nunca contenido |
| `enqueued_at` | INTEGER | Orden de la cola, de la más antigua a la más reciente |

- **Fin del trabajo:** al terminar bien, la fila se borra en la misma transacción que crea la
  `interpretation` y pasa la nota a `PROCESSED`.
- **Volver a interpretar / Reintentar todas:** crea una fila nueva o reinicia la existente, con
  `costly_attempts = 0`. La interpretación anterior se conserva hasta que llegue una válida.
- **Botón "Interpretar"** (notas `legacy`): crea la fila del trabajo.
- **Nota de voz sin texto:** no tiene fila. Se crea cuando el usuario escribe su texto (FR-021).
- **Al arrancar:** las filas que se quedaron en `RUNNING` porque el proceso murió vuelven a
  `QUEUED`, con `costly_attempts + 1` (FR-027).
- **Paso a `RUNNING`:** es atómico (`UPDATE … WHERE state = 'QUEUED'`); si no cambia ninguna
  fila, otro proceso ya la tomó.

## account / category

| Campo | Tipo | Reglas |
|---|---|---|
| `id` | INTEGER PK | |
| `name` | TEXT | De 1 a 40 caracteres, recortado. Único sin importar mayúsculas (`UNIQUE` sobre `lower(name)`) |
| `position` | INTEGER | Orden en Ajustes |

- **Límites:** 50 cuentas y 100 categorías (FR-022).
- **Lista inicial:**
  - **Cuentas:** Nequi, Bancolombia, Davivienda, Daviplata, Efectivo.
  - **Categorías:** Comida, Mercado, Transporte, Servicios, Arriendo, Salud, Ropa,
    Entretenimiento, Mascotas, Universidad, Salario.

## capture (columna nueva)

| Campo | Tipo | Reglas |
|---|---|---|
| `legacy` | INTEGER (0/1), por defecto 0 | La migración pone 1 en todas las notas existentes; también se pone 1 a las que se guardan sin token configurado. No entran solas a la cola (FR-026) |

## Relación con la feature 1

- `capture.status` pasa de `PENDING` a `PROCESSED` al guardar la interpretación (FR-012). Desde
  ese momento corren los 30 días del audio (`RetentionPolicy`).
- Al descartar una nota se borran su `interpretation_job`, su `interpretation` y sus
  `operation` en cascada, igual que el borrado completo de la feature 1.
- La Bandeja sigue mostrando `capture.status = PENDING`, más el estado que se deriva de su
  `interpretation_job` (research R8).
