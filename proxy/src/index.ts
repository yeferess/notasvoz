// Punto de entrada del Worker de NotasVoz. Solo exporta el handler y la clase del Durable Object:
// el runtime de Workers no admite otras exportaciones en el módulo principal.
import type { Env } from "./config.js";
import { handle } from "./handler.js";

export { UsageLimiter } from "./limiter.js";

export default {
  fetch(request: Request, env: Env): Promise<Response> {
    return handle(request, env);
  },
} satisfies ExportedHandler<Env>;
