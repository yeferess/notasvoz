# Quickstart: verificar Finanzas y dashboard

## En la PC

```bash
./gradlew --console=plain :shared:testAndroidHostTest   # incluye finance/ y MigrationV4Test
./gradlew --console=plain :androidApp:assembleDebug
```

Esperado: todas las pruebas pasan, incluidos los casos de `contracts/money-rules.md`.

## En el teléfono

Instalar encima de la versión 0.3.0 para conservar las notas (la base pasa a la versión 5: movimientos,
presupuestos y hora por defecto en las operaciones):

```bash
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

1. **Migración (SC-004)**: las operaciones registradas antes aparecen en Movimientos; Bandeja y Por
   revisar siguen iguales; la moneda es COP sin preguntar.
2. **Saldos iniciales**: en Ajustes → Cuentas, Nequi = $100.000. Dictar "pagué 15 mil de taxi con
   Nequi" → Nequi $85.000 en Inicio en menos de 1 s (SC-002).
3. **Corregir y descartar**: corregir a 20 mil → $80.000; descartar → $100.000.
4. **Transferencia**: "le pasé 50 mil de Bancolombia a Nequi" → total sin cambio; gastos del mes
   sin cambio.
5. **Ajuste**: Nequi a $90.000 desde el formulario → movimiento de ajuste y saldo $90.000.
6. **Presupuesto**: Comida $100.000; gastos hasta 69, 70, 91 y 101 mil → verde, amarillo, rojo,
   excedido.
7. **Periodos**: ‹ a noviembre y vista Año; cifras coherentes con los movimientos.
8. **Fecha de la nota (FR-022)**: sin red, dictar "ayer gasté 10 mil en almuerzo"; activar la red
   al día siguiente → el movimiento queda con la fecha de ayer respecto a la nota.
9. **Captura**: la barra está en las cuatro pestañas; grabar sigue tomando < 3 s (SC-005).
10. **Categorías y moneda**: dictar una frase sin categoría que encaje, por ejemplo "vendí unos audífonos
    en 120 mil y me los pagaron a Nequi" ("gimnasio" suele caer en Entretenimiento) → va a Por revisar
    con "Categoría (nueva)"; al confirmar queda en Ajustes con el tipo de la operación y el siguiente
    color libre. Borrar una categoría con movimientos pide otra a la que pasarlos. En Ajustes → Moneda,
    COP aparece fija.
11. **Hora por defecto**: dictar "pagué 8 mil de un tinto con Nequi" y abrir el movimiento → la hora es
    la de la nota y se puede cambiar. Con "ayer…" la hora queda vacía; los recordatorios no se tocan.
12. **Tarjeta de crédito**: con la cuenta Nu en negativo (deuda), "pagué 100 mil de la tarjeta Nu desde
    Bancolombia" → transferencia Bancolombia → Nu, la deuda baja y los gastos del mes no cambian. Sin
    decir desde qué cuenta, va a Por revisar con "Falta: cuenta". "Compré … con la tarjeta Nu" es un
    gasto de Nu (la deuda sube).
