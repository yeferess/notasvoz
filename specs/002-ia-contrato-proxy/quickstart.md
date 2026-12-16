# Quickstart: validar la feature 2a

Esta guía cubre cómo correr las pruebas, los evals y el despliegue, y la lista de verificación que
cierra la feature. La forma de la API está en [contracts/api-interpretar.md](contracts/api-interpretar.md),
los evals en [contracts/evals.md](contracts/evals.md) y los datos en [data-model.md](data-model.md).

## Requisitos previos (los hace el dueño)

- Node.js 22.19 o superior; Wrangler 4.173 no arranca con Node 20 (instalado: v26.15.0).
- Cuenta de Cloudflare. Después, `npx wrangler login` desde `proxy/`.
- API key de pago de Anthropic y de OpenAI en el `.env` de la raíz, que git ignora (ya están). **No**
  se pegan en el chat ni en el repo. Al `.env` hay que agregarle `APP_TOKEN` (al menos 32 bytes
  aleatorios) y `ENTORNO=local`. Si ya tiene `LIMITS_ENABLED=false`, esa línea se reemplaza por
  `ENTORNO=local`.
- Revisar los resultados esperados de `proxy/evals/casos.json` (52 frases sintéticas) antes de la
  primera ronda.

## 1. Pruebas automáticas (sin red ni claves)

```
cd proxy
npm ci
npm run typecheck
npm test
```

Todas las pruebas deben pasar. El CI corre lo mismo en el job "Proxy".

| Requisito | Prueba (en `proxy/test/`) |
|---|---|
| FR-001, petición válida e inválida, tope de 2.000 caracteres | `contract.test.ts` |
| FR-002 a FR-008, esquema, requeridos por tipo, cuentas fuera de la lista, `faltantes` coherentes, 1 a 5 operaciones, `incompleta` | `contract.test.ts`, `business-rules.test.ts` |
| FR-003, RRULE válida e inválida | `rrule.test.ts` |
| FR-011, un solo reintento y luego `interpretacion_invalida`; nunca se entrega algo inválido (SC-003) | `interpret.test.ts` |
| FR-012, plazo de 15 s; proveedor lento, caído o sin saldo → 503 sin respaldo | `interpret.test.ts` |
| FR-013, códigos HTTP y cuerpos de error | `handler.test.ts` |
| FR-017, token ausente, mal formado, incorrecto y anterior a una rotación; comparación antes de todo; HTTP y `OPTIONS` rechazados, sin encabezados CORS (SC-008) | `auth.test.ts`, `handler.test.ts` |
| FR-018, límites de 8/60/350, reinicio de ventanas, qué descuenta y qué no, `retry_after_s`, tope cambiado a mitad de ventana, contador caído → 503 sin llamar al proveedor, límites encendidos salvo con `ENTORNO=local` (SC-008) | `limiter.test.ts`, `handler.test.ts` |
| FR-014, ningún registro con contenido ni IP; error no previsto → 500 `error_interno` con mensaje fijo (SC-007) | `logging.test.ts`, `handler.test.ts` |
| FR-009 y FR-010, el mismo formato con ambos adaptadores (proveedor simulado) | `handler.test.ts` |
| FR-020 y FR-022, emparejamiento y puntaje de evals | `evals/score.test.ts` |

## 2. Evals (proveedores reales, copia local)

```
cd proxy
# npm run dev revisa el .env de la raíz sin mostrar valores (scripts/check-env.mjs)
# y arranca wrangler dev --env-file ../.env solo en 127.0.0.1 (research.md R14)
npm run dev -- --var PROVIDER:anthropic --var MODEL:claude-haiku-5-5
# en otra terminal:
npm run eval -- --ejecuciones 3
```

Después, lo mismo con `npm run dev -- --var PROVIDER:openai --var MODEL:gpt-5.6-luna` (modelo verificado en research R3).

> **Windows:** al cerrar `npm run dev` puede quedar vivo un proceso `workerd` escuchando en el puerto 8787, y la siguiente copia local responde con la configuración vieja. Antes de cambiar de proveedor, comprueba que no quede ninguno (`Get-Process workerd`) y ciérralo.

**Resultado esperado:** un informe por proveedor en `proxy/evals/data/informes/`. El proveedor
elegido debe salir **APROBADO**, es decir, ≥ 90 % de aciertos y ≤ 2 % de autoguardados
incorrectos. El resumen numérico, sin frases, se anota en [research.md](research.md).

**Costo aproximado:** unos US$0,20 por ronda con Haiku.

## 3. Despliegue

```
cd proxy
npx wrangler secret put APP_TOKEN          # al menos 32 bytes aleatorios; distinto del local
npx wrangler secret put ANTHROPIC_API_KEY  # solo la clave del proveedor activo
npx wrangler deploy
```

**Cambiar de proveedor** (SC-006, menos de 10 minutos):
1. Editar `PROVIDER` y `MODEL` en `wrangler.jsonc`.
2. `wrangler secret put` con la clave del nuevo proveedor.
3. `wrangler secret delete` con la del anterior.
4. `npx wrangler deploy`.

## 4. Lista de verificación del despliegue

Se ejecuta contra el servicio publicado. Los resultados se anotan en `verificacion-despliegue.md`.

- [ ] **Una nota válida con el token** → 200 con una interpretación que cumple el contrato.
- [ ] **Sin token, o con un token incorrecto** → 401.
- [ ] **Una petición con la transcripción vacía** → 400.
- [ ] **Límite por minuto:** 9 notas en menos de un minuto → la novena responde 429 con
  `Retry-After`. Gasta 8 notas del cupo diario.
- [ ] **Registros (SC-007):** en los registros de Workers de esas llamadas no aparece la
  transcripción, ni los nombres de las cuentas o categorías, ni la respuesta.
- [ ] **Secretos:** `wrangler secret list` muestra solo `APP_TOKEN` y la clave del proveedor
  activo.
- [ ] **Repositorio (US4-4):** `git log -p --all` y una búsqueda en todas las ramas no encuentran
  los prefijos de las claves (`sk-ant-`, `sk-`) ni el valor del token (`.env` y
  `proxy/evals/data/` están ignorados).
- [ ] **HTTP y navegadores:** una llamada por `http://` y una `OPTIONS` se rechazan, y ninguna
  respuesta trae encabezados `Access-Control-*`.
- [ ] **Registros de la plataforma:** en los registros de Workers no aparecen el encabezado
  `Authorization`, la IP ni contenido, ni siquiera en los registros automáticos de cada petición.
- [ ] **Entorno:** `wrangler.jsonc` dice `ENTORNO=produccion` y no hay secretos en sus `vars`.
- [ ] **Términos de los proveedores (FR-016):** la clave es de la API de pago y los términos
  vigentes dicen que no se entrena con los datos enviados. La fecha de la revisión se anota en
  [research.md R10](research.md).
- [ ] **Tiempo de respuesta (SC-004):** 20 notas reales al servicio publicado; el 95 % responde en
  menos de 5 s y ninguna pasa de 15 s.

## 5. Si se filtra un secreto

**Clave de un proveedor:**
1. Revocarla en la consola del proveedor.
2. Crear una nueva y subirla con `npx wrangler secret put <NOMBRE>_API_KEY`. Si era la clave
   local, actualizar el `.env`.
3. Revisar el consumo reciente en la consola del proveedor.
4. Si la clave llegó a git, rotarla es lo que la protege: reescribir el historial no basta, porque
   el repositorio es público.

**Token de la app:**
1. Generar uno nuevo y subirlo con `npx wrangler secret put APP_TOKEN`. El anterior deja de servir
   de inmediato.
2. Recompilar la app con el token nuevo (feature 2b).
3. Si el token viajó alguna vez por HTTP sin cifrar, se trata igual que una filtración.
