# Contrato: `POST /v1/interpretar`

Es el único endpoint del servicio. Lo consumirá la app en la feature 2b. Los campos y las reglas
están en [data-model.md](../data-model.md); aquí va la forma HTTP.

## Petición

```http
POST /v1/interpretar
Authorization: Bearer <APP_TOKEN>
Content-Type: application/json
```

```json
{
  "transcripcion": "gasté 120 mil en un maletín para la universidad con nequi",
  "ahora": "2026-12-11T15:00:00-05:00",
  "zona_horaria": "America/Bogota",
  "cuentas": ["NEQUI", "Efectivo", "Bancolombia"],
  "categorias": ["Universidad", "Comida", "Transporte"]
}
```

- **Cuerpo:** máximo 16 KB. Uno más grande → `peticion_invalida` sin leerlo completo.
- **Otras rutas o métodos:** 404 o 405 con el mismo formato de error, código `peticion_invalida`.

## Orden de procesamiento

El orden es normativo y lo verifican las pruebas:

0. **Transporte.** En producción, una petición por HTTP sin cifrar → 400 `peticion_invalida`.
   `OPTIONS` → 405; el servicio nunca envía encabezados `Access-Control-*` (sin CORS).
1. **Autorización.** Si falla → 401. No lee el cuerpo, no reserva cupo y no llama al proveedor.
2. **Configuración.** Si no es válida → 500 `configuracion_invalida`.
3. **Validación de la petición.** Si no es válida → 400. No reserva cupo.
4. **Reserva de cupo** (minuto, día y mes). Si algún contador está en su tope → 429. No llama al
   proveedor. Si el contador falla o no responde → 503 `proveedor_no_disponible`, sin llamar al
   proveedor.
5. **Llamada al proveedor, validación y, si hace falta, un reintento.** El plazo total es de 15 s.
6. **Respuesta.** 200, o 502 o 503. El cupo reservado en el paso 4 no se devuelve.

## Respuesta 200

```json
{
  "interpretacion": {
    "operaciones": [
      {
        "tipo": "gasto",
        "monto": 120000,
        "cuenta": "NEQUI",
        "cuenta_destino": null,
        "categoria": "Universidad",
        "categoria_nueva": false,
        "descripcion": "Maletín para la universidad",
        "fecha": "2026-12-11",
        "hora": null,
        "recurrencia": null,
        "confianza": 0.95,
        "faltantes": []
      }
    ],
    "incompleta": false
  },
  "meta": {
    "proveedor": "anthropic",
    "modelo": "claude-haiku-5-5",
    "version_contrato": 1,
    "tokens_entrada": 1450,
    "tokens_salida": 210
  }
}
```

`meta` sirve para depurar y para los evals, que calculan el costo con los tokens. No contiene
contenido de la nota. La app no debe tomar decisiones con él.

### Ejemplo con varias operaciones

Para la nota "pagué 50 mil del gas con efectivo y recuérdame pagar la luz el viernes", con
`ahora` en el miércoles 2026-12-09, el servicio devuelve dos operaciones:

- **Un gasto:** 50000 en Efectivo, sin categoría reconocida.
  - O la categoría `Servicios`, si está en la lista.
  - O una categoría nueva marcada con `categoria_nueva: true`.
- **Un recordatorio:** fecha `2026-12-11` y hora `null`, porque la nota no dijo hora.

## Errores

Todos tienen el mismo cuerpo:

```json
{ "error": { "codigo": "limite_alcanzado", "mensaje": "Se alcanzó el límite de uso.", "reintentable": true, "retry_after_s": 37 } }
```

| HTTP | `codigo` | `reintentable` | Notas |
|---|---|---|---|
| 400 | `peticion_invalida` | false | No descuenta cupo |
| 401 | `no_autorizado` | false | No descuenta cupo |
| 404 / 405 | `peticion_invalida` | false | Ruta o método desconocido |
| 429 | `limite_alcanzado` | true | Incluye `retry_after_s` y el encabezado `Retry-After` |
| 500 | `configuracion_invalida` | false | No expone qué secreto falta |
| 500 | `error_interno` | true | Error no previsto; mensaje fijo, sin detalles internos |
| 502 | `interpretacion_invalida` | true | La IA falló la validación dos veces. Ya descontó cupo |
| 503 | `proveedor_no_disponible` | true | Timeout, red o error del proveedor: ya descontó cupo. Contador de uso caído: no descontó |

**Mensajes:** son textos fijos en español, uno por código. Nunca incluyen la transcripción, las
listas ni la respuesta del proveedor.

## Garantías

- Toda respuesta 200 cumple el esquema y las reglas de negocio de
  [data-model.md](../data-model.md) (SC-003).
- **Mismo formato para ambos proveedores:** la forma de la respuesta no depende del proveedor
  configurado (FR-010).
- **Compatibilidad:** un cambio incompatible del contrato crea `/v2`. `/v1` se mantiene mientras
  haya una versión de la app que lo use.
