# Verificación del despliegue — feature 2a

**Servicio:** `https://notasvoz-proxy.notasflash.workers.dev/v1/interpretar`
**Fecha:** 2026-12-15
**Versión desplegada:** Anthropic `claude-haiku-5-5`, `ENTORNO=produccion`, límites 8/60/350
**Lista:** [quickstart.md §4](quickstart.md)

Las frases usadas son las sintéticas de `proxy/evals/casos.json`; ningún token ni clave se
imprimió durante la verificación (se leyeron del `.env` por tubería).

| Punto | Resultado | Detalle |
|---|---|---|
| Nota válida con el token | ✅ | 20 de 20 respondieron 200 con `meta` = anthropic / claude-haiku-5-5 / v1 |
| Sin token / token mal formado / token incorrecto | ✅ | 401 `no_autorizado`, mensaje fijo |
| Token local contra producción | ✅ | 401: los dos tokens son distintos |
| Rotación del token (D3) | ✅ | El token anterior, filtrado en el chat, responde 401 al instante tras `secret put` |
| Transcripción vacía | ✅ | 400 `peticion_invalida`, no descuenta cupo |
| Límite por minuto | ✅ | 9 notas a la vez → 8 con 200 y 1 con 429 `limite_alcanzado`, `Retry-After: 59` |
| Secretos | ✅ | `wrangler secret list`: solo `APP_TOKEN` y `ANTHROPIC_API_KEY` |
| Repositorio (US4-4) | ✅ | Ni los dos tokens ni las dos claves aparecen en `git log -p --all` ni en los archivos versionados |
| HTTP y navegadores | ✅ | `http://` → 400; `OPTIONS` → 405; ninguna respuesta trae `Access-Control-*` |
| Ruta y método | ✅ | Otra ruta → 404; `GET` → 405 |
| Entorno | ✅ | `wrangler.jsonc` y la salida de `deploy`: `ENTORNO=produccion`, sin secretos en `vars` |
| Registros del código (SC-007) | ✅ | 22 líneas de `log.ts`; solo los campos permitidos (`ts`, `duracion_ms`, `resultado`, `proveedor`, `modelo`, `operaciones`, `bytes_entrada`, `tokens_entrada`, `tokens_salida`). Sin frases, cuentas, categorías, token ni `Bearer` |
| Registros de la plataforma | ✅ | Panel → Logs: *Include Invocation logs* desactivado y `invocation_logs: false`; solo se guardan las líneas de `log.ts`. Ver nota 1 |
| Tiempo de respuesta (SC-004) | ✅ | 19 de 20 en menos de 5 s (95 %); p95 3,5 s; máximo 6,0 s (< 15 s) |
| Aciertos en producción | ✅ | 20 de 20 frases correctas, 0 autoguardados incorrectos |
| Términos de los proveedores (FR-016) | ⏳ | T055: falta la fecha de revisión |

## Notas

1. **`wrangler tail` (flujo en vivo) muestra metadatos de la petición** que pone Cloudflare:
   el encabezado `Authorization` sale como `REDACTED`, pero aparecen `cf-connecting-ip`,
   `x-real-ip` y la ubicación aproximada (`request.cf`). Ese flujo no se guarda: solo lo ve el
   dueño de la cuenta mientras está conectado. El panel (**Workers & Pages → notasvoz-proxy →
   Logs**) confirma que los registros guardados tienen *Include Invocation logs* desactivado,
   así que no se guardan la petición, sus encabezados ni la IP (revisado por el dueño,
   2026-12-15).
2. Cupo consumido por la verificación: 20 notas del día (de 60) y del mes (de 350). Las
   peticiones rechazadas (401, 400, 429) no descuentan.
