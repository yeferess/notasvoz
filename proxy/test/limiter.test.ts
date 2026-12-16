import { env, runInDurableObject } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import type { Env } from "../src/config.js";
import { UsageLimiter, ventanasActuales } from "../src/limiter.js";
import { handle } from "../src/handler.js";
import { envDe, harness, peticion } from "./helpers.js";

const ns = (env as unknown as Env).USAGE_LIMITER;
const limites = { perMinute: 2, perDay: 3, perMonth: 4 };
let n = 0;
const nuevo = () => ns.get(ns.idFromName(`prueba-${n++}`));

// 2026-12-09 10:00:30 en Bogotá (UTC-5) = 15:00:30 UTC.
const T = Date.UTC(2026, 11, 9, 15, 0, 30);

describe("ventanas (research R11)", () => {
  it("minuto en UTC; día y mes en America/Bogota", () => {
    const [m, d, mes] = ventanasActuales(T);
    expect(m).toMatchObject({ ventana: "minuto", inicio: "2026-12-09T15:00:00.000Z", finMs: Date.UTC(2026, 11, 9, 15, 1) });
    expect(d).toMatchObject({ ventana: "dia", inicio: "2026-12-09", finMs: Date.UTC(2026, 11, 10, 5) });
    expect(mes).toMatchObject({ ventana: "mes", inicio: "2026-12", finMs: Date.UTC(2027, 0, 1, 5) });
  });

  it("a las 23:30 de Bogotá todavía es el mismo día aunque en UTC ya sea mañana", () => {
    const t = Date.UTC(2026, 11, 10, 4, 30);
    expect(ventanasActuales(t)[1]!.inicio).toBe("2026-12-09");
  });
});

describe("UsageLimiter.reservar (FR-018)", () => {
  it("reserva en las tres ventanas y rechaza en el tope del minuto con retry_after_s", async () => {
    await runInDurableObject(nuevo(), (lim: UsageLimiter) => {
      expect(lim.reservar(limites, T)).toEqual({ ok: true });
      expect(lim.reservar(limites, T)).toEqual({ ok: true });
      expect(lim.reservar(limites, T)).toEqual({ ok: false, retryAfterS: 30 });
      expect(lim.usado(T)).toEqual({ minuto: 2, dia: 2, mes: 2 });
    });
  });

  it("un rechazo no descuenta", async () => {
    await runInDurableObject(nuevo(), (lim: UsageLimiter) => {
      lim.reservar(limites, T);
      lim.reservar(limites, T);
      lim.reservar(limites, T);
      expect(lim.usado(T)).toEqual({ minuto: 2, dia: 2, mes: 2 });
    });
  });

  it("tope diario: espera hasta la medianoche de Bogotá", async () => {
    await runInDurableObject(nuevo(), (lim: UsageLimiter) => {
      const t = [T, T + 60_000, T + 120_000];
      t.forEach((x) => expect(lim.reservar(limites, x).ok).toBe(true));
      const r = lim.reservar(limites, T + 180_000);
      expect(r).toEqual({ ok: false, retryAfterS: Math.ceil((Date.UTC(2026, 11, 10, 5) - (T + 180_000)) / 1000) });
    });
  });

  it("tope mensual: espera hasta el 1 del mes siguiente en Bogotá", async () => {
    await runInDurableObject(nuevo(), (lim: UsageLimiter) => {
      const dia = 86_400_000;
      [T, T + dia, T + 2 * dia, T + 3 * dia].forEach((x) => expect(lim.reservar(limites, x).ok).toBe(true));
      const t = T + 4 * dia;
      expect(lim.reservar(limites, t)).toEqual({ ok: false, retryAfterS: Math.ceil((Date.UTC(2027, 0, 1, 5) - t) / 1000) });
    });
  });

  it("el minuto y el día se reinician con su ventana", async () => {
    await runInDurableObject(nuevo(), (lim: UsageLimiter) => {
      lim.reservar(limites, T);
      lim.reservar(limites, T);
      expect(lim.reservar(limites, T + 60_000).ok).toBe(true);
      expect(lim.usado(T + 60_000)).toEqual({ minuto: 1, dia: 3, mes: 3 });
    });
  });

  it("un tope cambiado aplica de inmediato sobre lo ya usado", async () => {
    await runInDurableObject(nuevo(), (lim: UsageLimiter) => {
      const amplios = { perMinute: 100, perDay: 100, perMonth: 100 };
      for (let i = 0; i < 40; i++) lim.reservar(amplios, T + i * 60_000);
      expect(lim.reservar({ ...amplios, perDay: 30 }, T + 41 * 60_000).ok).toBe(false);
      expect(lim.reservar(amplios, T + 42 * 60_000).ok).toBe(true);
    });
  });
});

describe("ENTORNO decide si hay límites (research R11)", () => {
  const conTopeAlcanzado = () => harness(undefined, async () => ({ ok: false, retryAfterS: 10 }));

  it("con ENTORNO=local no se reserva cupo", async () => {
    const h = conTopeAlcanzado();
    const res = await handle(peticion(), envDe({ ENTORNO: "local" }), h.deps);
    expect(res.status).toBe(200);
    expect(h.reservas).toBe(0);
  });

  it.each([["produccion"], ["Local"], ["local "], [""], [undefined]])("con ENTORNO=%s sí se limita", async (valor) => {
    const h = conTopeAlcanzado();
    const res = await handle(peticion(), envDe({ ENTORNO: valor as string | undefined }), h.deps);
    expect(res.status).toBe(429);
    expect(h.reservas).toBe(1);
  });
});
