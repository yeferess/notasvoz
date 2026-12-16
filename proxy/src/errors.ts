// Errores de FR-013 (data-model.md ErrorInterpretacion.codigo). Los mensajes son textos fijos:
// nunca llevan datos de la petición ni de la respuesta del proveedor (FR-014).

export type ErrorCode =
  | "no_autorizado"
  | "limite_alcanzado"
  | "peticion_invalida"
  | "interpretacion_invalida"
  | "proveedor_no_disponible"
  | "configuracion_invalida"
  | "error_interno";

interface ErrorDef {
  status: number;
  reintentable: boolean;
  mensaje: string;
}

const ERRORS: Record<ErrorCode, ErrorDef> = {
  no_autorizado: { status: 401, reintentable: false, mensaje: "No autorizado." },
  limite_alcanzado: { status: 429, reintentable: true, mensaje: "Se alcanzó el límite de uso." },
  peticion_invalida: { status: 400, reintentable: false, mensaje: "La petición no es válida." },
  interpretacion_invalida: {
    status: 502,
    reintentable: true,
    mensaje: "No se obtuvo una interpretación válida.",
  },
  proveedor_no_disponible: {
    status: 503,
    reintentable: true,
    mensaje: "El servicio de interpretación no está disponible en este momento.",
  },
  configuracion_invalida: {
    status: 500,
    reintentable: false,
    mensaje: "El servicio no está configurado correctamente.",
  },
  error_interno: { status: 500, reintentable: true, mensaje: "Error interno del servicio." },
};

/** Error con un código del contrato. `message` es siempre el texto fijo del código. */
export class ServiceError extends Error {
  constructor(
    readonly codigo: ErrorCode,
    readonly options: {
      retryAfterS?: number;
      status?: number;
      /** Tokens ya gastados con el proveedor (solo para el registro). */
      tokensEntrada?: number;
      tokensSalida?: number;
      /** Clase del error original (solo para el registro). */
      claseError?: string;
    } = {},
  ) {
    super(ERRORS[codigo].mensaje);
    this.name = "ServiceError";
  }
}

export function errorStatus(codigo: ErrorCode): number {
  return ERRORS[codigo].status;
}

export function errorResponse(error: ServiceError): Response {
  const def = ERRORS[error.codigo];
  const body: Record<string, unknown> = {
    codigo: error.codigo,
    mensaje: def.mensaje,
    reintentable: def.reintentable,
  };
  const headers = new Headers({ "content-type": "application/json; charset=utf-8" });
  if (error.codigo === "limite_alcanzado" && error.options.retryAfterS !== undefined) {
    const retry = Math.max(1, Math.ceil(error.options.retryAfterS));
    body.retry_after_s = retry;
    headers.set("retry-after", String(retry));
  }
  return new Response(JSON.stringify({ error: body }), {
    status: error.options.status ?? def.status,
    headers,
  });
}
