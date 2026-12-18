package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.11 — Hugo probó la v2.4.10 en vivo (video) y pidió 3
 * arreglos:
 *  1. Al encoger la píldora del rayito, se reducía arriba y
 *     luego bajaba a su lugar, como un bug. Solo la parte de
 *     arriba debe crecer/reducirse; la de abajo, fija.
 *  2. La cámara tenía dos rayos de flash (arriba y al lado del
 *     capturador): eliminar el de abajo.
 *  3. Eliminar el botón de activar la cámara del escáner QR:
 *     abre en automático tras el permiso.
 */
class V2411Test {

    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }

    private fun mainSrc(name: String): String =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/$name").readText()

    private fun chatScreen(): String =
        mainSrc("AppScreens.kt").substringAfter("fun ChatScreen(")
            .substringBefore("// ------------------------------------------- pantalla de contacto")

    private fun scannerScreen(): String =
        mainSrc("AppScreens.kt").substringAfter("fun ScannerScreen(")
            .substringBefore("// ------------------------------------------- secuencia de permisos v2.4.5")

    // ----------------- 1. la píldora encoge sin viajar
    @Test
    fun `la altura de la pildora se anima con el contenido pegado abajo`() {
        // Causa del bug: animateContentSize ancla el contenido
        // ARRIBA del hueco animado (en Compose 1.3 ni tiene
        // parámetro de anclaje). Al encoger, la fila de escribir
        // quedaba pegada arriba y luego bajaba a su lugar.
        // Arreglo: se anima SOLO la altura de la caja
        // (animateDpAsState) y el contenido va pegado al borde
        // inferior: ese borde no se mueve y solo se mueve el
        // superior, al abrir y al cerrar.
        val chat = chatScreen()
        assertFalse(
            "sin animateContentSize en el chat",
            chat.contains(".animateContentSize(")
        )
        assertTrue(
            "altura animada de la caja",
            chat.contains("val pillHeightAnim = remember(chatPillBaseHeightDp) {") &&
                chat.contains("pillHeightAnim.snapTo(pillContentHeightDp)") &&
                chat.contains("pillHeightAnim.animateTo(") &&
                chat.contains("animationSpec = tween(MOVE_PANEL_ANIM_MS)") &&
                chat.contains(".height(pillAnimatedHeightDp)")
        )
        assertTrue(
            "contenido pegado abajo",
            chat.contains(".align(Alignment.BottomStart)") &&
                chat.contains(".wrapContentHeight(align = Alignment.Bottom, unbounded = true)")
        )
        assertTrue(
            "se mide el contenido real para animar hasta su alto",
            chat.contains(".onSizeChanged { size ->") &&
                chat.contains("pillContentHeightDp = h")
        )
    }

    @Test
    fun `el borde inferior de la pildora no se mueve al abrir ni al cerrar`() {
        // La columna de la caja sigue alineada abajo en el overlay
        // y la fila [píldora][botón] alinea el botón abajo: con el
        // anclaje inferior de la animación, el borde inferior de
        // la píldora (16 dp del borde) es el mismo crecida y chica.
        val chat = chatScreen()
        assertTrue("overlay alineado abajo",
            chat.contains(".align(Alignment.BottomCenter)"))
        assertTrue("el botón redondo se queda abajo",
            chat.contains("verticalAlignment = Alignment.Bottom"))
        assertEquals(16f, CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP, 0.01f)
        assertEquals(71.62f, chatFloatingInputTopFromBottomDp(), 0.01f)
        assertEquals(250, MOVE_PANEL_ANIM_MS)
        // Y la conversación sigue sin moverse (v2.4.10): el
        // despeje no depende del rayito.
        assertEquals(87.62f, chatFloatingInputClearanceDp(
            showEmojiPicker = false, showClipMenu = false, hasFilterOpts = false), 0.01f)
    }

    @Test
    fun `la lista del rayito sigue dentro de la pildora`() {
        val chat = chatScreen()
        val panelIdx = chat.indexOf("MoveStepPanel(")
        val inputIdx = chat.indexOf("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder")
        assertTrue("la lista sigue dentro de la píldora", panelIdx in 0 until inputIdx)
        assertTrue("sigue moviendo al cliente por el mismo camino",
            chat.contains("confirmMoveStep = step.id"))
    }

    // ----------------- 2. un solo flash, el de arriba
    @Test
    fun `la camara tiene un solo boton de flash el de arriba`() {
        val cam = mainSrc("ChatCamera.kt")
        assertEquals(
            "un solo WaFlashIcon pintado en toda la cámara",
            1, cam.split("WaFlashIcon(").size - 1
        )
        // El que queda va en la fila de arriba (cerrar/flash),
        // antes de la tira de recientes y de los controles.
        val flashIdx = cam.indexOf("WaFlashIcon(")
        val recentsIdx = cam.indexOf("recentUris.isNotEmpty()") // v2.4.13: la tira pintada, no el comentario del permiso
        val shutterIdx = cam.indexOf("Botón grande de disparo")
        assertTrue("el flash que queda es el de arriba",
            flashIdx in 0 until recentsIdx && flashIdx < shutterIdx)
        assertTrue("sigue ciclando el modo de flash",
            cam.contains("flash = ChatMedia.nextFlashMode(flash, mode != ChatMedia.CameraMode.FOTO)"))
        assertEquals(
            "un solo sitio que cicla el flash",
            1, cam.split("ChatMedia.nextFlashMode(").size - 1
        )
    }

    @Test
    fun `sin flash junto al capturador el disparo sigue centrado`() {
        val cam = mainSrc("ChatCamera.kt")
        val controls = cam.substringAfter("Botón grande de disparo")
        assertFalse("nada de flash junto al disparo", controls.contains("WaFlashIcon("))
        // v2.4.12: sin huecos fijos; galería y voltear van cada
        // uno en su esquina con huecos flexibles y el disparo
        // centrado entre los dos.
        val row = cam.substringAfter("CAMERA_CONTROLS_SIDE_MARGIN_DP")
            .substringBefore("Spacer(modifier = Modifier.height(14.dp))")
        assertFalse("sin hueco fijo de 52 dp",
            row.contains("Spacer(modifier = Modifier.size(52.dp))"))
        assertTrue("huecos flexibles a las esquinas",
            row.split("Spacer(modifier = Modifier.weight(1f))").size - 1 == 2)
        assertTrue("disparo de 76 dp", row.contains("Modifier.size(CAMERA_SHUTTER_DP.dp)"))
        assertTrue("cambiar cámara sigue", row.contains("WaSwitchCameraIcon("))
    }

    // ----------------- 3. escáner QR sin botón
    @Test
    fun `el escaner QR no tiene boton de activar camara`() {
        val scanner = scannerScreen()
        assertFalse("sin el botón eliminado",
            scanner.contains("Abrir cámara para escanear"))
        assertFalse("sin función de abrir a mano", scanner.contains("fun openCamera()"))
        assertFalse("sin toque en el marco para abrir",
            scanner.contains(".clickable { if (!cameraOpened)"))
        assertFalse("sin parámetro de apertura automática",
            scanner.contains("autoOpenCamera"))
        val activity = mainSrc("MainActivity.kt")
        assertFalse("MainActivity ya no pasa autoOpenCamera",
            activity.contains("autoOpenCamera"))
    }

    @Test
    fun `el escaner abre la camara en automatico tras el permiso`() {
        val scanner = scannerScreen()
        // Re-chequeo del permiso real y apertura sola si concedido.
        assertTrue("re-chequeo al volver de Ajustes",
            scanner.contains("LaunchedEffect(permissionRefreshTick)"))
        assertTrue("lee el permiso real",
            scanner.contains("ContextCompat.checkSelfPermission(") &&
                scanner.contains("Manifest.permission.CAMERA"))
        val effect = scanner.substringAfter("LaunchedEffect(permissionRefreshTick)")
            .substringBefore("// Arranca el controlador")
        assertTrue("si está concedido, se abre sola",
            effect.contains("if (grantedNow)") &&
                effect.contains("if (!cameraOpened)") &&
                effect.contains("cameraOpened = true") &&
                effect.contains("onCameraOpened()"))
        assertTrue("arranca el controlador al abrirse",
            scanner.contains("LaunchedEffect(cameraOpened, hasCameraPermission)") &&
                scanner.contains("controller.start()"))
    }

    @Test
    fun `sin permiso el escaner muestra texto claro sin boton`() {
        val scanner = scannerScreen()
        assertTrue("texto de permiso faltante",
            scanner.contains("if (!hasCameraPermission && !linking)") &&
                scanner.contains("Falta el permiso de cámara para leer el QR."))
        assertTrue("dónde activarlo",
            scanner.contains("Ajustes > Aplicaciones > ") &&
                scanner.contains("WhatsApp CRM > Permisos > Cámara"))
        // El diálogo lo sigue pidiendo la secuencia de arranque,
        // no el escáner (nada de doble diálogo).
        assertFalse("el escáner no pide el permiso por su cuenta",
            scanner.contains("RequestPermission()"))
        val host = mainSrc("AppScreens.kt")
            .substringAfter("fun StartupPermissionSequenceHost(")
        assertTrue("la secuencia sigue pidiendo cámara primero",
            host.contains("RequestPermission()"))
    }

    // ------------------------------------------------------------- version
    @Test
    fun `version interna y artefacto fijo de Actions`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(Regex("""versionCode \d+""").containsMatchIn(gradle))
        assertTrue(Regex("""versionName '[0-9]+\.[0-9]+\.[0-9]+'""").containsMatchIn(gradle))
        val workflow = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }
}
