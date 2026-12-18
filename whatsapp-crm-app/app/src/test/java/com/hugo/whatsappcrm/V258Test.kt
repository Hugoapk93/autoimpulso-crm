package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.5.8 — Chat como WhatsApp real (capturas de Hugo en claro y
 * video de su app): la pildora de escribir ya no crece al entrar,
 * camara y rayito se deslizan al escribir, la foto va sin la
 * etiqueta inventada del bot, cabecera y caja blancas en claro. */
class V258Test {
    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }
    private fun mainSrc(name: String) =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/$name").readText()
    private fun chatScreen() = mainSrc("AppScreens.kt")
        .substringAfter("fun ChatScreen(")
        .substringBefore("// ------------------------------------------- diálogos v2.3.0")

    @Test fun `la pildora nace en su alto final y no crece al entrar`() {
        // Causa medida en el video: nacia en 56 dp y la animacion
        // la llevaba a los 60 medidos (56 del TextField + 2 + 2 de
        // padding de la fila) en 250 ms, en cada entrada y en cada
        // refresco que recrea la pantalla.
        assertEquals(60f, CHAT_FLOATING_INPUT_PILL_HEIGHT_DP, 0.01f)
        assertEquals(
            CHAT_INPUT_TEXT_FIELD_HEIGHT_DP + 2f * CHAT_INPUT_ROW_VERTICAL_PADDING_DP,
            CHAT_FLOATING_INPUT_PILL_HEIGHT_DP, 0.01f
        )
        assertEquals(76f, chatFloatingInputTopFromBottomDp(), 0.01f)
        assertEquals(92f, CHAT_FLOATING_INPUT_CLEARANCE_DP, 0.01f)
        val chat = chatScreen()
        // Nace en el alto final y la primera medicion se aplica de
        // golpe (snap), no animada; la animacion queda para abrir
        // el rayito o escribir varias lineas ya dentro del chat.
        assertTrue(chat.contains("Animatable(CHAT_FLOATING_INPUT_PILL_HEIGHT_DP)"))
        assertTrue(chat.contains("pillHeightAnim.snapTo(pillContentHeightDp)"))
        assertTrue(chat.contains("pillMeasuredOnce"))
        assertTrue(chat.contains("pillHeightAnim.animateTo("))
        assertFalse("ya no hay animateDpAsState que crezca al entrar",
            mainSrc("AppScreens.kt").contains("by animateDpAsState"))
        // El borde inferior sigue fijo y el contenido pegado abajo.
        assertTrue(chat.contains(".align(Alignment.BottomCenter)"))
        assertTrue(chat.contains(".wrapContentHeight(align = Alignment.Bottom, unbounded = true)"))
    }

    @Test fun `camara y rayito se deslizan al escribir y regresan al borrar`() {
        assertEquals(220, CHAT_ICON_SLIDE_ANIM_MS)
        assertTrue(chatCameraIconVisible(""))
        assertFalse(chatCameraIconVisible("h"))
        assertTrue(chatBoltIconVisible("", movePanelOpen = false))
        assertFalse(chatBoltIconVisible("h", movePanelOpen = false))
        assertTrue(chatBoltIconVisible("/", movePanelOpen = true))
        val chat = chatScreen()
        // Dos AnimatedVisibility (camara y rayito) con deslizamiento
        // horizontal + ancho animado + fundido, en las dos direcciones.
        assertTrue(chat.split("AnimatedVisibility(").size - 1 >= 2)
        assertTrue(chat.contains("visible = chatCameraIconVisible(draft.text)"))
        assertTrue(chat.contains("chatBoltIconVisible(draft.text, showMovePanel)"))
        assertTrue(chat.contains("slideInHorizontally("))
        assertTrue(chat.contains("slideOutHorizontally("))
        assertTrue(chat.contains("expandHorizontally("))
        assertTrue(chat.contains("shrinkHorizontally("))
        assertTrue(chat.contains("fadeIn(tween(CHAT_ICON_SLIDE_ANIM_MS))"))
        assertTrue(chat.contains("fadeOut(tween(CHAT_ICON_SLIDE_ANIM_MS))"))
        // Cara y clip nunca se esconden.
        assertTrue(chat.contains("WaSmileIcon("))
        assertTrue(chat.contains("WaClipIcon("))
    }

    @Test fun `la foto va sin la etiqueta inventada del bot`() {
        val foto = "\uD83D\uDCF7 Imagen"
        assertEquals("", Models.mediaCaption(foto, "image", "/uploads/a.jpeg"))
        assertEquals("", Models.mediaCaption("\uD83C\uDFA5 Video", "video", "/uploads/a.mp4"))
        assertEquals("", Models.mediaCaption("\uD83C\uDFB5 Audio", "audio", "/uploads/a.ogg"))
        assertEquals("", Models.mediaCaption("\uD83D\uDCC4 Documento", "document", "/uploads/a.pdf"))
        // El pie real si se pinta, tal cual.
        assertEquals("Mira esta moto", Models.mediaCaption("Mira esta moto", "image", "/uploads/a.jpeg"))
        assertEquals("Con pie", Models.mediaCaption("Con pie", "video", "/uploads/a.mp4"))
        // Un mensaje de texto que diga Imagen no se toca.
        assertEquals("Imagen", Models.mediaCaption("Imagen", "text", null))
        // El mensaje tal como lo entrega el bot: sin pie pintado.
        val msg = Models.parseMessage(JSONObject(
            """{"id":"1","text":"$foto","mediaUrl":"/uploads/a.jpeg","fromMe":true,"timestamp":"2026-12-18T16:36:00.000Z","type":"image","status":3}"""
        ))
        assertEquals("image", msg.mediaKind)
        assertEquals("", msg.caption)
        // La burbuja: hora encima de la foto y sin etiqueta de media.
        val bubble = mainSrc("AppScreens.kt").substringAfter("fun MessageBubble(")
            .substringBefore("fun StickerBubble(")
        assertTrue(bubble.contains("val mediaOnly"))
        assertTrue(bubble.contains("onMedia = true"))
        assertFalse(bubble.contains("nonImageLabel"))
        assertFalse(bubble.contains("Text(text = msg.safeText"))
        // La optimista tampoco inventa la palabra.
        val main = mainSrc("MainActivity.kt")
        assertFalse(main.contains("caption.ifEmpty"))
        assertFalse(main.contains("optimisticMediaMessage(phone, \"Audio\""))
    }

    @Test fun `video audio y documento como el real con lo que entrega el bot`() {
        assertEquals("video", Models.mediaKind("video", "/uploads/a.mp4"))
        assertEquals("audio", Models.mediaKind(null, "/uploads/a.ogg"))
        assertEquals("document", Models.mediaKind("document", "/uploads/a.pdf"))
        assertEquals("image", Models.mediaKind(null, "/uploads/a.jpg"))
        assertEquals("text", Models.mediaKind("text", null))
        // Extras del bot: nombre real del documento y encuesta.
        val doc = Models.parseMessage(JSONObject(
            """{"id":"2","text":"factura.pdf","mediaUrl":"/uploads/x.pdf","fromMe":false,"timestamp":"2026-12-18T10:00:00.000Z","type":"document","fileName":"factura.pdf","status":1}"""
        ))
        assertEquals("factura.pdf", doc.fileName)
        assertEquals("", doc.caption)
        val poll = Models.parseMessage(JSONObject(
            """{"id":"3","text":"Te gusta?","fromMe":false,"timestamp":"2026-12-18T10:00:00.000Z","type":"poll","pollQuestion":"Te gusta?","pollOptions":["Si","No"],"status":1}"""
        ))
        assertEquals(listOf("Si", "No"), poll.pollOptions)
        val src = mainSrc("AppScreens.kt")
        // Audio: reproducir/pausar, onda, duracion real y token.
        assertTrue(src.contains("private fun AudioBubble("))
        assertTrue(src.contains("Models.audioWaveform("))
        assertTrue(src.contains("setDataSource(context, Uri.parse(url), headers)"))
        assertTrue(src.contains("WaPlayIcon(") && src.contains("WaPauseIcon("))
        // Video dentro de la burbuja con controles.
        assertTrue(src.contains("private fun VideoBubble("))
        assertTrue(src.contains("setMediaController(controller)"))
        // Documento: nombre real y apertura con FileProvider.
        assertTrue(src.contains("private fun DocumentBubble("))
        assertTrue(src.contains("FileProvider.getUriForFile("))
        val manifest = projectFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
        assertTrue(projectFile("app/src/main/res/xml/file_paths.xml").isFile)
    }

    @Test fun `la onda del audio es estable y con barras validas`() {
        val a = Models.audioWaveform("msg-1")
        val b = Models.audioWaveform("msg-1")
        assertEquals(a, b)
        assertEquals(AUDIO_WAVEFORM_BARS, a.size)
        assertTrue(a.all { it in 0.25f..1.0f })
        assertFalse(a == Models.audioWaveform("msg-2"))
    }

    @Test fun `cabecera y caja como WhatsApp real en claro y en oscuro`() {
        val theme = mainSrc("CrmTheme.kt")
        val light = theme.substringAfter("val LightPalette").substringBefore("val DarkPalette")
        val dark = theme.substringAfter("val DarkPalette")
        // Claro: cabecera y pildora blancas, nombre/texto negros,
        // iconos grises, boton negro con icono blanco.
        assertTrue(light.contains("chatHeaderBackground = Color(0xFFFFFFFF)"))
        assertTrue(light.contains("chatHeaderContent = Color(0xFF111B21)"))
        assertTrue(light.contains("chatInputPillBackground = Color(0xFFFFFFFF)"))
        assertTrue(light.contains("chatInputPillIcon = Color(0xFF54656F)"))
        assertTrue(light.contains("sendButtonBackground = Color(0xFF000000)"))
        assertTrue(light.contains("sendButtonContent = Color(0xFFFFFFFF)"))
        assertTrue(light.contains("incomingBubble = Color(0xFFFFFFFF)"))
        assertTrue(light.contains("outgoingBubble = Color(0xFFD9FDD3)"))
        // Oscuro: cabecera #0B141A, pildora #1F2C34, boton inverso.
        assertTrue(dark.contains("chatHeaderBackground = Color(0xFF0B141A)"))
        assertTrue(dark.contains("chatHeaderContent = Color(0xFFE9EDEF)"))
        assertTrue(dark.contains("chatInputPillBackground = Color(0xFF1F2C34)"))
        assertTrue(dark.contains("sendButtonBackground = Color(0xFFFFFFFF)"))
        assertTrue(dark.contains("sendButtonContent = Color(0xFF000000)"))
        val chat = chatScreen()
        assertTrue(chat.contains("containerColor = CrmColors.ChatHeaderBackground"))
        assertTrue(chat.contains("color = CrmColors.ChatHeaderContent"))
        assertTrue(chat.contains("ContactAvatar(phone = phone, sizeDp = 40)"))
        // El switch del bot se queda; sin llamada/video decorativos
        // en la cabecera.
        assertTrue(chat.contains("Switch("))
        val header = chat.substringAfter("topBar = {").substringBefore(") { padding ->")
        assertFalse(header.contains("WaPhoneIcon("))
        assertFalse(header.contains("WaVideoIcon("))
        // Placeholder solo Mensaje.
        assertTrue(chat.contains("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder, maxLines = 1)"))
        // La lista del rayito ya no pinta texto blanco sobre blanco.
        val panel = mainSrc("AppScreens.kt").substringAfter("private fun MoveStepPanel(")
            .substringBefore("private fun ClipSheet(")
        assertFalse(panel.contains("Color.White"))
    }

    @Test fun `garabatos densos como el real y burbuja con hora en linea`() {
        assertEquals(14, DOODLE_GLYPHS_PER_TILE)
        assertTrue(DOODLE_GLYPH_MAX_DP >= 32f)
        assertTrue(DOODLE_TILE_DP <= 200f)
        val icons = mainSrc("WaIcons.kt")
        assertTrue(icons.contains("DOODLE_GLYPHS_PER_TILE"))
        assertTrue(icons.contains("private const val DOODLE_KINDS = 18"))
        assertTrue(icons.contains("CrmColors.IsDarkTheme"))
        // Hora en la misma linea si el texto es corto; debajo si no.
        assertTrue(bubbleMetaInline("Buenas tardes"))
        assertTrue(bubbleMetaInline("Aok"))
        assertFalse(bubbleMetaInline("Bien, ya esta, le estan autorizando 4,500"))
        assertFalse(bubbleMetaInline("linea uno\nlinea dos"))
        assertEquals(10f, BUBBLE_CORNER_DP, 0.01f)
        assertEquals(4f, BUBBLE_MEDIA_PADDING_DP, 0.01f)
        // Fecha centrada en pildora.
        val chat = chatScreen()
        assertTrue(chat.contains("CrmColors.DayChipBackground, RoundedCornerShape(10.dp)"))
    }

    @Test fun `version 2_5_8 artefacto fijo y dependencia de animacion`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 34"))
        assertTrue(gradle.contains("versionName '2.5.8'"))
        assertTrue(gradle.contains("androidx.compose.animation:animation"))
        val wf = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(wf.contains("name: Build WhatsApp CRM Nativa"))
        assertTrue(wf.contains("name: whatsapp-crm"))
        assertFalse(wf.contains("whatsapp-crm-2."))
    }
}
