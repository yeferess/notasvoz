// Esquema de la petición (FR-001; data-model.md PeticionInterpretacion).
import { z } from "zod";

export const MAX_TRANSCRIPCION = 2000;
export const MAX_CUENTAS = 50;
export const MAX_CATEGORIAS = 100;
export const MAX_NOMBRE = 40;

const ISO_CON_DESFASE = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d{1,9})?)?(Z|[+-]\d{2}:\d{2})$/;

export function isValidTimeZone(tz: string): boolean {
  if (!tz.includes("/") && tz !== "UTC") return false;
  try {
    new Intl.DateTimeFormat("en-US", { timeZone: tz });
    return true;
  } catch {
    return false;
  }
}

const nombre = z.string().trim().min(1).max(MAX_NOMBRE);

function listaSinRepetidos(max: number) {
  return z
    .array(nombre)
    .max(max)
    .refine((xs) => new Set(xs.map((x) => x.toLocaleLowerCase("es"))).size === xs.length, {
      message: "nombres repetidos",
    });
}

export const PeticionSchema = z.strictObject({
  transcripcion: z.string().trim().min(1).max(MAX_TRANSCRIPCION),
  ahora: z
    .string()
    .regex(ISO_CON_DESFASE)
    .refine((s) => !Number.isNaN(Date.parse(s)), { message: "fecha inválida" }),
  zona_horaria: z.string().refine(isValidTimeZone, { message: "zona horaria desconocida" }),
  cuentas: listaSinRepetidos(MAX_CUENTAS),
  categorias: listaSinRepetidos(MAX_CATEGORIAS),
});

export type Peticion = z.infer<typeof PeticionSchema>;
