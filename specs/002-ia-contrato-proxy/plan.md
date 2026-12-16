# Implementation Plan: Interpretación con IA, parte A — contrato, proxy y evals

**Branch**: `002-ia-contrato-proxy` | **Date**: 2026-12-15 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-ia-contrato-proxy/spec.md`

## Summary

Un Cloudflare Worker sin estado de usuario recibe la transcripción de una nota con la fecha, la hora
y las listas de cuentas y categorías. Le pide al proveedor de IA configurado una interpretación en
JSON y la valida antes de devolverla: de 1 a 5 operaciones, con contrato estricto. La validación es
doble:
- **Esquema:** forma, tipos y rangos (Zod).
- **Reglas de negocio:** cuentas en la lista, campos requeridos por tipo, fechas y RRULE válidas.

**Proveedores:**
- El Worker sabe hablar con Anthropic (Claude Haiku 5.5) y con OpenAI.
- El servicio publicado tiene un solo proveedor activo, sin respaldo automático.

**Seguridad y límites:**
- Las llamadas se autorizan con un token compartido.
- Los límites de 8 notas por minuto, 60 por día y 350 por mes los lleva un único Durable Object.
  Solo guarda contadores, nunca contenido.

**Evals:**
- Un script de Node corre 52 frases sintéticas en español colombiano contra una copia local del
  Worker (`wrangler dev`) sin límites, 3 veces por proveedor.
- Produce un informe con aciertos, autoguardados incorrectos, estabilidad, tiempo y costo, y lo
  marca aprobado o no aprobado (90 % / 2 %).
- Las frases no son datos reales, así que van en git. Si después se suman frases reales, quedan
  fuera del repositorio público.

No hay cambios en la app (eso es 2b).

## Technical Context

**Language/Version**: TypeScript 7.0 sobre el runtime de Cloudflare Workers (`compatibility_date`
2026-12-01, `nodejs_compat`). Scripts de evals en TypeScript, compilados con `tsc` y ejecutados con Node.js 22.19 o superior, que exigen Wrangler 4.173 y Vitest 5 (instalado:
v20.19.5).

**Primary Dependencies** (justificadas en la tabla de abajo, Principio VIII):
- **Runtime:** `@anthropic-ai/sdk` 1.21, `openai` 7.74 y `zod` 4.6.
- **Desarrollo:** `wrangler` 4.173, `vitest` 5.1, `@cloudflare/vitest-plugin` 1.11 (nuevo nombre de `@cloudflare/vitest-pool-workers`, compatible con Vitest 5), `@types/node` y
  `@cloudflare/workers-types`.

**Storage**: un Durable Object (backend SQLite) con un único objeto `UsageLimiter` que solo guarda
contadores por ventana (minuto, día y mes). No guarda contenido de notas. No hay KV ni D1.

**Testing**:
- Vitest con `@cloudflare/vitest-plugin`, que corre las pruebas dentro del runtime real de
  Workers con proveedores simulados.
- Evals con un script de Node contra `wrangler dev` y proveedores reales.

**Target Platform**: Cloudflare Workers (plan gratuito: 100.000 peticiones al día y Durable Objects
SQLite incluidos).

**Project Type**: servicio web (un endpoint HTTP) más una herramienta de evals de línea de comandos.

**Performance Goals**: el 95 % de las interpretaciones en menos de 5 s y ninguna sobre 15 s
(SC-004). El volumen esperado es ≤ 350 notas al mes.

**Constraints**:
- Sin datos de usuario en almacenamiento ni en registros (FR-014).
- Claves solo en los secretos de Wrangler (FR-015).
- Repositorio público, así que ni datos reales ni secretos van en git. Las claves locales están en
  el `.env` de la raíz, ignorado ([R14](research.md)).
- Costo menor a US$1 al mes (SC-005).

**Scale/Scope**: un usuario, un endpoint, dos adaptadores de proveedor, 52 casos de eval.

### Dependencias nuevas (Principio VIII)

| Dependencia | Para qué | Alternativa más simple descartada |
|---|---|---|
| `@anthropic-ai/sdk` | Llamar a Claude con salida estructurada (`output_config.format`), errores tipados, reintentos y timeouts | `fetch` a mano: habría que reimplementar los tipos, los errores y el formato de salida estructurada |
| `openai` | Llamar a OpenAI con salida estructurada para comparar en los evals | `fetch` a mano: el mismo motivo. Es solo un adaptador; si se descarta OpenAI tras los evals, se puede quitar |
| `zod` | Un único esquema del contrato, que sirve para dos cosas: generar el JSON Schema que se envía a ambos proveedores y validar la respuesta | Escribir a mano un JSON Schema más un validador: dos fuentes de verdad que se desincronizan |
| `wrangler` | Desarrollo local (`wrangler dev`), secretos y despliegue | Ninguna: es la herramienta oficial de Workers |
| `typescript` (desarrollo) | Verificar tipos (`tsc --noEmit`) y compilar los evals para Node, que no ejecuta TypeScript directamente | `tsx` o `ts-node`: otra dependencia para lo mismo |
| `vitest` + `@cloudflare/vitest-plugin` | Pruebas dentro del runtime real de Workers, incluido el Durable Object | Probar con Node puro: no ejercita el Durable Object ni las API del runtime |

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principio | Cómo se cumple | Estado |
|---|---|---|
| I. Ninguna nota se pierde | No aplica directo: la nota ya está guardada en el teléfono (feature 1). Los errores tipados (FR-013) le permiten a la app (2b) reintentar sin perder nada | ✅ |
| II. Practicidad en la captura | No toca la captura | ✅ N/A |
| III. Privacidad | El Worker no guarda contenido: el Durable Object solo guarda contadores y los registros solo llevan campos operativos ([R7](research.md)). Las claves de los proveedores están en los secretos de Wrangler. Se usa la API de pago, que no entrena con los datos ([R10](research.md)). Las frases de los evals son sintéticas; las reales, si se agregan, no se suben ([R9](research.md)). Las claves locales están en el `.env` ignorado ([R14](research.md)). Modelo de amenazas en [R15](research.md). La API key del LLM nunca va en la app | ✅ |
| IV. Dinero exacto | `monto` es un entero positivo en pesos. El esquema rechaza decimales y la validación rechaza montos no seguros (> 2^53) | ✅ |
| V. IA con contrato | Hay un esquema único (Zod): salida estructurada en el proveedor y validación en el Worker. Nada inválido se entrega (FR-011). La confianza y los faltantes van por operación, así que la app (2b) puede aplicar el 0,85 | ✅ |
| VI. Arquitectura | El Worker es la "única pieza en la nube" que prevé la constitución, en una carpeta propia `proxy/` fuera de `shared/`. No toca `commonMain` | ✅ |
| VII. Pruebas obligatorias | Cada criterio determinista tiene su prueba en `proxy/test/`: validación, autorización, límites, errores, registros sin contenido y timeouts. La IA se mide con evals y umbral (90 % / 2 %). No hay integración nativa nueva, así que no hay lista de verificación en el teléfono; hay una lista de verificación del despliegue ([quickstart.md](quickstart.md)) | ✅ |
| VIII. Simplicidad | Las 6 dependencias están justificadas arriba. Un solo Durable Object, sin KV ni D1. Sin respaldo automático entre proveedores | ✅ |

**Nota sobre `commonTest`:** el Principio VII nombra `commonTest` porque la app es Kotlin. El
Worker es TypeScript, así que sus pruebas deterministas viven en `proxy/test/` con Vitest y
corren en el CI. Es la aplicación directa del principio a esta pieza, no una excepción.

**Re-evaluación tras el diseño (Fase 1):** sin cambios. Ninguna decisión de research.md,
data-model.md o los contratos agrega estado de usuario, dependencias o pasos fuera de lo
justificado.

## Project Structure

### Documentation (this feature)

```text
specs/002-ia-contrato-proxy/
├── plan.md                         # Este archivo
├── research.md                     # Fase 0: decisiones técnicas R1–R15
├── data-model.md                   # Fase 1: petición, interpretación, operación, errores, contadores, casos de eval
├── quickstart.md                   # Fase 1: cómo correr pruebas, evals y desplegar; lista de verificación
├── contracts/
│   ├── api-interpretar.md          # POST /v1/interpretar: petición, respuestas y errores
│   └── evals.md                    # Formato de casos, ejecución e informe de evals
├── verificacion-despliegue.md     # resultados de la lista de verificación del quickstart §4
├── checklists/                     # requirements.md y seguridad.md
└── tasks.md                        # Fase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
proxy/                              # Worker de Cloudflare (nuevo); fuera de Gradle
├── package.json
├── package-lock.json
├── tsconfig.json
├── wrangler.jsonc                  # nombre, compatibility_date, Durable Object, vars públicas (PROVIDER, MODEL, límites, ENTORNO=produccion); nunca secretos
├── .env.example                    # plantilla de las variables locales (sin valores); las reales van en ../.env
├── vitest.config.ts
├── scripts/check-env.mjs           # revisa el ../.env sin imprimir valores; `wrangler dev --env-file ../.env` lo carga (R14)
├── src/
│   ├── index.ts                    # punto de entrada: solo exporta el handler y UsageLimiter (exigencia del runtime)
│   ├── handler.ts                  # ruta, autorización, límites, orquestación, respuesta
│   ├── auth.ts                     # comparación en tiempo constante del token compartido (FR-017)
│   ├── config.ts                   # lectura y validación de vars y secretos; error de configuración claro
│   ├── contract/
│   │   ├── request.ts              # esquema Zod de la petición (FR-001)
│   │   ├── interpretation.ts       # esquema Zod de interpretación y operación (FR-002)
│   │   ├── business-rules.ts       # reglas de FR-003/004/007 (cuentas en lista, requeridos por tipo, fechas)
│   │   └── rrule.ts                # validador del subconjunto de RRULE admitido (R6)
│   ├── prompt.ts                   # instrucciones únicas para todos los proveedores (FR-010)
│   ├── providers/
│   │   ├── provider.ts             # interfaz InterpretationProvider + errores comunes
│   │   ├── anthropic.ts            # adaptador Claude (salida estructurada)
│   │   └── openai.ts               # adaptador OpenAI (salida estructurada)
│   ├── interpret.ts                # llamada + validación + reintento único (FR-011) dentro del plazo (FR-012)
│   ├── limiter.ts                  # Durable Object UsageLimiter (FR-018)
│   ├── errors.ts                   # errores de FR-013 → código HTTP y cuerpo
│   └── log.ts                      # registro operativo sin contenido (FR-014)
├── test/
│   ├── fakes/fake-provider.ts      # proveedor simulado con respuestas programables
│   ├── contract.test.ts
│   ├── business-rules.test.ts
│   ├── rrule.test.ts
│   ├── interpret.test.ts
│   ├── auth.test.ts
│   ├── limiter.test.ts
│   ├── handler.test.ts             # extremo a extremo dentro del runtime de Workers
│   └── logging.test.ts             # ningún registro contiene contenido (SC-007)
└── evals/
    ├── run.ts                      # ejecuta casos contra la copia local, N veces por proveedor
    ├── score.ts                    # emparejamiento de operaciones y métricas (FR-020)
    ├── report.ts                   # informe Markdown + JSON, aprobado/no aprobado
    ├── score.test.ts               # pruebas del puntaje (deterministas)
    ├── tsconfig.json               # compilación de los evals para Node
    ├── dist/                       # IGNORADO: salida compilada
    ├── casos.json                  # 52 casos sintéticos en español colombiano (en git)
    ├── precios.json                # precio por millón de tokens de cada modelo, para el costo del informe
    └── data/                       # IGNORADO por git: casos-reales.json (opcional) e informes
.github/workflows/ci.yml            # se agrega un job "Proxy" (npm ci + typecheck + vitest)
.gitignore                          # + proxy/node_modules, proxy/.dev.vars, proxy/evals/data/, proxy/.wrangler (.env ya está)
```

**Structure Decision**: el Worker vive en `proxy/`, en el mismo repositorio, como proyecto npm
independiente de Gradle. Así spec, contrato y código evolucionan juntos en los mismos pull
requests. La app (Kotlin) no depende de él en compilación; en 2b solo consumirá el contrato HTTP de
[contracts/api-interpretar.md](contracts/api-interpretar.md).

## Complexity Tracking

Sin violaciones de la constitución que justificar.
