import { describe, expect, it } from "vitest";
import { applyBusinessRules } from "../src/contract/business-rules.js";
import type { Interpretacion } from "../src/contract/interpretation.js";
import type { Peticion } from "../src/contract/request.js";
import { gastoValido, peticionBase } from "./fakes/fake-provider.js";

const pet = peticionBase() as Peticion;

function interp(...ops: Record<string, unknown>[]): Interpretacion {
  return { operaciones: ops, incompleta: false } as unknown as Interpretacion;
}

function errores(i: Interpretacion, p: Peticion = pet): string[] {
  return applyBusinessRules(i, p).errores;
}

const transferencia = (o: Record<string, unknown> = {}) =>
  gastoValido({
    tipo: "transferencia",
    cuenta: "Bancolombia",
    cuenta_destino: "Nequi",
    categoria: null,
    categoria_nueva: false,
    ...o,
  });

const recordatorio = (o: Record<string, unknown> = {}) =>
  gastoValido({
    tipo: "recordatorio",
    monto: null,
    cuenta: null,
    categoria: null,
    categoria_nueva: false,
    fecha: "2026-12-11",
    hora: "09:00",
    descripcion: "Pagar la luz",
    ...o,
  });

const nota = (o: Record<string, unknown> = {}) =>
  gastoValido({
    tipo: "nota",
    monto: null,
    cuenta: null,
    categoria: null,
    categoria_nueva: false,
    descripcion: "Idea para la app",
    ...o,
  });

describe("Reglas de negocio (FR-003, FR-004, FR-007)", () => {
  it("acepta operaciones válidas de cada tipo", () => {
    expect(errores(interp(gastoValido(), transferencia(), recordatorio(), nota()))).toEqual([]);
    expect(errores(interp(gastoValido({ tipo: "ingreso", categoria: "Comida" })))).toEqual([]);
  });

  it("normaliza cuenta y categoría al nombre exacto de la lista", () => {
    const r = applyBusinessRules(interp(gastoValido({ cuenta: "NEQUI", categoria: "universidad" })), pet);
    expect(r.errores).toEqual([]);
    expect(r.interpretacion.operaciones[0]?.cuenta).toBe("Nequi");
    expect(r.interpretacion.operaciones[0]?.categoria).toBe("Universidad");
  });

  it("nunca acepta una cuenta fuera de la lista (FR-007)", () => {
    expect(errores(interp(gastoValido({ cuenta: "Davivienda" })))).not.toEqual([]);
  });

  it("la cuenta destino solo va en transferencias, está en la lista y es distinta", () => {
    expect(errores(interp(gastoValido({ cuenta_destino: "Efectivo" })))).not.toEqual([]);
    expect(errores(interp(transferencia({ cuenta_destino: "Nequi", cuenta: "Nequi" })))).not.toEqual([]);
    expect(errores(interp(transferencia({ cuenta_destino: "Davivienda" })))).not.toEqual([]);
  });

  it("categoría de la lista, o nueva marcada con categoria_nueva", () => {
    expect(errores(interp(gastoValido({ categoria: "Regalos" })))).not.toEqual([]);
    expect(errores(interp(gastoValido({ categoria: "Regalos", categoria_nueva: true })))).toEqual([]);
    expect(errores(interp(gastoValido({ categoria: "Comida", categoria_nueva: true })))).not.toEqual([]);
    expect(
      errores(interp(gastoValido({ categoria: null, categoria_nueva: true, faltantes: ["categoria"] }))),
    ).not.toEqual([]);
  });

  it("un requerido vacío debe estar en faltantes (FR-004)", () => {
    expect(errores(interp(gastoValido({ cuenta: null })))).not.toEqual([]);
    expect(errores(interp(gastoValido({ cuenta: null, faltantes: ["cuenta"] })))).toEqual([]);
    expect(errores(interp(gastoValido({ monto: null, faltantes: ["monto"] })))).toEqual([]);
    expect(errores(interp(transferencia({ cuenta_destino: null, faltantes: ["cuenta_destino"] })))).toEqual([]);
    expect(errores(interp(recordatorio({ fecha: null, faltantes: ["fecha"] })))).toEqual([]);
  });

  it("cada faltante corresponde a un campo vacío, sin repetidos", () => {
    expect(errores(interp(gastoValido({ faltantes: ["cuenta"] })))).not.toEqual([]);
    expect(
      errores(interp(gastoValido({ cuenta: null, faltantes: ["cuenta", "cuenta"] }))),
    ).not.toEqual([]);
    expect(errores(interp(gastoValido({ recurrencia: null, faltantes: ["recurrencia"] })))).toEqual([]);
  });

  it("campos que deben ser nulos según el tipo", () => {
    expect(errores(interp(gastoValido({ hora: "10:00" })))).not.toEqual([]);
    expect(errores(interp(transferencia({ categoria: "Comida" })))).not.toEqual([]);
    expect(errores(interp(recordatorio({ cuenta: "Nequi" })))).not.toEqual([]);
    expect(errores(interp(recordatorio({ categoria: "Servicios" })))).not.toEqual([]);
    expect(errores(interp(nota({ monto: 5000 })))).not.toEqual([]);
    expect(errores(interp(nota({ recurrencia: "FREQ=DAILY" })))).not.toEqual([]);
  });

  it("fecha de calendario real y hora válida", () => {
    expect(errores(interp(gastoValido({ fecha: "2026-02-30" })))).not.toEqual([]);
    expect(errores(interp(recordatorio({ hora: "24:00" })))).not.toEqual([]);
    expect(errores(interp(recordatorio({ hora: "23:59" })))).toEqual([]);
  });

  it("valida la recurrencia y la normaliza", () => {
    expect(errores(interp(recordatorio({ recurrencia: "FREQ=HOURLY" })))).not.toEqual([]);
    const r = applyBusinessRules(interp(recordatorio({ recurrencia: "bymonthday=5;freq=monthly" })), pet);
    expect(r.errores).toEqual([]);
    expect(r.interpretacion.operaciones[0]?.recurrencia).toBe("BYMONTHDAY=5;FREQ=MONTHLY");
  });

  it("incompleta solo con 5 operaciones", () => {
    const una = { operaciones: [gastoValido()], incompleta: true } as unknown as Interpretacion;
    expect(errores(una)).not.toEqual([]);
    const cinco = {
      operaciones: Array.from({ length: 5 }, () => gastoValido()),
      incompleta: true,
    } as unknown as Interpretacion;
    expect(errores(cinco)).toEqual([]);
  });

  it("los errores no repiten valores de la petición", () => {
    const e = errores(interp(gastoValido({ cuenta: "Mi cuenta secreta" })));
    expect(e.join(" ")).not.toContain("Mi cuenta secreta");
  });
});
