# Contrato: pantallas (feature 2b)

Los textos van en español y los identificadores de código en inglés.

## Pantalla principal

- **Barra superior:** tres pestañas y el ícono de Ajustes.
  - **Bandeja:** como en la feature 1, más una etiqueta de estado por nota (FR-016):
    "Pendiente", "Interpretando…", "Se interpretará más tarde" (con hora o fecha), "Sin
    transcripción", "No se pudo interpretar" (botón "Volver a interpretar") o "Sin interpretar"
    (notas anteriores, botón "Interpretar"). Con 2 o más fallidas, arriba aparece "Reintentar
    todas".
  - **Por revisar (n):** el contador muestra las operaciones `PENDING_REVIEW`. Cada elemento
    muestra la transcripción, el resumen y los campos faltantes resaltados.
  - **Registradas:** las operaciones `AUTO_UNREVIEWED` (con el sello "Sin revisar") y
    `ACCEPTED`, de la más reciente a la más antigua, con el filtro "Notas" apagado.
- **Barra de captura:** grabar y teclado, siempre visible en las tres pestañas (FR-024).
- **Sin configurar:** si falta el token o la URL, la Bandeja muestra "Interpretación no
  configurada".

## Tarjeta de operación

- **Arriba:** la transcripción y el botón para reproducir el audio mientras exista (FR-012).
- **Campos editables:** tipo, monto (con `AmountParser` para lo que se escriba), cuenta y cuenta
  destino (selectores con la lista), categoría (selector o "nueva"), fecha, hora y descripción.
- **Acciones:** Confirmar (valida según FR-011), Descartar y Devolver a revisión.
- **Volver a interpretar** (en el menú de la nota): si hay operaciones aceptadas o corregidas,
  pide confirmar con "Se reemplazarán las operaciones de esta nota, incluidas tus correcciones".
- **Al terminar una interpretación con la app abierta:** se abre la tarjeta de su primera
  operación autoguardada, o de la primera por revisar si no hay autoguardadas (FR-015). Es una
  hoja inferior que se cierra deslizándola; no se abre mientras se graba o se escribe (espera a
  que termine) y nunca tapa la barra de captura.

## Ajustes → Cuentas y categorías

- Dos listas, cada una con "Agregar", renombrar al tocar y quitar con confirmación.
- **Errores:** "Ya existe" o "Máximo 40 caracteres", y el botón Agregar se desactiva al llegar a
  50 cuentas o 100 categorías.

## Notificaciones

| Caso | Título | Texto | Acciones |
|---|---|---|---|
| Una nota | "Gasto registrado" (o según el tipo) | "$20.000 · Nequi · Comida" (+ "y 1 más" si hay varias operaciones) | Deshacer, Editar |
| Agrupada | "4 operaciones registradas" | "Total $85.000" | Ninguna; tocarla abre "Registradas" |
