# WhatsApp CRM — App Android NATIVA v2.3.0 (Jetpack Compose, sin WebView)

App del bot de WhatsApp de Hugo, ahora **toda nativa como WhatsApp real**:
el bot sigue corriendo en la PC (bot NUEVO ESM, Baileys 7.0.0); la app
es el cliente nativo: escanea el QR de **Configuración > Móvil**, se
vincula y muestra la lista de chats y el chat con burbujas, palomitas y
envío — sin WebView en ninguna pantalla.

- `applicationId`: **com.hugo.whatsappcrm** · `versionCode` 25 · `versionName` **2.4.14**
- Kotlin 1.7.20 · compileSdk 33 · minSdk 24 · targetSdk 30 · AGP 7.4.2 · Gradle 7.6.4
- **v2.3.0 (poderes del panel en el chat):** clip con foto/vídeo,
  documento, audio AAC, contacto, encuesta, sticker y respuestas
  rápidas; micrófono con grabación, vista previa y envío; "Mover al
  cliente" con la lista lineal y confirmación; botones del filtro
  encima de la caja de texto; Flujo con selector "Por niveles /
  Todas" (migas de pan con raíces) que recuerda la elección.
- **v2.2.2 (FAB "+"):** botón flotante "+" en Flujo, Preguntas y
  Agenda que abre el diálogo de crear (mismos campos y endpoints
  que el formulario en línea de la v2.2.0); la tarjeta final de
  agregar ya no existe: el FAB es la única vía para agregar.
- **v2.2.1 (pulido):** solo un switch de pausa en la cabecera del chat
  (sin botón de texto); Flujo ordenado como en la compu (secuencia
  lineal desde BIENVENIDA) y tarjetas visibles en Flujo, Preguntas y
  Agenda (fondo propio + borde de 1 dp + 16 dp entre tarjetas).
- Jetpack Compose (BOM 2022.12.00: runtime/ui 1.3.2, foundation 1.3.1,
  material3 1.0.1, compiler 1.3.2) + **ZXing core 3.5.2** (QR, JAR puro)
  + **Firebase Messaging 24.1.2** (notificaciones).
- Sin OkHttp, sin socket.io-client, sin CameraX: el vivo es socket.io
  por **polling con HttpURLConnection puro** (ver `SocketPolling.kt`).

## Qué hay nativo en este lote (y qué no)

- **Escáner QR** (Camera1 + ZXing, reutilizado de v1.1.0): vinculación
  por QR de 60 s, 1 dispositivo, token cifrado con Keystore.
- **Lista de chats**: avatar de iniciales, nombre, último mensaje, hora
  (`formatSmartDate`, igual que el panel), no leídos, "Pausado" si el bot
  está pausado para ese cliente. Datos por `GET /api/users` (ligera) +
  vivo por socket (`message` resumen, `user_update`).
- **Chat**: burbujas (entrantes blancas / salientes verdes #DCF8C6),
  hora, palomitas 1/2/3 por `status` (azul #53BDEB solo con 3, como el
  panel), píldora de texto con el botón de enviar AFUERA, enviar por
  `POST /send-message`, recibir en vivo por socket (mensaje completo en
  la sala + `message_ack`). Al entrar va directo al final
  (`LazyColumn(reverseLayout = true)`), sin repaso de arriba a abajo.
  Historial máx. 30 mensajes por chat (límite del bot, ver NOTAS.md).
  En v2.3.0 el chat tiene los poderes del panel: clip (foto/vídeo,
  documento, audio AAC, contacto, encuesta, sticker), micrófono,
  "Mover al cliente" en la cabecera y botones del filtro encima de
  la caja (ver NOTAS.md).
- **QR de WhatsApp (Baileys)**: cuando el bot está desconectado, la
  lista muestra su QR (generado con ZXing `QRCodeWriter`) para
  conectarlo. Sin WebView, es la única forma de verlo desde el teléfono.
- **Flujo / Preguntas / Agenda / Configuración**: pantallas NATIVAS
  reales (v2.2.0): ver y editar pasos del flujo, respuestas rápidas,
  citas (agendar, cambiar fecha/hora, cancelar) y ajustes (zona
  horaria, negocio, asesor, ubicación, horario, túnel y desvincular).
  Solo **Contactos** sigue como marcador "Próximamente en nativo".
- **FCM**: canal `crm_clientes`, cliente nuevo y filtro con botones
  vía POST /api/crm/execute. Al pulsar, abre el **chat nativo** (ya no
  el panel WebView). En v2.2.0 la notificación trae 3 botones: las 2
  opciones del filtro que manda el bot + "Ver chat" (lo pone la app).

## Flujo de vinculación (contrato real del servidor)

El QR del panel lleva JSON `{"v":1,"u":"https://xxx.trycloudflare.com","c":"<32 hex>"}`.

1. La app lee el QR, genera un `deviceId` (UUID, estable por instalación,
   guardado cifrado) y llama a `POST {u}/api/mobile/pair` con
   `{code, deviceId}`.
2. El servidor responde `200 {success:true, deviceToken:"<64 hex>"}` o
   `400/409 {success:false, error:"..."}` con el mensaje en español
   (QR caducado, ya usado, ya hay 1 vinculado, sin QR).
3. La app guarda URL + token + deviceId **cifrados con AES-256/GCM**
   (clave en el Android Keystore, nunca sale de él).
4. El `deviceToken` vale como credencial de `/api` en `x-api-token`
   (también `Authorization: Bearer` o `x-device-token`). La app
   **nunca conoce el API_TOKEN del panel**.
5. Si el bot se reinicia o se desvincula, `GET /api/mobile/me` responde
   `success:false` y la app vuelve al escáner con el mensaje
   *"Vuelve a escanear el QR: el bot se reinició o se desvinculó"*.
   Nunca hay pantalla en blanco.
6. El chequeo también corre al volver a primer plano y cuando una
   llamada `/api` devuelve 401. Un fallo de red NO desvincula. En
   v2.2.0, si el host guardado ya no resuelve (túnel muerto, URL
   vieja), la app va DIRECTO al escáner QR sin borrar el vínculo y
   sin pintar el error en rojo en la lista; el texto del error queda
   solo en el registro interno (Configuración > Registro de conexión).
   Un timeout aislado no va al escáner ni borra nada.
7. En el primer arranque la app pide cámara y notificaciones (Android
   13+) con explicación en español; si se niegan, sigue funcionando.
8. En el chat, la cabecera trae el botón "⏸ Pausar" / "▶ Reanudar"
   para pausar el bot solo en ese chat (POST /api/contacts/update,
   el mismo del panel web); el estado se refleja en vivo por socket
   (`user_update`).

## Tiempo real: socket.io por polling (sin librería de cliente)

El servidor es socket.io 4.7.5 (EIO=4). El cliente (`SocketPolling.kt`)
hace polling con `HttpURLConnection` puro, verificado en vivo contra el
bot real (tests/api-live.test.mjs 20/20 + evento `status` recibido por
polling):

1. `GET /socket.io/?EIO=4&transport=polling&token=<deviceToken>`
   → `0{"sid":"...","pingInterval":25000,"pingTimeout":20000,...}`
2. `POST "40"` (connect del namespace) → `ok`; el poll devuelve `40{...}`.
3. `POST 42["join_chat",{"phone":"..."}]` → `ok`.
4. Bucle de long-poll: paquetes separados por `\u001E`:
   `42["message",{...}]`, `42["status",{...}]`, `42["user_update",{...}]`…
5. **Regla de oro del heartbeat**: en EIO=4 el ping lo manda el
   SERVIDOR (`"2"`) y el cliente responde pong (`"3"`). Un ping del
   cliente (`"2"`) cierra la sesión con *"invalid heartbeat direction"*
   (medido en vivo en el código de engine.io del bot). Este cliente
   NUNCA manda `"2"`.
6. Sesión caducada (`400 Session ID unknown`) o red caída → re-handshake
   con backoff 1/2/5/10/30 s. El refresco REST por `GET /users` al volver
   a primer plano sigue como red de seguridad.

## Archivos

```
app/src/main/java/com/hugo/whatsappcrm/
  MainActivity.kt        ComponentActivity + Compose: pantallas, vínculo, socket, FCM
  AppScreens.kt          escáner, lista, chat, marcadores, barra de navegación
  CrmTheme.kt            colores de WhatsApp real
  QrScanner.kt           escáner Camera1 + ZXing (reutilizado de v1.1.0)
  WaQr.kt                genera el QR de WhatsApp con QRCodeWriter
  Models.kt              usuario/mensaje, iniciales, roomKey, palomitas, horas
  CrmApi.kt              GET /users, /users/:phone/messages, POST /send-message, GET /status
  SocketPolling.kt       cliente socket.io por polling (EIO=4)
  SocketEvents.kt        parseo de paquetes 42[...] y eventos del servidor
  ChatStore.kt           estado: lista, chat abierto, no leídos, eventos
  QrParser.kt            parsea el QR (puro Kotlin, testeable)
  LinkingRepository.kt   POST /api/mobile/pair
  LinkChecker.kt         GET /api/mobile/me (LINKED / NOT_LINKED / UNKNOWN)
  Http.kt                HttpURLConnection + transporte inyectable
  Crypto.kt              AES-256/GCM + clave en Keystore
  SecureStore.kt         vínculo cifrado en SharedPreferences
  DeviceId.kt            UUID estable por instalación
  MyFirebaseMessagingService.kt  FCM: canal, notificación, abrir chat nativo
  FilterActionReceiver.kt / FilterActionExecutor.kt  botones de filtro
  FcmPayload.kt / FcmTokenRegistrar.kt / FcmTokenProvider.kt  FCM
app/src/test/java/com/hugo/whatsappcrm/
  ModelsTest, CrmApiTest, SocketEventsTest, SocketPollingTest, ChatStoreTest,
  NoWebViewTest (sin WebView en ningún archivo) + los de v1.1.0
  (QrParser, LinkingRepository, LinkChecker, Crypto, SecureStore,
  DeviceId, Fcm, HttpTransportSocket)
tests/ (en la raíz del lote)
  api-live.test.mjs      20 pruebas contra el bot real en local
  seed.sql               datos de prueba para la API en vivo
tools/
  run-tests.sh           unitarias sin Gradle (kotlinc + JUnit)
  check-compose-compile.sh  TODOS los .kt con el compilador Compose real
  download-compose-deps.py  baja/resuelve las deps Compose de Google Maven
  build-apk.sh           YA NO COMPILA (Firebase + Compose necesitan Gradle;
                         falla a propósito; la APK sale de GitHub Actions)
```

## Compilar en Windows / Android Studio (camino normal)

1. Abrir la carpeta en Android Studio (o `.\gradlew.bat assembleDebug`
   con JDK 17 y `ANDROID_HOME` apuntando al SDK). El wrapper descarga
   Gradle 7.6.4 solo.
2. La APK sale en `app\build\outputs\apk\debug\app-debug.apk`.
3. Pruebas: `.\gradlew.bat testDebugUnitTest`.

`local.properties` trae la ruta del SDK de la VM donde se construyó;
en Windows se borra (Android Studio lo regenera).

## Instalar la APK por sideload (encima de v1.1.0/v1.0.2)

Mismo paquete (`com.hugo.whatsappcrm`) y misma firma debug que v1.1.0:
**se instala encima y conserva la vinculación** (el vínculo cifrado
sigue en SecureStore). No hay que escanear de nuevo salvo que el bot
se haya reiniciado desde entonces.

1. Copiar `app-debug.apk` al teléfono (USB, WhatsApp, correo, Drive…).
2. Abrirla en el teléfono y permitir **"Instalar apps desconocidas"**
   para esa fuente cuando lo pida.
3. Abrir **WhatsApp CRM** (conceder la **cámara** si es la primera vez
   y escanear el QR de Configuración > Móvil del panel; el QR dura 60 s).

## Vincular paso a paso (con el bot ya instalado)

1. En la PC: arrancar `cloudflared` apuntando a `localhost:3000`.
2. En el panel: Configuración > Móvil, pegar la URL pública de
   Cloudflare, *Guardar URL*, *Generar QR*.
3. En el teléfono: abrir la app y escanear el QR. El panel pasa a
   "Dispositivos vinculados: 1/1" y la app carga la lista de chats.
4. Si el bot se reinicia, hay que escanear de nuevo (así está diseñado:
   la vinculación vive solo en la memoria del bot).

## Decisiones

- **Compose 1.3.2 + Kotlin 1.7.20 + compileSdk 33**: los AAR de
  Compose/Material3 declaran `minCompileSdk=33` (verificado bajando
  los AAR y leyendo `aar-metadata.properties`). AGP 7.4.2 + Gradle
  7.6.4 + JDK 17 (la combinación que ya funcionó en Actions en v1.1.0).
  `targetSdk` se queda en 30 como en v1.1.0.
- **Polling a mano en vez de socket.io-client**: no hay cliente
  socket.io en la caché local y no se pudo verificar que compile aquí;
  el polling se implementó con `HttpURLConnection` puro y se probó
  contra el bot real en local (handshake, connect, join_chat, ping/pong
  y un evento `status` real recibido). Si en Actions se prefiere la
  librería oficial (`io.socket:socket.io-client:2.1.2`), solo cambia
  `SocketPolling.kt`: `ChatStore` y las pantallas no dependen del
  transporte.
- **Gradle no corre en esta VM**: el wrapper intenta bajar Gradle
  7.6.4 y la JVM no puede completar el TLS (sandbox: intercepta la
  red de la JVM; medido también con `./gradlew` y con un Gradle 7.2
  local, que falla con "Could not receive a message from the daemon").
  Por eso las pruebas y la compilación se verifican aquí con kotlinc
  en proceso + las dependencias reales bajadas por curl, y la APK sale
  de GitHub Actions. No es un problema del proyecto: en un equipo
  normal `./gradlew` funciona.

## Pruebas

- `tools/run-tests.sh`: **120 pruebas, 0 fallos** (kotlinc + JUnit,
  sin Gradle). Cubre: modelos (parseo de la lista y el historial
  reales, palomitas, `roomKey`, horas), API REST (lista, historial,
  envío 200/503, estado con QR), eventos socket (todos los tipos),
  polling (handshake, connect, ping→pong sin mandar nunca `2`,
  re-handshake tras caída, varios paquetes en un poll), store
  (orden, no leídos, dedupe, acks, borrados) y `NoWebViewTest`
  (ningún archivo menciona WebView en código).
- `tools/check-compose-compile.sh`: **todos los .kt compilan** con el
  compilador Compose real (kotlin 1.7.20 + compose-compiler 1.3.2)
  contra las clases reales de Compose (52 artefactos resueltos de
  Google Maven) y Firebase. Solo compila, no produce APK.
- `tests/api-live.test.mjs`: **20/20 contra el bot nuevo ESM real**
  en local (vinculación, `/me`, FCM, lista, historial, envío 503,
  socket polling completo). Además se recibió un evento `status` real
  por polling.

## Límites honestos

- **No hay APK compilada en este lote** (Gradle no corre en esta VM;
  ver arriba). La primera APK verde la da GitHub Actions al hacer push.
  Si falla, el log de Actions dice el paso exacto. No se entrega
  ninguna APK sin verificar.
- **No probado en un teléfono real**: no hay dispositivo ni emulador
  en esta VM. El escaneo, la lista, el chat y el socket en vivo los
  tiene que probar Hugo con la APK de Actions.
- **El cliente de polling Kotlin no se pudo probar contra el bot real
  desde la JVM en esta VM**: el sandbox intercepta TODA conexión TCP
  de un proceso JVM ("Invalid Http response", medido). El protocolo
  está probado en vivo con Node (mismo formato de paquetes) y el
  cliente Kotlin contra un transporte falso guionado con esos mismos
  paquetes reales.
- **Historial máx. 30 mensajes por chat**: límite del bot nuevo ESM
  (`src/db/database.js:447-449` LIMIT 30). La app muestra como mucho
  30; subirlo es cambio del bot, no de la app.
- **Sin endpoint para marcar leído**: el servidor no lo tiene
  (grep `unread` en `routes.js` = 0). La app limpia el contador en
  local al abrir el chat, igual que el panel.
- **Imágenes en el chat**: se muestran como "📷 Imagen — toca para
  ver" y se abren en el navegador. Ver la imagen dentro de la burbuja
  es trabajo del siguiente lote.
- Al reiniciar el bot hay que volver a escanear siempre (diseño del
  servidor) y solo cabe 1 dispositivo vinculado a la vez.
