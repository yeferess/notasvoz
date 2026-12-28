# Plan consolidado — NotasVoz (v1)

> Documento de traspaso: resume TODAS las decisiones de diseño tomadas en la planificación
> (2026-12-06 a 2026-12-14). Es el insumo técnico para `/speckit-plan`.
> Si algo aquí contradice `.specify/memory/constitution.md`, manda la constitución.
> Las specs (`/speckit-specify`) describen el QUÉ y el PORQUÉ; la tecnología vive aquí.
>
> **Actualización 2026-12-15:** para la feature 1 mandan `specs/001-captura-notas/plan.md` y
> `research.md`. Allí se decidió: audio WAV en vez de Opus, sin Koin ni WorkManager por ahora,
> mínimo Android 13 (minSdk 33) y la tabla se llama `capture` (identificadores en inglés).

## 1. Qué es

App Android + iOS para registrar por voz o teclado: gastos, ingresos, transferencias y
recordatorios. Una nota se dicta en menos de 3 segundos desde el atajo, se guarda al instante
y la IA la convierte en un registro estructurado en segundo plano.

Principios de diseño:

- **Practicidad primero:** grabar y soltar el teléfono debe bastar. Nada exige confirmar en el momento.
- **Nunca perder una nota:** el audio y la transcripción se guardan antes de cualquier procesamiento.
- **Datos del usuario solo en el teléfono:** la nube solo interpreta texto y no guarda nada.
- **Lista para publicarse:** la API key nunca vive dentro de la app.

## 2. Decisiones tomadas

| Tema | Decisión |
| --- | --- |
| Plataformas | Android + iOS (Android primero) |
| Framework | Kotlin Multiplatform + Compose Multiplatform; piezas de acceso rápido nativas (Kotlin / Swift) |
| Módulos | `:shared` (lógica, datos, UI común) y `:androidApp`; `iosApp/` (Xcode) para iOS |
| Almacenamiento | Solo en el teléfono (SQLite vía SQLDelight) |
| Interpretación de voz | Híbrido: transcripción del sistema en el dispositivo + LLM en la nube vía proxy; sin red queda pendiente |
| Proveedor de LLM | Intercambiable en el proxy por configuración. **Elegido con evals (feature 2a, 2026-12-15): Claude Haiku 5.5** (`claude-haiku-5-5`, esfuerzo `low`): 98,7 % de aciertos y 0 % de autoguardados incorrectos. OpenAI `gpt-5.6-luna` no aprobó (85,3 % / 11,1 %). Ver `specs/002-ia-contrato-proxy/research.md` |
| Alcance | Uso propio primero, publicación en tiendas después |
| Calendario | Calendario propio + escritura en el calendario del sistema (sincroniza con Google / iCloud) |
| Flujo de captura | Guardar primero, revisar después |
| Autoguardado | Confianza ≥ 0,85 y sin campos faltantes; afecta saldo y presupuesto de inmediato con marca "sin revisar" |
| Categorías | La IA puede proponer categorías nuevas; el usuario las aprueba |
| Presupuesto | Por categoría + global del mes; umbrales fijos de color |
| Cuentas | Saldo inicial, transferencias, ajuste manual |
| Moneda | Una sola, elegida en la configuración inicial; la palabra de moneda dictada se ignora |
| Recordatorios | Fecha, hora (por defecto configurable) y notificación; recurrentes; gastos recurrentes |
| Audio | Se conserva hasta resolver la nota en la bandeja y 30 días después de registrarla |
| Copia de seguridad | Local, comprimida, rotación diaria + semanal, sin audio |

## 3. Acceso rápido

Descartado: doble toque de volumen (ninguna app lo escucha con pantalla bloqueada; un
AccessibilityService con ese fin es rechazado en Google Play).

| Entrada | Android | iOS | Requiere código |
| --- | --- | --- | --- |
| Atajo de hardware del sistema | Doble toque del botón de encendido (Samsung, Motorola, Xiaomi) o Quick Tap en Pixel | Botón de Acción (15 Pro+) o Back Tap | Solo exponer la acción "Grabar nota" |
| Control en pantalla de bloqueo / Ajustes rápidos | Mosaico (TileService) | Control de iOS 18 (ControlWidget + App Intent) | Sí, nativo |
| Notificación persistente | Botón "Grabar" visible en la pantalla de bloqueo | No aplica | Sí, Android |
| Widget de inicio | Botón de micrófono | Widget + App Intent | Sí, nativo |
| Atajo del ícono | App Shortcuts | Quick Actions | Mínimo |

La pantalla de grabación se muestra sobre la pantalla de bloqueo (`showWhenLocked` en Android,
App Intent con audio en iOS). Esa pantalla solo graba: datos financieros y dashboard exigen desbloqueo.

### 3.1 Burbuja flotante (solo Android)

Botón flotante sobre cualquier app (permiso `SYSTEM_ALERT_WINDOW`, concedido a mano por el usuario).
Al tocarlo se abre una mini grabadora encima de la app actual; al soltar, la nota queda guardada.

- Activable desde ajustes (apagada por defecto).
- Pausa desde la notificación.
- Tocar = voz; mantener presionado = nota por teclado.
- Ocultar en apps elegidas por el usuario (juegos, video en pantalla completa).

Riesgo: desde Android 12 una app puede ocultar ventanas flotantes mientras está en pantalla; las
apps bancarias suelen hacerlo. Respaldo: mosaico o atajo del botón de encendido. Validar con un
prototipo. En iOS no existe equivalente (lo más cercano: control del Centro de Control).

## 4. Flujo de captura

Un solo flujo para voz y teclado:

1. Grabar y soltar (desde atajo, burbuja o pantalla bloqueada) o escribir.
2. **Guardado local al instante:** audio + transcripción del sistema (o texto) en la tabla `captura`.
3. ¿Hay red?
   - No → queda "pendiente de procesar" en la bandeja; se reintenta al volver la red.
   - Sí → se interpreta con IA a través del Worker de Cloudflare, que envía la nota al proveedor
     configurado (Anthropic o OpenAI, ver 5.2) → JSON + confianza.
4. ¿Confianza ≥ 0,85 y `faltantes` vacío?
   - Sí → se registra al instante + notificación con **Deshacer** y **Editar**. En la feature 2b
     se guarda la interpretación junto a la nota; el movimiento se crea desde la feature 3.
   - No → bandeja "por revisar"; el usuario completa o corrige.
5. Si la pantalla sigue abierta, aparece la tarjeta de confirmación de inmediato.

La confianza es alta cuando la IA identifica tipo, monto, cuenta y categoría (o fecha, si es
recordatorio) sin ambigüedad. Un gasto autoguardado afecta el saldo de inmediato y lleva la marca
"sin revisar" hasta que el usuario lo confirma o edita.

### 4.1 Audio original

- Cada registro muestra siempre la transcripción junto al resultado.
- Notas en la bandeja: el audio se conserva hasta resolverlas.
- Notas registradas: el audio se conserva 30 días y luego se borra; la transcripción queda siempre.
- Botón "Escuchar original" mientras exista el audio.
- Formato: Opus a 16 kbps (≈16 KB por nota de 8 s; ≈5 MB por 300 notas).

## 5. Arquitectura técnica

KMP comparte interfaz, lógica y datos; solo las integraciones del sistema (acceso rápido, voz,
calendario, alarmas) se escriben en nativo detrás de interfaces `expect/actual`. La única pieza en
la nube es un proxy sin estado.

```text
Android nativo (Kotlin)            iOS nativo (Swift)
  mosaico, widget, notificación,     Control, widget, App Intents,
  shortcuts, burbuja                 botón de Acción
  SpeechRecognizer, grabación        reconocimiento de voz, grabación
  CalendarContract, alarmas          EventKit, notificaciones locales
            \                         /
             expect / actual
                     |
   :shared (commonMain)
     Interfaz (Compose): captura, bandeja, dashboard, presupuestos, cuentas
     Dominio: parser, presupuesto, saldos, recurrencias, recordatorios
     Datos (en el teléfono): SQLDelight + archivos de audio, cola de IA
                     |
                (solo texto)
                     |
   Nube (no guarda datos del usuario)
     Proxy (Cloudflare Worker): guarda las API keys, limita uso
       -> LLM configurable (Claude u OpenAI): texto a JSON estructurado
```

| Capa | Tecnología |
| --- | --- |
| Interfaz | Compose Multiplatform; gráficas con Canvas propio o una librería KMP |
| Estado y asíncrono | Coroutines + Flow, ViewModel multiplataforma |
| Inyección de dependencias | Koin |
| Base de datos | SQLDelight (SQLite), con migraciones versionadas |
| Fechas | kotlinx-datetime, zona horaria America/Bogota por defecto |
| HTTP | Ktor client hacia el proxy |
| Trabajo en segundo plano | WorkManager (Android), BGTaskScheduler (iOS) |
| Voz a texto | Reconocedor en el dispositivo de cada sistema, en español de Latinoamérica: es-CO, es-US, es-MX, es-419 (ver FR-030 de la feature 1) |
| Calendario | CalendarContract (Android), EventKit (iOS) |
| Proxy | Cloudflare Worker con límite de uso; antes de publicar, Play Integrity y App Attest |

### 5.1 Contrato con la IA

El proxy recibe la transcripción, la fecha y hora actual, y las listas de cuentas y categorías
existentes. El LLM configurado responde con salida estructurada (JSON validado contra un esquema):

```json
{
  "tipo": "gasto",
  "monto": 120000,
  "cuenta": "NEQUI",
  "categoria": "Universidad",
  "categoria_nueva": false,
  "descripcion": "Maletín para la universidad",
  "fecha": "2026-12-06",
  "recurrencia": null,
  "confianza": 0.93,
  "faltantes": []
}
```

Tipos: `gasto`, `ingreso`, `transferencia`, `recordatorio`, `nota`. Si `faltantes` no está vacío o
`confianza` < 0,85 → bandeja "por revisar". La nota por teclado usa el mismo contrato.
`monto` siempre en la unidad mínima de la moneda configurada.

Costo estimado (300 notas/mes, ~600 tokens de entrada y ~150 de salida por nota): ≈ US$0,03–0,05/mes
con Claude Haiku 5.5 o GPT-5 nano.

### 5.2 Proveedor intercambiable

- El Worker tiene un adaptador por proveedor (Anthropic, OpenAI) que traduce el mismo prompt y el
  mismo esquema JSON a la API de cada uno. La app nunca sabe qué proveedor se usa.
- Configuración en el Worker: variables `LLM_PROVIDER` (`anthropic` | `openai`) y `LLM_MODEL`;
  secretos `ANTHROPIC_API_KEY` y `OPENAI_API_KEY`.
- Cambiar entre proveedores ya implementados = cambiar variables y desplegar el Worker
  (desde el computador con Wrangler, o desde el panel web de Cloudflare). La app no se reinstala.
- Agregar un proveedor nuevo = escribir su adaptador + correr los evals + desplegar.
- No se usa el plan gratuito de ningún proveedor con datos reales si ese plan permite usar los
  datos para entrenar (principio III).

## 6. Modelo de datos

Siete tablas en SQLite. La nota original y el registro que produce van separados, así una mala
interpretación se corrige sin perder lo que se dijo. Montos como `Long` en la unidad mínima de la
moneda configurada (pesos en COP, centavos en USD).

| Tabla | Campos principales | Para qué |
| --- | --- | --- |
| `captura` | id, origen (voz/teclado), audio_path, transcripcion, estado (pendiente, por_revisar, procesada, descartada), json_ia, confianza, creada_en | Toda entrada cruda; alimenta la bandeja |
| `cuenta` | id, nombre (NEQUI, Efectivo, Banco), saldo_inicial, archivada | Cuentas del usuario |
| `categoria` | id, nombre, tipo (gasto/ingreso), propuesta_por_ia, aprobada | Categorías, incluidas las que propone la IA |
| `movimiento` | id, tipo (gasto, ingreso, transferencia, ajuste), monto, cuenta_id, cuenta_destino_id, categoria_id, descripcion, fecha, revisado, captura_id, moneda_original (nula), tasa (nula) | Dinero que entra, sale o se mueve |
| `presupuesto` | id, categoria_id (nulo = global), monto_mensual, vigente_desde | Topes por categoría y del mes |
| `recordatorio` | id, texto, fecha (puede ser nula), hora, regla_recurrencia, evento_calendario_id, completado, captura_id | Recordatorios; sin fecha = bandeja |
| `recurrencia_gasto` | id, plantilla de movimiento, regla_recurrencia, proximo_en | Gastos que se registran solos |

Los ajustes de saldo son `movimiento` de tipo `ajuste`.

El saldo de una cuenta no se guarda: saldo inicial + ingresos + transferencias entrantes − gastos
− transferencias salientes ± ajustes. Las recurrencias usan RRULE (RFC 5545).

### 6.1 Moneda

- Una sola moneda (ISO 4217), elegida en la configuración inicial. Sin tasas de cambio.
- "11.000 pesos" → 11.000; "11" → 11; "11 dólares" → 11. La palabra de moneda se ignora.
- "11 mil" → 11.000 ("mil" es parte del número).
- Futuro: `moneda_original` y `tasa` (hoy nulas) permitirán convertir a una moneda base sin migrar datos.

### 6.2 Copia de seguridad

- Local, en el almacenamiento privado de la app. Sin Drive ni iCloud.
- Dos versiones que rotan: diaria (se reemplaza cada día) y semanal (se renueva cada 7 días).
- Snapshot consistente de SQLite (`VACUUM INTO`) comprimido en zip (≈2–3 MB por año de uso cada versión).
- Sin audio.
- Restaurar desde ajustes: elegir diaria o semanal y reemplazar la base actual.
- Límite: no protege si se desinstala la app o se pierde el teléfono. Futuro: copia al servidor propio.

## 7. Presupuestos, saldos y dashboard

Reglas de color (umbrales fijos, por categoría y total del mes):

| Color | Consumo del tope |
| --- | --- |
| Verde | < 70 % |
| Amarillo | 70 % a 90 % |
| Rojo | > 90 % y ≤ 100 % |
| Excedido | > 100 % |

Presupuestos mensuales. En vistas de día y semana el color refleja el consumo del mes en curso; la
vista de año resume los 12 meses. Las transferencias no cuentan como gasto ni ingreso en el presupuesto.

Bloques del dashboard:

1. Selector de periodo: día, semana, mes, año, con flechas anterior/siguiente.
2. Saldo total y tarjeta por cuenta, con ingresos y gastos del periodo.
3. Barra del presupuesto global del mes con su color.
4. Categorías con barra de progreso y color, ordenadas por porcentaje consumido.
5. Gráfica de gastos del periodo (barras por día en semana/mes, por mes en año).
6. Últimos movimientos, con la marca "sin revisar" en los autoguardados.

## 8. Recordatorios, calendario y recurrencias

- Con fecha: se guarda en la app y se escribe en el calendario del sistema (sin OAuth ni servidor).
- Sin fecha: queda en la bandeja hasta asignarla.
- La IA convierte "mañana", "el viernes a las 8" en fecha/hora absolutas con la fecha que envía la app.
  Sin hora → hora por defecto configurable.
- Notificación: alarma exacta local (Android) / notificación local (iOS), programadas por la app.
- Recurrentes: regla RRULE + evento recurrente en el calendario.
- Gastos recurrentes: plantilla; cada vencimiento genera el movimiento ("sin revisar") y notifica.
- Editar o borrar en la app actualiza o elimina el evento del calendario (se guarda su id).

## 9. Entorno de desarrollo

- PC Windows, Git Bash, Claude Code, Spec Kit (`specify`, instalado con `uv tool`).
- Android Studio con SDK en `%LOCALAPPDATA%\Android\Sdk`; `ANDROID_HOME` configurado; `adb` en PATH.
- Proyecto generado con kmp.jetbrains.com (Android + iOS, UI compartida, con tests).
- Compilar: `./gradlew assembleDebug`. Instalar en el celular: `./gradlew :androidApp:installDebug`.
- Pruebas en celular real (micrófono, pantalla de bloqueo, mosaico y burbuja no se prueban bien en emulador).
- iOS (fase 6) requiere una Mac.
- Repositorio privado: github.com/yeferess/notasvoz.

## 10. Hoja de ruta por features (una spec por feature)

| # | Feature | Entrega verificable |
| --- | --- | --- |
| 1 | Núcleo y captura (Android) | SQLDelight, grabación + transcripción del sistema, nota por teclado, bandeja, política de audio. Ninguna nota se pierde aunque se cierre la app. |
| 2a | IA: contrato, proxy y evals ✅ | Worker de Cloudflare que cambia de proveedor (Anthropic / OpenAI) por configuración, contrato JSON validado, límite de uso (8/min, 60/día, 350/mes), evals con 56 frases (4 de pago de tarjeta de crédito, agregadas el 2026-12-28) comparando ambos proveedores y umbral de 90 % de aciertos y ≤ 2 % de autoguardados incorrectos. No toca la app. **Publicado** en `https://notasvoz-proxy.notasflash.workers.dev/v1/interpretar` con Claude Haiku 5.5 (redesplegado el 2026-12-28 con la regla de pago de tarjeta: 99,4 % de aciertos); el token va solo en secretos de Cloudflare y en el `.env` local. |
| 2b | IA: integración en la app (✅ verificada en el teléfono el 2026-12-27) | Cola en segundo plano con reintento al volver la red, la interpretación se guarda junto a la nota (la IA solo interpreta; no crea movimientos), "por revisar" si confianza < 0,85 o hay faltantes, tarjeta de confirmación, notificación con Deshacer/Editar. |
| 3 | Finanzas y dashboard (🟡 implementada; verificada en el teléfono el 2026-12-28 salvo la fecha "ayer" pasando la medianoche y la medición de SC-003/SC-005) | Convierte las interpretaciones de 2b en movimientos. Moneda única, cuentas, movimientos, transferencias, ajustes, categorías (propuestas por IA), presupuestos, colores, selector de periodo. |
| 4 | Recordatorios y calendario | Fechas, hora por defecto, alarmas, RRULE, escritura en el calendario, gastos recurrentes. |
| 5 | Acceso rápido Android | Mosaico, notificación persistente, widget, shortcuts, grabación sobre pantalla bloqueada, burbuja flotante (+ prototipo con apps bancarias). |
| 6 | iOS | Piezas nativas en Swift (Control, widget, App Intents, EventKit) sobre el mismo núcleo. |
| 7 | Copia y publicación | Copia local rotativa, Play Integrity y App Attest, límites de uso, política de privacidad, exportar CSV, firma release. |

## 11. Cómo se prueba cada tipo de pieza

- **Lógica determinista** (saldos, colores, "11 mil" → 11000, RRULE, rotación de copias): una prueba en `commonTest` por criterio de aceptación.
- **IA (no determinista):** evals con ~50 frases reales y su JSON esperado, ejecutadas varias veces, con umbral mínimo de aciertos.
- **Integraciones nativas:** pruebas instrumentadas + lista de verificación en dispositivo real.