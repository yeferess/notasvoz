# Data Model: Interpretación con IA, parte A

El servicio no guarda datos de usuario. Este modelo describe:
- los objetos que viajan en cada llamada: petición, interpretación, operación y error;
- los únicos datos persistentes, que son los contadores de uso;
- los archivos de evals, que viven solo en el PC del dueño.

Los nombres de los campos del contrato están en español porque son el formato de intercambio con
la app y con el LLM, ya fijado en el plan consolidado. Los identificadores de código siguen en
inglés.

## PeticionInterpretacion (entrada, FR-001)

| Campo | Tipo | Reglas |
|---|---|---|
| `transcripcion` | string | Obligatorio. De 1 a 2.000 caracteres después de quitar espacios a los lados. Más largo → `peticion_invalida` |
| `ahora` | string | Obligatorio. Fecha y hora local ISO 8601 con desfase, por ejemplo `2026-12-11T15:00:00-05:00` |
| `zona_horaria` | string | Obligatorio. Nombre IANA, por ejemplo `America/Bogota`. Debe ser reconocido por el runtime |
| `cuentas` | string[] | Obligatorio, puede estar vacío. Máximo 50. Cada nombre de 1 a 40 caracteres, sin repetir (sin distinguir mayúsculas) |
| `categorias` | string[] | Obligatorio, puede estar vacío. Máximo 100. Las mismas reglas que `cuentas` |

Cualquier campo extra → `peticion_invalida`. Existe solo mientras dura la llamada.

## Interpretacion (salida, FR-002)

| Campo | Tipo | Reglas |
|---|---|---|
| `operaciones` | Operacion[] | De 1 a 5 elementos, en el orden en que se dijeron |
| `incompleta` | boolean | `true` solo si la nota tenía más de 5 operaciones |

## Operacion (FR-002 a FR-008)

| Campo | Tipo | Reglas |
|---|---|---|
| `tipo` | enum | `gasto`, `ingreso`, `transferencia`, `recordatorio` o `nota` |
| `monto` | integer \| null | Entero ≥ 1 y ≤ 2^53−1, en pesos. `null` si no se dijo |
| `cuenta` | string \| null | Debe ser exactamente uno de los nombres de `cuentas`. Nunca un nombre fuera de la lista (FR-007) |
| `cuenta_destino` | string \| null | Solo en `transferencia`; si no, `null`. Debe estar en `cuentas` y ser distinta de `cuenta` |
| `categoria` | string \| null | Si `categoria_nueva` es `false`, debe estar en `categorias`. Si es `true`, es un nombre nuevo de 1 a 40 caracteres que no está en la lista |
| `categoria_nueva` | boolean | `false` si `categoria` es `null` |
| `descripcion` | string | De 1 a 120 caracteres |
| `fecha` | string \| null | Fecha `YYYY-MM-DD` válida en el calendario. Si no se dijo, hoy (según `ahora`), salvo en recordatorios (FR-005). Con `recurrencia`, la próxima ocurrencia desde hoy, inclusive |
| `hora` | string \| null | `HH:mm` de 24 h. Solo en `recordatorio`; en los demás tipos, `null` |
| `recurrencia` | string \| null | Regla del subconjunto de RRULE ([research.md R6](research.md)) o `null` |
| `confianza` | number | De 0 a 1 |
| `faltantes` | string[] | Sin repetidos. Valores permitidos: `monto`, `cuenta`, `cuenta_destino`, `categoria`, `fecha`, `descripcion`, `recurrencia` |

### Campos requeridos por tipo (FR-004)

| Tipo | Requeridos | Además debe ser `null` |
|---|---|---|
| `gasto`, `ingreso` | `monto`, `cuenta`, `categoria`, `fecha` | `cuenta_destino`, `hora` |
| `transferencia` | `monto`, `cuenta`, `cuenta_destino`, `fecha` | `categoria` (y `categoria_nueva` en `false`), `hora` |
| `recordatorio` | `descripcion`, `fecha` | `cuenta`, `cuenta_destino`, `categoria` (y `categoria_nueva` en `false`) |
| `nota` | — | `monto`, `cuenta`, `cuenta_destino`, `categoria`, `hora`, `recurrencia` |

**Coherencia de `faltantes`**: cada campo requerido que vale `null` DEBE estar en `faltantes`, y
cada nombre en `faltantes` DEBE corresponder a un campo que vale `null`. Una operación que no
cumple → la interpretación es inválida (se reintenta una vez, FR-011).

**Autoguardable** (lo decide la app en 2b, Principio V; aquí solo lo miden los evals): la operación
tiene `confianza ≥ 0,85` y `faltantes` vacío, y la interpretación no está `incompleta`.

## ErrorInterpretacion (FR-013)

| `codigo` | HTTP | `reintentable` | Cuándo |
|---|---|---|---|
| `no_autorizado` | 401 | no | Falta el token o no coincide |
| `limite_alcanzado` | 429 | sí, después de `retry_after_s` | Algún contador de uso está en su tope |
| `peticion_invalida` | 400 | no | La petición no cumple `PeticionInterpretacion` |
| `interpretacion_invalida` | 502 | sí | La IA falló la validación dos veces |
| `proveedor_no_disponible` | 503 | sí | Timeout, red, 5xx, 429 o falta de saldo del proveedor |
| `proveedor_no_disponible` (contador) | 503 | sí | El contador de uso falló o no respondió; no se consultó al proveedor ni se descontó cupo |
| `configuracion_invalida` | 500 | no | Falta la clave del proveedor activo o un límite no es válido |
| `error_interno` | 500 | sí | Error no previsto. Se registra solo la clase del error |

`mensaje` es un texto fijo por código; nunca contiene datos de la petición.

## ContadoresUso (único dato persistente, FR-018)

Lo guarda el Durable Object `UsageLimiter`. Hay una sola fila por ventana:

| Campo | Tipo | Reglas |
|---|---|---|
| `ventana` | enum | `minuto`, `dia` o `mes` |
| `inicio` | string | Inicio de la ventana: minuto UTC, o día y mes en `America/Bogota` |
| `cuenta` | integer | Notas reservadas en esa ventana |

**Transiciones**:
- Si `inicio` es anterior a la ventana actual, se reinicia a 0 con el nuevo `inicio`.
- `reservar()` incrementa las tres ventanas solo si ninguna está en su tope.

No hay ninguna otra tabla.

## CasoEval (archivo local, FR-019)

| Campo | Tipo | Reglas |
|---|---|---|
| `id` | string | Único, por ejemplo `gasto-nequi-01` |
| `frase` | string | La transcripción, en español colombiano natural |
| `ahora` / `zona_horaria` | string | Momento de referencia fijo, para que "mañana" sea comparable entre ejecuciones |
| `cuentas` / `categorias` | string[] | Listas de prueba |
| `esperado` | object | `{ operaciones, incompleta }`; cada operación como Operacion pero **sin** `descripcion` ni `confianza`, que no se puntúan (FR-022) |
| `etiquetas` | string[] | Opcional, para agrupar en el informe: `fecha_relativa`, `varias`, `sin_cuenta`, `monto_palabras`… |

## InformeEval (archivo local, FR-020)

Hay uno por ronda y por proveedor y modelo. Incluye:
- **Configuración de la ronda:** proveedor, modelo, esfuerzo, fecha y ejecuciones por caso.
- **Resultados:** por caso y ejecución, si acertó y qué campos fallaron.
- **Métricas:**
  - porcentaje de aciertos;
  - porcentaje de autoguardados incorrectos, por operación;
  - casos estables (el mismo resultado en todas las ejecuciones);
  - errores de servicio;
  - latencia p50, p95 y máxima;
  - tokens y costo estimado por nota.
- **`veredicto`** (enum `aprobado` | `no_aprobado`): `aprobado` si aciertos ≥ 90 % y
  autoguardados incorrectos ≤ 2 % (SC-001, SC-002); si no, `no_aprobado`.
