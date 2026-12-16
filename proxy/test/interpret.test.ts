import { describe, expect, it } from "vitest";
import { interpretar } from "../src/interpret.js";
import { ServiceError } from "../src/errors.js";
import type { Peticion } from "../src/contract/request.js";
import { FakeProvider, gastoValido, interpretacion, peticionBase } from "./fakes/fake-provider.js";

const pet = peticionBase() as Peticion;
// Plazos reducidos en la misma proporción que los reales (15 s / 9 s / 4 s).
const timings = { totalMs: 1500, firstAttemptMs: 900, minRetryMs: 400 };
const valida = interpretacion(gastoValido());
const invalida = interpretacion(gastoValido({ cuenta: "Inventada" }));

async function codigo(p: Promise<unknown>): Promise<string> {
  try {
    await p;
    return "ok";
  } catch (e) {
    return e instanceof ServiceError ? e.codigo : `otro:${String(e)}`;
  }
}

describe("interpretar (FR-011, FR-012, SC-003)", () => {
  it("devuelve la interpretación válida al primer intento", async () => {
    const fake = new FakeProvider([{ tipo: "ok", salida: valida, tokensEntrada: 10, tokensSalida: 5 }]);
    const r = await interpretar(fake, pet, { timings });
    expect(r.interpretacion.operaciones).toHaveLength(1);
    expect(r.tokensEntrada).toBe(10);
    expect(fake.vecesLlamado).toBe(1);
  });

  it("reintenta una sola vez e incluye los errores de validación", async () => {
    const fake = new FakeProvider([
      { tipo: "ok", salida: invalida },
      { tipo: "ok", salida: valida },
    ]);
    const r = await interpretar(fake, pet, { timings });
    expect(r.interpretacion.operaciones[0]?.cuenta).toBe("Nequi");
    expect(fake.vecesLlamado).toBe(2);
    expect(fake.llamadas[1]?.mensaje).not.toBe(fake.llamadas[0]?.mensaje);
    expect(fake.llamadas[1]?.mensaje).toContain("no cumplió");
  });

  it("suma los tokens de los dos intentos", async () => {
    const fake = new FakeProvider([
      { tipo: "ok", salida: invalida, tokensEntrada: 10, tokensSalida: 1 },
      { tipo: "ok", salida: valida, tokensEntrada: 12, tokensSalida: 2 },
    ]);
    const r = await interpretar(fake, pet, { timings });
    expect([r.tokensEntrada, r.tokensSalida]).toEqual([22, 3]);
  });

  it("tras dos respuestas inválidas devuelve interpretacion_invalida, nunca un resultado sin validar", async () => {
    const fake = new FakeProvider([{ tipo: "ok", salida: invalida }]);
    expect(await codigo(interpretar(fake, pet, { timings }))).toBe("interpretacion_invalida");
    expect(fake.vecesLlamado).toBe(2);
  });

  it("una salida que no es JSON del esquema cuenta como inválida", async () => {
    const fake = new FakeProvider([{ tipo: "ok", salida: undefined }]);
    expect(await codigo(interpretar(fake, pet, { timings }))).toBe("interpretacion_invalida");
  });

  it("proveedor caído o sin saldo → proveedor_no_disponible sin reintento", async () => {
    for (const step of [{ tipo: "caido" as const }, { tipo: "sin_saldo" as const }]) {
      const fake = new FakeProvider([step]);
      expect(await codigo(interpretar(fake, pet, { timings }))).toBe("proveedor_no_disponible");
      expect(fake.vecesLlamado).toBe(1);
    }
  });

  it("el primer intento se corta en su plazo → proveedor_no_disponible", async () => {
    const fake = new FakeProvider([{ tipo: "lento", ms: 5000, salida: valida }]);
    const inicio = Date.now();
    expect(await codigo(interpretar(fake, pet, { timings }))).toBe("proveedor_no_disponible");
    expect(Date.now() - inicio).toBeLessThan(1400);
    expect(fake.vecesLlamado).toBe(1);
  });

  it("no reintenta si quedan menos de minRetryMs", async () => {
    const fake = new FakeProvider([
      { tipo: "lento", ms: 1200, salida: invalida },
      { tipo: "ok", salida: valida },
    ]);
    // Primer intento permitido hasta el plazo total para forzar que no quede tiempo.
    const t = { totalMs: 1500, firstAttemptMs: 1400, minRetryMs: 400 };
    expect(await codigo(interpretar(fake, pet, { timings: t }))).toBe("interpretacion_invalida");
    expect(fake.vecesLlamado).toBe(1);
  });

  it("respeta el plazo total contando desde el inicio de la petición", async () => {
    const fake = new FakeProvider([{ tipo: "lento", ms: 5000, salida: valida }]);
    const inicio = Date.now();
    const startedAt = inicio - 1300; // ya se gastaron 1.300 ms (p. ej. en el contador de uso)
    expect(await codigo(interpretar(fake, pet, { timings, startedAt }))).toBe("proveedor_no_disponible");
    expect(Date.now() - inicio).toBeLessThan(500);
  });

  it("errores inesperados del adaptador se propagan (el handler responde error_interno)", async () => {
    const fake = new FakeProvider([{ tipo: "error_con_contenido" }]);
    expect(await codigo(interpretar(fake, pet, { timings }))).toMatch(/^otro:/);
  });
});
