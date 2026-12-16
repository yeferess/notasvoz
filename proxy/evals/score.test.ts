import { describe, expect, it } from "vitest";
import casosJson from "./casos.json";
import { applyBusinessRules } from "../src/contract/business-rules.js";
import { InterpretacionSchema } from "../src/contract/interpretation.js";
import { PeticionSchema } from "../src/contract/request.js";
import {
  puntuarCaso,
  puntuarEjecucion,
  resumir,
  veredicto,
  type CasoEval,
  type Ejecucion,
  type OperacionObtenida,
} from "./score.js";

const gasto = (o: Partial<OperacionObtenida> = {}): OperacionObtenida => ({
  tipo: "gasto",
  monto: 18000,
  cuenta: "Nequi",
  cuenta_destino: null,
  categoria: "Comida",
  categoria_nueva: false,
  fecha: "2026-12-09",
  hora: null,
  recurrencia: null,
  faltantes: [],
  confianza: 0.95,
  ...o,
});

function sinPuntaje(o: OperacionObtenida) {
  const { confianza: _c, descripcion: _d, ...resto } = o;
  return resto;
}

const caso = (ops: OperacionObtenida[], incompleta = false): CasoEval => ({
  id: "c",
  frase: "x",
  ahora: "2026-12-09T10:00:00-05:00",
  zona_horaria: "America/Bogota",
  cuentas: ["Nequi"],
  categorias: ["Comida", "Transporte"],
  esperado: { operaciones: ops.map(sinPuntaje), incompleta },
});

const ok = (ops: OperacionObtenida[], incompleta = false): Ejecucion => ({
  ok: true,
  interpretacion: { operaciones: ops, incompleta },
  tokensEntrada: 3000,
  tokensSalida: 150,
  latenciaMs: 1000,
});

describe("puntaje de una ejecución", () => {
  const dos = [gasto(), gasto({ monto: 12000, categoria: "Transporte" })];

  it("empareja sin importar el orden", () => {
    expect(puntuarEjecucion(caso(dos), ok([dos[1]!, dos[0]!])).acierto).toBe(true);
  });

  it("exige el mismo número de operaciones", () => {
    const p = puntuarEjecucion(caso(dos), ok([dos[0]!]));
    expect(p.acierto).toBe(false);
    expect(p.camposFallidos).toContain("numero_operaciones");
  });

  it("exige la misma marca incompleta", () => {
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto()], true)).camposFallidos).toContain("incompleta");
  });

  it("un campo clave distinto es fallo; descripción y confianza no cuentan", () => {
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto({ monto: 18001 })])).camposFallidos).toEqual(["monto"]);
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto({ descripcion: "otra", confianza: 0.4 })])).acierto).toBe(true);
  });

  it("cuenta y categoría sin distinguir mayúsculas", () => {
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto({ cuenta: "NEQUI", categoria: "comida" })])).acierto).toBe(true);
  });

  it("con categoría nueva esperada, el nombre no se compara", () => {
    const e = gasto({ categoria: "Regalos", categoria_nueva: true });
    expect(puntuarEjecucion(caso([e]), ok([gasto({ categoria: "Regalo", categoria_nueva: true })])).acierto).toBe(true);
    expect(puntuarEjecucion(caso([e]), ok([gasto({ categoria: "Comida" })])).acierto).toBe(false);
  });

  it("RRULE normalizada", () => {
    const e = gasto({ recurrencia: "FREQ=MONTHLY;BYMONTHDAY=5" });
    expect(
      puntuarEjecucion(caso([e]), ok([gasto({ recurrencia: "BYMONTHDAY=5;FREQ=MONTHLY;INTERVAL=1" })])).acierto,
    ).toBe(true);
  });

  it("faltantes como conjunto", () => {
    const e = gasto({ cuenta: null, categoria: null, faltantes: ["cuenta", "categoria"] });
    expect(puntuarEjecucion(caso([e]), ok([{ ...e, faltantes: ["categoria", "cuenta"] }])).acierto).toBe(true);
  });

  it("autoguardado incorrecto: confiada, sin faltantes y con un campo clave mal", () => {
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto({ monto: 1 })])).autoguardadosIncorrectos).toBe(1);
    // Baja confianza o con faltantes: va a revisión, no es autoguardado.
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto({ monto: 1, confianza: 0.6 })])).autoguardadosIncorrectos).toBe(0);
    // Operación inventada (sin pareja) y confiada: autoguardado incorrecto.
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto(), gasto({ monto: 5000 })])).autoguardadosIncorrectos).toBe(1);
    // Con incompleta true nada se autoguarda.
    expect(puntuarEjecucion(caso([gasto()]), ok([gasto({ monto: 1 })], true)).autoguardadosIncorrectos).toBe(0);
  });

  it("un 502 o 503 cuenta como fallo y no como autoguardado", () => {
    const p = puntuarEjecucion(caso([gasto()]), { ok: false, status: 503, codigo: "proveedor_no_disponible", latenciaMs: 5 });
    expect(p).toMatchObject({ acierto: false, autoguardadosIncorrectos: 0, operacionesObtenidas: 0 });
  });
});

describe("resumen y veredicto (SC-001, SC-002)", () => {
  it("estabilidad: mismo resultado en todas las ejecuciones", () => {
    const c = caso([gasto()]);
    expect(puntuarCaso(c, [ok([gasto()]), ok([gasto({ descripcion: "x" })]), ok([gasto()])]).estable).toBe(true);
    expect(puntuarCaso(c, [ok([gasto()]), ok([gasto({ monto: 2 })]), ok([gasto()])]).estable).toBe(false);
  });

  it("veredicto: ≥ 90 % de aciertos y ≤ 2 % de autoguardados incorrectos", () => {
    expect(veredicto(0.9, 0.02)).toBe("aprobado");
    expect(veredicto(0.899, 0)).toBe("no_aprobado");
    expect(veredicto(1, 0.0201)).toBe("no_aprobado");
  });

  it("resumen con costo de 350 notas al mes (SC-005)", () => {
    const c = caso([gasto()]);
    const ejs = [ok([gasto()]), ok([gasto()]), ok([gasto()])];
    const m = resumir([puntuarCaso(c, ejs)], ejs, { entrada: 0.1, salida: 0.5 });
    expect(m.porcentajeAciertos).toBe(1);
    expect(m.veredicto).toBe("aprobado");
    expect(m.costoMedioPorNotaUsd).toBeCloseTo((3000 * 0.1 + 150 * 0.5) / 1e6);
    expect(m.costoMesUsd).toBeCloseTo(m.costoMedioPorNotaUsd! * 350);
    expect(m.cumpleCostoMes).toBe(true);
  });
});

describe("casos.json", () => {
  const casos = (casosJson as { version: number; casos: CasoEval[] }).casos;

  it("tiene 52 casos con id único", () => {
    expect(casos).toHaveLength(52);
    expect(new Set(casos.map((c) => c.id)).size).toBe(casos.length);
  });

  it.each(casos.map((c) => [c.id, c]))("%s: petición válida y esperado que cumple las reglas", (_id, c) => {
    const caso = c as CasoEval;
    const pet = PeticionSchema.parse({
      transcripcion: caso.frase,
      ahora: caso.ahora,
      zona_horaria: caso.zona_horaria,
      cuentas: caso.cuentas,
      categorias: caso.categorias,
    });
    for (const op of caso.esperado.operaciones) {
      expect(op).not.toHaveProperty("descripcion");
      expect(op).not.toHaveProperty("confianza");
    }
    const completa = {
      incompleta: caso.esperado.incompleta,
      operaciones: caso.esperado.operaciones.map((o) => ({ ...o, descripcion: "x", confianza: 1 })),
    };
    const interp = InterpretacionSchema.parse(completa);
    expect(applyBusinessRules(interp, pet).errores).toEqual([]);
  });
});
