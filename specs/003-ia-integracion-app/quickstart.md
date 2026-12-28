# Quickstart: Interpretación con IA en la app (feature 2b)

## 1. Requisitos

- El Worker de la feature 2a publicado en `https://notasvoz-proxy.notasflash.workers.dev`.
- El teléfono con Android 13 o superior, conectado por USB, como en la feature 1.

## 2. Configurar el token (solo en tu PC)

Agrega estas dos líneas a `local.properties` (en la raíz; git lo ignora). El token es el mismo
`APP_TOKEN_PRODUCCION` de tu `.env`: cópialo **en tu editor**, nunca por el chat.

```properties
notasvoz.proxyUrl=https://notasvoz-proxy.notasflash.workers.dev/v1/interpretar
notasvoz.appToken=<el valor de APP_TOKEN_PRODUCCION>
```

Sin estas líneas la app compila igual, pero muestra "Interpretación no configurada". Así compila
el CI.

## 3. Pruebas automáticas

```bash
./gradlew :shared:testAndroidHostTest :androidApp:assembleDebug
```

Cubren la cola, los reintentos y el tope de 3, la validación del contrato, las reglas de
autoguardado, la agrupación de notificaciones, las cuentas y categorías y la migración 2 → 3.

Para instalar en el teléfono conservando las notas (corre la migración al abrir):

```bash
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

Tras "Forzar detención" desde Ajustes de Android, la cola espera hasta que abras la app: es una
pausa de Android, no un fallo.

## 4. Lista de verificación en el teléfono (Principio VII)

Cada prueba gasta cupo real del Worker (60 notas al día). Esta lista usa unas 25.

- [ ] **Con red (SC-001):** "gasté 20 mil en almuerzo con Nequi" aparece en "Registradas" en
  menos de 10 s, con la marca "Sin revisar".
- [ ] **Por revisar:** "gasté 20 mil" (sin cuenta) va a "Por revisar" con "Cuenta" resaltada.
  Al completarla y confirmar, pasa a "Registradas".
- [ ] **Sin red (US1, SC-002):** en modo avión, dicta 3 notas; quedan como "Pendiente". Al
  quitar el modo avión, con la app cerrada, en menos de 1 minuto están interpretadas.
- [ ] **Cierre forzado y reinicio (SC-003):** 10 veces cada caso: dicta 2 notas en modo avión,
  fuerza el cierre de la app (o reinicia el teléfono) y quita el modo avión. A los 5 minutos
  ninguna nota sigue pendiente. Tras "Forzar detención", abre la app una vez (supuesto de la spec).
- [ ] **Notas anteriores (FR-026):** tras instalar esta versión, las notas viejas muestran "Sin
  interpretar" y no gastan cupo; "Interpretar" envía solo esa nota.
- [ ] **Reintentar todas:** con 2 notas en "No se pudo interpretar" (por ejemplo, con un token
  incorrecto en una compilación de prueba), aparece "Reintentar todas".
- [ ] **Notificación individual:** con la app en segundo plano, una nota clara genera la
  notificación con Deshacer y Editar. Deshacer la manda a "Por revisar"; Editar abre su tarjeta.
- [ ] **Agrupada:** dicta 3 notas en modo avión y luego quita el modo avión con la app cerrada;
  llega una sola notificación "3 operaciones registradas · Total …".
- [ ] **Tipo nota:** "idea: vender las camisetas viejas" no notifica y solo aparece en
  "Registradas" con el filtro "Notas".
- [ ] **Permiso negado:** niega las notificaciones; las operaciones siguen en "Registradas".
- [ ] **Ajustes:** agrega la cuenta "Lulo"; "pagué 30 mil con lulo" sale con la cuenta Lulo.
  Agregar "nequi" se rechaza con "Ya existe".
- [ ] **Volver a interpretar:** edita la transcripción de una nota ya interpretada; aparece
  "Volver a interpretar" y reemplaza la interpretación.
- [ ] **Sin transcripción:** una nota de voz sin texto no se envía; al escribirle texto, se
  interpreta.
- [ ] **Captura (SC-004):** con la app abierta en cualquier pestaña, grabar una nota sigue
  tomando menos de 3 s.
- [ ] **Registros (SC-007):** `adb logcat | grep -i notasvoz` no muestra transcripciones, montos
  ni el token.

Los resultados se anotan en `verificacion-dispositivo.md`.
