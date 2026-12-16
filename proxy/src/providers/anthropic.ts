// Adaptador de Anthropic (research R2). API tomada de la guía TypeScript de la skill claude-api:
// salida estructurada con `output_config.format` a partir del esquema Zod (zodOutputFormat),
// esfuerzo bajo, sin prefill y sin reintentos internos del SDK.
import Anthropic from "@anthropic-ai/sdk";
import { zodOutputFormat } from "@anthropic-ai/sdk/helpers/zod";
import { InterpretacionSchema } from "../contract/interpretation.js";
import {
  ProviderUnavailableError,
  type InterpretationProvider,
  type ProviderRequest,
  type ProviderResult,
} from "./provider.js";

const FORMAT = zodOutputFormat(InterpretacionSchema);
const OUTPUT_FORMAT = { type: FORMAT.type, schema: FORMAT.schema };

export class AnthropicProvider implements InterpretationProvider {
  readonly nombre = "anthropic";
  private readonly client: Anthropic;

  constructor(
    apiKey: string,
    readonly modelo: string,
  ) {
    this.client = new Anthropic({ apiKey, maxRetries: 0 });
  }

  async interpretar(req: ProviderRequest): Promise<ProviderResult> {
    let message: Anthropic.Message;
    try {
      message = await this.client.messages.create(
        {
          model: this.modelo,
          max_tokens: 4096,
          system: req.instrucciones,
          messages: [{ role: "user", content: req.mensaje }],
          output_config: { effort: "low", format: OUTPUT_FORMAT },
        },
        { signal: req.signal },
      );
    } catch (e) {
      throw mapError(e);
    }

    const tokensEntrada = message.usage.input_tokens;
    const tokensSalida = message.usage.output_tokens;
    // Rechazo de seguridad o salida cortada: la salida no se usa (cuenta como inválida).
    if (message.stop_reason !== "end_turn") return { salida: undefined, tokensEntrada, tokensSalida };

    const texto = message.content
      .filter((b): b is Anthropic.TextBlock => b.type === "text")
      .map((b) => b.text)
      .join("");
    let salida: unknown;
    try {
      salida = JSON.parse(texto);
    } catch {
      salida = undefined;
    }
    return { salida, tokensEntrada, tokensSalida };
  }
}

/**
 * Tiempo agotado, red, 5xx, 429, falta de saldo o clave rechazada → proveedor no disponible
 * (FR-012). Se conserva solo la clase y el código HTTP, nunca el mensaje.
 * Una petición rechazada por mal formada (400) es un fallo nuestro: se propaga como error interno.
 */
function mapError(e: unknown): unknown {
  if (e instanceof Anthropic.APIUserAbortError) return new ProviderUnavailableError("TimeoutError");
  if (e instanceof Anthropic.APIConnectionError) return new ProviderUnavailableError(e.constructor.name);
  if (e instanceof Anthropic.APIError) {
    const status = e.status;
    if (status === 400 || status === 404 || status === 413 || status === 422) return e;
    return new ProviderUnavailableError(e.constructor.name, status);
  }
  if (e instanceof Error && (e.name === "AbortError" || e.name === "TimeoutError")) {
    return new ProviderUnavailableError("TimeoutError");
  }
  return e;
}
