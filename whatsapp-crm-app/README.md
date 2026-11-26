# WhatsApp CRM — App Android v1.1.0 (FCM)

App del bot de WhatsApp de Hugo: el panel del bot en el teléfono. El bot
sigue corriendo en la PC (Node.js + Baileys); la app es solo un cascarón:
escanea el QR de **Configuración > Móvil**, se vincula y muestra el panel
en un WebView por la URL pública de Cloudflare.

- `applicationId`: **com.hugo.whatsappcrm** · `versionCode` 4 · `versionName` **1.1.0**
- Kotlin 1.7.20 · compileSdk 30 · minSdk 24 · targetSdk 30 · AGP 7.2.2 · Gradle 7.2
- Sin Compose (Views), sin OkHttp, sin CameraX, sin AppCompat: solo el
  framework de Android + **ZXing core 3.5.2** (JAR Java puro) para el QR
  + **Firebase Messaging 24.1.2** para las notificaciones (AAR, solo
  compilable con Gradle — ver "v1.1.0" abajo).
  El porqué está abajo, en "Decisiones".

## v1.1.0 — notificaciones propias (FCM)

La app ya no depende de las notificaciones del navegador: el servidor
manda pushes FCM (solo datos) y la app muestra su propia notificación
nativa, con la app cerrada o en segundo plano.

- `MyFirebaseMessagingService`: recibe el push, crea el canal
  "crm_clientes" (HIGH, con sonido) y la notificación con título/cuerpo
  del servidor. Al pulsar abre el panel en ese chat
  (`/#activity?chat=<teléfono>`). Si es filtro, añade hasta 2 botones
  (Aprobar/Rechazar) que mueven al cliente vía POST /api/crm/execute.
  Con la app en primer plano no muestra la notificación del sistema
  (el panel/socket ya avisa).
- El token FCM se guarda cifrado en SecureStore y se registra en el
  servidor con POST /api/mobile/fcm-token (header `x-api-token`), al
  arrancar y al vincularse. Sin Firebase configurado el token falla y
  la app sigue funcionando sin notificaciones, sin crashear.
- **La APK con Firebase solo sale de GitHub Actions**
  (`.github/workflows/build_whatsapp_crm.yml`, repo
  Hugoapk93/autoimpulso-crm, subcarpeta `whatsapp-crm-app/`):
  `tools/build-apk.sh` ya no compila (falla a propósito) porque el
  camino manual no puede meter un AAR con recursos. El
  `google-services.json` viene del secreto GOOGLE_SERVICES_JSON y
  nunca se commitea. Las pruebas sí corren aquí
  (`tools/run-tests.sh`, 76/76) y la compilación de todos los .kt
  contra las clases reales de Firebase se verifica con
  `tools/check-fcm-compile.sh`.

## v1.0.1 — sin barra verde superior

La barra verde "WhatsApp CRM" de v1.0.0 era un LinearLayout propio de
56 dp en `activity_main.xml` (el tema ya era NoActionBar). Se eliminó:
el WebView queda a pantalla completa y el panel trae su propia cabecera
(AUTOIMPULSO). El menú (Volver a escanear / Desvincular) ahora es un
botón flotante ⋮ de 36 dp, círculo negro semitransparente, a 72 dp del
borde superior (bajo la cabecera del panel, para no tapar su
hamburguesa) y 12 dp del borde derecho. Nada más cambió: mismo flujo
de vinculación, mismo token cifrado.

## Flujo de vinculación (contrato real del servidor)

El QR del panel lleva JSON `{"v":1,"u":"https://xxx.trycloudflare.com","c":"<32 hex>"}`.

1. La app lee el QR, genera un `deviceId` (UUID, estable por instalación,
   guardado cifrado) y llama a `POST {u}/api/mobile/pair` con
   `{code, deviceId}`.
2. El servidor responde `200 {success:true, deviceToken:"<64 hex>"}` o
   `400/409 {success:false, error:"..."}` con el mensaje en español
   (QR caducado, ya usado, ya hay 1 vinculado, sin QR).
3. La app guarda URL + token + deviceId **cifrados con AES-256/GCM**
   (clave en el Android Keystore, nunca sale de él) y carga el panel en
   el WebView con el header `X-Device-Token` en la carga inicial.
4. El panel usa `window.Android.getApiToken()` como `x-api-token` en
   TODAS sus llamadas `/api`: la app expone ese puente con el
   `deviceToken` guardado. La app **nunca conoce el API_TOKEN del panel**.
5. Si el bot se reinicia o se desvincula, `GET /api/mobile/me` responde
   `success:false` y la app vuelve al escáner con el mensaje
   *"Vuelve a escanear el QR: el bot se reinició o se desvinculó"*.
   Nunca hay pantalla en blanco.
6. El chequeo también corre al volver a primer plano y cuando el WebView
   recibe un HTTP 401 en una llamada `/api`. Un fallo de red NO
   desvincula: solo muestra "Sin conexión con el servidor".

## Pantallas

1. **Escáner** a pantalla completa (cámara trasera, permiso CAMERA en
   runtime con explicación). Si el QR no es del bot, avisa y sigue
   escaneando sin bloquearse.
2. **WebView** a pantalla completa, con JavaScript + DOM storage +
   subida de archivos (las fotos de los pasos del flujo). Los links
   fuera del panel se abren en el navegador.
3. **Menú (⋮)**: *Volver a escanear* (borra el vínculo y abre el
   escáner) y *Desvincular* (borra el vínculo local y avisa que también
   hay que desvincular en Configuración > Móvil del panel si hace falta).

## Archivos

```
app/src/main/java/com/hugo/whatsappcrm/
  MainActivity.kt        escáner (Camera1 + ZXing) + WebView + menú + chequeo
  QrParser.kt            parsea el QR (puro Kotlin, testeable)
  LinkingRepository.kt   POST /api/mobile/pair
  LinkChecker.kt         GET /api/mobile/me (LINKED / NOT_LINKED / UNKNOWN)
  Http.kt                HttpURLConnection + transporte inyectable
  Crypto.kt              AES-256/GCM + clave en Keystore
  SecureStore.kt         vínculo cifrado en SharedPreferences
  DeviceId.kt            UUID estable por instalación
  WebAppInterface.kt     puente window.Android.getApiToken()
app/src/test/java/com/hugo/whatsappcrm/
  QrParserTest, LinkingRepositoryTest, LinkCheckerTest,
  CryptoTest, SecureStoreTest, DeviceIdTest,
  HttpTransportSocketTest (servidor real en el propio test)
tools/
  build-apk.sh           YA NO COMPILA (v1.1.0: Firebase necesita Gradle;
                         falla a propósito; la APK sale de GitHub Actions)
  check-fcm-compile.sh   compila todos los .kt contra Firebase real
  run-tests.sh           corre las pruebas sin Gradle
```

## Compilar en Windows / Android Studio (camino normal)

1. Abrir la carpeta en Android Studio (o `.\gradlew.bat assembleDebug`
   con JDK 11 y `ANDROID_HOME` apuntando al SDK). El wrapper descarga
   Gradle 7.2 solo.
2. La APK sale en `app\build\outputs\apk\debug\app-debug.apk`.
3. Pruebas: `.\gradlew.bat testDebugUnitTest`.

`local.properties` trae la ruta del SDK de la VM donde se construyó;
en Windows se borra (Android Studio lo regenera).

## Instalar la APK por sideload

1. Copiar `app-debug.apk` al teléfono (USB, WhatsApp, correo, Drive…).
2. Abrirla en el teléfono y permitir **"Instalar apps desconocidas"**
   para esa fuente cuando lo pida.
3. Abrir **WhatsApp CRM**, conceder la **cámara** y escanear el QR de
   Configuración > Móvil del panel (el QR dura 60 s; si caduca, pulsar
   *Regenerar QR* en el panel).

## Vincular paso a paso (con el bot ya instalado)

1. En la PC: arrancar `cloudflared` apuntando a `localhost:3000`.
2. En el panel: Configuración > Móvil, pegar la URL pública de
   Cloudflare, *Guardar URL*, *Generar QR*.
3. En el teléfono: abrir la app y escanear el QR. El panel pasa a
   "Dispositivos vinculados: 1/1" y la app carga el panel.
4. Si el bot se reinicia, hay que escanear de nuevo (así está diseñado:
   la vinculación vive solo en la memoria del bot).

## Decisiones (y por qué no es lo que pedía el encargo original)

El encargo pedía CameraX 1.2.x + ML Kit 17.2.0 + security-crypto
1.1.0-alpha06 + appcompat 1.6.1 con compileSdk 30, compilado con
Gradle 7.2 en esta VM. Medido, eso no se puede cumplir a la vez:

- **compileSdk 30 vs. dependencias fijadas**: los AAR de CameraX 1.2.3,
  camera-view 1.2.3, security-crypto 1.1.0-alpha06 y appcompat 1.6.1
  declaran `minCompileSdk=33` en su `aar-metadata.properties`
  (verificado descargando los AAR). AGP rechaza compilarlos con
  compileSdk 30. CameraX 1.1.0 exige 31 y 1.0.2 es de 2021.
- **Gradle no corre en esta VM**: el cliente Gradle (JVM) no puede
  hablar con su daemon por loopback: el cortafuegos del sandbox
  intercepta TODA conexión TCP que sale de un proceso JVM y devuelve
  el texto *"muse: Other TCP connections is turned off for this
  assistant"*. Probado: 5 intentos de `gradle hello` (daemon vivo,
  cliente conectado, EOF a los 3 ms), Python↔Python por loopback
  funciona, Java→Python y Java→Java son interceptados, e incluso un
  `HttpServer` en el propio proceso JVM no recibe su propio
  `HttpURLConnection` ("Invalid Http response"). No es un problema del
  proyecto: es el sandbox. En un equipo normal `./gradlew` funciona.

Por eso la v1 usa solo lo que compila sin Gradle y sin AARs con
recursos: **Camera1 del framework + ZXing core (JAR puro) + AES/GCM
con Keystore hecho a mano + Views del framework**. El comportamiento
pedido es el mismo (QR, canje, puente `Android.getApiToken()`,
chequeo de vínculo, menú). Si en el futuro se quiere CameraX/ML Kit,
hay que subir `compileSdk` a 33 y compilar en un equipo con Gradle
funcionando; el contrato con el servidor no cambia.

## Compilar aquí sin Gradle (`tools/build-apk.sh`)

Reproduce la build con la toolchain del SDK directamente:

```
aapt2 compile/link → R.java + APK sin dex
kotlinc en proceso (K2JVMCompiler, sin daemon) → clases
d8 → classes.dex (+ kotlin-stdlib + zxing)
zipalign + apksigner (debug keystore generado en el trabajo)
```

Las dependencias (kotlin-compiler-embeddable, stdlib, reflect,
trove4j de JetBrains, zxing, junit, org.json) se descargan de Maven
Central a `~/.cache/wacrm-deps` la primera vez.

## Pruebas

`tools/run-tests.sh` (equivale a `./gradlew testDebugUnitTest`):

- **41 pruebas, 0 fallos, 4 saltadas** (medido 2026-11-24 en esta VM).
- Las 4 saltadas son `HttpTransportSocketTest` (canje y `/me` contra
  un `HttpServer` real con el transporte de producción): se saltan
  solas con `Assume` porque el loopback TCP desde JVM está bloqueado
  en este sandbox. En un equipo normal corren de verdad.
- El resto cubre: QrParser (10 casos: válido, JSON inválido, sin `u`,
  sin `c`, v=2, sin versión, `u`/`c` vacías, `u` sin esquema),
  canje (ok, expirado 400, ya usado 400, segundo dispositivo 409,
  sin red, respuesta no-JSON), `/me` (vinculado, no vinculado,
  header `X-Device-Token`, sin red → UNKNOWN, 500 → UNKNOWN),
  cifrado AES/GCM (reversible, IV aleatorio, blob alterado, otra
  clave, basura) y guardado/borrado del vínculo (nada en texto plano,
  `clear()`, deviceId estable).
- `EncryptedSharedPreferences` no corre en JVM unitaria: el cifrado
  se probó con la misma clase `AesGcmCrypto` (JCE puro) y una clave
  generada; la clave de producción viene del Keystore
  (`KeystoreKeyProvider`, solo Android, no unit-testeado).

## Límites honestos

- **No probado en un teléfono real ni con el túnel de Cloudflare en
  vivo**: no hay dispositivo ni emulador en esta VM (`adb devices`
  vacío). La APK está verificada a nivel de paquete (ver abajo), pero
  el escaneo, el WebView y el canje real contra el bot con Cloudflare
  los tiene que probar Hugo.
- **La cámara es Camera1** (API antigua, deprecada pero presente en
  API 24–33). Funciona en la práctica totalidad de teléfonos; si en
  algún modelo nuevo diese problemas, habría que pasar a Camera2 o
  CameraX (con compileSdk 33).
- **Los archivos `build.gradle` de Gradle no se pudieron ejecutar
  aquí** (Gradle bloqueado, ver arriba). Son estándar (AGP 7.2.2,
  Kotlin 1.7.20, ZXing 3.5.2, JUnit 4.13.2) y deberían funcionar en
  Android Studio, pero hay que verificarlo con `./gradlew
  assembleDebug` en un equipo normal antes de fiarse.
- **El SDK de esta VM tiene un layout raro**: las plataformas y los
  build-tools traen sus archivos un nivel más adentro
  (`platforms/android-30/android-11/android.jar`,
  `build-tools/30.0.3/android-11/aapt2`). Los scripts de `tools/`
  ya usan esas rutas; en un SDK estándar no haría falta.
- Al reiniciar el bot hay que volver a escanear siempre (diseño del
  servidor) y solo cabe 1 dispositivo vinculado a la vez.

## Verificación de la APK entregada (2026-11-24)

- `app/build/outputs/apk/debug/app-debug.apk` — **927.161 bytes**,
  md5 `2f123163734162869ebe2160482b62d6`.
- `aapt2 dump badging`: package `com.hugo.whatsappcrm`,
  versionCode 2, versionName 1.0.1, minSdk 24, targetSdk 30,
  permisos INTERNET + CAMERA + ACCESS_NETWORK_STATE,
  `launchable-activity: com.hugo.whatsappcrm.MainActivity`.
- `dexdump`: 1.221 clases; están todas las de la app
  (`MainActivity`, `QrParser`, `LinkingRepository`, `LinkChecker`,
  `SecureStore`, `AesGcmCrypto`, `WebAppInterface`, …) y en el dex
  aparecen `getApiToken`, `/api/mobile/pair`, `/api/mobile/me` y
  `X-Device-Token`.
- `apksigner verify`: firma v2 y v3 válida (debug keystore).
- Contrato comprobado contra el `src/mobile.js` REAL del lote
  (servidor Node mínimo en esta VM): canje ok → token de 64 hex;
  `/me` con token bueno → `{success:true, linked:1}`; sin token →
  `{success:false, linked:0}`.
