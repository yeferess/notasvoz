// Informe de una ronda de evals (contracts/evals.md §Informe; data-model.md InformeEval).
// Se guarda en evals/data/informes/, que git ignora: puede contener frases.
import { mkdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { NOTAS_POR_MES, TOPE_COSTO_MES_USD, UMBRAL_ACIERTOS, UMBRAL_AUTOGUARDADOS, type Metricas, type ResultadoCaso } from "./score.js";

export interface ConfigRonda {
  proveedor: string;
  modelo: string;
  esfuerzo: string;
  fecha: string;
  casosArchivo: string;
  ejecucionesPorCaso: number;
}

const pct = (x: number) => `${(x * 100).toFixed(1)} %`;
const usd = (x: number | null) => (x === null ? "n/d" : `US$${x.toFixed(x < 0.01 ? 5 : 2)}`);

export function informeMarkdown(cfg: ConfigRonda, m: Metricas, resultados: ResultadoCaso[], frases: Map<string, string>, esperados: Map<string, unknown>): string {
  const lineas: string[] = [];
  lineas.push(`# Evals: ${cfg.proveedor} / ${cfg.modelo} — ${m.veredicto === "aprobado" ? "APROBADO" : "NO APROBADO"}`);
  lineas.push("");
  lineas.push(`- Fecha: ${cfg.fecha}`);
  lineas.push(`- Esfuerzo: ${cfg.esfuerzo}`);
  lineas.push(`- Casos: ${m.casos} (${cfg.casosArchivo}), ${cfg.ejecucionesPorCaso} ejecuciones cada uno`);
  lineas.push("");
  lineas.push("| Métrica | Valor | Umbral |");
  lineas.push("|---|---|---|");
  lineas.push(`| Aciertos | ${pct(m.porcentajeAciertos)} | ≥ ${pct(UMBRAL_ACIERTOS)} |`);
  lineas.push(`| Autoguardados incorrectos | ${pct(m.porcentajeAutoguardadosIncorrectos)} (${m.autoguardadosIncorrectos} de ${m.operacionesObtenidas} operaciones) | ≤ ${pct(UMBRAL_AUTOGUARDADOS)} |`);
  lineas.push(`| Casos estables | ${m.casosEstables} de ${m.casos} | |`);
  lineas.push(`| Errores de servicio | ${m.erroresServicio} | |`);
  lineas.push(`| Latencia p50 / p95 / máx. | ${m.latenciaMs.p50} / ${m.latenciaMs.p95} / ${m.latenciaMs.max} ms | |`);
  lineas.push(`| Tokens medios (entrada / salida) | ${m.tokensMediosEntrada} / ${m.tokensMediosSalida} | |`);
  lineas.push(`| Costo por nota | ${usd(m.costoMedioPorNotaUsd)} | |`);
  lineas.push(`| Costo de ${NOTAS_POR_MES} notas al mes | ${usd(m.costoMesUsd)} ${m.cumpleCostoMes === null ? "" : m.cumpleCostoMes ? "✅" : "❌"} | < US$${TOPE_COSTO_MES_USD} (SC-005) |`);
  lineas.push("");
  const campos = Object.entries(m.fallosPorCampo).sort((a, b) => b[1] - a[1]);
  if (campos.length > 0) {
    lineas.push("## Fallos por campo");
    lineas.push("");
    for (const [c, n] of campos) lineas.push(`- ${c}: ${n}`);
    lineas.push("");
  }
  const fallidos = resultados.filter((r) => r.aciertos < r.ejecuciones.length);
  if (fallidos.length > 0) {
    lineas.push("## Casos con fallos");
    for (const r of fallidos) {
      lineas.push("");
      lineas.push(`### ${r.id} — ${r.aciertos}/${r.ejecuciones.length} aciertos${r.estable ? "" : " (inestable)"}`);
      lineas.push("");
      lineas.push(`Frase: ${frases.get(r.id) ?? ""}`);
      lineas.push("");
      lineas.push("Esperado: `" + JSON.stringify(esperados.get(r.id)) + "`");
      r.ejecuciones.forEach((e, i) => {
        if (e.acierto) return;
        lineas.push("");
        lineas.push(`Ejecución ${i + 1} (falló: ${e.camposFallidos.join(", ")}): \`${JSON.stringify(e.obtenido)}\``);
      });
    }
  }
  return lineas.join("\n") + "\n";
}

export function guardarInforme(dir: string, cfg: ConfigRonda, m: Metricas, resultados: ResultadoCaso[], md: string): string {
  mkdirSync(dir, { recursive: true });
  const seguro = (s: string) => s.replace(/[^A-Za-z0-9._-]/g, "_");
  const base = join(dir, `${seguro(cfg.fecha.replace(/[:]/g, "-"))}-${seguro(cfg.proveedor)}-${seguro(cfg.modelo)}`);
  writeFileSync(`${base}.json`, JSON.stringify({ config: cfg, metricas: m, veredicto: m.veredicto, resultados }, null, 2));
  writeFileSync(`${base}.md`, md);
  return base;
}
