// Revisa que el .env de la raíz tenga lo que necesita la copia local, sin imprimir ningún valor.
// `wrangler dev --env-file ../.env` lo carga directamente (research R14): no se copia a otro archivo.
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const path = fileURLToPath(new URL("../../.env", import.meta.url));
let text;
try {
  text = readFileSync(path, "utf8");
} catch {
  console.error("No se encontró el .env de la raíz del repositorio. Revisa proxy/.env.example.");
  process.exit(1);
}

const vars = new Map();
for (const line of text.split(/\r?\n/)) {
  const m = /^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/.exec(line);
  if (m) vars.set(m[1], m[2]);
}

const problems = [];
if (vars.get("ENTORNO") !== "local") problems.push("ENTORNO debe valer exactamente 'local'");
if ((vars.get("APP_TOKEN") ?? "").length < 32) problems.push("APP_TOKEN falta o es muy corto (mínimo 32 caracteres)");
if (!vars.get("ANTHROPIC_API_KEY") && !vars.get("OPENAI_API_KEY")) problems.push("falta la clave de al menos un proveedor");

if (problems.length > 0) {
  console.error("El .env de la raíz no está listo para la copia local:\n- " + problems.join("\n- "));
  process.exit(1);
}
console.log("El .env de la raíz tiene lo necesario (valores no mostrados).");
