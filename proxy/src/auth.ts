// Autorización con token compartido (FR-017; research R8). Compara SHA-256 de ambos lados en
// tiempo constante; nunca registra el valor del token.

const encoder = new TextEncoder();

async function sha256(text: string): Promise<Uint8Array> {
  return new Uint8Array(await crypto.subtle.digest("SHA-256", encoder.encode(text)));
}

function iguales(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i]! ^ b[i]!;
  return diff === 0;
}

/** Verdadero solo si el encabezado es exactamente `Bearer <token>` con el token configurado. */
export async function isAuthorized(header: string | null, token: string | undefined): Promise<boolean> {
  if (!token) return false;
  const recibido = header !== null && header.startsWith("Bearer ") ? header.slice("Bearer ".length) : "";
  // Siempre se calcula el hash, haya o no token, para no revelar por tiempos qué falló.
  const [h1, h2] = await Promise.all([sha256(recibido), sha256(token)]);
  return recibido.length > 0 && iguales(h1, h2);
}
