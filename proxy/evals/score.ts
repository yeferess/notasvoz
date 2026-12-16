// Puntaje de los evals (contracts/evals.md §Puntaje; data-model.md CasoEval e InformeEval).
// Funciones puras: las usan run.ts (Node) y score.test.ts (runtime de Workers).
import { normalizeRRule, validateRRule } from "../src/contract/rrule.js";

export const UMBRAL_ACIERTOS = 0.9;
export const UMBRAL_AUTOGUARDADOS = 0.02;
export const CONFIANZA_AUTOGUARDADO = 0.85;
export const NOTAS_POR_MES = 350;
export const TOPE_COSTO_MES_USD = 1;

export const CAMPOS_CLAVE = [
  "tipo",
  "monto",
  "cuenta",
  "cuenta_destino",
  "categoria",
  "categoria_nueva",
  "fecha",
  "hora",
  "recurrencia",
  "faltantes",
] as const;
export type CampoClave = (typeof CAMPOS_CLAVE)[number];

export interface OperacionEsperada {
  tipo: string;
  monto: number | null;
  cuenta: string | null;
  cuenta_destino: string | null;
  categoria: string | null;
  categoria_nueva: boolean;
  fecha: string | null;
  hora: string | null;
  recurrencia: string | null;
  faltantes: string[];
}

export interface OperacionObtenida extends OperacionEsperada {
  descripcion?: string;
  confianza: number;
}

export interface CasoEval {
  id: string;
  frase: string;
  ahora: string;
  zona_horaria: string;
  cuentas: string[];
  categorias: string[];
  esperado: { operaciones: OperacionEsperada[]; incompleta: boolean };
  etiquetas?: string[];
}

export type Ejecucion =
  | {
      ok: true;
      interpretacion: { operaciones: OperacionObtenida[]; incompleta: boolean };
      tokensEntrada: number;
      tokensSalida: number;
      latenciaMs: number;
    }
  | { ok: false; status: number; codigo: string; latenciaMs: number };

export interface PuntajeEjecucion {
  acierto: boolean;
  camposFallidos: string[];
  operacionesObtenidas: number;
  autoguardadosIncorrectos: number;
  /** Resumen comparable entre ejecuciones, para medir estabilidad. */
  firma: string;
}

const texto = (v: string | null) => (v === null ? null : v.trim().toLocaleLowerCase("es"));

function recurrenciaNormal(r: string | null): string | null {
  if (r === null) return null;
  return validateRRule(r) ? normalizeRRule(r) : r.trim().toUpperCase();
}

/** Campos clave en los que difieren una operación esperada y una obtenida. */
export function diferencias(e: OperacionEsperada, o: OperacionEsperada): CampoClave[] {
  const out: CampoClave[] = [];
  if (e.tipo !== o.tipo) out.push("tipo");
  if (e.monto !== o.monto) out.push("monto");
  if (texto(e.cuenta) !== texto(o.cuenta)) out.push("cuenta");
  if (texto(e.cuenta_destino) !== texto(o.cuenta_destino)) out.push("cuenta_destino");
  if (e.categoria_nueva !== o.categoria_nueva) out.push("categoria_nueva");
  // Con categoría nueva esperada, el nombre es texto libre y no se compara.
  if (!(e.categoria_nueva && o.categoria_nueva) && texto(e.categoria) !== texto(o.categoria)) out.push("categoria");
  if (e.fecha !== o.fecha) out.push("fecha");
  if (e.hora !== o.hora) out.push("hora");
  if (recurrenciaNormal(e.recurrencia) !== recurrenciaNormal(o.recurrencia)) out.push("recurrencia");
  const fe = new Set(e.faltantes);
  const fo = new Set(o.faltantes);
  if (fe.size !== fo.size || [...fe].some((f) => !fo.has(f))) out.push("faltantes");
  return out;
}

/** Empareja por mejor coincidencia sin importar el orden: mismo tipo primero, luego más campos iguales. */
export function emparejar(
  esperadas: OperacionEsperada[],
  obtenidas: OperacionEsperada[],
): Array<{ e: number; o: number }> {
  const pares: Array<{ e: number; o: number; puntos: number }> = [];
  esperadas.forEach((e, i) =>
    obtenidas.forEach((o, j) => {
      const difs = diferencias(e, o).length;
      pares.push({ e: i, o: j, puntos: (e.tipo === o.tipo ? 100 : 0) + (CAMPOS_CLAVE.length - difs) });
    }),
  );
  pares.sort((a, b) => b.puntos - a.puntos || a.e - b.e || a.o - b.o);
  const usadasE = new Set<number>();
  const usadasO = new Set<number>();
  const out: Array<{ e: number; o: number }> = [];
  for (const p of pares) {
    if (usadasE.has(p.e) || usadasO.has(p.o)) continue;
    usadasE.add(p.e);
    usadasO.add(p.o);
    out.push({ e: p.e, o: p.o });
  }
  return out;
}

function firmaDe(interp: { operaciones: OperacionEsperada[]; incompleta: boolean }): string {
  const ops = interp.operaciones
    .map((o) =>
      JSON.stringify([
        o.tipo,
        o.monto,
        texto(o.cuenta),
        texto(o.cuenta_destino),
        o.categoria_nueva ? "*nueva*" : texto(o.categoria),
        o.fecha,
        o.hora,
        recurrenciaNormal(o.recurrencia),
        [...new Set(o.faltantes)].sort(),
      ]),
    )
    .sort();
  return JSON.stringify([interp.incompleta, ops]);
}

export function puntuarEjecucion(caso: CasoEval, ej: Ejecucion): PuntajeEjecucion {
  if (!ej.ok) {
    // Un error de servicio es un fallo de la ejecución, nunca un autoguardado.
    return {
      acierto: false,
      camposFallidos: [`error:${ej.codigo}`],
      operacionesObtenidas: 0,
      autoguardadosIncorrectos: 0,
      firma: `error:${ej.codigo}`,
    };
  }
  const esperadas = caso.esperado.operaciones;
  const obtenidas = ej.interpretacion.operaciones;
  const pares = emparejar(esperadas, obtenidas);
  const fallidos = new Set<string>();
  if (esperadas.length !== obtenidas.length) fallidos.add("numero_operaciones");
  if (caso.esperado.incompleta !== ej.interpretacion.incompleta) fallidos.add("incompleta");

  const difPorObtenida = new Map<number, CampoClave[]>();
  for (const { e, o } of pares) {
    const difs = diferencias(esperadas[e]!, obtenidas[o]!);
    difPorObtenida.set(o, difs);
    difs.forEach((d) => fallidos.add(d));
  }

  let autoguardadosIncorrectos = 0;
  obtenidas.forEach((o, j) => {
    const autoguardable =
      o.confianza >= CONFIANZA_AUTOGUARDADO && o.faltantes.length === 0 && !ej.interpretacion.incompleta;
    const difs = difPorObtenida.get(j);
    if (autoguardable && (difs === undefined || difs.length > 0)) autoguardadosIncorrectos++;
  });

  return {
    acierto: fallidos.size === 0,
    camposFallidos: [...fallidos].sort(),
    operacionesObtenidas: obtenidas.length,
    autoguardadosIncorrectos,
    firma: firmaDe(ej.interpretacion),
  };
}

export interface ResultadoCaso {
  id: string;
  etiquetas: string[];
  ejecuciones: Array<PuntajeEjecucion & { latenciaMs: number; ok: boolean; obtenido?: unknown }>;
  aciertos: number;
  estable: boolean;
}

export interface Precio {
  entrada: number;
  salida: number;
}

export interface Metricas {
  casos: number;
  ejecucionesPorCaso: number;
  ejecuciones: number;
  porcentajeAciertos: number;
  operacionesObtenidas: number;
  autoguardadosIncorrectos: number;
  porcentajeAutoguardadosIncorrectos: number;
  casosEstables: number;
  erroresServicio: number;
  latenciaMs: { p50: number; p95: number; max: number };
  tokensMediosEntrada: number;
  tokensMediosSalida: number;
  costoMedioPorNotaUsd: number | null;
  costoMesUsd: number | null;
  cumpleCostoMes: boolean | null;
  fallosPorCampo: Record<string, number>;
  veredicto: "aprobado" | "no_aprobado";
}

function percentil(valores: number[], p: number): number {
  if (valores.length === 0) return 0;
  const orden = [...valores].sort((a, b) => a - b);
  const i = Math.min(orden.length - 1, Math.max(0, Math.ceil(p * orden.length) - 1));
  return orden[i]!;
}

export function veredicto(porcentajeAciertos: number, porcentajeAutoguardados: number): "aprobado" | "no_aprobado" {
  return porcentajeAciertos >= UMBRAL_ACIERTOS && porcentajeAutoguardados <= UMBRAL_AUTOGUARDADOS
    ? "aprobado"
    : "no_aprobado";
}

export function puntuarCaso(caso: CasoEval, ejecuciones: Ejecucion[]): ResultadoCaso {
  const puntajes = ejecuciones.map((ej) => ({
    ...puntuarEjecucion(caso, ej),
    latenciaMs: ej.latenciaMs,
    ok: ej.ok,
    obtenido: ej.ok ? ej.interpretacion : { status: ej.status, codigo: ej.codigo },
  }));
  return {
    id: caso.id,
    etiquetas: caso.etiquetas ?? [],
    ejecuciones: puntajes,
    aciertos: puntajes.filter((p) => p.acierto).length,
    estable: new Set(puntajes.map((p) => p.firma)).size <= 1,
  };
}

export function resumir(
  resultados: ResultadoCaso[],
  ejecucionesCrudas: Ejecucion[],
  precio: Precio | undefined,
): Metricas {
  const todas = resultados.flatMap((r) => r.ejecuciones);
  const total = todas.length;
  const aciertos = todas.filter((e) => e.acierto).length;
  const opsObtenidas = todas.reduce((s, e) => s + e.operacionesObtenidas, 0);
  const autoInc = todas.reduce((s, e) => s + e.autoguardadosIncorrectos, 0);
  const fallosPorCampo: Record<string, number> = {};
  for (const e of todas) for (const c of e.camposFallidos) fallosPorCampo[c] = (fallosPorCampo[c] ?? 0) + 1;
  const okCrudas = ejecucionesCrudas.filter((e): e is Extract<Ejecucion, { ok: true }> => e.ok);
  const tin = okCrudas.length ? okCrudas.reduce((s, e) => s + e.tokensEntrada, 0) / okCrudas.length : 0;
  const tout = okCrudas.length ? okCrudas.reduce((s, e) => s + e.tokensSalida, 0) / okCrudas.length : 0;
  const costo = precio && okCrudas.length ? (tin * precio.entrada + tout * precio.salida) / 1_000_000 : null;
  const latencias = todas.map((e) => e.latenciaMs);
  const pAciertos = total ? aciertos / total : 0;
  const pAuto = opsObtenidas ? autoInc / opsObtenidas : 0;
  return {
    casos: resultados.length,
    ejecucionesPorCaso: resultados.length ? Math.round(total / resultados.length) : 0,
    ejecuciones: total,
    porcentajeAciertos: pAciertos,
    operacionesObtenidas: opsObtenidas,
    autoguardadosIncorrectos: autoInc,
    porcentajeAutoguardadosIncorrectos: pAuto,
    casosEstables: resultados.filter((r) => r.estable).length,
    erroresServicio: todas.filter((e) => !e.ok).length,
    latenciaMs: { p50: percentil(latencias, 0.5), p95: percentil(latencias, 0.95), max: Math.max(0, ...latencias) },
    tokensMediosEntrada: Math.round(tin),
    tokensMediosSalida: Math.round(tout),
    costoMedioPorNotaUsd: costo,
    costoMesUsd: costo === null ? null : costo * NOTAS_POR_MES,
    cumpleCostoMes: costo === null ? null : costo * NOTAS_POR_MES < TOPE_COSTO_MES_USD,
    fallosPorCampo,
    veredicto: veredicto(pAciertos, pAuto),
  };
}
