import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { handle } from "../src/handler.js";
import { FakeProvider, gastoValido, interpretacion, peticionBase } from "./fakes/fake-provider.js";
import { TOKEN, envDe, harness, peticion } from "./helpers.js";

// Valores marcados que no deben aparecer nunca en un registro (FR-014, SC-007).
const SECRETO_NOTA = "gasté 77 mil en la farmacia del barrio Chapinero";
const CUENTA = "CuentaSecretaXYZ";
const CATEGORIA = "CategoriaSecretaABC";
const IP = "203.0.113.77";

const peticionMarcada = () =>
  peticion(peticionBase({ transcripcion: SECRETO_NOTA, cuentas: [CUENTA, "Nequi"], categorias: [CATEGORIA, "Universidad"] }), {
    headers: { "cf-connecting-ip": IP, "x-forwarded-for": IP },
  });

let lineas: string[] = [];

beforeEach(() => {
  lineas = [];
  for (const m of ["log", "info", "warn", "error", "debug"] as const) {
    vi.spyOn(console, m).mockImplementation((...args: unknown[]) => {
      lineas.push(args.map((a) => (typeof a === "string" ? a : JSON.stringify(a))).join(" "));
    });
  }
});
afterEach(() => vi.restoreAllMocks());

function sinContenido() {
  expect(lineas.length).toBeGreaterThan(0);
  const todo = lineas.join("\n");
  for (const prohibido of [SECRETO_NOTA, "farmacia", "Chapinero", CUENTA, CATEGORIA, TOKEN, "Bearer", IP, "Maletín", "120000"]) {
    expect(todo).not.toContain(prohibido);
  }
  for (const l of lineas) {
    const campos = Object.keys(JSON.parse(l));
    for (const c of campos) {
      expect([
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
      ]).toContain(c);
    }
  }
}

describe("registros sin contenido (FR-014, SC-007)", () => {
  it("petición válida", async () => {
    const res = await handle(peticionMarcada(), envDe(), harness().deps);
    expect(res.status).toBe(200);
    sinContenido();
  });

  it("petición inválida", async () => {
    const req = peticion({ ...peticionBase({ transcripcion: SECRETO_NOTA }), extra: CUENTA });
    expect((await handle(req, envDe(), harness().deps)).status).toBe(400);
    sinContenido();
  });

  it("sin autorización", async () => {
    expect((await handle(peticion(peticionBase({ transcripcion: SECRETO_NOTA }), { token: "malo" }), envDe(), harness().deps)).status).toBe(401);
    sinContenido();
  });

  it("proveedor que falla con contenido en su mensaje → error_interno sin el mensaje", async () => {
    const h = harness(new FakeProvider([{ tipo: "error_con_contenido" }]));
    expect((await handle(peticionMarcada(), envDe(), h.deps)).status).toBe(500);
    sinContenido();
    expect(lineas.join("\n")).toContain('"clase_error":"Error"');
  });

  it("interpretación inválida con valores inventados", async () => {
    const h = harness(new FakeProvider([{ tipo: "ok", salida: interpretacion(gastoValido({ cuenta: "Inventada", descripcion: SECRETO_NOTA })) }]));
    expect((await handle(peticionMarcada(), envDe(), h.deps)).status).toBe(502);
    sinContenido();
  });

  it("proveedor caído", async () => {
    const h = harness(new FakeProvider([{ tipo: "caido", status: 529 }]));
    expect((await handle(peticionMarcada(), envDe(), h.deps)).status).toBe(503);
    sinContenido();
  });
});
