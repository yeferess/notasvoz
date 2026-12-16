// Proveedor simulado con respuestas programables. Nunca llama a la red.
import {
  ProviderUnavailableError,
  type InterpretationProvider,
  type ProviderRequest,
  type ProviderResult,
} from "../../src/providers/provider.js";

export type FakeStep =
  | { tipo: "ok"; salida: unknown; tokensEntrada?: number; tokensSalida?: number }
  | { tipo: "lento"; ms: number; salida?: unknown }
  | { tipo: "caido"; status?: number }
  | { tipo: "sin_saldo" }
  /** Lanza un error cuyo mensaje repite el contenido de la nota (para la prueba de registros). */
  | { tipo: "error_con_contenido" };

export class FakeProvider implements InterpretationProvider {
  readonly llamadas: ProviderRequest[] = [];
  private paso = 0;

  constructor(
    private readonly pasos: FakeStep[],
    readonly nombre = "anthropic",
    readonly modelo = "modelo-simulado",
  ) {}

  get vecesLlamado(): number {
    return this.llamadas.length;
  }

  async interpretar(req: ProviderRequest): Promise<ProviderResult> {
    this.llamadas.push(req);
    const step = this.pasos[Math.min(this.paso, this.pasos.length - 1)];
    this.paso++;
    if (!step) throw new Error("FakeProvider sin pasos programados");
    switch (step.tipo) {
      case "ok":
        return {
          salida: structuredClone(step.salida),
          tokensEntrada: step.tokensEntrada ?? 100,
          tokensSalida: step.tokensSalida ?? 20,
        };
      case "lento":
        await esperar(step.ms, req.signal);
        return { salida: structuredClone(step.salida), tokensEntrada: 100, tokensSalida: 20 };
      case "caido":
        throw new ProviderUnavailableError("InternalServerError", step.status ?? 500);
      case "sin_saldo":
        throw new ProviderUnavailableError("PaymentRequiredError", 402);
      case "error_con_contenido":
        throw new Error(`fallo procesando: ${req.peticion.transcripcion} ${req.peticion.cuentas.join(",")}`);
    }
  }
}

function esperar(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal.aborted) return reject(new ProviderUnavailableError("AbortError"));
    const t = setTimeout(resolve, ms);
    signal.addEventListener(
      "abort",
      () => {
        clearTimeout(t);
        reject(new ProviderUnavailableError("AbortError"));
      },
      { once: true },
    );
  });
}

/** Una operación de gasto válida para la petición base de las pruebas. */
export function gastoValido(over: Record<string, unknown> = {}) {
  return {
    tipo: "gasto",
    monto: 120000,
    cuenta: "Nequi",
    cuenta_destino: null,
    categoria: "Universidad",
    categoria_nueva: false,
    descripcion: "Maletín para la universidad",
    fecha: "2026-12-09",
    hora: null,
    recurrencia: null,
    confianza: 0.95,
    faltantes: [],
    ...over,
  };
}

export function interpretacion(...operaciones: unknown[]) {
  return { operaciones, incompleta: false };
}

/** Petición base válida. */
export function peticionBase(over: Record<string, unknown> = {}) {
  return {
    transcripcion: "gasté 120 mil en un maletín para la universidad con nequi",
    ahora: "2026-12-09T10:00:00-05:00",
    zona_horaria: "America/Bogota",
    cuentas: ["Nequi", "Efectivo", "Bancolombia"],
    categorias: ["Universidad", "Comida", "Transporte", "Servicios"],
    ...over,
  };
}
