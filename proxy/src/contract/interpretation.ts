// Esquema de la interpretación (FR-002; data-model.md Interpretacion y Operacion).
// Solo forma, tipos, enumeraciones y rangos. Las reglas que dependen de la petición
// (cuentas en la lista, requeridos por tipo, fechas reales, RRULE) están en business-rules.ts.
import { z } from "zod";

export const TIPOS = ["gasto", "ingreso", "transferencia", "recordatorio", "nota"] as const;
export const CAMPOS_FALTANTES = [
  "monto",
  "cuenta",
  "cuenta_destino",
  "categoria",
  "fecha",
  "descripcion",
  "recurrencia",
] as const;
export const MAX_OPERACIONES = 5;

export type Tipo = (typeof TIPOS)[number];
export type CampoFaltante = (typeof CAMPOS_FALTANTES)[number];

export const OperacionSchema = z.strictObject({
  tipo: z.enum(TIPOS),
  monto: z.int().min(1).max(Number.MAX_SAFE_INTEGER).nullable(),
  cuenta: z.string().nullable(),
  cuenta_destino: z.string().nullable(),
  categoria: z.string().min(1).max(40).nullable(),
  categoria_nueva: z.boolean(),
  descripcion: z.string().min(1).max(120),
  fecha: z
    .string()
    .regex(/^\d{4}-\d{2}-\d{2}$/)
    .nullable(),
  hora: z
    .string()
    .regex(/^\d{2}:\d{2}$/)
    .nullable(),
  recurrencia: z.string().nullable(),
  confianza: z.number().min(0).max(1),
  faltantes: z.array(z.enum(CAMPOS_FALTANTES)),
});

export const InterpretacionSchema = z.strictObject({
  operaciones: z.array(OperacionSchema).min(1).max(MAX_OPERACIONES),
  incompleta: z.boolean(),
});

export type Operacion = z.infer<typeof OperacionSchema>;
export type Interpretacion = z.infer<typeof InterpretacionSchema>;
