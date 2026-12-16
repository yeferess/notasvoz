# Research: Interpretación con IA en la app (feature 2b)

Decisiones técnicas del plan. No quedan dudas abiertas.

## R1. La cola vive en la base local

- **Decisión:** la tabla `interpretation_job` tiene una fila por nota a interpretar, con su
  estado, el número de intentos que gastaron cupo, cuándo toca el siguiente intento
  (`next_attempt_at`) y el último código de error, sin contenido. El trabajo en segundo plano
  solo dice "revisa la cola"; no lleva datos.
- **Por qué:** es la misma base donde ya vive la nota (Principio I). Si WorkManager pierde o
  duplica un trabajo, la cola sigue siendo correcta, y todo se prueba en `commonTest`.
- **Descartado:** un trabajo de WorkManager por nota con los datos dentro (dos fuentes de
  verdad, difícil de probar).

## R2. WorkManager con un trabajo único

- **Decisión:** un trabajo único `interpretation-queue` con la condición `NetworkType.CONNECTED`
  y la política `KEEP`.
  - Se programa al guardar una nota, al abrir la app y al terminar cada vuelta, con un retraso
    inicial igual al `next_attempt_at` más cercano.
  - En cada vuelta, el trabajo llama a `InterpretationRunner.drain()`, que procesa las notas
    cuyo turno ya llegó, de una en una y de la más antigua a la más reciente.
  - WorkManager reprograma sus trabajos tras reiniciar el teléfono.
- **Con la app abierta:** el runner también se lanza de inmediato tras guardar una nota, para
  cumplir los 10 s de SC-001. Un `Mutex` evita que dos vueltas procesen la misma nota.
- **Descartado:** un servicio en primer plano (notificación permanente) o `AlarmManager` (no
  espera a la red).

## R3. Reintentos (FR-004, FR-005)

| Resultado | ¿Gasta cupo? | Siguiente intento |
|---|---|---|
| 200 válido | sí | — (terminada) |
| Sin red (fallo de conexión antes de enviar) | no | Cuando vuelva la red, con espera creciente de 30 s a 1 h |
| Tiempo agotado después de enviar | sí | Como `interpretacion_invalida` |
| 429 `limite_alcanzado` | no | `retry_after_s` (como mínimo 30 s) |
| 502 `interpretacion_invalida`, 503 `proveedor_no_disponible`, 500 `error_interno` | sí | 30 s, 2 min y 10 min. Al tercer fallo: `FAILED` |
| 400 `peticion_invalida`, 401 `no_autorizado` | no | `FAILED` sin reintento |
| 500 `configuracion_invalida` | sí | `FAILED` sin reintento |
| Respuesta 200 que la app no puede validar, o con `version_contrato` ≠ 1 | sí | Como `interpretacion_invalida` (dentro del tope de 3) |

- **Esperas:** las crecientes sin red se calculan como 30 s × 4ⁿ, con un tope de 1 h. El
  primer envío es inmediato; la regla de "1 intento cada 30 s" aplica a los reintentos (FR-005).
- **Volver a interpretar** y **Reintentar todas** reinician `costly_attempts` a 0 (FR-017).
- **Tiempo de espera de la llamada:** 20 s, que es el plazo del Worker (15 s) más un margen de
  red.

## R4. Transporte HTTP: `HttpURLConnection`

- **Decisión:** `InterpretationTransport.post(json): TransportResult`. En Android usa
  `HttpURLConnection` con HTTPS obligatorio: se rechaza toda URL que no empiece por `https://`
  antes de llamar.
  - Envía el encabezado `Authorization: Bearer <token>`.
  - Devuelve el código HTTP, el cuerpo y el encabezado `Retry-After`, o "sin red".
  - Corre en `Dispatchers.IO`.
- **Por qué:** es una sola llamada y no necesita dependencias. El contrato y la validación
  quedan en `commonMain`.

## R5. Contrato con kotlinx.serialization

- **Decisión:** DTO `@Serializable` de la petición y la respuesta v1, con
  `ignoreUnknownKeys = true` para tolerar campos nuevos.
- **`ContractValidator`:** revisa en la app las reglas de las que depende la seguridad del
  autoguardado:
  - el tipo existe y hay de 1 a 5 operaciones;
  - el monto es un entero mayor que 0 o `null`;
  - la cuenta y la categoría están en las listas enviadas (sin importar mayúsculas), salvo una
    `categoria_nueva`;
  - la fecha es real;
  - la confianza está entre 0 y 1;
  - `faltantes` solo nombra campos conocidos.
- **Si no cumple:** no se guarda nada (Principio V). El resto de las reglas ya lo valida el Worker.

## R6. Datos de la petición

- **`ahora`:** la hora del teléfono en ISO-8601 con desfase.
- **`zona_horaria`:** `TimeZone.currentSystemDefault().id`.
- **Listas:** las de `account` y `category` en el momento del envío (FR-006).
- **Transcripción:** el texto de la nota recortado. La app ya limita las notas a 1.000
  caracteres, y el contrato permite 2.000.
- **El audio nunca se envía.**

## R7. Respuesta con el texto cambiado (caso límite)

- **Decisión:** el trabajo guarda el texto que envió.
  - Si al llegar la respuesta la nota ya no tiene ese mismo texto, la respuesta se descarta y la
    nota vuelve a la cola.
  - Si la nota se descartó, la respuesta se ignora.
- El intento sí cuenta para el tope, porque gastó cupo.

## R8. Estados

- **Nota:** `capture.status` pasa de `PENDING` a `PROCESSED` en la misma transacción en que se
  guarda la interpretación (FR-012).
- **Interpretación:** el estado de cara al usuario se deriva del trabajo.

| Estado del trabajo | Se muestra como |
|---|---|
| `QUEUED` con turno vencido, o esperando red | Pendiente |
| `QUEUED` con turno futuro por un error que gastó cupo | "Pendiente · reintento en 2 min" (cuenta regresiva aproximada) |
| `RUNNING` | Interpretando |
| `QUEUED` con turno futuro por `limite_alcanzado` | Se interpretará más tarde (con hora o fecha) |
| `FAILED` | No se pudo interpretar |
| Nota `PENDING` sin trabajo y `legacy = 1` | Sin interpretar, con botón "Interpretar" (FR-026) |

  Una nota de voz sin texto no tiene trabajo y se muestra como "Sin transcripción".
- **Operación:** `AUTO_UNREVIEWED`, `PENDING_REVIEW`, `ACCEPTED` o `DISCARDED`.

## R9. Notificaciones

- **Canales:** "Operaciones registradas" (`ops_single`) y "Resúmenes" (`ops_summary`).
- **`NotificationPlanner`, en `commonMain`:** decide qué mostrar con las autoguardadas no
  notificadas de los últimos 60 s.
  - Si son de una sola nota: notificación individual, con id = id de la nota, y las acciones
    Deshacer (`BroadcastReceiver`) y Editar (abre `MainActivity` con el id de la operación).
  - Si son de 2 o más notas: se cancelan las individuales y se muestra una agrupada (id fijo)
    con la cantidad y la suma de los montos.
  - Las operaciones de tipo `nota` se excluyen (FR-025).
- **Con la app en primer plano:** no se notifica; la UI muestra la tarjeta (FR-015). El estado
  de primer plano se toma de `ProcessLifecycleOwner` o, para no sumar dependencias, de
  `onStart`/`onStop` de `MainActivity`.
- **Permiso `POST_NOTIFICATIONS`:** Android solo deja pedirlo con una pantalla abierta. Se pide
  **al abrir la app** la primera vez que haya una operación autoguardada, y como mucho una vez.
  Las autoguardadas antes de tener el permiso solo quedan en "Registradas". Si se niega, no se
  vuelve a pedir; se puede activar en Ajustes de Android.

## R10. Token y URL al compilar

- **Decisión:** `androidApp/build.gradle.kts` lee `notasvoz.proxyUrl` y `notasvoz.appToken`
  desde `local.properties` (ignorado por git) o desde las variables de entorno
  `NOTASVOZ_PROXY_URL` y `NOTASVOZ_APP_TOKEN` (secretos del CI), y los expone como campos de
  `BuildConfig`. `AppContainer` los recibe al construirse.
- **Sin token:** la app compila, pero no encola trabajos. La Bandeja muestra "Interpretación no
  configurada". El CI compila así.
- **Valor del token:** el usuario copia a `local.properties` el valor de `APP_TOKEN_PRODUCCION`
  de su `.env`, siempre en su terminal y nunca por el chat.

## R11. Cuentas y categorías

- **Tablas:** `account(id, name, position)` y `category(id, name, position)`, con índice único
  sobre `lower(name)`.
- **Lista inicial:** se inserta en la migración `2.sqm` (FR-022).
- **Renombrar o quitar** no toca las operaciones guardadas, que guardan el nombre como texto. Al
  mostrar una operación por revisar, se marca el campo si su nombre ya no está en la lista
  (FR-023).

## R12. Navegación sin librería

- **Decisión:** el estado de la pestaña y de la tarjeta abierta vive en el ViewModel, y Ajustes
  es una pantalla superpuesta. El intent de "Editar" lleva el id de la operación y el ViewModel
  abre su tarjeta.
- **Descartado:** Navigation Compose, una dependencia más para cuatro pantallas.

## R13. Red: cualquier conexión

- **Decisión:** se interpreta con Wi-Fi o con datos móviles (`NetworkType.CONNECTED`). Cada
  petición pesa unos 3 KB.

## R14. Notas anteriores y recuperación (checklist de confiabilidad)

- **Notas anteriores:** la migración `2.sqm` agrega `capture.legacy` (0/1) y marca con 1 todas
  las notas existentes. Las que se guardan sin token configurado también llevan `legacy = 1`.
  Ninguna entra sola a la cola; el botón "Interpretar" crea su trabajo (FR-026).
- **Recuperación:** al arrancar el runner o abrir la app, los trabajos en `RUNNING` vuelven a
  `QUEUED` con `costly_attempts + 1` (FR-027).
- **Sin doble envío:** el `Mutex` del runner y el cambio atómico `QUEUED → RUNNING` en la base
  (`UPDATE … WHERE state = 'QUEUED'`) evitan enviar una nota dos veces (FR-027).
- **Volver a interpretar:** la interpretación anterior se borra solo en la misma transacción que
  guarda la nueva (FR-017).

