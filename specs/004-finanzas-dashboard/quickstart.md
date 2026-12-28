# Quickstart: verificar Finanzas y dashboard

## En la PC

```bash
./gradlew --console=plain :shared:testAndroidHostTest   # incluye finance/ y MigrationV4Test
./gradlew --console=plain :androidApp:assembleDebug
```

Esperado: todas las pruebas pasan, incluidos los casos de `contracts/money-rules.md`.

## En el teléfono

Instalar encima de la versión 0.3.0 para conservar las notas:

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
10. **Categorías y moneda**: dictar "pagué 80 mil del gimnasio con Nequi" y aceptar la categoría nueva
    "Gimnasio" → queda en Ajustes con tipo gasto y color; borrar una categoría con movimientos pide
    otra a la que pasarlos; en Ajustes → Moneda, COP aparece fija.
