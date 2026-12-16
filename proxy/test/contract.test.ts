import { describe, expect, it } from "vitest";
import { PeticionSchema } from "../src/contract/request.js";
import { InterpretacionSchema } from "../src/contract/interpretation.js";
import { gastoValido, interpretacion, peticionBase } from "./fakes/fake-provider.js";

describe("PeticionInterpretacion (FR-001)", () => {
  it("acepta una petición válida", () => {
    expect(PeticionSchema.safeParse(peticionBase()).success).toBe(true);
  });

  it("acepta listas vacías", () => {
    expect(PeticionSchema.safeParse(peticionBase({ cuentas: [], categorias: [] })).success).toBe(true);
  });

  it("acepta 2.000 caracteres después de recortar y rechaza 2.001", () => {
    const ok = "  " + "a".repeat(2000) + "  ";
    expect(PeticionSchema.safeParse(peticionBase({ transcripcion: ok })).success).toBe(true);
    const largo = "a".repeat(2001);
    expect(PeticionSchema.safeParse(peticionBase({ transcripcion: largo })).success).toBe(false);
  });

  it("rechaza la transcripción vacía o de solo espacios", () => {
    expect(PeticionSchema.safeParse(peticionBase({ transcripcion: "   " })).success).toBe(false);
  });

  it("rechaza campos extra", () => {
    expect(PeticionSchema.safeParse({ ...peticionBase(), extra: 1 }).success).toBe(false);
  });

  it("rechaza campos faltantes", () => {
    const { cuentas: _omit, ...sinCuentas } = peticionBase();
    expect(PeticionSchema.safeParse(sinCuentas).success).toBe(false);
  });

  it("exige `ahora` ISO 8601 con desfase", () => {
    expect(PeticionSchema.safeParse(peticionBase({ ahora: "2026-12-09T10:00:00" })).success).toBe(false);
    expect(PeticionSchema.safeParse(peticionBase({ ahora: "2026-12-09" })).success).toBe(false);
    expect(PeticionSchema.safeParse(peticionBase({ ahora: "2026-13-40T10:00:00-05:00" })).success).toBe(false);
  });

  it("rechaza una zona horaria desconocida", () => {
    expect(PeticionSchema.safeParse(peticionBase({ zona_horaria: "Marte/Olympus" })).success).toBe(false);
  });

  it("rechaza nombres repetidos sin distinguir mayúsculas", () => {
    expect(PeticionSchema.safeParse(peticionBase({ cuentas: ["Nequi", "NEQUI"] })).success).toBe(false);
  });

  it("limita cuentas a 50, categorías a 100 y cada nombre a 40 caracteres", () => {
    const n = (k: number) => Array.from({ length: k }, (_, i) => `c${i}`);
    expect(PeticionSchema.safeParse(peticionBase({ cuentas: n(50) })).success).toBe(true);
    expect(PeticionSchema.safeParse(peticionBase({ cuentas: n(51) })).success).toBe(false);
    expect(PeticionSchema.safeParse(peticionBase({ categorias: n(100) })).success).toBe(true);
    expect(PeticionSchema.safeParse(peticionBase({ categorias: n(101) })).success).toBe(false);
    expect(PeticionSchema.safeParse(peticionBase({ cuentas: ["x".repeat(41)] })).success).toBe(false);
  });
});

describe("Interpretacion y Operacion: forma (FR-002)", () => {
  it("acepta una interpretación válida", () => {
    expect(InterpretacionSchema.safeParse(interpretacion(gastoValido())).success).toBe(true);
  });

  it("exige de 1 a 5 operaciones", () => {
    expect(InterpretacionSchema.safeParse(interpretacion()).success).toBe(false);
    const cinco = Array.from({ length: 5 }, () => gastoValido());
    const seis = Array.from({ length: 6 }, () => gastoValido());
    expect(InterpretacionSchema.safeParse(interpretacion(...cinco)).success).toBe(true);
    expect(InterpretacionSchema.safeParse(interpretacion(...seis)).success).toBe(false);
  });

  it("rechaza un tipo desconocido", () => {
    expect(InterpretacionSchema.safeParse(interpretacion(gastoValido({ tipo: "prestamo" }))).success).toBe(false);
  });

  it("exige monto entero ≥ 1", () => {
    for (const monto of [0, -5, 1.5, "1000"]) {
      expect(InterpretacionSchema.safeParse(interpretacion(gastoValido({ monto }))).success).toBe(false);
    }
  });

  it("exige confianza entre 0 y 1", () => {
    expect(InterpretacionSchema.safeParse(interpretacion(gastoValido({ confianza: 1.2 }))).success).toBe(false);
    expect(InterpretacionSchema.safeParse(interpretacion(gastoValido({ confianza: -0.1 }))).success).toBe(false);
  });

  it("exige descripción de 1 a 120 caracteres", () => {
    expect(InterpretacionSchema.safeParse(interpretacion(gastoValido({ descripcion: "" }))).success).toBe(false);
    expect(
      InterpretacionSchema.safeParse(interpretacion(gastoValido({ descripcion: "x".repeat(121) }))).success,
    ).toBe(false);
  });

  it("solo admite los valores permitidos en faltantes", () => {
    expect(
      InterpretacionSchema.safeParse(interpretacion(gastoValido({ faltantes: ["confianza"] }))).success,
    ).toBe(false);
  });

  it("rechaza campos extra en la operación", () => {
    expect(InterpretacionSchema.safeParse(interpretacion(gastoValido({ extra: true }))).success).toBe(false);
  });

  it("exige fecha YYYY-MM-DD y hora HH:mm", () => {
    expect(InterpretacionSchema.safeParse(interpretacion(gastoValido({ fecha: "09/12/2026" }))).success).toBe(false);
    expect(
      InterpretacionSchema.safeParse(interpretacion(gastoValido({ tipo: "recordatorio", hora: "9:00" }))).success,
    ).toBe(false);
  });
});
