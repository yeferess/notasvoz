import { defineConfig } from "vitest/config";
import { cloudflareTest } from "@cloudflare/vitest-plugin";

// Las pruebas corren dentro del runtime real de Workers con valores ficticios.
// Nunca se usan claves reales en las pruebas ni en el CI.
export default defineConfig({
  plugins: [
    cloudflareTest({
      wrangler: { configPath: "./wrangler.jsonc" },
      miniflare: {
        bindings: {
          APP_TOKEN: "token-de-prueba-0123456789abcdefghijklmnopqrstuv",
          ANTHROPIC_API_KEY: "clave-ficticia-anthropic",
          OPENAI_API_KEY: "clave-ficticia-openai",
          ENTORNO: "produccion",
        },
      },
    }),
  ],
  test: {
    include: ["test/**/*.test.ts", "evals/**/*.test.ts"],
    // El SDK de Anthropic importa `standardwebhooks` con rutas CommonJS que el runtime de pruebas
    // no resuelve solo; se empaqueta con Vite (problema conocido de la integración de Workers).
    deps: { optimizer: { ssr: { enabled: true, include: ["standardwebhooks"] } } },
  },
});
