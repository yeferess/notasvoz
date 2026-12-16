# Research: Interpretación con IA, parte A

Decisiones técnicas de la feature 2a. Cada una tiene la decisión, por qué y qué se descartó.

## R1. Plataforma del servicio: Cloudflare Workers

- **Decisión**: un Cloudflare Worker en TypeScript, ya elegido en `docs/plan-consolidado.md` §5.
- **Por qué**:
  - El plan gratuito alcanza de sobra para ≤ 350 notas al mes.
  - Tiene secretos administrados y despliegue en segundos (SC-006 < 10 min).
  - Los Durable Objects permiten llevar los límites sin otro servicio.
- **Descartado**:
  - Un servidor propio (VPS): mantenimiento y costo fijo.
  - AWS Lambda o Google Cloud Functions: más configuración para el mismo resultado.

## R2. Proveedor Claude: modelo, SDK y salida estructurada

- **Decisión**:
  - Modelo inicial `claude-haiku-5-5`. Lo pidió el usuario en el plan consolidado; el ganador se
    confirma con los evals.
  - Llamada con el SDK oficial `@anthropic-ai/sdk` (funciona en Workers porque usa `fetch`) y
    `client.messages.parse` con `output_config.format` generado desde el esquema Zod
    (`zodOutputFormat`), para recibir JSON conforme al esquema.
  - Esfuerzo `output_config.effort: "low"` para bajar latencia y costo. Si los evals no llegan al
    umbral, se prueba `medium`, que es el valor por defecto en Haiku 5.5.
  - Haiku 5.5 piensa por defecto. Apagar el pensamiento solo se permite con esfuerzo `high` o
    menor, así que se deja adaptativo y se controla con el esfuerzo.
  - No se usa *prefill*, porque Haiku 5.5 devuelve 400.
  - `max_tokens` 4096, suficiente para 5 operaciones con margen.
- **Costo** (precios de API: US$0,10 por millón de tokens de entrada y US$0,50 por millón de
  salida):
  - Una nota usa unos 1.500 tokens de entrada (instrucciones, listas y nota) y hasta unos 1.000 de
    salida, incluido el pensamiento.
  - Eso da ≈ US$0,0007 por nota, ≈ US$0,25 por 350 notas al mes (SC-005 < US$1) y ≈ US$0,20 por
    ronda de evals con ese proveedor (300 interpretaciones).
- **Descartado**:
  - `fetch` a mano: el SDK es la vía recomendada y trae errores tipados.
  - Uso forzado de herramientas (`tool_choice: tool`) para obtener JSON: la salida estructurada es
    el mecanismo directo.
  - Sonnet: más caro, y solo se considera si Haiku no aprueba los evals.

## R3. Proveedor OpenAI: adaptador para comparar

- **Decisión**:
  - SDK oficial `openai` con salida estructurada por JSON Schema en modo estricto, generada desde el
    mismo esquema Zod.
  - Modelo por configuración: candidatos del plan consolidado (familia GPT-5 nano / mini).
  - El identificador exacto, el precio y la forma de pedir salida estructurada se verifican contra
    la documentación de OpenAI al implementar (tarea explícita); no se fijan aquí de memoria.
- **Por qué**: el usuario pidió comparar los dos proveedores con datos (US2).
- **Descartado**: una capa genérica de terceros (LangChain o similar): dependencia grande para dos
  llamadas.

## R4. Un esquema, dos validaciones

- **Decisión**: el contrato se define una sola vez en Zod (`proxy/src/contract/`) y se usa para tres
  cosas:
  1. Generar el JSON Schema que se envía a cada proveedor.
  2. Validar la forma de la respuesta: tipos, enumeraciones, rangos y longitudes.
  3. Aplicar las reglas que un JSON Schema no expresa bien, en `business-rules.ts`:
     - cuenta y cuenta destino dentro de la lista enviada, y distintas entre sí;
     - categoría en la lista, o `categoria_nueva` verdadero;
     - campos requeridos por tipo (FR-004): si faltan, deben estar nombrados en `faltantes`;
     - fecha de calendario real, y hora `HH:mm` válida;
     - RRULE válida (R6);
     - coherencia entre `faltantes` y los campos vacíos.
- **Detalle**: la salida estructurada de los proveedores no admite todas las restricciones de JSON
  Schema. Por eso las restricciones finas (por ejemplo monto ≥ 1 o confianza ≤ 1) se validan
  siempre en el Worker, aunque el proveedor las ignore.
- **Descartado**: confiar solo en la salida estructurada del proveedor; viola el Principio V si el
  proveedor cambia o se equivoca.

## R5. Reintento y plazo (FR-011, FR-012)

- **Decisión**: un plazo total de 15 s por petición con `AbortSignal.timeout`.
  - **Primer intento:** hasta 9 s.
  - **Si la respuesta es inválida** (falla el esquema o las reglas), un único reintento con el
    tiempo restante, siempre que queden al menos 4 s. El reintento agrega a las instrucciones la
    lista de errores de validación, sin datos nuevos.
  - **Si vuelve a fallar:** `interpretacion_invalida`.
  - **Timeout, error de red, 5xx, 429 o falta de saldo del proveedor:** `proveedor_no_disponible`,
    sin reintento. La app (2b) reintenta más tarde.
  - Los reintentos internos de los SDK quedan en `maxRetries: 0` para no salirse del plazo.
- **Descartado**: los reintentos automáticos del SDK (2 por defecto): pueden pasar de 15 s y
  esconden fallos.

## R6. Recurrencia: subconjunto de RRULE (RFC 5545)

- **Decisión**: se acepta un subconjunto validado por código propio (`rrule.ts`), sin librería:
  - `FREQ` = DAILY, WEEKLY, MONTHLY o YEARLY;
  - `INTERVAL` de 1 a 99;
  - `BYDAY` (MO…SU, con prefijo numérico en mensual, como `-1FR`);
  - `BYMONTHDAY` de 1 a 31 o -1;
  - `BYMONTH` de 1 a 12;
  - `COUNT` de 1 a 999, o `UNTIL` en formato `YYYYMMDD`, no los dos a la vez.

  Cualquier otra parte, o una regla mal formada, invalida la operación.
- **Por qué**: cubre "todos los meses el 5", "cada lunes", "cada 15 días" y "el último viernes",
  que es lo que se dicta en la práctica. El plan consolidado ya fija RRULE para las features 3 y 4.
- **Descartado**: la librería `rrule` (no necesitamos calcular ocurrencias aquí, solo validar).

## R7. Registros sin contenido (FR-014, SC-007)

- **Decisión**: un único punto de registro (`log.ts`) que acepta solo estos campos tipados:
  - `ts`, `duracion_ms`, `proveedor`, `modelo` y `resultado` (ok o el código de error de FR-013);
  - `operaciones` (número), `bytes_entrada`, `tokens_entrada` y `tokens_salida`;
  - `clase_error`: solo el nombre de la clase del error, nunca su mensaje.

  Ningún otro código llama a `console.log`.
- **Errores:** los errores de proveedor se registran solo por clase y código HTTP, nunca por su
  mensaje, que puede repetir el contenido.
- **Workers Logs:** queda activado solo para estos campos, con `head_sampling_rate` 1. Los
  registros automáticos de cada petición se desactivan (`observability.logs.invocation_logs:
  false`), porque incluyen metadatos de la petición. Si al implementar esa opción no existe, la
  lista de despliegue comprueba que no aparezcan el encabezado `Authorization` ni contenido.
- **Errores no previstos:** un manejador general responde 500 `error_interno` con mensaje fijo y
  registra solo la clase del error, nunca su mensaje ni su traza.
- **Sin identificadores:** no se registra la IP ni ningún encabezado de la petición.
- **Prueba:** una prueba captura `console` durante peticiones de extremo a extremo y comprueba que
  no aparece ningún texto de la petición ni de la respuesta.
- **Descartado**: desactivar todo registro, porque se pierde la forma de ver fallos y latencias.

## R8. Autorización (FR-017): token compartido

- **Decisión**:
  - Encabezado `Authorization: Bearer <token>`. El secreto `APP_TOKEN` tiene al menos 32 bytes
    aleatorios en base64url.
  - El Worker compara en tiempo constante: hash SHA-256 de ambos lados y comparación byte a byte
    sin cortocircuito.
  - Sin token o con token incorrecto responde 401 antes de leer el cuerpo, de tocar los contadores
    o de llamar al proveedor.
  - **Rotación:** `wrangler secret put APP_TOKEN` y recompilar la app. El corte es inmediato, sin
    periodo de gracia (decisión del usuario, 2026-12-15). La inyección en la app al compilar es de
    2b.
  - **Solo HTTPS:** con `ENTORNO=produccion`, una petición cuyo esquema no sea `https` se rechaza
    con 400 antes de comparar el token.
  - **Sin CORS:** el Worker no envía encabezados `Access-Control-*` y responde 405 a `OPTIONS`, así
    que un navegador no puede usarlo desde otra página.
- **Descartado**: Cloudflare Access (service tokens): otra pieza de configuración para el mismo
  nivel de seguridad. Puede revisarse en la feature 7.

## R9. Datos de los evals en un repositorio público

- **Decisión**:
  - Las 52 frases de los evals (2 con instrucciones metidas en la nota) son **sintéticas**, escritas en español colombiano natural a
    pedido del usuario (2026-12-15). No contienen datos reales, así que viven en git:
    `proxy/evals/casos.json`.
  - Si más adelante se agregan frases reales, van en `proxy/evals/data/casos-reales.json`, que
    está **ignorado por git**. Los informes también se escriben en `proxy/evals/data/`.
  - El resumen de cada ronda (porcentajes, proveedor y modelo) se copia a mano a `research.md` en
    el cierre de la feature.
- **Por qué**: las frases reales revelarían gastos, cuentas y hábitos del usuario. Publicarlas
  violaría el Principio III.
- **Riesgo**: las frases sintéticas pueden no reflejar del todo cómo habla el usuario. Se mitiga
  con expresiones colombianas reales ("lucas", "palo", "la otra semana", "de una") y, si hace
  falta, sumando después frases reales en el archivo ignorado.

## R14. Claves locales en el `.env` de la raíz

- **Decisión**: las claves de los proveedores ya están en el `.env` de la raíz del repositorio, que
  git ignora y que nunca entró en un commit (comprobado el 2026-12-15). La copia local del Worker
  las toma de ahí, junto con `APP_TOKEN` y `ENTORNO=local`, sin duplicarlas en otro archivo.
  Es la primera verificación al implementar.
  El mecanismo exacto para que `wrangler dev` lea ese archivo se verifica al implementar. Si
  Wrangler solo lee `proxy/.dev.vars`, un script de `npm` lo genera desde `../.env`, y ese archivo
  también está ignorado.
- **Producción**: las claves se suben con `wrangler secret put`; el `.env` nunca se despliega.

## R10. Política de datos de los proveedores (FR-016)

- **Decisión**: usar solo las API de pago (Anthropic API con cuenta de Console y OpenAI API), que
  según sus términos comerciales no entrenan modelos con los datos enviados.
  - No se solicita retención cero (ZDR): requiere acuerdo empresarial y no aplica a un uso propio.
  - La retención estándar de la API es temporal, para control de abuso, y se documenta como riesgo
    aceptado.
  - El dueño verifica los términos vigentes de ambos proveedores al crear las claves; es un ítem
    de la lista de verificación del quickstart. La fecha de cada revisión se anota aquí, y la
    revisión se repite cada vez que se cambia de proveedor.
  - **Revisiones:** Anthropic — pendiente; OpenAI — pendiente.
- **Descartado**: planes de consumo o capas gratuitas que pueden usar datos para entrenar.

## R11. Límites de uso: un Durable Object

- **Decisión**: un único Durable Object `UsageLimiter` (backend SQLite), direccionado por un
  nombre fijo (`idFromName("global")`).
  - **Ventanas:** guarda contadores por minuto (fijo), día y mes calendario. Los límites de día y
    mes se reinician a las 00:00 de `America/Bogota`.
  - **Flujo:** antes de consultar al proveedor, el Worker pide `reservar()`, que es atómico.
    - Si algún contador está en su tope, responde `limite_alcanzado` con `retry_after_s` hasta el
      inicio de la siguiente ventana.
    - Si no, incrementa los tres contadores y deja pasar la petición.
  - **Qué descuenta:** se reserva solo después de autorizar y validar la petición, así que las
    rechazadas antes no descuentan. El reintento de R5 no reserva otra vez (FR-018).
  - **Configuración:** los topes vienen de `vars` (`LIMIT_PER_MINUTE`, `LIMIT_PER_DAY`,
    `LIMIT_PER_MONTH`).
  - **Entorno:** una sola variable `ENTORNO`. `wrangler.jsonc`, que es lo que se despliega, dice
    `produccion`; solo el `.env` local dice `local`, y el `.env` nunca se despliega. El limitador
    se apaga únicamente con `ENTORNO=local`; cualquier otro valor, o su ausencia, lo deja
    encendido. Así el servicio publicado no puede quedar sin límites por un olvido.
  - **Falla cerrado:** si `reservar()` lanza un error o no responde en **1 s**, el Worker no
    llama al proveedor y responde 503 `proveedor_no_disponible`, reintentable (decisión del
    usuario, 2026-12-15). Ese segundo sale del plazo total de 15 s; el primer intento con el
    proveedor sigue limitado a 9 s.
  - **Cambio de topes:** los contadores guardan lo usado y el tope se lee de la configuración en
    cada reserva, así que un tope nuevo aplica de inmediato sobre lo ya usado.
  - **Copia local:** escucha solo en `127.0.0.1` (`wrangler dev --ip 127.0.0.1`) y exige el mismo
    token.
- **Por qué**: los Durable Objects son fuertemente consistentes, así que el conteo es exacto.
  - KV es eventualmente consistente y dejaría pasar llamadas de más.
  - El *binding* de Rate Limiting de Workers solo admite ventanas de 10 o 60 segundos, sin día ni
    mes.
- **Privacidad**: guarda solo números y fechas de ventana, nunca contenido (Principio III).

## R12. Formato de la API y versión del contrato

- **Decisión**:
  - `POST /v1/interpretar` con JSON. La versión va en la ruta (`/v1`): un cambio incompatible del
    contrato crea `/v2` sin romper la app instalada.
  - Errores con cuerpo `{ "error": { "codigo", "mensaje", "reintentable" } }` y el código HTTP de
    [contracts/api-interpretar.md](contracts/api-interpretar.md). Los mensajes de error son fijos
    y nunca incluyen datos del usuario.
- **Descartado**: GraphQL o gRPC, innecesarios para un endpoint.

## R13. Pruebas

- **Decisión**:
  - **Pruebas deterministas:** Vitest con `@cloudflare/vitest-pool-workers`, que ejecuta el Worker
    y el Durable Object en el runtime real (`workerd`). El proveedor se inyecta como interfaz y en
    las pruebas se usa `FakeProvider` con respuestas programables: válidas, inválidas, lentas,
    caídas o sin saldo.
  - **Evals:** con proveedores reales, fuera del CI, para no gastar ni exponer claves.
- **CI**: se agrega al workflow existente un job "Proxy" que corre `npm ci`, `tsc --noEmit` y
  `vitest run` dentro de `proxy/`.

## R15. Modelo de amenazas

El servicio está en internet y el repositorio es público. Estas son las amenazas consideradas y
lo que las cubre:

| Amenaza | Qué consigue el atacante | Lo cubre |
|---|---|---|
| Alguien sin token llama al servicio | Nada: se rechaza antes de consultar al proveedor. Una avalancha puede agotar el cupo gratuito diario de la plataforma (riesgo aceptado) | FR-017, SC-008 |
| Alguien extrae el token del APK | Interpretar notas a costa del dueño, hasta el tope mensual (riesgo aceptado hasta la feature 7) | FR-018, rotación de FR-017 |
| Se filtra una clave del proveedor | Usar la cuenta del proveedor sin límite | FR-015; procedimiento en el quickstart §5 |
| El contenido de las notas queda en registros | Leer gastos y hábitos del dueño | FR-014, SC-007, R7 |
| El proveedor retiene o usa los datos | Retención temporal (riesgo aceptado); nunca entrenamiento | FR-016, R10 |
| Una nota trae instrucciones para la IA | Una interpretación equivocada, que igual pasa por el esquema y las reglas | Caso límite de la spec, evals |
| La copia local queda expuesta en la red | Usar las claves reales sin límites | FR-021: solo `127.0.0.1` y token |

