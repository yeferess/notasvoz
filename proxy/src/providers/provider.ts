// Interfaz común de los proveedores de IA (FR-009, FR-010).
import type { Peticion } from "../contract/request.js";

export interface ProviderRequest {
  peticion: Peticion;
  /** Instrucciones del sistema, iguales para todos los proveedores (prompt.ts). */
  instrucciones: string;
  /** Mensaje con los datos de la nota. */
  mensaje: string;
  signal: AbortSignal;
}

export interface ProviderResult {
  /** JSON devuelto por el proveedor, sin validar. `undefined` si no devolvió JSON legible. */
  salida: unknown;
  tokensEntrada: number;
  tokensSalida: number;
}

export interface InterpretationProvider {
  readonly nombre: string;
  readonly modelo: string;
  interpretar(req: ProviderRequest): Promise<ProviderResult>;
}

/**
 * El proveedor no está disponible: tiempo agotado, red, 5xx, 429, falta de saldo u otro error
 * de su API. Nunca se reintenta con otro proveedor (FR-012). `causa` es solo la clase del error
 * original, para el registro; su mensaje no se guarda porque puede repetir el contenido.
 */
export class ProviderUnavailableError extends Error {
  constructor(
    readonly causa: string,
    readonly status?: number,
  ) {
    super("proveedor no disponible");
    this.name = "ProviderUnavailableError";
  }
}
