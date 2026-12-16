import { describe, expect, it } from "vitest";
import { normalizeRRule, validateRRule } from "../src/contract/rrule.js";

describe("Subconjunto de RRULE (research R6)", () => {
  it.each([
    "FREQ=MONTHLY;BYMONTHDAY=5",
    "FREQ=WEEKLY;BYDAY=MO",
    "FREQ=DAILY;INTERVAL=15",
    "FREQ=MONTHLY;BYDAY=-1FR",
    "FREQ=YEARLY;BYMONTH=12;BYMONTHDAY=25",
    "FREQ=WEEKLY;BYDAY=MO,WE,FR;COUNT=10",
    "FREQ=MONTHLY;BYMONTHDAY=-1;UNTIL=20271231",
    "FREQ=MONTHLY;BYDAY=2TU",
  ])("acepta %s", (r) => {
    expect(validateRRule(r)).toBe(true);
  });

  it.each([
    ["sin FREQ", "BYMONTHDAY=5"],
    ["FREQ desconocida", "FREQ=HOURLY"],
    ["INTERVAL fuera de rango", "FREQ=DAILY;INTERVAL=100"],
    ["INTERVAL cero", "FREQ=DAILY;INTERVAL=0"],
    ["BYDAY inválido", "FREQ=WEEKLY;BYDAY=XX"],
    ["prefijo numérico en semanal", "FREQ=WEEKLY;BYDAY=1MO"],
    ["BYMONTHDAY fuera de rango", "FREQ=MONTHLY;BYMONTHDAY=32"],
    ["BYMONTHDAY -2", "FREQ=MONTHLY;BYMONTHDAY=-2"],
    ["BYMONTH 13", "FREQ=YEARLY;BYMONTH=13"],
    ["COUNT y UNTIL a la vez", "FREQ=DAILY;COUNT=3;UNTIL=20271231"],
    ["COUNT 1000", "FREQ=DAILY;COUNT=1000"],
    ["UNTIL con fecha imposible", "FREQ=DAILY;UNTIL=20270230"],
    ["parte desconocida", "FREQ=DAILY;BYHOUR=9"],
    ["parte repetida", "FREQ=DAILY;FREQ=WEEKLY"],
    ["mal formada", "FREQ=DAILY;;"],
    ["vacía", ""],
  ])("rechaza: %s", (_nombre, r) => {
    expect(validateRRule(r)).toBe(false);
  });

  it("normaliza: partes en orden, mayúsculas, sin INTERVAL=1 ni prefijo RRULE:", () => {
    expect(normalizeRRule("bymonthday=5;freq=monthly;interval=1")).toBe("BYMONTHDAY=5;FREQ=MONTHLY");
    expect(normalizeRRule("RRULE:FREQ=WEEKLY;BYDAY=MO")).toBe("BYDAY=MO;FREQ=WEEKLY");
    expect(normalizeRRule("FREQ=DAILY;INTERVAL=15")).toBe("FREQ=DAILY;INTERVAL=15");
  });
});
