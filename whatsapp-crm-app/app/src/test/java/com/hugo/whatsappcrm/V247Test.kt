package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.7 — Tres ajustes de Hugo tras probar la v2.4.6 ("Quedó muy
 * bien"), con capturas de la lista y del chat:
 *  1. Iconos de la píldora principal minimalistas: la "tuerquita"
 *     de Configuración parecía un sol.
 *  2. El buscador sube un poco hacia la cabecera, sin cambiar su
 *     altura de 48 dp ni su color, y el primer chat se ve completo.
 *  3. La caja de texto y el botón de enviar/micrófono del chat
 *     flotan por encima de los mensajes, como la píldora de la
 *     pantalla principal, con despeje para el último mensaje.
 */
class V247Test {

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

    private fun iconBlock(icons: String, name: String, next: String?): String {
        val from = icons.substringAfter("fun $name")
        return if (next == null) from else from.substringBefore("fun $next")
    }

    private fun chatScreen(): String =
        mainSrc("AppScreens.kt").substringAfter("fun ChatScreen(")
            .substringBefore("// ------------------------------------------- pantalla de contacto")

    // -------------------------------------- 1. iconos minimalistas
    @Test
    fun `la tuerquita es un engranaje de dientes cortos y no un sol`() {
        val icons = mainSrc("BottomBarIcons.kt")
        val gear = iconBlock(icons, "GearIcon", null)
        // Sin rayos: ninguna línea sale del círculo.
        assertFalse("sin rayos de sol", gear.contains("drawLine"))
        // Una silueta de 6 dientes cortos integrados en el contorno.
        assertTrue(gear.contains("val teeth = 8"))
        assertTrue(gear.contains("val outerR = w * 0.42f"))
        assertTrue(gear.contains("val valleyR = w * 0.34f"))
        // El diente sobresale solo 0,08 del ancho (~2,2 dp a 28 dp).
        assertEquals(0.08f, 0.42f - 0.34f, 0.001f)
        assertTrue("silueta de una pieza", gear.contains("gear.close()"))
        assertTrue("círculo del centro", gear.contains("drawCircle(color, w * 0.14f"))
        assertTrue("contorno como la imagen (v2.4.8)", gear.contains("drawPath(gear, color, style = fineStroke(w))"))
    }

    @Test
    fun `los 5 iconos son minimalistas de trazo muy fino blancos sobre negro`() {
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue("trazo fino como la imagen (v2.4.8)", icons.contains("Stroke(width = w * 0.055f"))
        assertFalse("ya no el trazo de la v2.4.6", icons.contains("0.065f"))
        assertFalse(icons.contains("0.075f"))
        assertFalse(icons.contains("0.085f"))
        for (name in listOf("ChatBubbleIcon", "FlowIcon", "FaqIcon", "AgendaIcon", "GearIcon")) {
            assertTrue("falta $name", icons.contains("fun $name"))
        }
        assertTrue("blanco activo, blanco al 62 % inactivo",
            icons.contains("if (selected) content else content.copy(alpha = 0.62f)"))
        assertTrue("huecos recortados con el negro", icons.contains("CrmColors.FloatingBarBackground"))
        assertFalse("sin emojis", icons.contains("📎") || icons.contains("🎤"))
        val theme = mainSrc("CrmTheme.kt")
        assertEquals(1, theme.split("floatingBarBackground = Color(0xFF000000)").size - 1)
    }

    @Test
    fun `chats es solo el globo sin lineas dentro`() {
        val chat = iconBlock(mainSrc("BottomBarIcons.kt"), "ChatBubbleIcon", "FlowIcon")
        assertFalse("sin líneas dentro del globo", chat.contains("drawLine"))
        assertTrue(chat.contains("drawPath(bubble, color, style = fineStroke(w))"))
        assertTrue(chat.contains("style = fineStroke(w)"))
    }

    @Test
    fun `preguntas es el signo dentro de un circulo como la imagen`() {
        // v2.4.8: Hugo mandó la imagen de su escritorio y el icono
        // de Preguntas es el signo DENTRO de un círculo.
        // v2.4.10: signo más grande y grueso para que se distinga.
        val faq = iconBlock(mainSrc("BottomBarIcons.kt"), "FaqIcon", "AgendaIcon")
        assertTrue("círculo alrededor", faq.contains("FAQ_ICON_CIRCLE_RADIUS_FRACTION"))
        assertTrue(faq.contains("drawPath(") && faq.contains("FAQ_ICON_GLYPH_STROKE_FRACTION"))
        assertTrue("punto del signo", faq.contains("FAQ_ICON_DOT_RADIUS_FRACTION"))
    }

    @Test
    fun `agenda sin puntos de dias y flujo en circulos con lineas rectas`() {
        val icons = mainSrc("BottomBarIcons.kt")
        val agenda = iconBlock(icons, "AgendaIcon", "GearIcon")
        assertFalse("sin puntos de días", agenda.contains("drawCircle"))
        assertTrue(agenda.contains("drawRoundRect"))
        val flow = iconBlock(icons, "FlowIcon", "FaqIcon")
        assertTrue("nodos en círculos", flow.contains("drawCircle(color, w * 0.12f"))
        assertEquals("dos líneas rectas", 2, flow.split("drawLine(color, left,").size - 1)
        assertFalse("sin nodos cuadrados", flow.contains("drawRoundRect"))
    }

    // -------------------------------------- 2. buscador subido
    @Test
    fun `el buscador subio 8 dp y mide lo mismo con el mismo color`() {
        // Antes (v2.4.6): cabecera 48 dp, el buscador empezaba a
        // 48 dp de arriba y cabecera + buscador medían 96 dp.
        // v2.4.7: cabecera 40 dp y buscador pegado a 40 dp.
        // v2.4.12: 8 dp de aire fuera de la píldora (bug visual),
        // el buscador empieza a 48 dp y el total es 104 dp. Su
        // alto no cambia.
        assertEquals(40f, CHAT_LIST_HEADER_HEIGHT_DP, 0.01f)
        assertEquals(48f, chatListSearchTopDp(), 0.01f)
        assertEquals(48f, CHAT_LIST_SEARCH_HEIGHT_DP, 0.01f)
        assertEquals(104f, chatListHeaderTotalDp(), 0.01f)
        val list = mainSrc("AppScreens.kt").substringAfter("fun ChatListScreen")
            .substringBefore("fun ChatRow")
        assertTrue("mismo alto", list.contains(".height(CHAT_LIST_SEARCH_HEIGHT_DP.dp)"))
        assertTrue("mismo color", list.contains("CrmColors.SearchBackground, RoundedCornerShape(24.dp)"))
        assertTrue("cabecera de 40 dp", list.contains(".height(CHAT_LIST_HEADER_HEIGHT_DP.dp)"))
        assertTrue("título en una línea sin cortarse", list.contains("maxLines = 1"))
    }

    @Test
    fun `el primer chat se ve completo debajo del buscador`() {
        val list = mainSrc("AppScreens.kt").substringAfter("fun ChatListScreen")
            .substringBefore("fun ChatRow")
        // El buscador va en la columna, encima de la lista (no es
        // overlay): la lista empieza debajo de él, así que el
        // primer chat no queda tapado por el buscador.
        assertTrue("buscador antes que la lista",
            list.indexOf("\"Buscar chats\"") in 0 until list.indexOf("LazyColumn("))
        assertFalse("el buscador no flota sobre la lista", list.contains("align(Alignment.BottomCenter)"))
        // Y el último chat sigue pudiendo subir por encima de la
        // píldora de navegación (96 dp de despeje, v2.4.3).
        assertTrue(list.contains("contentPadding = PaddingValues(bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp)"))
        assertEquals(96.90f, FLOATING_BAR_LIST_BOTTOM_PADDING_DP, 0.01f)
    }

    // -------------------------------------- 3. caja de texto flotante
    @Test
    fun `las medidas de la caja flotante son las de la pildora principal`() {
        // v2.4.12 (Hugo: estirar a lo ancho): margen lateral de
        // 8 dp (antes 16, como la píldora principal) y botón de
        // 52 dp (antes 48). Abajo y sombra, como la principal.
        assertEquals(8f, CHAT_FLOATING_INPUT_SIDE_MARGIN_DP, 0.01f)
        assertEquals(360f * 40f / 945f, CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP, 0.01f)
        assertEquals(8f, CHAT_FLOATING_INPUT_SHADOW_DP, 0.01f)
        assertEquals(360f * 40f / 945f, CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP, 0.01f)
        assertEquals(55.62f, CHAT_FLOATING_INPUT_BUTTON_SIZE_DP, 0.01f)
        // Borde superior de la caja: 16 de margen + 56 de píldora.
        assertEquals(70.86f, chatFloatingInputTopFromBottomDp(), 0.01f)
        // Despeje: 88 dp dejan el último mensaje entero con 16 dp
        // de aire; 72 dp (pegado) y 80 dp ya no bastan.
        assertEquals(86.86f, CHAT_FLOATING_INPUT_CLEARANCE_DP, 0.01f)
        assertTrue(chatFloatingInputClearsLastMessage(CHAT_FLOATING_INPUT_CLEARANCE_DP))
        assertFalse(chatFloatingInputClearsLastMessage(70.86f))
        assertFalse(chatFloatingInputClearsLastMessage(80f))
        assertFalse(chatFloatingInputClearsLastMessage(0f))
    }

    @Test
    fun `la caja flota como overlay y el Scaffold del chat ya no reserva hueco`() {
        val chat = chatScreen()
        assertFalse("ya no es el bottomBar del Scaffold", chat.contains("bottomBar = {"))
        assertFalse("sin fondo de barra de lado a lado", chat.contains("CrmColors.InputBarBackground"))
        assertTrue("overlay alineado abajo", chat.contains(".align(Alignment.BottomCenter)"))
        assertTrue("margen lateral", chat.contains("start = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp"))
        assertTrue("margen inferior", chat.contains("chatFloatingInputBottomMarginDp(chatScreenWidthDp).dp"))
        // Sombra en la píldora de texto y en el botón redondo.
        assertTrue("sombra de la píldora",
            chat.contains(".shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, RoundedCornerShape(chatPillCornerDp(showMovePanel, chatScreenWidthDp).dp))"))
        assertTrue("sombra del botón",
            chat.contains(".shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, CircleShape)"))
        assertTrue("botón redondo de 52 dp (v2.4.12)",
            chat.contains("Modifier.size(chatInputButtonSizeDp(chatScreenWidthDp).dp)"))
    }

    @Test
    fun `los mensajes reservan el despeje para el ultimo mensaje entero`() {
        val chat = chatScreen()
        assertTrue("espaciador de despeje en la lista invertida",
            chat.contains("item(key = \"floating-input-clearance\")"))
        assertTrue(chat.contains("Spacer(modifier = Modifier.height(floatingInputClearanceDp.dp))"))
        assertTrue("despeje por la función pura (v2.4.10: el rayito no lo cambia)",
            chat.contains("val floatingInputClearanceDp = chatFloatingInputClearanceDp("))
        // Con emojis o botones del filtro abiertos, crece lo que ocupan
        // (dentro de la función pura, en Models).
        val models = mainSrc("Models.kt")
        assertTrue(models.contains("EmojiData.PANEL_HEIGHT_DP.toFloat()"))
        assertTrue(models.contains("if (hasFilterOpts) 48f else 0f"))
        assertTrue("lista invertida como siempre", chat.contains("reverseLayout = true"))
    }

    @Test
    fun `la caja flotante conserva Mensaje rayito microfono y enviar`() {
        val chat = chatScreen()
        assertTrue("placeholder solo Mensaje",
            chat.contains("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder, maxLines = 1)"))
        assertFalse(chat.contains("Escribe un mensaje"))
        assertTrue("cara, clip, cámara y rayito dentro de la píldora",
            chat.contains("WaSmileIcon(") && chat.contains("WaClipIcon(") &&
                chat.contains("WaCameraIcon(") && chat.contains("WaBoltIcon("))
        assertTrue("el rayito sigue moviendo al cliente (v2.4.12: con diagonal)", chat.contains("openMovePanel()") && chat.contains("closeMovePanel()"))
        assertTrue("micrófono sin texto, enviar con texto",
            chat.contains("WaMicIcon(CrmColors.SendButtonContent)") && chat.contains("WaSendIcon(CrmColors.SendButtonContent)"))
        assertTrue("selector de emojis sigue", chat.contains("EmojiPickerPanel("))
    }

    @Test
    fun `dentro del chat no aparece la pildora de navegacion`() {
        val chat = chatScreen()
        assertFalse(chat.contains("CrmBottomBar"))
        val activity = mainSrc("MainActivity.kt")
        assertTrue("MainActivity sigue sin píldora en el chat",
            activity.contains("AppScreen.Chat") || activity.contains("is AppScreen.Chat"))
    }

    @Test
    fun `grabacion y vista previa de audio tambien flotan con sombra`() {
        val chat = chatScreen()
        // Las dos filas (grabando y audio grabado) llevan la misma
        // píldora flotante con sombra que la caja de texto.
        // v2.4.9: la píldora de texto usa otra esquina (crece); las
        // 2 de audio conservan la esquina 28.
        assertEquals(2, chat.split(
            ".background(CrmColors.ChatInputPillBackground, RoundedCornerShape(CHAT_FLOATING_INPUT_CORNER_DP.dp))"
        ).size - 1)
        assertTrue(chat.contains("Grabando"))
        assertTrue(chat.contains("Descartar"))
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
