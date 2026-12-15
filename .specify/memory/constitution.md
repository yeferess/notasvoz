<!--
Sync Impact Report
- Cambio de versión: (plantilla sin ratificar) → 1.0.0
- Principios definidos (antes eran marcadores de la plantilla):
  - [PRINCIPLE_1_NAME] → I. Ninguna nota se pierde
  - [PRINCIPLE_2_NAME] → II. Practicidad en la captura
  - [PRINCIPLE_3_NAME] → III. Privacidad
  - [PRINCIPLE_4_NAME] → IV. Dinero exacto
  - [PRINCIPLE_5_NAME] → V. IA con contrato
  - Agregados: VI. Arquitectura compartida, VII. Pruebas obligatorias, VIII. Simplicidad
- Secciones agregadas: "Restricciones técnicas", "Flujo de desarrollo y puertas de calidad"
- Secciones eliminadas: ninguna
- Pendientes: el umbral numérico de aciertos de los evals de IA (Principio VII) se fija en el plan
  de la primera feature que use el LLM; no queda ningún marcador sin resolver en este documento.
-->

# Constitución de NotasVoz

NotasVoz es una app Android + iOS (Kotlin Multiplatform + Compose Multiplatform) para registrar
por voz o por teclado gastos, ingresos, transferencias y recordatorios. Los principios siguientes
son no negociables.

## Core Principles

### I. Ninguna nota se pierde

- Toda captura (audio + transcripción, o texto) DEBE persistirse en la base de datos local ANTES
  de cualquier procesamiento con IA.
- La captura persistida DEBE sobrevivir al cierre de la app (incluido el cierre forzado por el
  sistema), a la falta de red y a cualquier error o respuesta inválida de la IA.
- Un fallo de la IA nunca borra ni descarta una captura: la deja pendiente de procesar o en la
  bandeja "por revisar".

**Razón**: la nota cruda es el dato primario del usuario; todo lo demás se puede reconstruir desde
ella, pero ella no se puede reconstruir desde nada.

### II. Practicidad en la captura

- Registrar una nota DEBE tomar menos de 3 segundos desde el atajo de captura.
- Ninguna feature PUEDE agregar pasos obligatorios al flujo de captura.
- Las confirmaciones son opcionales: se guarda primero y se revisa después.

**Razón**: si capturar cuesta esfuerzo, el usuario deja de registrar y la app pierde su propósito.

### III. Privacidad

- Los datos del usuario DEBEN vivir solo en el teléfono.
- La única pieza en la nube es un proxy sin estado hacia el LLM, que NO DEBE guardar datos del
  usuario.
- La API key del LLM NUNCA DEBE incluirse en el binario ni en la configuración de la app.
- Sin telemetría, analítica ni reportes de errores enviados a terceros.

**Razón**: se registran finanzas personales; la confianza del usuario depende de que nada salga del
dispositivo salvo lo estrictamente necesario para interpretar una nota.

### IV. Dinero exacto

- Los montos DEBEN representarse como `Long` en la unidad mínima de una única moneda, configurada
  al inicio.
- NUNCA se usa `Double` ni `Float` para dinero, ni en almacenamiento, ni en cálculos, ni en el
  contrato con la IA.
- Los saldos DEBEN calcularse a partir de los movimientos; no se almacenan.

**Razón**: la aritmética de punto flotante introduce errores de redondeo, y los saldos almacenados
se desincronizan de su historial.

### V. IA con contrato

- El LLM DEBE devolver JSON que se valida contra un esquema definido.
- Nada se registra como movimiento o recordatorio sin pasar esa validación.
- Si la confianza es < 0,85 o faltan campos requeridos, la nota va a la bandeja "por revisar".

**Razón**: la salida del LLM es probabilística; el esquema y el umbral convierten esa
incertidumbre en un comportamiento determinista y verificable.

### VI. Arquitectura compartida

- La lógica, los datos y la UI DEBEN ir en el módulo `shared` (`commonMain`).
- El código nativo se usa solo para integraciones del sistema (voz, calendario, alarmas, accesos
  rápidos), siempre detrás de interfaces `expect`/`actual`.
- Android se entrega primero; iOS se construye sobre el mismo núcleo, sin bifurcar la lógica.

**Razón**: un único núcleo evita divergencias entre plataformas y concentra las pruebas donde está
el valor.

### VII. Pruebas obligatorias

- Cada criterio de aceptación determinista DEBE tener una prueba en `commonTest`.
- El comportamiento de la IA DEBE medirse con evals (frases reales + JSON esperado) contra un
  umbral mínimo de aciertos declarado en el plan de la feature.
- Las integraciones nativas DEBEN tener una lista de verificación ejecutada en un dispositivo real.
- Una feature no está terminada sin estos tres elementos, según le apliquen.

**Razón**: la app maneja dinero y depende de un componente no determinista; sin pruebas no hay
forma de saber si un cambio rompe algo.

### VIII. Simplicidad

- No se agregan dependencias ni abstracciones sin justificarlas explícitamente en el plan.
- Ante dos soluciones válidas, se elige la más simple.

**Razón**: cada dependencia y cada capa de indirección es costo de mantenimiento en dos
plataformas.

## Restricciones técnicas

- Stack: Kotlin Multiplatform + Compose Multiplatform; destinos Android e iOS.
- Persistencia: base de datos local en el dispositivo; es la fuente de verdad (Principios I y III).
- Nube: únicamente el proxy sin estado hacia el LLM (Principio III).
- Moneda: una sola por instalación, elegida en la configuración inicial (Principio IV).
- Idioma: specs, planes y documentación en español; identificadores de código en inglés; textos de
  la interfaz en español.

## Flujo de desarrollo y puertas de calidad

- Cada feature sigue el flujo Spec Kit: especificación → plan → tareas → implementación.
- El plan DEBE incluir un chequeo de cumplimiento de esta constitución y justificar toda
  dependencia o abstracción nueva (Principio VIII).
- Una feature solo se da por terminada cuando: las pruebas de `commonTest` pasan, los evals de IA
  alcanzan el umbral declarado (si aplica) y la lista de verificación en dispositivo real está
  completada (si aplica).
- Toda revisión de código verifica: persistencia antes de IA (I), ausencia de pasos obligatorios
  nuevos en la captura (II), ausencia de secretos y telemetría (III) y ausencia de `Double`/`Float`
  para dinero (IV).

## Governance

- Esta constitución prevalece sobre cualquier otra práctica o guía del proyecto.
- Toda enmienda requiere una nueva versión y un registro del cambio (qué cambió y por qué).
- Versionado semántico:
  - MAJOR: eliminación o redefinición incompatible de un principio o regla de gobernanza.
  - MINOR: principio o sección nuevos, o ampliación material de una regla.
  - PATCH: aclaraciones, redacción o correcciones sin cambio semántico.
- Las violaciones solo se aceptan si se justifican en la sección de complejidad del plan y se
  aprueban explícitamente; si no, la feature no avanza.

**Version**: 1.0.0 | **Ratified**: 2026-12-14 | **Last Amended**: 2026-12-14
