// Ejecuta los evals contra la copia LOCAL del servicio (contracts/evals.md §Ejecución, FR-021).
// Uso: npm run eval -- [--casos evals/casos.json] [--ejecuciones 3] [--url http://localhost:8787]
//                     [--solo id1,id2] [--esfuerzo low]
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { informeMarkdown, guardarInforme, type ConfigRonda } from "./report.js";
import { puntuarCaso, resumir, type CasoEval, type Ejecucion, type Precio } from "./score.js";

const CONCURRENCIA = 4;
const TIMEOUT_MS = 30_000;

function opciones(argv: string[]): Record<string, string> {
  const out: Record<string, string> = {};
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i]!;
    if (!a.startsWith("--")) throw new Error(`Argumento inesperado: ${a}`);
    const v = argv[i + 1];
    if (v === undefined || v.startsWith("--")) throw new Error(`Falta el valor de ${a}`);
    out[a.slice(2)] = v;
    i++;
  }
  return out;
}

function urlLocal(texto: string): URL {
  const url = new URL(texto);
  if (url.hostname !== "localhost" && url.hostname !== "127.0.0.1") {
    throw new Error("Los evals solo corren contra la copia local (localhost o 127.0.0.1), nunca contra el servicio publicado.");
  }
  return url;
}

function leerToken(): string {
  const env = readFileSync(resolve(process.cwd(), "../.env"), "utf8");
  const m = /^\s*APP_TOKEN\s*=\s*(.+?)\s*$/m.exec(env);
  if (!m) throw new Error("Falta APP_TOKEN en el .env de la raíz.");
  return m[1]!;
}

function validarCasos(datos: unknown): CasoEval[] {
  const casos = (datos as { casos?: unknown }).casos;
  if (!Array.isArray(casos) || casos.length === 0) throw new Error("El archivo de casos no tiene `casos`.");
  const ids = new Set<string>();
  for (const c of casos as CasoEval[]) {
    const okTexto = (v: unknown) => typeof v === "string" && v.length > 0;
    const okLista = (v: unknown) => Array.isArray(v) && v.every((x) => typeof x === "string");
    if (!okTexto(c.id) || !okTexto(c.frase) || !okTexto(c.ahora) || !okTexto(c.zona_horaria)) {
      throw new Error(`Caso inválido: ${String(c.id)}`);
    }
    if (!okLista(c.cuentas) || !okLista(c.categorias) || (c.etiquetas !== undefined && !okLista(c.etiquetas))) {
      throw new Error(`Caso ${c.id}: listas inválidas`);
    }
    if (!c.esperado || !Array.isArray(c.esperado.operaciones) || typeof c.esperado.incompleta !== "boolean") {
      throw new Error(`Caso ${c.id}: esperado inválido`);
    }
    if (ids.has(c.id)) throw new Error(`Caso repetido: ${c.id}`);
    ids.add(c.id);
  }
  return casos as CasoEval[];
}

interface Meta {
  proveedor: string;
  modelo: string;
}

async function ejecutar(url: URL, token: string, caso: CasoEval, metas: Meta[]): Promise<Ejecucion> {
  const inicio = Date.now();
  try {
    const res = await fetch(new URL("/v1/interpretar", url), {
      method: "POST",
      headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
      body: JSON.stringify({
        transcripcion: caso.frase,
        ahora: caso.ahora,
        zona_horaria: caso.zona_horaria,
        cuentas: caso.cuentas,
        categorias: caso.categorias,
      }),
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    const latenciaMs = Date.now() - inicio;
    const body = (await res.json()) as any;
    if (res.ok) {
      metas.push(body.meta);
      return {
        ok: true,
        interpretacion: body.interpretacion,
        tokensEntrada: body.meta.tokens_entrada,
        tokensSalida: body.meta.tokens_salida,
        latenciaMs,
      };
    }
    const codigo = body?.error?.codigo ?? "desconocido";
    if (res.status === 401 || res.status === 429 || codigo === "configuracion_invalida") {
      throw new Error(`El servicio respondió ${res.status} ${codigo}; se detiene la ronda.`);
    }
    return { ok: false, status: res.status, codigo, latenciaMs };
  } catch (e) {
    if (e instanceof Error && e.message.startsWith("El servicio respondió")) throw e;
    return { ok: false, status: 0, codigo: "sin_respuesta", latenciaMs: Date.now() - inicio };
  }
}

async function main() {
  const o = opciones(process.argv.slice(2));
  const url = urlLocal(o.url ?? "http://localhost:8787");
  const ejecuciones = Number(o.ejecuciones ?? "3");
  if (!Number.isInteger(ejecuciones) || ejecuciones < 3) throw new Error("--ejecuciones debe ser un entero ≥ 3 (SC-001).");
  const casosArchivo = o.casos ?? "evals/casos.json";
  let casos = validarCasos(JSON.parse(readFileSync(resolve(process.cwd(), casosArchivo), "utf8")));
  if (o.solo) {
    const solo = new Set(o.solo.split(","));
    casos = casos.filter((c) => solo.has(c.id));
    if (casos.length === 0) throw new Error("--solo no coincide con ningún caso.");
  }
  const token = leerToken();
  const precios = JSON.parse(readFileSync(resolve(process.cwd(), "evals/precios.json"), "utf8")) as {
    modelos: Record<string, Precio>;
  };

  const trabajos = casos.flatMap((c) => Array.from({ length: ejecuciones }, () => c));
  const crudas = new Map<string, Ejecucion[]>(casos.map((c) => [c.id, []]));
  const metas: Meta[] = [];
  let siguiente = 0;
  let hechas = 0;
  const trabajador = async () => {
    while (siguiente < trabajos.length) {
      const caso = trabajos[siguiente++]!;
      const ej = await ejecutar(url, token, caso, metas);
      crudas.get(caso.id)!.push(ej);
      hechas++;
      if (hechas % 20 === 0 || hechas === trabajos.length) console.log(`${hechas}/${trabajos.length} ejecuciones`);
    }
  };
  await Promise.all(Array.from({ length: CONCURRENCIA }, trabajador));

  const meta = metas[0] ?? { proveedor: "desconocido", modelo: "desconocido" };
  const resultados = casos.map((c) => puntuarCaso(c, crudas.get(c.id)!));
  const metricas = resumir(resultados, [...crudas.values()].flat(), precios.modelos[meta.modelo]);
  const cfg: ConfigRonda = {
    proveedor: meta.proveedor,
    modelo: meta.modelo,
    esfuerzo: o.esfuerzo ?? "low",
    fecha: new Date().toISOString(),
    casosArchivo,
    ejecucionesPorCaso: ejecuciones,
  };
  const md = informeMarkdown(
    cfg,
    metricas,
    resultados,
    new Map(casos.map((c) => [c.id, c.frase])),
    new Map(casos.map((c) => [c.id, c.esperado])),
  );
  const base = guardarInforme(resolve(process.cwd(), "evals/data/informes"), cfg, metricas, resultados, md);
  // En consola solo números, nunca frases.
  console.log(
    `\n${metricas.veredicto === "aprobado" ? "APROBADO" : "NO APROBADO"}: aciertos ${(metricas.porcentajeAciertos * 100).toFixed(1)} %, ` +
      `autoguardados incorrectos ${(metricas.porcentajeAutoguardadosIncorrectos * 100).toFixed(1)} %, ` +
      `errores de servicio ${metricas.erroresServicio}, p95 ${metricas.latenciaMs.p95} ms, ` +
      `costo 350 notas/mes ${metricas.costoMesUsd === null ? "n/d" : "US$" + metricas.costoMesUsd.toFixed(3)}`,
  );
  console.log(`Informe: ${base}.md`);
  process.exitCode = metricas.veredicto === "aprobado" ? 0 : 1;
}

main().catch((e: unknown) => {
  console.error(e instanceof Error ? e.message : "Error inesperado");
  process.exitCode = 1;
});
