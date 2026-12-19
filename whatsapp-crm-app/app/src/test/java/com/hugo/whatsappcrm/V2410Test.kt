package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.10 — Hugo probó la v2.4.9 en vivo (video y captura) y
 * reportó 2 bugs y 1 ajuste:
 *  1. Al abrir el rayito, la conversación se empujaba hacia
 *     arriba; en WhatsApp real la píldora crece por encima de
 *     los mensajes sin moverlos.
 *  2. Con la cámara frontal aparecía de cabeza.
 *  3. El icono de interrogación de la píldora principal no se
 *     distinguía.
 */
class V2410Test {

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

    // ----------------- 1. el rayito no empuja la conversación
    @Test
    fun `el despeje de mensajes no depende del rayito`() {
        // Sin emojis/clip/filtro: 92 dp (v2.5.8, alto real 60), abra o cierre el rayito.
        // La función ni recibe ese estado, así que el espaciador
        // de la lista invertida no cambia y nada se desplaza.
        assertEquals(86.86f, chatFloatingInputClearanceDp(
            showEmojiPicker = false, showClipMenu = false, hasFilterOpts = false), 0.01f)
        assertEquals(CHAT_FLOATING_INPUT_CLEARANCE_DP, chatFloatingInputClearanceDp(
            showEmojiPicker = false, showClipMenu = false, hasFilterOpts = false), 0.01f)
        val models = mainSrc("Models.kt")
        val fn = models.substringAfter("fun chatFloatingInputClearanceDp(")
            .substringBefore("/** Borde superior de la caja flotante")
        assertFalse("la función no recibe el estado del rayito", fn.contains("showMovePanel"))
        assertFalse("sin la constante que empujaba 400 dp",
            models.contains("const val MOVE_PANEL_CLEARANCE_DP"))
    }

    @Test
    fun `emojis clip y filtro conservan su despeje sin depender del rayito`() {
        // Emojis: 92 + 248 + 8 = 348. Clip: 92 + 308 = 400.
        // Filtro: 92 + 48 = 140, también con el rayito abierto
        // (antes su despeje desaparecía al abrirlo y la lista se
        // movía 48 dp).
        assertEquals(342.86f, chatFloatingInputClearanceDp(
            showEmojiPicker = true, showClipMenu = false, hasFilterOpts = false), 0.01f)
        assertEquals(394.86f, chatFloatingInputClearanceDp(
            showEmojiPicker = false, showClipMenu = true, hasFilterOpts = false), 0.01f)
        assertEquals(134.86f, chatFloatingInputClearanceDp(
            showEmojiPicker = false, showClipMenu = false, hasFilterOpts = true), 0.01f)
    }

    @Test
    fun `la pantalla usa el despeje invariante y la pildora sigue creciendo`() {
        val chat = chatScreen()
        val call = chat.substringAfter("val floatingInputClearanceDp = chatFloatingInputClearanceDp(")
            .substringBefore("LazyColumn(")
        assertFalse("el cálculo no mira el rayito", call.contains("showMovePanel"))
        assertTrue("espaciador como siempre",
            chat.contains("Spacer(modifier = Modifier.height(floatingInputClearanceDp.dp))"))
        // La píldora sigue creciendo/encogiéndose con la lista
        // dentro, como en la v2.4.9: solo dejó de empujar.
        assertTrue("animación de crecer/encoger",
            chat.contains("pillHeightAnim.animateTo(") && chat.contains(".height(pillAnimatedHeightDp)"))
        val panelIdx = chat.indexOf("MoveStepPanel(")
        val inputIdx = chat.indexOf("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder")
        assertTrue("la lista sigue dentro de la píldora", panelIdx in 0 until inputIdx)
        assertTrue("overlay alineado abajo, por encima de los mensajes",
            chat.contains(".align(Alignment.BottomCenter)"))
    }

    // ----------------- 2. cámara frontal derecha
    @Test
    fun `la vista previa frontal ya no sale de cabeza`() {
        // Frontal típica (sensor 270) en vertical: 90, no 270.
        // Esos 180° de más eran el bug del video de Hugo.
        assertEquals(90, ChatMedia.cameraDisplayRotationDegrees(true, 270, 0))
        // Trasera típica (sensor 90) en vertical: 90, intacta.
        assertEquals(90, ChatMedia.cameraDisplayRotationDegrees(false, 90, 0))
        // Las 4 rotaciones de pantalla, frontal sensor 270.
        assertEquals(90, ChatMedia.cameraDisplayRotationDegrees(true, 270, 0))
        assertEquals(0, ChatMedia.cameraDisplayRotationDegrees(true, 270, 90))
        assertEquals(270, ChatMedia.cameraDisplayRotationDegrees(true, 270, 180))
        assertEquals(180, ChatMedia.cameraDisplayRotationDegrees(true, 270, 270))
        // Las 4 rotaciones de pantalla, trasera sensor 90.
        assertEquals(90, ChatMedia.cameraDisplayRotationDegrees(false, 90, 0))
        assertEquals(0, ChatMedia.cameraDisplayRotationDegrees(false, 90, 90))
        assertEquals(270, ChatMedia.cameraDisplayRotationDegrees(false, 90, 180))
        assertEquals(180, ChatMedia.cameraDisplayRotationDegrees(false, 90, 270))
    }

    @Test
    fun `la captura de video conserva su rotacion sin espejo`() {
        // El archivo de vídeo no va espejado: su orientation hint
        // sigue siendo la rotación de captura (frontal 270 en
        // vertical), distinta de la de la vista previa (90).
        assertEquals(270, ChatMedia.cameraCaptureRotationDegrees(true, 270, 0))
        assertEquals(90, ChatMedia.cameraCaptureRotationDegrees(false, 90, 0))
        assertEquals(0, ChatMedia.cameraCaptureRotationDegrees(true, 270, 90))
        assertEquals(90, ChatMedia.cameraCaptureRotationDegrees(true, 270, 180))
        // En frontal vertical difieren 180° (el espejo: ese era
        // el bug); en trasera coinciden siempre.
        assertEquals(180, (ChatMedia.cameraCaptureRotationDegrees(true, 270, 0) -
            ChatMedia.cameraDisplayRotationDegrees(true, 270, 0) + 360) % 360)
        for (display in listOf(0, 90, 180, 270)) {
            assertEquals(
                ChatMedia.cameraCaptureRotationDegrees(false, 90, display),
                ChatMedia.cameraDisplayRotationDegrees(false, 90, display)
            )
        }
    }

    @Test
    fun `cada rotacion va a su sitio en la camara`() {
        val cam = mainSrc("ChatCamera.kt")
        assertTrue("vista previa con compensación de espejo",
            cam.contains("cam.setDisplayOrientation(displayRotationDegreesForCamera())"))
        assertTrue("vídeo con rotación de captura",
            cam.contains("rec.setOrientationHint(captureRotationDegrees())"))
        assertFalse("ya no hay una sola rotación para todo",
            cam.contains("cameraRotationDegrees("))
        // La foto: primero espejo, después girar con la rotación
        // de la vista previa. Al revés salía de cabeza.
        val photo = cam.substringAfter("private fun rotatePhoto(")
            .substringBefore("private fun camcorderProfile(")
        assertTrue("foto con rotación de vista previa",
            photo.contains("val rotation = displayRotationDegreesForCamera()"))
        assertTrue("espejo antes que giro",
            photo.indexOf("matrix.postScale(-1f, 1f)") in 0 until
                photo.indexOf("matrix.postRotate(rotation.toFloat())"))
        assertTrue("espejo solo si la cámara abierta es la frontal",
            photo.contains("val front = actualFrontFacing()"))
    }

    // ----------------- 3. icono de interrogación definido
    @Test
    fun `el signo de interrogacion se distingue a 28 dp`() {
        // Trazo del signo: 0,09 × 28 = 2,52 dp, frente a los
        // 1,54 dp de antes (0,055 × 28). Círculo de 0,42 de radio
        // (23,52 dp de diámetro) y punto de 0,055 (3,08 dp).
        assertEquals(0.42f, FAQ_ICON_CIRCLE_RADIUS_FRACTION, 0.001f)
        assertEquals(0.09f, FAQ_ICON_GLYPH_STROKE_FRACTION, 0.001f)
        assertEquals(0.055f, FAQ_ICON_DOT_RADIUS_FRACTION, 0.001f)
        assertEquals(1.95f, faqIconGlyphStrokeDp(FLOATING_BAR_ICON_SIZE_DP), 0.01f)
        assertTrue("más grueso que el trazo fino de los demás",
            faqIconGlyphStrokeDp(FLOATING_BAR_ICON_SIZE_DP) >
                FLOATING_BAR_ICON_SIZE_DP * 0.055f)
        assertEquals(21.71f, FLOATING_BAR_ICON_SIZE_DP, 0.01f)
    }

    @Test
    fun `el signo es un trazo grande con curva bajada y punto`() {
        val icons = mainSrc("BottomBarIcons.kt")
        val faq = icons.substringAfter("private fun FaqIcon(")
            .substringBefore("private fun AgendaIcon(")
        assertTrue("círculo mayor", faq.contains("FAQ_ICON_CIRCLE_RADIUS_FRACTION"))
        assertTrue("curva del signo en trazo propio",
            faq.contains("cubicTo(") && faq.contains("drawPath("))
        assertTrue("trazo grueso propio", faq.contains("FAQ_ICON_GLYPH_STROKE_FRACTION"))
        assertTrue("punto grande", faq.contains("FAQ_ICON_DOT_RADIUS_FRACTION"))
        assertFalse("ya no el arco pequeño de antes", faq.contains("drawArc("))
        // El signo ocupa de 0,375 a 0,625 de ancho (0,25 = 7 dp),
        // más que el arco anterior de 0,22 (6,16 dp).
        assertTrue(faq.contains("moveTo(w * 0.375f") && faq.contains("w * 0.625f"))
    }

    @Test
    fun `los otros 4 iconos no se tocaron`() {
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue("trazo fino de siempre", icons.contains("Stroke(width = w * 0.055f"))
        assertTrue("globo", icons.contains("drawPath(bubble, color, style = fineStroke(w))"))
        assertTrue("nodos", icons.contains("val left = Offset(w * 0.24f, h * 0.50f)"))
        assertTrue("calendario", icons.contains("val frame = Offset(w * 0.16f, h * 0.20f)"))
        assertTrue("engranaje de 8 dientes", icons.contains("val teeth = 8"))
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
