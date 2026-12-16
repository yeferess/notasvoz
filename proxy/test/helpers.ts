// Utilidades comunes de las pruebas del handler. Nunca usan claves reales.
import { env as testEnv } from "cloudflare:test";
import type { Env } from "../src/config.js";
import { defaultDeps, type Deps } from "../src/handler.js";
import type { Reserva } from "../src/limiter.js";
import { FakeProvider, gastoValido, interpretacion, peticionBase } from "./fakes/fake-provider.js";

export const TOKEN = "token-de-prueba-0123456789abcdefghijklmnopqrstuv";
export const URL_OK = "https://proxy.example.com/v1/interpretar";

export function envDe(over: Partial<Env> = {}): Env {
  return {
    PROVIDER: "anthropic",
    MODEL: "modelo-simulado",
    LIMIT_PER_MINUTE: "8",
    LIMIT_PER_DAY: "60",
    LIMIT_PER_MONTH: "350",
    ENTORNO: "produccion",
    APP_TOKEN: TOKEN,
    ANTHROPIC_API_KEY: "clave-ficticia-anthropic",
    OPENAI_API_KEY: "clave-ficticia-openai",
    USAGE_LIMITER: (testEnv as unknown as Env).USAGE_LIMITER,
    ...over,
  };
}

export interface Harness {
  deps: Deps;
  proveedor: FakeProvider;
  reservas: number;
}

export function harness(
  proveedor = new FakeProvider([{ tipo: "ok", salida: interpretacion(gastoValido()) }]),
  reservar: () => Promise<Reserva> = async () => ({ ok: true }),
): Harness {
  const h: Harness = {
    proveedor,
    reservas: 0,
    deps: {
      ...defaultDeps,
      crearProveedor: () => proveedor,
      reservar: () => {
        h.reservas++;
        return reservar();
      },
      timings: { totalMs: 1500, firstAttemptMs: 900, minRetryMs: 400 },
    },
  };
  return h;
}

export function peticion(
  body: unknown = peticionBase(),
  opts: { url?: string; method?: string; token?: string | null; headers?: Record<string, string> } = {},
): Request {
  const headers = new Headers({ "content-type": "application/json", ...opts.headers });
  const token = opts.token === undefined ? TOKEN : opts.token;
  if (token !== null) headers.set("authorization", `Bearer ${token}`);
  const method = opts.method ?? "POST";
  return new Request(opts.url ?? URL_OK, {
    method,
    headers,
    body: method === "GET" || method === "HEAD" ? undefined : typeof body === "string" ? body : JSON.stringify(body),
  });
}

export async function errorDe(res: Response): Promise<{ codigo: string; mensaje: string; reintentable: boolean; retry_after_s?: number }> {
  const body = (await res.json()) as { error: { codigo: string; mensaje: string; reintentable: boolean; retry_after_s?: number } };
  return body.error;
}
