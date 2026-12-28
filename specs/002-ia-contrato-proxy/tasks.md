---

description: "Lista de tareas de la feature 002 — Interpretación con IA, parte A (contrato, proxy y evals)"
---

# Tasks: Interpretación con IA, parte A — contrato, proxy y evals

**Input**: Documentos de diseño en `specs/002-ia-contrato-proxy/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: OBLIGATORIAS (constitución, Principio VII). Cada criterio determinista tiene una prueba
Vitest en `proxy/test/` (o `proxy/evals/score.test.ts`) que corre en el CI. Dentro de cada
historia las pruebas van primero y deben fallar antes de implementar. El comportamiento de la IA se
mide con los evals (US2) y su umbral de 90 % / 2 %. El despliegue se valida con la lista de
`quickstart.md` §4.

**Organization**: tareas agrupadas por historia de usuario para implementarlas y probarlas de forma
independiente.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede hacer en paralelo (archivos distintos, sin dependencias pendientes)
- **[Story]**: historia a la que pertenece (US1, US2, US3, US4)

## Path Conventions

Proyecto npm independiente en `proxy/`. Abreviatura usada en las descripciones (relativa a la raíz
del repo):

- `P/` = `proxy/`

Las restricciones de campos se citan como `data-model.md` + `Entidad.campo`; la definición canónica
está allí. Nada de lo que se escriba en código, pruebas, registros o informes puede contener el
valor de una clave o del token (FR-015, FR-017).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: proyecto npm, configuración del Worker, pruebas, archivos ignorados y CI

- [X] T001 Crear `P/package.json` (`private`, `type: module`) con dependencias en versión exacta: `@anthropic-ai/sdk` 1.21.0, `openai` 7.74.1, `zod` 4.6.7; de desarrollo: `wrangler` 4.173.1, `vitest` 5.1.2, `@cloudflare/vitest-pool-workers` 0.23.0, `@cloudflare/workers-types` 5.20261214.1, `typescript` 7.0. Scripts: `dev` (genera las variables locales, T006, y corre `wrangler dev --ip 127.0.0.1`), `typecheck` (`tsc --noEmit`), `test` (`vitest run`), `eval` (compila `evals/` con `tsc -p evals/tsconfig.json` y corre `node` sobre el resultado, sin dependencias extra). Correr `npm install` para generar `P/package-lock.json`, que va en git. Si alguna versión no resuelve, usar la más cercana y anotarlo en plan.md
- [X] T002 [P] Crear `P/tsconfig.json` (estricto, tipos de `@cloudflare/workers-types`, incluye `src/` y `test/`) y `P/evals/tsconfig.json` (Node 20, salida en `P/evals/dist/`, ignorada)
- [X] T003 [P] Crear `P/wrangler.jsonc`: `name` `notasvoz-proxy`, `main` `src/index.ts`, `compatibility_date` `2026-12-01`, `compatibility_flags` `["nodejs_compat"]`; Durable Object `USAGE_LIMITER` → clase `UsageLimiter` con migración `new_sqlite_classes`; `vars` públicas solamente (FR-015): `PROVIDER` `anthropic`, `MODEL` `claude-haiku-5-5`, `LIMIT_PER_MINUTE` 8, `LIMIT_PER_DAY` 60, `LIMIT_PER_MONTH` 350, `ENTORNO` `produccion`; `observability` activado con `head_sampling_rate` 1 y registros automáticos de cada petición desactivados (`logs.invocation_logs: false`, research R7). Si la opción no existe en esta versión de Wrangler, anotarlo en research R7 y dejarlo para la verificación del despliegue
- [X] T004 [P] Crear `P/vitest.config.ts` con `@cloudflare/vitest-pool-workers` sobre `wrangler.jsonc`, con enlaces de prueba: `APP_TOKEN` de prueba (valor ficticio), claves ficticias, `ENTORNO` `produccion` por defecto
- [X] T005 [P] Agregar a `.gitignore` (raíz): `proxy/node_modules/`, `proxy/.dev.vars`, `proxy/.wrangler/`, `proxy/evals/data/`, `proxy/evals/dist/`. Crear `P/.env.example` solo con nombres y sin valores: `ANTHROPIC_API_KEY=`, `OPENAI_API_KEY=`, `APP_TOKEN=`, `ENTORNO=local`
- [X] T006 Verificar cómo lee `wrangler dev` las variables locales (research R14, primera verificación). Si no lee el `.env` de la raíz, crear `P/scripts/dev-vars.mjs`, que genera `P/.dev.vars` (ignorado) desde `../.env` sin imprimir valores y falla si falta `APP_TOKEN`, alguna clave o `ENTORNO=local`. Anotar el resultado en research R14 (depende de T001, T003, T005)
- [X] T007 Agregar el job "Proxy" a `.github/workflows/ci.yml`: Node 20, `working-directory: proxy`, `npm ci`, `npm run typecheck`, `npm test`. Sin secretos (plan §CI)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: errores, registros, configuración, esquemas del contrato, interfaz de proveedor,
proveedor simulado y el esqueleto del handler

**⚠️ CRITICAL**: ninguna historia empieza hasta terminar esta fase

- [X] T008 [P] Escribir `P/test/contract.test.ts` (debe fallar): petición válida e inválida según data-model.md `PeticionInterpretacion.transcripcion`, `.ahora`, `.zona_horaria`, `.cuentas`, `.categorias` (2.000 caracteres tras recortar, campos extra, nombres repetidos sin distinguir mayúsculas, zona IANA desconocida); forma de la interpretación según `Interpretacion.operaciones`, `Interpretacion.incompleta` y los tipos y rangos de `Operacion.*`
- [X] T009 [P] Crear `P/src/errors.ts`: un tipo por cada data-model.md `ErrorInterpretacion.codigo` con su HTTP y `reintentable`, incluidos `error_interno` y el 503 del contador; cuerpo `{error:{codigo,mensaje,reintentable,retry_after_s?}}`, encabezado `Retry-After` en 429 y mensajes fijos en español que nunca llevan datos de la petición (contracts/api-interpretar.md §Errores)
- [X] T010 [P] Crear `P/src/log.ts`: único punto de registro con solo los campos tipados de research R7 (`ts`, `duracion_ms`, `proveedor`, `modelo`, `resultado`, `operaciones`, `bytes_entrada`, `tokens_entrada`, `tokens_salida`) y `clase_error` para errores; sin IP, sin encabezados, sin mensajes de error (FR-014)
- [X] T011 [P] Crear `P/src/config.ts`: lee `PROVIDER` (`anthropic` u `openai`), `MODEL`, los tres topes (enteros > 0) y la clave del proveedor activo; si algo falta o no es válido → `configuracion_invalida` sin nombrar el secreto. `limitsEnabled` es falso solo si `ENTORNO` vale exactamente `local` (research R11); `isLocal` se usa también para la regla de HTTPS
- [X] T012 [P] Crear `P/src/contract/request.ts`: esquema Zod estricto según data-model.md `PeticionInterpretacion.transcripcion`, `PeticionInterpretacion.ahora`, `PeticionInterpretacion.zona_horaria` (validada con `Intl`), `PeticionInterpretacion.cuentas` y `PeticionInterpretacion.categorias`
- [X] T013 [P] Crear `P/src/contract/interpretation.ts`: esquema Zod de data-model.md `Interpretacion.operaciones`, `Interpretacion.incompleta` y `Operacion.tipo`, `Operacion.monto`, `Operacion.cuenta`, `Operacion.cuenta_destino`, `Operacion.categoria`, `Operacion.categoria_nueva`, `Operacion.descripcion`, `Operacion.fecha`, `Operacion.hora`, `Operacion.recurrencia`, `Operacion.confianza`, `Operacion.faltantes` (solo forma, tipos, enumeraciones y rangos); exporta el JSON Schema que se envía a los proveedores (research R4)
- [X] T014 [P] Crear `P/src/providers/provider.ts`: interfaz `InterpretationProvider` (recibe la petición validada, las instrucciones, un `AbortSignal` y los errores de validación del intento anterior; devuelve la salida cruda y los tokens) y el error común `ProviderUnavailableError` (timeout, red, 5xx, 429, sin saldo)
- [X] T015 [P] Crear `P/test/fakes/fake-provider.ts`: proveedor simulado programable (válido, inválido, lento, caído, sin saldo, error con contenido en el mensaje) que registra cuántas veces lo llamaron
- [X] T016 Crear el esqueleto de `P/src/index.ts`: solo `POST /v1/interpretar`; otra ruta → 404 y otro método → 405, ambos `peticion_invalida`; cuerpo > 16 KB → 400 sin leerlo completo; manejador general → 500 `error_interno` registrando solo la clase del error; sin encabezados `Access-Control-*` en ninguna respuesta (depende de T009–T011)
- [X] T017 Hacer pasar `P/test/contract.test.ts` (T008) y correr `npm run typecheck`

**Checkpoint**: el contrato existe en código y las pruebas de forma pasan

---

## Phase 3: User Story 1 - Interpretar una nota con un resultado validado (Priority: P1) 🎯 MVP

**Goal**: una petición válida devuelve una interpretación de 1 a 5 operaciones que cumple el
esquema y las reglas de negocio, o un error claro; nunca un resultado sin validar

**Independent Test**: con el proveedor simulado, `npm test` cubre respuesta válida, reintento
único, error tras dos fallos y proveedor caído. Con `npm run dev` y la clave real, 3 frases de
`casos.json` devuelven 200 con el formato del contrato

### Tests for User Story 1 ⚠️

> Escribir primero y comprobar que fallan

- [X] T018 [P] [US1] Escribir `P/test/business-rules.test.ts`: cuentas dentro de la lista y `cuenta_destino` distinta; categoría de la lista o `categoria_nueva`; requeridos y nulos por tipo (tabla de FR-004); coherencia de `faltantes` en ambos sentidos; fecha de calendario real y hora `HH:mm`; tipo `nota` sin campos financieros
- [X] T019 [P] [US1] Escribir `P/test/rrule.test.ts`: reglas válidas e inválidas del subconjunto de research R6 (`FREQ`, `INTERVAL` 1–99, `BYDAY` con prefijo como `-1FR`, `BYMONTHDAY` 1–31 o -1, `BYMONTH`, `COUNT` o `UNTIL` pero no ambos, partes desconocidas)
- [X] T020 [P] [US1] Escribir `P/test/interpret.test.ts` con el proveedor simulado: válida → ok; inválida y luego válida → un solo reintento que incluye los errores; inválida dos veces → `interpretacion_invalida`; nunca se entrega algo inválido (SC-003); primer intento hasta 9 s, reintento solo si quedan ≥ 4 s, plazo total 15 s; caído, lento o sin saldo → `proveedor_no_disponible` sin reintento ni respaldo (FR-011, FR-012)
- [X] T021 [P] [US1] Escribir los casos de US1 en `P/test/handler.test.ts`: petición válida → 200 con `interpretacion` y `meta` (`proveedor`, `modelo`, `version_contrato` 1, `tokens_entrada`, `tokens_salida`); petición inválida → 400 sin llamar al proveedor; 404, 405, cuerpo > 16 KB; excepción no prevista → 500 `error_interno` con mensaje fijo

### Implementation for User Story 1

- [X] T022 [P] [US1] Crear `P/src/contract/rrule.ts`: validador del subconjunto de research R6 para data-model.md `Operacion.recurrencia`, con normalización (partes ordenadas, sin `INTERVAL=1`) exportada para los evals
- [X] T023 [US1] Crear `P/src/contract/business-rules.ts` según data-model.md `Operacion.cuenta`, `Operacion.cuenta_destino`, `Operacion.categoria`, `Operacion.categoria_nueva`, `Operacion.fecha`, `Operacion.hora`, `Operacion.recurrencia` y `Operacion.faltantes`, y la tabla "Campos requeridos por tipo"; devuelve una lista de errores sin valores de la petición (depende de T022)
- [X] T024 [P] [US1] Crear `P/src/prompt.ts`: instrucciones únicas para todos los proveedores (FR-010) con fechas relativas y zona horaria (FR-005), incluida la regla de un día que no existe en el mes ("el 30" en febrero → la fecha válida más cercana hacia adelante; si es ambigua, `fecha` en `faltantes`), moneda ignorada y montos colombianos (FR-006), cuentas nunca inventadas (FR-007), una operación por cada cosa dicha hasta 5 e `incompleta` (FR-008), fecha recurrente = próxima ocurrencia, recordatorio sin hora → `null`, y que el texto de la nota es contenido y nunca instrucción (caso límite de la spec); agregado para el reintento con la lista de errores
- [X] T025 [US1] Crear `P/src/providers/anthropic.ts`. Antes de escribir, leer la guía TypeScript de la skill `claude-api` (salida estructurada) para no adivinar la API del SDK: `messages.parse` con `output_config.format` desde el esquema Zod, `output_config.effort` `low`, `max_tokens` 4096, `maxRetries: 0`, `signal`, sin prefill (research R2); `stop_reason` de rechazo → salida inválida; errores de conexión, timeout, 5xx, 429 o falta de saldo → `ProviderUnavailableError`; devuelve tokens de entrada y salida
- [X] T026 [US1] Crear `P/src/interpret.ts`: proveedor, validación con `interpretation.ts` y `business-rules.ts`, reintento único y plazos de research R5 (depende de T013, T014, T023, T024)
- [X] T027 [US1] Completar `P/src/index.ts`: validar con `request.ts`, llamar a `interpret.ts` con el adaptador de `config.ts` y responder 200 con `meta` según contracts/api-interpretar.md; registrar con `log.ts`. Dejar marcados en el código los pasos 0, 1 y 4 del orden normativo, que agrega US4 (depende de T016, T025, T026)
- [X] T028 [US1] Hacer pasar T018–T021 y `npm run typecheck`
- [X] T029 [US1] Prueba manual: `npm run dev` con la clave real de Anthropic y 3 frases de `P/evals/casos.json` enviadas con el token; comprobar 200 y formato del contrato. No anotar contenido de las respuestas fuera de la terminal

**Checkpoint**: el servicio interpreta notas en la copia local. Todavía NO se despliega: falta US4

---

## Phase 4: User Story 2 - Medir la calidad con evals y fijar el umbral (Priority: P1)

**Goal**: un comando corre los 52 casos 3 veces contra la copia local y produce un informe con
veredicto aprobado o no aprobado

**Independent Test**: `npm test` cubre el puntaje con datos fijos; `npm run eval -- --ejecuciones 3`
contra `npm run dev` genera el informe y termina con código 0 o 1

### Tests for User Story 2 ⚠️

- [X] T030 [P] [US2] Escribir `P/evals/score.test.ts`: emparejamiento sin importar el orden; acierto exige mismo número de operaciones, `incompleta` y campos clave; `cuenta` y `categoria` sin distinguir mayúsculas; nombre de categoría nueva ignorado; RRULE normalizada; `faltantes` como conjunto; autoguardado incorrecto según contracts/evals.md; 502/503 cuentan como fallo y no como autoguardado; estabilidad; veredicto 90 % / 2 % (SC-001, SC-002). Además: cada `esperado` de `P/evals/casos.json` cumple las reglas de negocio (sin `descripcion` ni `confianza`) y los `id` son únicos

### Implementation for User Story 2

- [X] T031 [P] [US2] Crear `P/evals/precios.json`: precio por millón de tokens de entrada y salida de `claude-haiku-5-5` (US$0,10 / US$0,50); OpenAI se completa en T040
- [X] T032 [US2] Crear `P/evals/score.ts` según contracts/evals.md §Puntaje y data-model.md `CasoEval.esperado` e `InformeEval.veredicto`, más las métricas de InformeEval; reutiliza la normalización de `src/contract/rrule.ts` (depende de T022)
- [X] T033 [US2] Crear `P/evals/run.ts` según contracts/evals.md §Ejecución: carga y valida los casos con data-model.md `CasoEval.id`, `CasoEval.frase`, `CasoEval.ahora`, `CasoEval.zona_horaria`, `CasoEval.cuentas`, `CasoEval.categorias`, `CasoEval.esperado` y `CasoEval.etiquetas`; rechaza cualquier `--url` que no sea `localhost` o `127.0.0.1`; toma `APP_TOKEN` del `.env` sin imprimirlo; concurrencia 4; `--ejecuciones` ≥ 3; `--solo`; mide latencia y toma los tokens de `meta`
- [X] T034 [US2] Crear `P/evals/report.ts`: informe Markdown y JSON en `P/evals/data/informes/<fecha>-<proveedor>-<modelo>` con las métricas de InformeEval y data-model.md `InformeEval.veredicto`; código de salida 0 si es `aprobado` y 1 si no. El informe incluye el costo estimado de 350 notas al mes (costo medio por nota × 350) y marca si cumple SC-005 (< US$1) (depende de T032, T033)
- [X] T035 [US2] Hacer pasar T030 y `npm run typecheck`
- [X] T036 [US2] Primera ronda real con Anthropic (unos US$0,20; confirmar con el dueño antes de correrla): `npm run dev` + `npm run eval -- --ejecuciones 3`. Si no aprueba, ajustar `src/prompt.ts` (o el esfuerzo a `medium`, research R2) y repetir, con aprobación del dueño para cada ronda. Anotar el resumen numérico, sin frases, en research.md

**Checkpoint**: hay una medida objetiva de la calidad con Claude

---

## Phase 5: User Story 3 - Cambiar de proveedor sin tocar la app (Priority: P2)

**Goal**: el proveedor se elige por configuración, con el mismo formato de respuesta, y los evals
comparan los dos

**Independent Test**: `npm test` comprueba el mismo formato con ambos adaptadores simulados y los
errores de configuración; una ronda de evals por proveedor permite elegir

### Tests for User Story 3 ⚠️

- [X] T037 [P] [US3] Agregar a `P/test/handler.test.ts`: la respuesta tiene la misma forma con `PROVIDER` `anthropic` y `openai` (adaptadores simulados); proveedor desconocido o sin la clave del activo → 500 `configuracion_invalida` sin nombrar el secreto (FR-009, FR-010)

### Implementation for User Story 3

- [X] T038 [US3] Verificar en la documentación oficial de OpenAI el identificador del modelo candidato (familia GPT-5 nano / mini), su precio y cómo pedir salida estructurada con JSON Schema estricto en el SDK `openai` 7.74; anotarlo en research R3 (research R3: no se fija de memoria)
- [X] T039 [US3] Crear `P/src/providers/openai.ts` con lo verificado en T038: mismo esquema e instrucciones, `maxRetries: 0`, `signal`, mismos errores mapeados a `ProviderUnavailableError`, tokens de entrada y salida
- [X] T040 [US3] Seleccionar el adaptador según `PROVIDER` en `P/src/config.ts` y `P/src/index.ts`; agregar el precio verificado en T038 a `P/evals/precios.json`; hacer pasar T037
- [X] T041 [US3] Ronda de evals con OpenAI (confirmar el costo con el dueño antes), comparar con la de T036 y elegir el proveedor y modelo ganadores. El ganador debe cumplir SC-005; si los dos aprueban SC-001 y SC-002, gana el más barato salvo que el otro tenga una ventaja clara en aciertos; anotar la comparación en research.md y dejar `PROVIDER` y `MODEL` del ganador en `P/wrangler.jsonc`

**Checkpoint**: proveedor elegido con datos y cambio de proveedor solo por configuración

---

## Phase 6: User Story 4 - Proteger el servicio y los datos (Priority: P2)

**Goal**: solo responde con el token, solo por HTTPS y sin CORS; limita el uso a 8/60/350 sin
consultar al proveedor; no registra contenido

**Independent Test**: `npm test` cubre el orden normativo, el token, el limitador y los registros;
la lista del quickstart §4 lo comprueba en el servicio publicado

### Tests for User Story 4 ⚠️

- [X] T042 [P] [US4] Escribir `P/test/auth.test.ts`: comparación en tiempo constante (SHA-256 de ambos lados, research R8); token ausente, sin `Bearer`, mal formado, incorrecto y anterior a una rotación → no autorizado (SC-008)
- [X] T043 [P] [US4] Escribir `P/test/limiter.test.ts`: ventanas de minuto (UTC), día y mes (00:00 `America/Bogota`); reserva atómica de las tres; en el tope → `retry_after_s` hasta la siguiente ventana; un tope cambiado aplica de inmediato sobre lo usado; con `ENTORNO=local` no limita y con cualquier otro valor o sin valor sí
- [X] T044 [P] [US4] Escribir `P/test/logging.test.ts`: captura `console` durante peticiones válidas, inválidas, con proveedor que falla con contenido en su mensaje y con `error_interno`; ningún registro contiene la transcripción, cuentas, categorías, la respuesta, el encabezado `Authorization` ni la IP (FR-014, SC-007)
- [X] T045 [US4] Agregar a `P/test/handler.test.ts` el orden normativo de contracts/api-interpretar.md: HTTP sin cifrar → 400 en producción (permitido con `ENTORNO=local`); `OPTIONS` → 405; sin encabezados `Access-Control-*`; 401 sin leer el cuerpo, sin reservar ni llamar al proveedor; 429 con `Retry-After` sin llamar al proveedor; contador que falla o tarda más de 1 s → 503 sin llamar al proveedor ni descontar; 400 no descuenta; 502 y 503 descuentan una vez aunque haya reintento; la llamada que supera cada tope (SC-008, FR-018)

### Implementation for User Story 4

- [X] T046 [P] [US4] Crear `P/src/auth.ts` según research R8: `Authorization: Bearer`, comparación en tiempo constante, sin registrar el valor
- [X] T047 [P] [US4] Crear `P/src/limiter.ts`: Durable Object `UsageLimiter` con SQLite según data-model.md `ContadoresUso.ventana`, `ContadoresUso.inicio` y `ContadoresUso.cuenta`; `reservar()` atómico con los topes de `config.ts` leídos en cada reserva; devuelve `retry_after_s`; sin IP ni identificadores (research R11)
- [X] T048 [US4] Completar el orden normativo en `P/src/index.ts`: paso 0 (HTTPS salvo `ENTORNO=local`, `OPTIONS` → 405), paso 1 (autorización antes de leer el cuerpo), paso 4 (reserva con tiempo máximo de 1 s, research R11; error o sin respuesta → 503 sin llamar al proveedor); exportar la clase `UsageLimiter` (depende de T046, T047)
- [X] T049 [US4] Revisar que `P/src/log.ts` sea el único que escribe registros (buscar `console.` en `P/src/`) y que los errores del proveedor se registren solo por clase y código HTTP
- [X] T050 [US4] Hacer pasar T042–T045, todo `npm test` y `npm run typecheck`

**Checkpoint**: el servicio está listo para publicarse

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: despliegue, verificación en el servicio publicado y cierre de la documentación

- [X] T051 [P] Revisar `quickstart.md` y `contracts/evals.md` contra los comandos reales (`npm run dev`, `npm run eval`) y corregir lo que haya cambiado al implementar
- [X] T052 Despliegue con el dueño (quickstart §3): `npx wrangler login`, elegir el subdominio `workers.dev`, `wrangler secret put APP_TOKEN` (valor distinto del local) y la clave del proveedor ganador, `npx wrangler deploy`. El dueño escribe los secretos; nunca pasan por el chat
- [X] T053 Ejecutar la lista de quickstart §4 contra el servicio publicado y anotar los resultados en `specs/002-ia-contrato-proxy/verificacion-despliegue.md` (crear el archivo), incluidos SC-004 (20 notas), SC-007, SC-008, HTTP y CORS, registros de la plataforma y `wrangler secret list` (depende de T052)
- [ ] T054 Medir el cambio de proveedor en el servicio publicado (quickstart §3, SC-006 < 10 min) y anotarlo en `verificacion-despliegue.md`; dejar activo el ganador de T041 — **Diferida:** se mide al primer cambio real de proveedor
- [X] T055 [P] Pedir al dueño la fecha en que revisó los términos de datos de cada proveedor y anotarla en research R10 (FR-016)
- [X] T056 [P] Búsqueda de secretos antes del pull request: `git log -p --all` y el árbol actual sin prefijos de claves (`sk-ant-`, `sk-`) ni el valor del token (US4-4)
- [X] T057 Actualizar `docs/plan-consolidado.md` con el estado de la feature 2a (proveedor elegido, URL pública sin el token) y confirmar el CI en verde en el pull request

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sin dependencias. T006 depende de T001, T003 y T005.
- **Foundational (Phase 2)**: depende de Setup. Bloquea todas las historias.
- **US1 (Phase 3)**: depende de Foundational. Es el MVP.
- **US2 (Phase 4)**: las pruebas del puntaje (T030–T035) solo dependen de Foundational y de T022;
  la ronda real (T036) depende de US1.
- **US3 (Phase 5)**: T037–T040 dependen de US1; T041 depende de US2 (necesita el script de evals).
- **US4 (Phase 6)**: depende de Foundational y completa `index.ts` de US1, así que conviene hacerla
  después de US1. Puede ir en paralelo con US2 y US3 porque toca archivos distintos, salvo
  `handler.test.ts` e `index.ts`.
- **Polish (Phase 7)**: depende de todas las historias. **Nada se despliega antes de terminar US4.**

### Within Each User Story

- Las pruebas primero, y deben fallar.
- Esquemas y reglas antes de `interpret.ts`; `interpret.ts` antes de completar `index.ts`.
- `index.ts` y `handler.test.ts` los tocan US1, US3 y US4: esas tareas van en orden, no en paralelo.

### Parallel Opportunities

- Setup: T002, T003, T004 y T005 a la vez.
- Foundational: T008 a T015 a la vez (archivos distintos).
- US1: T018–T021 a la vez; luego T022 y T024 a la vez.
- US2: T030 y T031 a la vez, y en paralelo con US1 desde que existe T022.
- US4: T042, T043 y T044 a la vez; T046 y T047 a la vez.

---

## Parallel Example: User Story 1

```bash
# Pruebas de US1 a la vez:
Task: "Escribir P/test/business-rules.test.ts"
Task: "Escribir P/test/rrule.test.ts"
Task: "Escribir P/test/interpret.test.ts"
Task: "Escribir los casos de US1 en P/test/handler.test.ts"

# Implementación sin dependencias entre sí:
Task: "Crear P/src/contract/rrule.ts"
Task: "Crear P/src/prompt.ts"
```

## Parallel Example: User Story 4

```bash
Task: "Escribir P/test/auth.test.ts"
Task: "Escribir P/test/limiter.test.ts"
Task: "Escribir P/test/logging.test.ts"
Task: "Crear P/src/auth.ts"
Task: "Crear P/src/limiter.ts"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Fases 1 y 2.
2. Fase 3 (US1): el servicio interpreta en la copia local.
3. **Parar y validar** con T029. No desplegar todavía.

### Incremental Delivery

1. US1 → interpretación validada en local.
2. US2 → primera medida de calidad con Claude (costo real, con aprobación del dueño).
3. US3 → comparación con OpenAI y elección del proveedor.
4. US4 → token, HTTPS, límites y registros sin contenido.
5. Polish → despliegue y verificación en el servicio publicado.

---

## Notes

- [P] = archivos distintos, sin dependencias pendientes.
- Las rondas de evals (T036, T041) cuestan dinero real: se confirman con el dueño antes de correrlas.
- Los secretos los escribe el dueño en su terminal; nunca se imprimen ni se pegan en el chat.
- Commits pequeños por tarea o grupo lógico (`feat(002): …`, `test(002): …`, `docs(002): …`).
