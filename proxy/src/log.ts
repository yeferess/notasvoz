// Único punto de registro del servicio (research R7, FR-014). Solo acepta campos operativos
// tipados: nunca la transcripción, las listas, la respuesta, mensajes de error, encabezados ni IP.
import type { ErrorCode } from "./errors.js";

export interface LogEntry {
  ts: string;
  duracion_ms: number;
  resultado: "ok" | ErrorCode;
  proveedor?: string;
  modelo?: string;
  operaciones?: number;
  bytes_entrada?: number;
  tokens_entrada?: number;
  tokens_salida?: number;
  /** Solo el nombre de la clase del error, nunca su mensaje. */
  clase_error?: string;
}

const ALLOWED: ReadonlyArray<keyof LogEntry> = [
  "ts",
  "duracion_ms",
  "resultado",
  "proveedor",
  "modelo",
  "operaciones",
  "bytes_entrada",
  "tokens_entrada",
  "tokens_salida",
  "clase_error",
];

export function logRequest(entry: LogEntry): void {
  // Se copian solo los campos permitidos, por si alguien pasa un objeto con más propiedades.
  const safe: Record<string, unknown> = {};
  for (const key of ALLOWED) {
    const value = entry[key];
    if (value !== undefined) safe[key] = value;
  }
  console.log(JSON.stringify(safe));
}

/** Nombre de la clase de un error, sin su mensaje. */
export function errorClass(error: unknown): string {
  if (error instanceof Error) return error.constructor?.name || error.name || "Error";
  return typeof error;
}
