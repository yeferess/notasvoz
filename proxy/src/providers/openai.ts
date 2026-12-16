// Adaptador de OpenAI (US3; verificado en T038, research R3): Responses API con Structured
// Outputs estrictos generados desde el mismo esquema Zod, esfuerzo bajo y sin reintentos del SDK.
import OpenAI from "openai";
import { zodTextFormat } from "openai/helpers/zod";
import { InterpretacionSchema } from "../contract/interpretation.js";
import {
  ProviderUnavailableError,
  type InterpretationProvider,
  type ProviderRequest,
  type ProviderResult,
} from "./provider.js";

const FORMAT = zodTextFormat(InterpretacionSchema, "interpretacion");
const TEXT_FORMAT = { type: FORMAT.type, name: FORMAT.name, strict: true, schema: FORMAT.schema };

export class OpenAIProvider implements InterpretationProvider {
  readonly nombre = "openai";
  private readonly client: OpenAI;

  constructor(
    apiKey: string,
    readonly modelo: string,
  ) {
    this.client = new OpenAI({ apiKey, maxRetries: 0 });
  }

  async interpretar(req: ProviderRequest): Promise<ProviderResult> {
    let res: OpenAI.Responses.Response;
    try {
      res = await this.client.responses.create(
        {
          model: this.modelo,
          instructions: req.instrucciones,
          input: req.mensaje,
          reasoning: { effort: "low" },
          max_output_tokens: 4096,
          store: false,
          text: { format: TEXT_FORMAT },
        },
        { signal: req.signal },
      );
    } catch (e) {
      throw mapError(e);
    }
    const tokensEntrada = res.usage?.input_tokens ?? 0;
    const tokensSalida = res.usage?.output_tokens ?? 0;
    // Incompleta (p. ej. sin tokens) o rechazo: la salida no se usa (cuenta como inválida).
    if (res.status !== "completed") return { salida: undefined, tokensEntrada, tokensSalida };
    const rechazo = res.output.some(
      (item) => item.type === "message" && item.content.some((c) => c.type === "refusal"),
    );
    if (rechazo) return { salida: undefined, tokensEntrada, tokensSalida };
    let salida: unknown;
    try {
      salida = JSON.parse(res.output_text);
    } catch {
      salida = undefined;
    }
    return { salida, tokensEntrada, tokensSalida };
  }
}

/** Mismo criterio que el adaptador de Anthropic: solo clase y código HTTP, nunca el mensaje. */
function mapError(e: unknown): unknown {
  if (e instanceof OpenAI.APIUserAbortError) return new ProviderUnavailableError("TimeoutError");
  if (e instanceof OpenAI.APIConnectionError) return new ProviderUnavailableError(e.constructor.name);
  if (e instanceof OpenAI.APIError) {
    const status = e.status;
    if (status === 400 || status === 404 || status === 413 || status === 422) return e;
    return new ProviderUnavailableError(e.constructor.name, status);
  }
  if (e instanceof Error && (e.name === "AbortError" || e.name === "TimeoutError")) {
    return new ProviderUnavailableError("TimeoutError");
  }
  return e;
}
