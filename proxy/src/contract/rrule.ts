// Subconjunto de RRULE (RFC 5545) de research R6, validado sin librería.
// Se usa en Operacion.recurrencia (data-model.md) y en la comparación de los evals.

const DAYS = new Set(["MO", "TU", "WE", "TH", "FR", "SA", "SU"]);
const FREQS = new Set(["DAILY", "WEEKLY", "MONTHLY", "YEARLY"]);
const ALLOWED = new Set(["FREQ", "INTERVAL", "BYDAY", "BYMONTHDAY", "BYMONTH", "COUNT", "UNTIL"]);

function parse(rule: string): Map<string, string> | null {
  let text = rule.trim().toUpperCase();
  if (text.startsWith("RRULE:")) text = text.slice("RRULE:".length);
  if (text === "") return null;
  const parts = new Map<string, string>();
  for (const piece of text.split(";")) {
    const m = /^([A-Z]+)=([A-Z0-9,+-]+)$/.exec(piece);
    if (!m) return null;
    const [, key, value] = m as unknown as [string, string, string];
    if (!ALLOWED.has(key) || parts.has(key)) return null;
    parts.set(key, value);
  }
  return parts;
}

function intIn(value: string, min: number, max: number): boolean {
  if (!/^-?\d+$/.test(value)) return false;
  const n = Number(value);
  return n >= min && n <= max;
}

function validDate(yyyymmdd: string): boolean {
  const m = /^(\d{4})(\d{2})(\d{2})$/.exec(yyyymmdd);
  if (!m) return false;
  const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const date = new Date(Date.UTC(y, mo - 1, d));
  return date.getUTCFullYear() === y && date.getUTCMonth() === mo - 1 && date.getUTCDate() === d;
}

function isValid(parts: Map<string, string>): boolean {
  const freq = parts.get("FREQ");
  if (!freq || !FREQS.has(freq)) return false;
  const interval = parts.get("INTERVAL");
  if (interval !== undefined && !intIn(interval, 1, 99)) return false;
  const byday = parts.get("BYDAY");
  if (byday !== undefined) {
    for (const d of byday.split(",")) {
      const m = /^([+-]?\d{1,2})?([A-Z]{2})$/.exec(d);
      if (!m || !DAYS.has(m[2]!)) return false;
      if (m[1] !== undefined) {
        // El prefijo numérico ("-1FR", "2TU") solo tiene sentido en reglas mensuales.
        if (freq !== "MONTHLY") return false;
        const n = Number(m[1]);
        if (n === 0 || n < -5 || n > 5) return false;
      }
    }
  }
  const bymonthday = parts.get("BYMONTHDAY");
  if (bymonthday !== undefined) {
    for (const d of bymonthday.split(",")) {
      if (!(d === "-1" || intIn(d, 1, 31))) return false;
    }
  }
  const bymonth = parts.get("BYMONTH");
  if (bymonth !== undefined) {
    for (const m of bymonth.split(",")) if (!intIn(m, 1, 12)) return false;
  }
  const count = parts.get("COUNT");
  const until = parts.get("UNTIL");
  if (count !== undefined && until !== undefined) return false;
  if (count !== undefined && !intIn(count, 1, 999)) return false;
  if (until !== undefined && !validDate(until)) return false;
  return true;
}

export function validateRRule(rule: string): boolean {
  const parts = parse(rule);
  return parts !== null && isValid(parts);
}

/** Forma canónica: mayúsculas, sin "RRULE:", sin INTERVAL=1 y partes en orden alfabético. */
export function normalizeRRule(rule: string): string {
  const parts = parse(rule);
  if (!parts || !isValid(parts)) throw new Error("RRULE inválida");
  if (parts.get("INTERVAL") === "1") parts.delete("INTERVAL");
  return [...parts.entries()]
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([k, v]) => `${k}=${v}`)
    .join(";");
}
