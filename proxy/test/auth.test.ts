import { describe, expect, it } from "vitest";
import { isAuthorized } from "../src/auth.js";

const TOKEN = "token-de-prueba-0123456789abcdefghijklmnopqrstuv";

describe("autorización con token compartido (FR-017, SC-008)", () => {
  it("acepta exactamente `Bearer <token>`", async () => {
    expect(await isAuthorized(`Bearer ${TOKEN}`, TOKEN)).toBe(true);
  });

  it.each([
    ["sin encabezado", null],
    ["vacío", ""],
    ["sin Bearer", TOKEN],
    ["esquema distinto", `Basic ${TOKEN}`],
    ["Bearer en minúsculas", `bearer ${TOKEN}`],
    ["Bearer sin token", "Bearer "],
    ["mal formado con espacios", `Bearer  ${TOKEN}`],
    ["token incorrecto", "Bearer otro-token-cualquiera-0123456789abcdefghij"],
    ["prefijo del token", `Bearer ${TOKEN.slice(0, 20)}`],
    ["token con sufijo", `Bearer ${TOKEN}x`],
  ])("rechaza: %s", async (_n, header) => {
    expect(await isAuthorized(header, TOKEN)).toBe(false);
  });

  it("tras una rotación, el token anterior deja de servir al instante", async () => {
    const nuevo = "token-rotado-9876543210zyxwvutsrqponmlkjihgfedcba";
    expect(await isAuthorized(`Bearer ${TOKEN}`, nuevo)).toBe(false);
    expect(await isAuthorized(`Bearer ${nuevo}`, nuevo)).toBe(true);
  });

  it("sin token configurado no autoriza nada", async () => {
    expect(await isAuthorized(`Bearer ${TOKEN}`, undefined)).toBe(false);
    expect(await isAuthorized("Bearer ", "")).toBe(false);
  });
});
