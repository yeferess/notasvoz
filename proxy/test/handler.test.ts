import { describe, expect, it } from "vitest";
import { handle } from "../src/handler.js";
import { FakeProvider, gastoValido, interpretacion, peticionBase } from "./fakes/fake-provider.js";
import { envDe, errorDe, harness, peticion } from "./helpers.js";

function sinCors(res: Response) {
  for (const [k] of res.headers) expect(k.toLowerCase().startsWith("access-control-")).toBe(false);
}

describe("US1: interpretación por HTTP", () => {
  it("petición válida → 200 con interpretacion y meta", async () => {
    const h = harness(new FakeProvider([{ tipo: "ok", salida: interpretacion(gastoValido()), tokensEntrada: 321, tokensSalida: 45 }]));
    const res = await handle(peticion(), envDe(), h.deps);
    expect(res.status).toBe(200);
    const body = (await res.json()) as Record<string, any>;
    expect(body.interpretacion.operaciones[0].monto).toBe(120000);
    expect(body.meta).toEqual({
      proveedor: "anthropic",
      modelo: "modelo-simulado",
      version_contrato: 1,
      tokens_entrada: 321,
      tokens_salida: 45,
    });
    sinCors(res);
  });

  it("petición inválida → 400 sin reservar ni llamar al proveedor", async () => {
    const h = harness();
    const res = await handle(peticion(peticionBase({ transcripcion: "" })), envDe(), h.deps);
    expect(res.status).toBe(400);
    expect((await errorDe(res)).codigo).toBe("peticion_invalida");
    expect(h.proveedor.vecesLlamado).toBe(0);
    expect(h.reservas).toBe(0);
  });

  it("JSON mal formado → 400", async () => {
    const h = harness();
    const res = await handle(peticion("{no es json"), envDe(), h.deps);
    expect(res.status).toBe(400);
  });

  it("otra ruta → 404 y otro método → 405, ambos peticion_invalida", async () => {
    const h = harness();
    const r404 = await handle(peticion(undefined, { url: "https://proxy.example.com/otra" }), envDe(), h.deps);
    expect(r404.status).toBe(404);
    expect((await errorDe(r404)).codigo).toBe("peticion_invalida");
    const r405 = await handle(peticion(undefined, { method: "GET" }), envDe(), h.deps);
    expect(r405.status).toBe(405);
    expect((await errorDe(r405)).codigo).toBe("peticion_invalida");
  });

  it("cuerpo de más de 16 KB → 400 sin llamar al proveedor", async () => {
    const h = harness();
    const grande = JSON.stringify({ ...peticionBase(), relleno: "x".repeat(17 * 1024) });
    const res = await handle(peticion(grande), envDe(), h.deps);
    expect(res.status).toBe(400);
    expect(h.proveedor.vecesLlamado).toBe(0);
  });

  it("interpretación inválida dos veces → 502 interpretacion_invalida reintentable", async () => {
    const h = harness(new FakeProvider([{ tipo: "ok", salida: interpretacion(gastoValido({ cuenta: "Inventada" })) }]));
    const res = await handle(peticion(), envDe(), h.deps);
    expect(res.status).toBe(502);
    const e = await errorDe(res);
    expect(e).toMatchObject({ codigo: "interpretacion_invalida", reintentable: true });
  });

  it("proveedor caído → 503 proveedor_no_disponible", async () => {
    const h = harness(new FakeProvider([{ tipo: "caido" }]));
    const res = await handle(peticion(), envDe(), h.deps);
    expect(res.status).toBe(503);
    expect((await errorDe(res)).codigo).toBe("proveedor_no_disponible");
  });

  it("excepción no prevista → 500 error_interno con mensaje fijo", async () => {
    const h = harness(new FakeProvider([{ tipo: "error_con_contenido" }]));
    const res = await handle(peticion(), envDe(), h.deps);
    expect(res.status).toBe(500);
    const e = await errorDe(res);
    expect(e).toEqual({ codigo: "error_interno", mensaje: "Error interno del servicio.", reintentable: true });
  });
});

describe("US4: orden normativo (contracts/api-interpretar.md)", () => {
  it("paso 0: HTTP sin cifrar → 400 en producción, permitido con ENTORNO=local", async () => {
    const h = harness();
    const http = peticion(undefined, { url: "http://proxy.example.com/v1/interpretar" });
    const res = await handle(http, envDe(), h.deps);
    expect(res.status).toBe(400);
    expect(h.proveedor.vecesLlamado).toBe(0);
    const local = peticion(undefined, { url: "http://127.0.0.1:8787/v1/interpretar" });
    expect((await handle(local, envDe({ ENTORNO: "local" }), h.deps)).status).toBe(200);
  });

  it("paso 0: OPTIONS → 405 y ninguna respuesta lleva Access-Control-*", async () => {
    const h = harness();
    const res = await handle(
      peticion(undefined, { method: "OPTIONS", headers: { origin: "https://malicioso.example", "access-control-request-method": "POST" } }),
      envDe(),
      h.deps,
    );
    expect(res.status).toBe(405);
    sinCors(res);
    sinCors(await handle(peticion(undefined, { token: "malo" }), envDe(), h.deps));
  });

  it("paso 1: 401 sin leer el cuerpo, sin reservar ni llamar al proveedor", async () => {
    const h = harness();
    let leido = false;
    const body = new ReadableStream({
      pull(c) {
        leido = true;
        c.enqueue(new TextEncoder().encode("{}"));
        c.close();
      },
    }, { highWaterMark: 0 });
    const req = new Request("https://proxy.example.com/v1/interpretar", { method: "POST", body, headers: { authorization: "Bearer malo" } });
    const res = await handle(req, envDe(), h.deps);
    expect(res.status).toBe(401);
    expect(await errorDe(res)).toEqual({ codigo: "no_autorizado", mensaje: "No autorizado.", reintentable: false });
    expect(leido).toBe(false);
    expect(req.bodyUsed).toBe(false);
    expect(h.reservas).toBe(0);
    expect(h.proveedor.vecesLlamado).toBe(0);
  });

  it("paso 1 va antes del paso 2: sin token y con configuración rota → 401", async () => {
    const h = harness();
    const res = await handle(peticion(undefined, { token: null }), envDe({ PROVIDER: "otro" }), h.deps);
    expect(res.status).toBe(401);
  });

  it("paso 2: configuración inválida → 500 configuracion_invalida sin nombrar el secreto", async () => {
    const h = harness();
    for (const over of [{ PROVIDER: "gemini" }, { ANTHROPIC_API_KEY: undefined }, { LIMIT_PER_DAY: "0" }, { MODEL: "" }]) {
      const res = await handle(peticion(), envDe(over), h.deps);
      expect(res.status).toBe(500);
      const e = await errorDe(res);
      expect(e.codigo).toBe("configuracion_invalida");
      expect(e.mensaje, JSON.stringify(e)).not.toMatch(/KEY|TOKEN|anthropic|openai/i);
    }
    expect(h.proveedor.vecesLlamado).toBe(0);
  });

  it("paso 4: tope alcanzado → 429 con Retry-After, sin llamar al proveedor", async () => {
    const h = harness(undefined, async () => ({ ok: false, retryAfterS: 42 }));
    const res = await handle(peticion(), envDe(), h.deps);
    expect(res.status).toBe(429);
    expect(res.headers.get("retry-after")).toBe("42");
    expect(await errorDe(res)).toMatchObject({ codigo: "limite_alcanzado", reintentable: true, retry_after_s: 42 });
    expect(h.proveedor.vecesLlamado).toBe(0);
  });

  it("paso 4: contador que falla → 503 sin llamar al proveedor", async () => {
    const h = harness(undefined, async () => {
      throw new Error("objeto caído");
    });
    const res = await handle(peticion(), envDe(), h.deps);
    expect(res.status).toBe(503);
    expect((await errorDe(res)).codigo).toBe("proveedor_no_disponible");
    expect(h.proveedor.vecesLlamado).toBe(0);
  });

  it("paso 4: contador que tarda más de 1 s → 503 sin llamar al proveedor", async () => {
    const h = harness(undefined, () => new Promise((r) => setTimeout(() => r({ ok: true }), 3000)));
    const inicio = Date.now();
    const res = await handle(peticion(), envDe(), h.deps);
    expect(res.status).toBe(503);
    expect(Date.now() - inicio).toBeLessThan(2000);
    expect(h.proveedor.vecesLlamado).toBe(0);
  });

  it("paso 4 con el Durable Object real: el reintento interno no reserva otra vez", async () => {
    const proveedor = new FakeProvider([
      { tipo: "ok", salida: interpretacion(gastoValido({ cuenta: "Inventada" })) },
      { tipo: "ok", salida: interpretacion(gastoValido()) },
    ]);
    const h = harness(proveedor);
    let reservas = 0;
    const deps = {
      ...h.deps,
      reservar: (env: Parameters<typeof h.deps.reservar>[0], limits: Parameters<typeof h.deps.reservar>[1]) => {
        reservas++;
        return env.USAGE_LIMITER.getByName("handler-reintento").reservar(limits);
      },
    };
    const res = await handle(peticion(), envDe(), deps);
    expect(res.status).toBe(200);
    expect(proveedor.vecesLlamado).toBe(2);
    expect(reservas).toBe(1);
  });
});

describe("US3: proveedor por configuración (FR-009, FR-010)", () => {
  it("la respuesta tiene la misma forma con anthropic y con openai", async () => {
    const formas: string[] = [];
    for (const PROVIDER of ["anthropic", "openai"]) {
      const h = harness(new FakeProvider([{ tipo: "ok", salida: interpretacion(gastoValido()) }], PROVIDER));
      const res = await handle(peticion(), envDe({ PROVIDER, MODEL: `modelo-${PROVIDER}` }), h.deps);
      expect(res.status).toBe(200);
      const body = (await res.json()) as Record<string, any>;
      expect(body.meta.proveedor).toBe(PROVIDER);
      expect(body.meta.modelo).toBe(`modelo-${PROVIDER}`);
      formas.push(JSON.stringify(body.interpretacion));
    }
    expect(formas[0]).toBe(formas[1]);
  });

  it("elige el adaptador real según PROVIDER", async () => {
    const { defaultDeps } = await import("../src/handler.js");
    const { readConfig } = await import("../src/config.js");
    expect(defaultDeps.crearProveedor(readConfig(envDe({ PROVIDER: "anthropic" }))).nombre).toBe("anthropic");
    expect(defaultDeps.crearProveedor(readConfig(envDe({ PROVIDER: "openai", MODEL: "gpt-5.6-luna" }))).nombre).toBe("openai");
  });

  it("proveedor desconocido o sin la clave del activo → 500 configuracion_invalida", async () => {
    const h = harness();
    for (const over of [{ PROVIDER: "gemini" }, { PROVIDER: "openai", OPENAI_API_KEY: undefined }, { PROVIDER: "anthropic", ANTHROPIC_API_KEY: "" }]) {
      const res = await handle(peticion(), envDe(over), h.deps);
      expect(res.status).toBe(500);
      expect((await errorDe(res)).codigo).toBe("configuracion_invalida");
    }
  });

  it("en producción basta la clave del proveedor activo (FR-009)", async () => {
    const h = harness();
    const res = await handle(peticion(), envDe({ OPENAI_API_KEY: undefined }), h.deps);
    expect(res.status).toBe(200);
  });
});
