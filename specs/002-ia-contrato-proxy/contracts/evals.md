# Contrato: evals de interpretación

Es la herramienta de línea de comandos en `proxy/evals/`. Los datos de cada caso y del informe
están en [data-model.md](../data-model.md) (CasoEval, InformeEval).

## Archivos

| Ruta | ¿En git? | Contenido |
|---|---|---|
| `proxy/evals/casos.json` | Sí | 52 casos sintéticos en español colombiano, 2 de ellos con instrucciones metidas en la nota |
| `proxy/evals/data/casos-reales.json` | **No** (ignorado) | Opcional: frases reales del usuario |
| `proxy/evals/data/informes/<fecha>-<proveedor>-<modelo>.{json,md}` | **No** (ignorado) | Informes de cada ronda |
| `.env` (raíz) | **No** (ignorado) | Claves de los proveedores, `APP_TOKEN` y `ENTORNO=local` para la copia local ([research.md R14](../research.md)) |

Formato de `casos.json`: `{ "version": 1, "casos": CasoEval[] }`.

## Ejecución

1. En una terminal, la copia local del servicio con el proveedor que se va a medir:
   ```
   cd proxy
   npm run dev -- --var PROVIDER:anthropic --var MODEL:claude-haiku-5-5
   ```
   `npm run dev` revisa el `.env` de la raíz sin mostrar valores y corre
   `wrangler dev --ip 127.0.0.1 --env-file ../.env`.
2. En otra terminal:
   ```
   cd proxy
   npm run eval -- --casos evals/casos.json --ejecuciones 3 --url http://localhost:8787
   ```

**Opciones de `npm run eval`:**
- `--casos` (por defecto `evals/casos.json`);
- `--ejecuciones` (por defecto 3, mínimo 3 para SC-001);
- `--url` (por defecto `http://localhost:8787`);
- `--solo <id,…>` para repetir casos concretos;
- `--esfuerzo` (por defecto `low`): solo se anota en el informe; el esfuerzo real lo fija el adaptador.

El proveedor y el modelo del informe salen de `meta` de las respuestas. En consola solo se muestran números; las frases quedan en el informe, dentro de `evals/data/`, que git ignora.

**Seguridad de `--url`:** el script **rechaza** cualquier URL que no sea `localhost` o
`127.0.0.1`, para no gastar el cupo del servicio publicado (FR-021).

**Concurrencia:** como máximo 4 peticiones a la vez. Así la ronda tarda unos minutos y no satura al
proveedor.

## Puntaje (FR-020, FR-022)

- **Emparejamiento de operaciones:** se emparejan las esperadas con las obtenidas por la mejor
  coincidencia, sin importar el orden. Coincidencia = mismo `tipo` y, después, la mayor cantidad de
  campos clave iguales.
- **Acierto de una ejecución:** se cumplen las tres condiciones:
  - mismo número de operaciones;
  - la marca `incompleta` coincide;
  - cada pareja coincide en `tipo`, `monto`, `cuenta`, `cuenta_destino`, `categoria`,
    `categoria_nueva`, `fecha`, `hora`, `recurrencia` y en el **conjunto** de `faltantes`.
- **Comparación de texto:** `cuenta` y `categoria` se comparan sin distinguir mayúsculas.
  `descripcion` y `confianza` no se comparan.
- **Categoría nueva:** si lo esperado tiene `categoria_nueva: true`, basta con que lo obtenido
  también la tenga en `true` con algún nombre. El nombre es texto libre ("Regalos" o "Regalo"),
  como la descripción.
- **Recurrencia:** las reglas se comparan normalizadas: partes en orden alfabético y sin
  `INTERVAL=1`, que es el valor por defecto.
- **Autoguardado incorrecto:** una operación obtenida con `confianza ≥ 0,85`, `faltantes` vacío y
  `incompleta` en `false` que no tiene pareja o cuya pareja difiere en algún campo clave. El
  porcentaje se calcula sobre el total de operaciones obtenidas.
- **Error de servicio (502/503):** cuenta como fallo de la ejecución y no como autoguardado.
- **Costo:** tokens de entrada y salida informados por el proveedor, multiplicados por el precio
  configurado en `evals/precios.json`. Ese archivo va en git y se actualiza a mano.

## Informe

- **Encabezado:** proveedor, modelo, esfuerzo, fecha, número de casos y ejecuciones, y
  **APROBADO** o **NO APROBADO**.
- **Tabla de métricas:** aciertos, autoguardados incorrectos, estabilidad, errores de servicio,
  latencia p50, p95 y máxima, y costo por nota.
- **Fallos por campo:** conteo de cada campo que falló.
- **Detalle por caso:** solo los que fallaron, con la diferencia entre lo esperado y lo obtenido.

**Salida del script:** termina con código 0 si la ronda aprobó y con 1 si no. Así se puede usar
como puerta antes de desplegar un cambio de instrucciones o de modelo (US2-3).
