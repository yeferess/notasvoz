// Límites de uso (FR-018; research R11): un único Durable Object con SQLite que guarda solo
// contadores por ventana (data-model.md ContadoresUso). Sin IP, sin identificadores, sin contenido.
import { DurableObject } from "cloudflare:workers";
import type { Env, Limits } from "./config.js";

export const ZONA_LIMITES = "America/Bogota";

export type Ventana = "minuto" | "dia" | "mes";

export interface VentanaActual {
  ventana: Ventana;
  /** Identificador del inicio de la ventana (ISO de minuto UTC, fecha local o año-mes local). */
  inicio: string;
  /** Milisegundos epoch en que empieza la siguiente ventana. */
  finMs: number;
}

export type Reserva = { ok: true } | { ok: false; retryAfterS: number };

/** Desfase (ms) de la zona respecto a UTC en un instante dado. */
function desfaseMs(instante: number, zona: string): number {
  const partes = new Intl.DateTimeFormat("en-US", {
    timeZone: zona,
    hourCycle: "h23",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  }).formatToParts(new Date(instante));
  const v = (t: string) => Number(partes.find((p) => p.type === t)?.value);
  const local = Date.UTC(v("year"), v("month") - 1, v("day"), v("hour"), v("minute"), v("second"));
  return local - Math.floor(instante / 1000) * 1000;
}

/** Instante UTC de la medianoche local (y, m, d) en la zona. */
function medianocheLocal(y: number, m: number, d: number, zona: string): number {
  const aprox = Date.UTC(y, m - 1, d);
  return aprox - desfaseMs(aprox, zona);
}

export function ventanasActuales(nowMs: number, zona = ZONA_LIMITES): VentanaActual[] {
  const minutoInicio = Math.floor(nowMs / 60_000) * 60_000;
  const local = new Date(nowMs + desfaseMs(nowMs, zona));
  const [y, m, d] = [local.getUTCFullYear(), local.getUTCMonth() + 1, local.getUTCDate()];
  const pad = (n: number) => String(n).padStart(2, "0");
  const manana = new Date(Date.UTC(y, m - 1, d + 1));
  const mesSiguiente = new Date(Date.UTC(y, m, 1));
  return [
    { ventana: "minuto", inicio: new Date(minutoInicio).toISOString(), finMs: minutoInicio + 60_000 },
    {
      ventana: "dia",
      inicio: `${y}-${pad(m)}-${pad(d)}`,
      finMs: medianocheLocal(manana.getUTCFullYear(), manana.getUTCMonth() + 1, manana.getUTCDate(), zona),
    },
    {
      ventana: "mes",
      inicio: `${y}-${pad(m)}`,
      finMs: medianocheLocal(mesSiguiente.getUTCFullYear(), mesSiguiente.getUTCMonth() + 1, 1, zona),
    },
  ];
}

function tope(limits: Limits, ventana: Ventana): number {
  return ventana === "minuto" ? limits.perMinute : ventana === "dia" ? limits.perDay : limits.perMonth;
}

export class UsageLimiter extends DurableObject<Env> {
  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    ctx.storage.sql.exec(
      "CREATE TABLE IF NOT EXISTS contadores (ventana TEXT PRIMARY KEY, inicio TEXT NOT NULL, cuenta INTEGER NOT NULL)",
    );
  }

  /**
   * Reserva una llamada en las tres ventanas de forma atómica (el objeto procesa una petición a
   * la vez y no hay `await` entre leer y escribir). Los topes llegan en cada llamada, así que un
   * tope cambiado aplica de inmediato sobre lo ya usado.
   */
  reservar(limits: Limits, nowMs: number = Date.now()): Reserva {
    const sql = this.ctx.storage.sql;
    const ventanas = ventanasActuales(nowMs);
    const usados = ventanas.map((v) => {
      const fila = sql
        .exec<{ inicio: string; cuenta: number }>("SELECT inicio, cuenta FROM contadores WHERE ventana = ?", v.ventana)
        .toArray()[0];
      return fila && fila.inicio === v.inicio ? fila.cuenta : 0;
    });

    let esperaMs = 0;
    ventanas.forEach((v, i) => {
      if (usados[i]! >= tope(limits, v.ventana)) esperaMs = Math.max(esperaMs, v.finMs - nowMs);
    });
    if (esperaMs > 0) return { ok: false, retryAfterS: Math.max(1, Math.ceil(esperaMs / 1000)) };

    ventanas.forEach((v, i) => {
      sql.exec(
        "INSERT INTO contadores (ventana, inicio, cuenta) VALUES (?, ?, ?) ON CONFLICT(ventana) DO UPDATE SET inicio = excluded.inicio, cuenta = excluded.cuenta",
        v.ventana,
        v.inicio,
        usados[i]! + 1,
      );
    });
    return { ok: true };
  }

  /** Solo para pruebas: lo usado en cada ventana vigente. */
  usado(nowMs: number = Date.now()): Record<Ventana, number> {
    const out = { minuto: 0, dia: 0, mes: 0 };
    for (const v of ventanasActuales(nowMs)) {
      const fila = this.ctx.storage.sql
        .exec<{ inicio: string; cuenta: number }>("SELECT inicio, cuenta FROM contadores WHERE ventana = ?", v.ventana)
        .toArray()[0];
      out[v.ventana] = fila && fila.inicio === v.inicio ? fila.cuenta : 0;
    }
    return out;
  }
}
