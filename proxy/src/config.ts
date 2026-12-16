// Lectura y validación de la configuración (research R11, FR-009, FR-015, FR-018).
// Los errores nunca nombran el secreto que falta.
import type { UsageLimiter } from "./limiter.js";
import { ServiceError } from "./errors.js";

export interface Env {
  PROVIDER?: string;
  MODEL?: string;
  LIMIT_PER_MINUTE?: string;
  LIMIT_PER_DAY?: string;
  LIMIT_PER_MONTH?: string;
  ENTORNO?: string;
  APP_TOKEN?: string;
  ANTHROPIC_API_KEY?: string;
  OPENAI_API_KEY?: string;
  USAGE_LIMITER: DurableObjectNamespace<UsageLimiter>;
}

export type ProviderName = "anthropic" | "openai";

export interface Limits {
  perMinute: number;
  perDay: number;
  perMonth: number;
}

export interface Config {
  provider: ProviderName;
  model: string;
  apiKey: string;
  limits: Limits;
  /** Falso solo con ENTORNO=local exactamente (research R11). */
  limitsEnabled: boolean;
  isLocal: boolean;
}

/** ENTORNO=local es la única forma de apagar los límites y de aceptar HTTP. */
export function isLocalEnv(env: Pick<Env, "ENTORNO">): boolean {
  return env.ENTORNO === "local";
}

function positiveInt(value: string | undefined): number | null {
  if (value === undefined || !/^\d+$/.test(value.trim())) return null;
  const n = Number(value.trim());
  return Number.isSafeInteger(n) && n > 0 ? n : null;
}

export function readLimits(env: Env): Limits {
  const perMinute = positiveInt(env.LIMIT_PER_MINUTE);
  const perDay = positiveInt(env.LIMIT_PER_DAY);
  const perMonth = positiveInt(env.LIMIT_PER_MONTH);
  if (perMinute === null || perDay === null || perMonth === null) {
    throw new ServiceError("configuracion_invalida");
  }
  return { perMinute, perDay, perMonth };
}

export function readConfig(env: Env): Config {
  const provider = env.PROVIDER;
  if (provider !== "anthropic" && provider !== "openai") {
    throw new ServiceError("configuracion_invalida");
  }
  const model = env.MODEL?.trim();
  if (!model) throw new ServiceError("configuracion_invalida");
  const apiKey = provider === "anthropic" ? env.ANTHROPIC_API_KEY : env.OPENAI_API_KEY;
  if (!apiKey) throw new ServiceError("configuracion_invalida");
  const isLocal = isLocalEnv(env);
  return { provider, model, apiKey, limits: readLimits(env), limitsEnabled: !isLocal, isLocal };
}
