// Reglas que el esquema no puede expresar porque dependen de la petición (data-model.md
// Operacion, FR-003, FR-004, FR-007). Los mensajes de error nunca repiten valores de la
// petición ni de la respuesta: solo nombran la operación y el campo (FR-014).
import type { CampoFaltante, Interpretacion, Operacion, Tipo } from "./interpretation.js";
import { MAX_OPERACIONES } from "./interpretation.js";
import type { Peticion } from "./request.js";
import { normalizeRRule, validateRRule } from "./rrule.js";

type CampoRequerido = Exclude<CampoFaltante, "recurrencia">;

const REQUERIDOS: Record<Tipo, CampoRequerido[]> = {
  gasto: ["monto", "cuenta", "categoria", "fecha"],
  ingreso: ["monto", "cuenta", "categoria", "fecha"],
  transferencia: ["monto", "cuenta", "cuenta_destino", "fecha"],
  recordatorio: ["descripcion", "fecha"],
  nota: [],
};

const DEBEN_SER_NULOS: Record<Tipo, Array<keyof Operacion>> = {
  gasto: ["cuenta_destino", "hora"],
  ingreso: ["cuenta_destino", "hora"],
  transferencia: ["categoria", "hora"],
  recordatorio: ["cuenta", "cuenta_destino", "categoria"],
  nota: ["monto", "cuenta", "cuenta_destino", "categoria", "hora", "recurrencia"],
};

export interface BusinessRulesResult {
  /** Interpretación con nombres de cuenta y categoría tal como están en la lista, y RRULE normalizada. */
  interpretacion: Interpretacion;
  errores: string[];
}

function buscar(lista: string[], nombre: string): string | undefined {
  const clave = nombre.trim().toLocaleLowerCase("es");
  return lista.find((x) => x.toLocaleLowerCase("es") === clave);
}

function fechaReal(fecha: string): boolean {
  const [y, m, d] = fecha.split("-").map(Number) as [number, number, number];
  const date = new Date(Date.UTC(y, m - 1, d));
  return date.getUTCFullYear() === y && date.getUTCMonth() === m - 1 && date.getUTCDate() === d;
}

function horaReal(hora: string): boolean {
  const [h, m] = hora.split(":").map(Number) as [number, number];
  return h >= 0 && h <= 23 && m >= 0 && m <= 59;
}

function valorDe(op: Operacion, campo: CampoFaltante): unknown {
  return op[campo];
}

export function applyBusinessRules(interp: Interpretacion, pet: Peticion): BusinessRulesResult {
  const errores: string[] = [];
  const operaciones = interp.operaciones.map((original, i) => {
    const op: Operacion = { ...original, faltantes: [...original.faltantes] };
    const n = `operación ${i + 1}`;
    const err = (msg: string) => errores.push(`${n}: ${msg}`);

    // Cuentas (FR-007): nunca fuera de la lista.
    if (op.cuenta !== null) {
      const exacta = buscar(pet.cuentas, op.cuenta);
      if (exacta === undefined) err("cuenta no está en la lista de cuentas; si no se dijo una cuenta de la lista, usa null y agrega \"cuenta\" a faltantes");
      else op.cuenta = exacta;
    }
    if (op.cuenta_destino !== null) {
      if (op.tipo !== "transferencia") {
        err("cuenta_destino solo se usa en transferencias");
      } else {
        const exacta = buscar(pet.cuentas, op.cuenta_destino);
        if (exacta === undefined) err("cuenta_destino no está en la lista de cuentas; usa null y agrega \"cuenta_destino\" a faltantes");
        else {
          op.cuenta_destino = exacta;
          if (op.cuenta !== null && exacta === op.cuenta) err("cuenta_destino debe ser distinta de cuenta");
        }
      }
    }

    // Categoría (FR-007).
    if (op.categoria === null) {
      if (op.categoria_nueva) err("categoria_nueva debe ser false cuando categoria es null");
    } else {
      const exacta = buscar(pet.categorias, op.categoria);
      if (op.categoria_nueva) {
        if (exacta !== undefined) err("categoria_nueva debe ser false porque la categoría ya está en la lista");
        else op.categoria = op.categoria.trim();
      } else if (exacta === undefined) {
        err("categoria no está en la lista; usa categoria_nueva true para proponer una nueva");
      } else {
        op.categoria = exacta;
      }
    }

    // Fecha, hora y recurrencia.
    if (op.fecha !== null && !fechaReal(op.fecha)) err("fecha no existe en el calendario");
    if (op.hora !== null && !horaReal(op.hora)) err("hora no es válida (HH:mm de 00:00 a 23:59)");
    if (op.recurrencia !== null) {
      if (!validateRRule(op.recurrencia)) err("recurrencia no cumple el subconjunto de RRULE permitido");
      else op.recurrencia = normalizeRRule(op.recurrencia);
    }

    // Campos que deben ser null según el tipo (FR-004).
    for (const campo of DEBEN_SER_NULOS[op.tipo]) {
      if (op[campo] !== null) err(`${campo} debe ser null en una operación de tipo ${op.tipo}`);
    }
    if ((op.tipo === "transferencia" || op.tipo === "recordatorio" || op.tipo === "nota") && op.categoria_nueva) {
      err(`categoria_nueva debe ser false en una operación de tipo ${op.tipo}`);
    }

    // Coherencia de faltantes en los dos sentidos.
    const vistos = new Set<CampoFaltante>();
    for (const f of op.faltantes) {
      if (vistos.has(f)) err(`faltantes repite "${f}"`);
      vistos.add(f);
      if (valorDe(op, f) !== null) err(`"${f}" está en faltantes pero tiene valor`);
    }
    for (const campo of REQUERIDOS[op.tipo]) {
      if (valorDe(op, campo) === null && !vistos.has(campo)) {
        err(`${campo} es requerido en ${op.tipo}: si no se dijo, agrégalo a faltantes`);
      }
    }
    return op;
  });

  if (interp.incompleta && interp.operaciones.length < MAX_OPERACIONES) {
    errores.push(`incompleta solo puede ser true cuando hay ${MAX_OPERACIONES} operaciones`);
  }

  return { interpretacion: { ...interp, operaciones }, errores };
}
