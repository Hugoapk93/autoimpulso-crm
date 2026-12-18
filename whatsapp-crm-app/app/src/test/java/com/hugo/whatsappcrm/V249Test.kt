package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.9 — Hugo probó la v2.4.8 y mandó video de WhatsApp real:
 * "Casi queda el de las respuestas rápidas, solo que en el bot se
 * crea un segundo módulo y en el whatsapp real la píldora aumenta
 * la altura, o sea que se hace grande y chica; me gustaría que el
 * icono para abrir la cámara funcionara como en whatsapp real y
 * el clip se abriera así como en el video". Tres cambios:
 *  1. La lista del rayito dentro de la píldora, que crece y se
 *     encoge con animación; nada de segundo módulo separado.
 *  2. Cámara dentro de la app como WhatsApp: pantalla completa,
 *     cerrar, flash, tira de recientes, galería, disparo grande,
 *     cambiar cámara y modos Video / Foto / Nota de video
 *     (Camera1, la del escáner QR, sin CameraX).
 *  3. El clip abre una hoja inferior en rejilla de 4 columnas con
 *     óvalo con borde e icono de color y etiqueta debajo (así se
 *     ve en el video), asa deslizable, mismas opciones y avisos.
 */
class V249Test {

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

    // ------------------------------ 1. píldora que crece y se encoge
    @Test
    fun `la pildora crecida usa esquina 24 y la chica 28`() {
        assertEquals(27.81f, chatPillCornerDp(expanded = false), 0.01f)
        assertEquals(24f, chatPillCornerDp(expanded = true), 0.01f)
        assertEquals(MOVE_PANEL_CORNER_DP, chatPillCornerDp(expanded = true), 0.01f)
        assertEquals(CHAT_FLOATING_INPUT_CORNER_DP, chatPillCornerDp(expanded = false), 0.01f)
        assertTrue("animación de altura", MOVE_PANEL_ANIM_MS in 150..400)
    }

    @Test
    fun `la lista vive dentro de la pildora arriba de la fila de escribir`() {
        val chat = chatScreen()
        assertTrue("píldora con animación de tamaño",
            chat.contains("pillHeightAnim.animateTo(") && chat.contains(".height(pillAnimatedHeightDp)"))
        assertTrue("fondo de la píldora según crecida",
            chat.contains(".background(CrmColors.ChatInputPillBackground, RoundedCornerShape(chatPillCornerDp(showMovePanel, chatScreenWidthDp).dp))"))
        val panelIdx = chat.indexOf("MoveStepPanel(")
        val inputIdx = chat.indexOf("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder")
        assertTrue("la lista va arriba de la fila de escribir", panelIdx in 0 until inputIdx)
        assertTrue("el botón redondo se queda abajo al crecer",
            chat.contains("verticalAlignment = Alignment.Bottom"))
    }

    @Test
    fun `ya no hay segundo modulo separado encima de la pildora`() {
        val src = mainSrc("AppScreens.kt")
        val panel = src.substringAfter("private fun MoveStepPanel(")
            .substringBefore("private fun ClipSheet(")
        assertFalse("sin sombra propia", panel.contains(".shadow("))
        assertFalse("sin fondo propio", panel.contains("MovePanelBackground") || panel.contains(".background(CrmColors.ChatInputPillBackground"))
        assertFalse("sin márgenes de módulo separado", panel.contains("MOVE_PANEL_END_MARGIN_DP"))
        val models = mainSrc("Models.kt")
        assertFalse("la constante del módulo separado se fue",
            models.contains("MOVE_PANEL_END_MARGIN_DP"))
        val theme = mainSrc("CrmTheme.kt")
        assertFalse("sin color de panel separado", theme.contains("movePanelBackground"))
    }

    @Test
    fun `mover sigue igual titulo filas actual confirmacion y endpoint`() {
        val src = mainSrc("AppScreens.kt")
        val panel = src.substringAfter("private fun MoveStepPanel(")
            .substringBefore("private fun ClipSheet(")
        assertTrue("título", panel.contains("text = \"Mover al cliente\""))
        assertTrue("X para cerrar", panel.contains("WaCloseIcon(") && panel.contains("onClose()"))
        assertTrue("paso y resumen", panel.contains("text = step.id") && panel.contains("text = step.summary"))
        assertTrue("icono a la derecha", panel.contains("WaBoltIcon(color = CrmColors.ChatInputPillIcon, iconSize = 20.dp)"))
        assertTrue("actual marcado", panel.contains("text = \"actual\""))
        val chat = chatScreen()
        assertTrue("confirmación de siempre", chat.contains("confirmMoveStep = step.id"))
        assertTrue("mismo endpoint reactivando", chat.contains("onExecuteStep?.invoke(moveStep, true)"))
        assertTrue("POST /api/crm/execute", mainSrc("CrmApi.kt").contains("/api/crm/execute"))
    }

    @Test
    fun `la lista se cierra tocando fuera con atras x o rayito`() {
        val chat = chatScreen()
        assertTrue("tocar fuera", chat.contains("if (showMovePanel || showClipMenu) {"))
        assertTrue("Atrás", chat.contains("showMovePanel -> closeMovePanel()"))
        assertTrue("rayito otra vez", chat.contains("closeMovePanel()") && chat.contains("openMovePanel()"))
        // v2.4.12: al abrir se escribe la "/" en la caja, así que
        // el teclado se muestra para seguir escribiendo el paso.
        assertTrue("al abrir sale el teclado para filtrar por nombre",
            chat.contains("inputFocus.requestFocus()") &&
                chat.contains("keyboardController?.show()"))
    }

    // ------------------------------------------- 2. cámara en la app
    @Test
    fun `los modos de la camara son video foto y nota de video`() {
        assertEquals("Video", ChatMedia.cameraModeLabel(ChatMedia.CameraMode.VIDEO))
        assertEquals("Foto", ChatMedia.cameraModeLabel(ChatMedia.CameraMode.FOTO))
        assertEquals("Nota de video", ChatMedia.cameraModeLabel(ChatMedia.CameraMode.NOTA_VIDEO))
        assertEquals(60, ChatMedia.VIDEO_NOTE_MAX_SECONDS)
        assertEquals("foto-123.jpg", ChatMedia.cameraPhotoFileName(123L))
        assertEquals("video-123.mp4", ChatMedia.cameraVideoFileName(123L))
    }

    @Test
    fun `el flash cicla apagado encendido automatico y linterna en video`() {
        assertEquals(ChatMedia.FlashMode.ON,
            ChatMedia.nextFlashMode(ChatMedia.FlashMode.OFF, recordingMode = false))
        assertEquals(ChatMedia.FlashMode.AUTO,
            ChatMedia.nextFlashMode(ChatMedia.FlashMode.ON, recordingMode = false))
        assertEquals(ChatMedia.FlashMode.OFF,
            ChatMedia.nextFlashMode(ChatMedia.FlashMode.AUTO, recordingMode = false))
        assertEquals(ChatMedia.FlashMode.TORCH,
            ChatMedia.nextFlashMode(ChatMedia.FlashMode.OFF, recordingMode = true))
        assertEquals(ChatMedia.FlashMode.OFF,
            ChatMedia.nextFlashMode(ChatMedia.FlashMode.TORCH, recordingMode = true))
    }

    @Test
    fun `la rotacion de la foto sale derecha en trasera y frontal`() {
        // v2.4.10: vista previa y captura son rotaciones distintas.
        // Trasera típica: sensor 90, pantalla vertical: 90 en ambas.
        assertEquals(90, ChatMedia.cameraDisplayRotationDegrees(false, 90, 0))
        assertEquals(90, ChatMedia.cameraCaptureRotationDegrees(false, 90, 0))
        // Frontal típica: sensor 270, vertical. Vista previa 90 (con
        // compensación del espejo; 270 lo dejaba de cabeza) y
        // captura sin espejo 270 para el vídeo.
        assertEquals(90, ChatMedia.cameraDisplayRotationDegrees(true, 270, 0))
        assertEquals(270, ChatMedia.cameraCaptureRotationDegrees(true, 270, 0))
        assertEquals(0, ChatMedia.cameraDisplayRotationDegrees(false, 90, 90))
        assertEquals(0, ChatMedia.cameraDisplayRotationDegrees(true, 270, 90))
    }

    @Test
    fun `el tamano de foto no pasa de 1920x1080 y el de video de 720p`() {
        val sizes = listOf(4032 to 3024, 1920 to 1080, 1280 to 720, 640 to 480)
        assertEquals(1920 to 1080, ChatMedia.choosePictureSize(sizes))
        assertEquals(1280 to 720, ChatMedia.chooseVideoSize(sizes))
        assertEquals(640 to 480, ChatMedia.choosePictureSize(listOf(4032 to 3024, 640 to 480)))
        assertEquals(4032 to 3024, ChatMedia.choosePictureSize(listOf(4032 to 3024, 8000 to 6000)))
        assertNull(ChatMedia.choosePictureSize(emptyList()))
        assertNull(ChatMedia.chooseVideoSize(emptyList()))
    }

    @Test
    fun `la camara abre dentro de la app y ya no el selector`() {
        val chat = chatScreen()
        assertTrue("icono cámara abre la pantalla de cámara",
            chat.contains("showCamera = true") && chat.contains("ChatCameraScreen("))
        assertTrue("la foto va a la vista previa con pie de siempre",
            chat.contains("onMediaPicked = { picked ->") && chat.contains("mediaPreview = picked"))
        assertTrue("galería desde la cámara usa el selector de siempre",
            chat.contains("onOpenGallery = {") &&
                chat.contains("mediaPickerLauncher.launch(arrayOf(\"image/*\", \"video/*\"))"))
        assertTrue("Atrás cierra la cámara", chat.contains("showCamera -> showCamera = false"))
    }

    @Test
    fun `la pantalla de camara es como la del video`() {
        val cam = mainSrc("ChatCamera.kt")
        assertTrue("pantalla completa negra", cam.contains("Modifier.fillMaxSize().background(Color.Black)"))
        assertTrue("vista previa Camera1 en TextureView recortada sin estirar",
            cam.contains("TextureView(ctx)") && cam.contains("Camera.open(id)") && cam.contains("updatePreviewTransform()"))
        assertTrue("cerrar arriba", cam.contains("WaCloseIcon(color = Color.White, iconSize = 22.dp)"))
        assertTrue("flash arriba y abajo, solo si la cámara tiene",
            cam.contains("if (flashSupported)") && cam.contains("WaFlashIcon("))
        assertTrue("tira de recientes de la galería",
            cam.contains("loadRecentMediaUris(context)") && cam.contains("LazyRow("))
        assertTrue("galería a la izquierda (v2.4.12: icono de 26 dp)", cam.contains("WaImageIcon(color = Color.White, iconSize = CAMERA_SIDE_ICON_DP.dp)"))
        assertTrue("disparo grande en el centro", cam.contains("Modifier.size(CAMERA_SHUTTER_DP.dp)"))
        assertTrue("cambiar cámara a la derecha (v2.4.12: icono de 26 dp)", cam.contains("WaSwitchCameraIcon(color = Color.White, iconSize = CAMERA_SIDE_ICON_DP.dp)"))
        val modes = cam.substringAfter("for (m in listOf(")
        assertTrue("modos abajo en orden del video",
            modes.indexOf("ChatMedia.CameraMode.VIDEO") < modes.indexOf("ChatMedia.CameraMode.FOTO") &&
                modes.indexOf("ChatMedia.CameraMode.FOTO") < modes.indexOf("ChatMedia.CameraMode.NOTA_VIDEO"))
        assertTrue("sin emojis de interfaz", !cam.contains("📷") && !cam.contains("⚡"))
    }

    @Test
    fun `foto captura jpeg y video graba mp4 con topes honestos`() {
        val cam = mainSrc("ChatCamera.kt")
        assertTrue("takePicture", cam.contains("cam.takePicture(null, null)"))
        assertTrue("foto derecha y espejo en frontal", cam.contains("matrix.postRotate") && cam.contains("matrix.postScale(-1f, 1f)"))
        assertTrue("MediaRecorder mp4", cam.contains("MediaRecorder.OutputFormat.MPEG_4"))
        assertTrue("tope 48 MB bajo el límite del bot", cam.contains("rec.setMaxFileSize(48L * 1024 * 1024)"))
        assertTrue("nota máximo 60 s", cam.contains("ChatMedia.VIDEO_NOTE_MAX_SECONDS * 1000"))
        assertTrue("nota con la frontal", cam.contains("if (controller.hasFrontCamera()) frontFacing = true"))
        assertTrue("máscara redonda de la nota", cam.contains("PathFillType.EvenOdd"))
        assertTrue("sin audio si falta el micrófono, avisando",
            cam.contains("Sin permiso de micrófono el vídeo va sin audio"))
        assertTrue("se suelta la cámara al salir", cam.contains("onDispose { controller.release() }"))
    }

    @Test
    fun `sin camerax ni dependencias nuevas y permiso de galeria acotado`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertFalse("sin CameraX", gradle.contains("camera-camera2") || gradle.contains("androidx.camera"))
        assertTrue("compileSdk sigue 33", gradle.contains("compileSdk 33"))
        val manifest = projectFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue("READ_EXTERNAL_STORAGE solo para recientes",
            manifest.contains("android.permission.READ_EXTERNAL_STORAGE") &&
                manifest.contains("android:maxSdkVersion=\"32\""))
        val perms = mainSrc("AppPermissions.kt")
        assertFalse("no entra en la secuencia de arranque",
            perms.contains("READ_EXTERNAL_STORAGE"))
    }

    @Test
    fun `los iconos de flash y cambiar camara son vectoriales`() {
        val icons = mainSrc("WaIcons.kt")
        assertTrue("flash con diagonal de apagado",
            icons.contains("fun WaFlashIcon") && icons.contains("if (off)"))
        assertTrue("cambiar cámara con dos arcos", icons.contains("fun WaSwitchCameraIcon"))
    }

    // --------------------------------------------- 3. hoja del clip
    @Test
    fun `las opciones del clip son 11 en rejilla de 4`() {
        assertEquals(11, CLIP_OPTIONS.size)
        assertEquals(4, CLIP_SHEET_COLUMNS)
        assertEquals(3, clipSheetRows(CLIP_OPTIONS.size))
        assertEquals(0, clipSheetRows(0))
        assertEquals(1, clipSheetRows(4))
        assertEquals(2, clipSheetRows(5))
        // Primero las del video de Hugo, en su orden.
        assertEquals(
            listOf("Documento", "Catálogo", "Respuesta rápida", "Contacto", "Encuesta", "Evento"),
            CLIP_OPTIONS.take(6)
        )
        assertTrue("las nuestras que no salen en su video siguen",
            CLIP_OPTIONS.containsAll(listOf("Foto o video", "Sticker", "Audio", "Pedido", "Cámara")))
    }

    @Test
    fun `el clip abre hoja inferior en rejilla y ya no un dialogo`() {
        val chat = chatScreen()
        assertTrue("hoja debajo de la píldora", chat.contains("if (showClipMenu) {\n                        ClipSheet("))
        assertFalse("ya no es AlertDialog Adjuntar", chat.contains("text = \"Adjuntar\""))
        val src = mainSrc("AppScreens.kt")
        assertFalse("fuera la fila vieja del menú", src.contains("private fun ClipMenuRow("))
        val sheet = src.substringAfter("private fun ClipSheet(")
            .substringBefore("private fun ClipSheetTile(")
        assertTrue("rejilla de 4 columnas", sheet.contains("CLIP_OPTIONS.chunked(CLIP_SHEET_COLUMNS)"))
        assertTrue("asa arriba", sheet.contains("detectVerticalDragGestures"))
        assertTrue("deslizar el asa cierra",
            sheet.contains("if (dragOffsetPx > dismissPx) onClose()"))
        assertTrue("esquinas superiores redondeadas de hoja",
            sheet.contains("RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)"))
    }

    @Test
    fun `cada opcion es ovalo con borde icono de color y etiqueta debajo`() {
        val src = mainSrc("AppScreens.kt")
        val tile = src.substringAfter("private fun ClipSheetTile(")
            .substringBefore("fun EmojiPickerPanel(")
        assertTrue("óvalo con borde como el video",
            tile.contains(".height(CLIP_TILE_OVAL_HEIGHT_DP.dp)") &&
                tile.contains(".border(1.dp, CrmColors.Divider, RoundedCornerShape(50))"))
        assertTrue("etiqueta debajo", tile.contains("text = label") &&
            tile.indexOf("Spacer(modifier = Modifier.height(6.dp))") < tile.indexOf("text = label"))
        for (icon in listOf(
            "WaDocIcon(iconColor)", "WaShopIcon(iconColor)", "WaBoltIcon(iconColor)",
            "WaContactIcon(iconColor)", "WaPollIcon(iconColor)", "WaCalendarIcon(iconColor)",
            "WaImageIcon(iconColor)", "WaStickerIcon(iconColor)", "WaMicIcon(iconColor)",
            "WaReceiptIcon(iconColor)", "WaCameraIcon(iconColor)"
        )) {
            assertTrue("falta $icon", tile.contains(icon))
        }
        assertFalse("sin emojis de interfaz", tile.contains("📎") || tile.contains("📷"))
    }

    @Test
    fun `cada opcion del clip hace lo que hacia con sus avisos`() {
        val chat = chatScreen()
        assertTrue("documento", chat.contains("\"Documento\" -> docPickerLauncher.launch(arrayOf(\"*/*\"))"))
        assertTrue("foto o video", chat.contains("\"Foto o video\" -> mediaPickerLauncher.launch(arrayOf(\"image/*\", \"video/*\"))"))
        assertTrue("sticker", chat.contains("\"Sticker\" -> stickerPickerLauncher.launch(arrayOf(\"image/*\"))"))
        assertTrue("audio graba", chat.contains("\"Audio\" -> startRecording()"))
        assertTrue("contacto", chat.contains("\"Contacto\" -> {") && chat.contains("showContactPicker = true"))
        assertTrue("encuesta", chat.contains("\"Encuesta\" -> showPollDialog = true"))
        assertTrue("respuesta rápida abre mover en la píldora",
            chat.contains("\"Respuesta rápida\" -> {") && chat.contains("showMovePanel = true"))
        assertTrue("cámara abre la cámara de la app", chat.contains("\"Cámara\" -> showCamera = true"))
        assertTrue("avisos honestos de API oficial",
            chat.contains("Los eventos necesitan la API oficial de WhatsApp Business") &&
                chat.contains("El catálogo necesita la API oficial de WhatsApp Business") &&
                chat.contains("Los pedidos necesitan la API oficial de WhatsApp Business"))
    }

    @Test
    fun `la hoja se cierra tocando fuera con atras o con el clip`() {
        val chat = chatScreen()
        assertTrue("tocar fuera", chat.contains("if (showMovePanel || showClipMenu) {") &&
            chat.contains("showClipMenu = false"))
        assertTrue("Atrás", chat.contains("showClipMenu -> showClipMenu = false"))
        assertTrue("clip otra vez", chat.contains("showClipMenu = !showClipMenu"))
        assertTrue("al abrir se esconde el teclado, como el video",
            chat.contains("keyboardController?.hide()\n                                    showClipMenu = !showClipMenu"))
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
