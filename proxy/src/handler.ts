// Lógica del único endpoint POST /v1/interpretar (contracts/api-interpretar.md).
// El orden de procesamiento es normativo; cada paso está marcado abajo.
import { isAuthorized } from "./auth.js";
import { readConfig, isLocalEnv, type Config, type Env, type Limits } from "./config.js";
import { PeticionSchema } from "./contract/request.js";
import { ServiceError, errorResponse } from "./errors.js";
import { interpretar, DEFAULT_TIMINGS, type Timings } from "./interpret.js";
import { errorClass, logRequest, type LogEntry } from "./log.js";
import type { Reserva } from "./limiter.js";
import { AnthropicProvider } from "./providers/anthropic.js";
import { OpenAIProvider } from "./providers/openai.js";
import type { InterpretationProvider } from "./providers/provider.js";

export const MAX_BODY_BYTES = 16 * 1024;
export const LIMITER_TIMEOUT_MS = 1_000;
const RUTA = "/v1/interpretar";

/** Dependencias reemplazables en las pruebas. */
export interface Deps {
  crearProveedor(config: Config): InterpretationProvider;
  reservar(env: Env, limits: Limits): Promise<Reserva>;
  timings: Timings;
}

export const defaultDeps: Deps = {
  crearProveedor(config) {
    return config.provider === "anthropic"
      ? new AnthropicProvider(config.apiKey, config.model)
      : new OpenAIProvider(config.apiKey, config.model);
  },
  reservar(env, limits) {
    return env.USAGE_LIMITER.getByName("global").reservar(limits);
  },
  timings: DEFAULT_TIMINGS,
};

function conPlazo<T>(p: Promise<T>, ms: number): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const t = setTimeout(() => reject(new Error("tiempo agotado")), ms);
    p.then(
      (v) => {
        clearTimeout(t);
        resolve(v);
      },
      (e) => {
        clearTimeout(t);
        reject(e);
      },
    );
  });
}

/** Lee el cuerpo sin pasar de `max` bytes; `null` si es más grande. */
async function leerCuerpo(request: Request, max: number): Promise<string | null> {
  const declarado = request.headers.get("content-length");
  if (declarado !== null && Number(declarado) > max) return null;
  if (!request.body) return "";
  const reader = request.body.getReader();
  const partes: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > max) {
      await reader.cancel();
      return null;
    }
    partes.push(value);
  }
  const todo = new Uint8Array(total);
  let off = 0;
  for (const p of partes) {
    todo.set(p, off);
    off += p.byteLength;
  }
  return new TextDecoder("utf-8", { fatal: true, ignoreBOM: false }).decode(todo);
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

export async function handle(request: Request, env: Env, deps: Deps = defaultDeps): Promise<Response> {
  const inicio = Date.now();
  const log: LogEntry = { ts: new Date(inicio).toISOString(), duracion_ms: 0, resultado: "ok" };
  let response: Response;
  try {
    response = await procesar(request, env, deps, inicio, log);
  } catch (e) {
    if (e instanceof ServiceError) {
      log.resultado = e.codigo;
      if (e.options.claseError) log.clase_error = e.options.claseError;
      if (e.options.tokensEntrada !== undefined) log.tokens_entrada = e.options.tokensEntrada;
      if (e.options.tokensSalida !== undefined) log.tokens_salida = e.options.tokensSalida;
      response = errorResponse(e);
    } else {
      // Error no previsto: mensaje fijo y solo la clase en el registro (research R7).
      log.resultado = "error_interno";
      log.clase_error = errorClass(e);
      response = errorResponse(new ServiceError("error_interno"));
    }
  }
  log.duracion_ms = Date.now() - inicio;
  logRequest(log);
  return response;
}

async function procesar(request: Request, env: Env, deps: Deps, inicio: number, log: LogEntry): Promise<Response> {
  const url = new URL(request.url);

  // Paso 0. Transporte: solo HTTPS salvo en la copia local; nunca CORS.
  if (url.protocol !== "https:" && !isLocalEnv(env)) throw new ServiceError("peticion_invalida");
  if (url.pathname !== RUTA) throw new ServiceError("peticion_invalida", { status: 404 });
  if (request.method !== "POST") throw new ServiceError("peticion_invalida", { status: 405 });

  // Paso 1. Autorización, antes de leer el cuerpo.
  if (!(await isAuthorized(request.headers.get("authorization"), env.APP_TOKEN))) {
    throw new ServiceError("no_autorizado");
  }

  // Paso 2. Configuración.
  const config = readConfig(env);
  log.proveedor = config.provider;
  log.modelo = config.model;
  const proveedor = deps.crearProveedor(config);

  // Paso 3. Validación de la petición (no reserva cupo).
  const texto = await leerCuerpo(request, MAX_BODY_BYTES).catch(() => null);
  if (texto === null) throw new ServiceError("peticion_invalida");
  log.bytes_entrada = new TextEncoder().encode(texto).byteLength;
  let cuerpo: unknown;
  try {
    cuerpo = JSON.parse(texto);
  } catch {
    throw new ServiceError("peticion_invalida");
  }
  const parsed = PeticionSchema.safeParse(cuerpo);
  if (!parsed.success) throw new ServiceError("peticion_invalida");

  // Paso 4. Reserva de cupo, con 1 s como máximo; si el contador falla, no se llama al proveedor.
  if (config.limitsEnabled) {
    let reserva: Reserva;
    try {
      reserva = await conPlazo(deps.reservar(env, config.limits), LIMITER_TIMEOUT_MS);
    } catch (e) {
      throw new ServiceError("proveedor_no_disponible", { claseError: `limiter:${errorClass(e)}` });
    }
    if (!reserva.ok) throw new ServiceError("limite_alcanzado", { retryAfterS: reserva.retryAfterS });
  }

  // Paso 5. Proveedor, validación y, si hace falta, un reintento (plazo total desde `inicio`).
  const r = await interpretar(proveedor, parsed.data, { timings: deps.timings, startedAt: inicio });

  // Paso 6. Respuesta.
  log.operaciones = r.interpretacion.operaciones.length;
  log.tokens_entrada = r.tokensEntrada;
  log.tokens_salida = r.tokensSalida;
  return json({
    interpretacion: r.interpretacion,
    meta: {
      proveedor: config.provider,
      modelo: config.model,
      version_contrato: 1,
      tokens_entrada: r.tokensEntrada,
      tokens_salida: r.tokensSalida,
    },
  });
}
