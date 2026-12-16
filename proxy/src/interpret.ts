// Interpretación con validación doble y un único reintento (FR-011, FR-012; research R5).
import { InterpretacionSchema, type Interpretacion } from "./contract/interpretation.js";
import { applyBusinessRules } from "./contract/business-rules.js";
import type { Peticion } from "./contract/request.js";
import { ServiceError } from "./errors.js";
import { INSTRUCCIONES, mensajeReintento, mensajeUsuario } from "./prompt.js";
import { ProviderUnavailableError, type InterpretationProvider } from "./providers/provider.js";

export interface Timings {
  totalMs: number;
  firstAttemptMs: number;
  minRetryMs: number;
}

export const DEFAULT_TIMINGS: Timings = { totalMs: 15_000, firstAttemptMs: 9_000, minRetryMs: 4_000 };

export interface InterpretOptions {
  timings?: Timings;
  /** Momento en que empezó la petición (ms); el plazo total cuenta desde aquí. */
  startedAt?: number;
}

export interface InterpretResult {
  interpretacion: Interpretacion;
  tokensEntrada: number;
  tokensSalida: number;
}

type Validacion = { ok: true; interpretacion: Interpretacion } | { ok: false; errores: string[] };

function validar(salida: unknown, pet: Peticion): Validacion {
  const parsed = InterpretacionSchema.safeParse(salida);
  if (!parsed.success) {
    // Solo la ruta y el tipo de problema: nunca los valores recibidos.
    const errores = parsed.error.issues
      .slice(0, 10)
      .map((i) => `${i.path.join(".") || "(raíz)"}: ${i.code}`);
    return { ok: false, errores: errores.length > 0 ? errores : ["la respuesta no cumple el esquema"] };
  }
  const reglas = applyBusinessRules(parsed.data, pet);
  if (reglas.errores.length > 0) return { ok: false, errores: reglas.errores };
  return { ok: true, interpretacion: reglas.interpretacion };
}

export async function interpretar(
  provider: InterpretationProvider,
  pet: Peticion,
  options: InterpretOptions = {},
): Promise<InterpretResult> {
  const t = options.timings ?? DEFAULT_TIMINGS;
  const deadline = (options.startedAt ?? Date.now()) + t.totalMs;
  let tokensEntrada = 0;
  let tokensSalida = 0;

  const intento = async (mensaje: string, maxMs: number) => {
    const ms = Math.min(maxMs, deadline - Date.now());
    if (ms <= 0) {
      throw new ServiceError("proveedor_no_disponible", { tokensEntrada, tokensSalida, claseError: "TimeoutError" });
    }
    try {
      const r = await provider.interpretar({
        peticion: pet,
        instrucciones: INSTRUCCIONES,
        mensaje,
        signal: AbortSignal.timeout(ms),
      });
      tokensEntrada += r.tokensEntrada;
      tokensSalida += r.tokensSalida;
      return r.salida;
    } catch (e) {
      if (e instanceof ProviderUnavailableError) {
        throw new ServiceError("proveedor_no_disponible", { tokensEntrada, tokensSalida, claseError: e.causa });
      }
      throw e;
    }
  };

  const primera = validar(await intento(mensajeUsuario(pet), t.firstAttemptMs), pet);
  if (primera.ok) return { interpretacion: primera.interpretacion, tokensEntrada, tokensSalida };

  if (deadline - Date.now() < t.minRetryMs) {
    throw new ServiceError("interpretacion_invalida", { tokensEntrada, tokensSalida });
  }
  const segunda = validar(await intento(mensajeReintento(pet, primera.errores), Number.POSITIVE_INFINITY), pet);
  if (segunda.ok) return { interpretacion: segunda.interpretacion, tokensEntrada, tokensSalida };
  throw new ServiceError("interpretacion_invalida", { tokensEntrada, tokensSalida });
}
