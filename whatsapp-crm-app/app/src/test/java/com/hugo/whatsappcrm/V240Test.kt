package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.0 — "idéntico a WhatsApp": rediseño visual completo.
 *
 * Hugo mandó 2 capturas de WhatsApp real y pidió que la app se viera
 * IDÉNTICA, y eliminar los emojis usados como iconos ("horribles")
 * para poner iconos vectoriales elegantes y exactos a los de
 * WhatsApp. Solo cambia el ASPECTO: ni el clip, ni el micrófono,
 * ni Mover, ni los filtros, ni el switch, ni el FAB, ni el selector
 * Por niveles/Todas, ni los endpoints.
 *
 * Lo que se comprueba aquí:
 *  - 0 emojis como icono en el código de UI (ni en botones, ni en
 *    cabeceras, ni en comentarios que se cuelan en el grep).
 *  - Paleta EXACTA de WhatsApp en oscuro y en claro (hex medidos).
 *  - Los 24 iconos vectoriales nuevos (WaIcons.kt) y dónde se usan.
 *  - Barra de texto como en la captura: emoji/clip/cámara DENTRO
 *    de la píldora, micrófono/enviar redondo FUERA.
 *  - Fondo de garabatos (vectores, sin imagen externa) y burbujas
 *    con cola y ancho máximo, como en WhatsApp real.
 *  - Versión 2.4.0, versionCode 11.
 *
 * Lo que NO se comprueba aquí (queda en vivo, con la APK de
 * Actions): que el dibujo de cada icono se parezca al de WhatsApp
 * al ojo, y la comparación visual con las 2 capturas de Hugo.
 *
 * Permitido seguir viendo: "✓"/"✓✓" (palomitas de lectura, no son
 * emoji; las dibuja el texto como siempre) y "→" (flecha de texto
 * corrido en las chips del flujo y en la línea del programador, no
 * es un icono). Los emojis DENTRO de los mensajes de los clientes
 * y del bot son contenido y no se tocan.
 */
class V240Test {

    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }

    private fun projectDir(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isDirectory) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }

    private fun mainSrc(name: String): String =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/$name").readText()

    // Emojis como icono: cualquier carácter astral (par sustituto,
    // donde viven TODOS los emojis 📎🎤📷...) más los símbolos BMP
    // que la v2.3.0 usaba como iconos: ⌕ lupa, ✕ cierre, ● punto
    // rojo, ⚡ rayo, ➤ enviar, ⏸/⏯ reproducir, ▶/◀, ❤, ★/☆ y el
    // selector de variación. NO incluye ✓ (palomitas) ni → (texto).
    private val emojiIconos = Regex(
        "[\\uD800-\\uDBFF][\\uDC00-\\uDFFF]|[\u2315\u2715\u25CF\u26A1\u27A4\u23F8\u23EF\u25B6\u25C0\u2764\u2605\u2606\uFE0F]"
    )

    private val uiFiles = listOf(
        "AppScreens.kt", "BottomBarIcons.kt", "WaIcons.kt",
        "MainActivity.kt", "ChatStore.kt", "MediaLoader.kt",
        "Models.kt", "CrmTheme.kt", "BotSections.kt", "ChatMedia.kt"
    )

    @Test
    fun `ningun emoji como icono en el codigo de UI`() {
        for (name in uiFiles) {
            val src = mainSrc(name)
            val found = emojiIconos.findAll(src).map { it.value }.toList()
            assertTrue("emojis en $name: $found", found.isEmpty())
        }
    }

    // CrmTheme.kt no se compila en las pruebas unitarias (necesita
    // Compose), así que la paleta se verifica leyendo el hex del
    // archivo, como hace V221Test con las tarjetas.
    private fun paletteHex(field: String, dark: Boolean): String {
        val src = mainSrc("CrmTheme.kt")
        val block = if (dark) src.substringAfter("val DarkPalette")
            else src.substringAfter("val LightPalette").substringBefore("val DarkPalette")
        val m = Regex("""$field\s*=\s*Color\(0x([0-9A-Fa-f]+)\)""").find(block)
            ?: throw AssertionError("no hay $field en la paleta")
        return m.groupValues[1].uppercase()
    }

    @Test
    fun `la paleta oscura es la exacta de WhatsApp`() {
        assertEquals("FF0B141A", paletteHex("chatBackground", true))
        assertEquals("FF0B141A", paletteHex("headerGreen", true))
        assertEquals("FF202C33", paletteHex("incomingBubble", true))
        assertEquals("FF005C4B", paletteHex("outgoingBubble", true))
        assertEquals("FFE9EDEF", paletteHex("textPrimary", true))
        assertEquals("FFAEBAC1", paletteHex("textSecondary", true))
        assertEquals("FF00A884", paletteHex("brandGreen", true))
        assertEquals("FF25D366", paletteHex("unreadBadge", true))
        assertEquals("FF1F2C34", paletteHex("searchBackground", true))
        assertEquals("FF222D34", paletteHex("divider", true))
        assertEquals("FF53BDEB", paletteHex("ticksBlue", true))
        assertEquals("FF0B141A", paletteHex("surface", true))
    }

    @Test
    fun `la paleta clara es la de WhatsApp real`() {
        assertEquals("FF075E54", paletteHex("headerGreen", false))
        assertEquals("FFEFEAE2", paletteHex("chatBackground", false))
        assertEquals("FFD9FDD3", paletteHex("outgoingBubble", false))
        assertEquals("FFFFFFFF", paletteHex("incomingBubble", false))
        assertEquals("FF111B21", paletteHex("textPrimary", false))
        assertEquals("FF54656F", paletteHex("textSecondary", false))
        assertEquals("FF00A884", paletteHex("brandGreen", false))
        assertEquals("FF25D366", paletteHex("unreadBadge", false))
        assertEquals("FFF0F2F5", paletteHex("searchBackground", false))
        assertEquals("FFE9EDEF", paletteHex("divider", false))
        assertEquals("FF53BDEB", paletteHex("ticksBlue", false))
        assertEquals("FFFFFFFF", paletteHex("surface", false))
    }

    @Test
    fun `WaIcons define los 24 iconos vectoriales y el fondo de garabatos`() {
        val src = mainSrc("WaIcons.kt")
        for (icon in listOf(
            "WaClipIcon", "WaCameraIcon", "WaMicIcon", "WaSendIcon",
            "WaSmileIcon", "WaBoltIcon", "WaSearchIcon", "WaCloseIcon",
            "WaPlusIcon", "WaPlayIcon", "WaPauseIcon", "WaDocIcon",
            "WaContactIcon", "WaPollIcon", "WaStickerIcon",
            "WaCalendarIcon", "WaShopIcon", "WaReceiptIcon",
            "WaVideoIcon", "WaImageIcon", "WaAudioIcon", "WaBellIcon",
            "WaBackIcon", "WaDoodleBackground"
        )) {
            assertTrue("falta $icon", src.contains("fun $icon"))
        }
        assertTrue("los iconos se dibujan con Canvas", src.contains("Canvas("))
        assertFalse("sin imagen externa para el fondo", src.contains("painterResource"))
        assertFalse("sin drawable externo", src.contains("R.drawable"))
    }

    @Test
    fun `la barra de texto es la de WhatsApp, iconos dentro de la pildora y micro fuera`() {
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        assertTrue("cara dentro de la píldora", chat.contains("WaSmileIcon"))
        assertTrue("clip dentro de la píldora", chat.contains("WaClipIcon"))
        assertTrue("cámara dentro de la píldora", chat.contains("WaCameraIcon"))
        assertTrue("la píldora flotante es el fondo de entrada (v2.4.7: esquina 28 dp)", chat.contains("CrmColors.ChatInputPillBackground, RoundedCornerShape(CHAT_FLOATING_INPUT_CORNER_DP.dp)"))
        assertTrue("la cara vuelve a enfocar la caja al cerrar el selector", chat.contains("inputFocus.requestFocus()"))
        assertTrue("la cámara abre la cámara dentro de la app (v2.4.9)", chat.contains("showCamera = true") && chat.contains("ChatCameraScreen("))
        assertTrue("micrófono si no hay texto", chat.contains("WaMicIcon(CrmColors.SendButtonContent)"))
        assertTrue("enviar si hay texto", chat.contains("WaSendIcon(CrmColors.SendButtonContent)"))
        assertFalse("sin emoji de clip", chat.contains("\"📎\""))
        assertFalse("sin emoji de micrófono", chat.contains("\"🎤\""))
    }

    @Test
    fun `la hoja del clip usa ovalos con iconos de color vectoriales`() {
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        for (icon in listOf(
            "WaCameraIcon(iconColor)", "WaDocIcon(iconColor)", "WaMicIcon(iconColor)",
            "WaContactIcon(iconColor)", "WaPollIcon(iconColor)", "WaStickerIcon(iconColor)",
            "WaBoltIcon(iconColor)", "WaCalendarIcon(iconColor)", "WaShopIcon(iconColor)",
            "WaReceiptIcon(iconColor)", "WaImageIcon(iconColor)"
        )) {
            assertTrue("falta $icon en el menú", chat.contains(icon))
        }
        for (label in listOf(
            "Foto o video", "Documento", "Audio", "Contacto", "Encuesta",
            "Sticker", "Respuesta rápida", "Evento", "Catálogo", "Pedido", "Cámara"
        )) {
            assertTrue("falta la opción $label", chat.contains("\"$label\""))
        }
        assertTrue("el óvalo lleva borde e icono de color (video v2.4.9)", src.contains(".border(1.dp, CrmColors.Divider, RoundedCornerShape(50))"))
        assertTrue("los avisos siguen sin emoji", chat.contains("Los eventos necesitan la API oficial de WhatsApp Business"))
    }

    @Test
    fun `el chat tiene fondo de garabatos y burbujas con cola y ancho maximo`() {
        val src = mainSrc("AppScreens.kt")
        assertTrue("fondo de garabatos", src.contains("WaDoodleBackground(Modifier.fillMaxSize())"))
        assertTrue("ancho máximo de burbuja", src.contains("widthIn(max = BUBBLE_MAX_WIDTH_DP.dp)"))
        assertTrue("cola de la burbuja", src.contains("Cola de la burbuja"))
        assertTrue("la cola usa el color de la burbuja", src.contains("bubbleColor"))
    }

    @Test
    fun `buscador visor y editor usan iconos vectoriales`() {
        // v2.4.5: la puerta de permisos (con sus iconos de cámara y
        // campana) se eliminó; el resto sigue vectorial, sin emojis.
        val src = mainSrc("AppScreens.kt")
        assertTrue("lupa del buscador", src.contains("WaSearchIcon(CrmColors.TextSecondary"))
        assertTrue("cierre del buscador", src.contains("WaCloseIcon(CrmColors.TextSecondary"))
        assertFalse("sin puerta de permisos", src.contains("PermissionsGateScreen"))
        assertTrue("cierre del visor", src.contains("WaCloseIcon("))
        assertTrue("cierre del editor de opciones", src.contains("WaCloseIcon(") && src.contains("color = CrmColors.ErrorRed"))
        assertTrue("atrás del chat", src.contains("WaBackIcon("))
        assertTrue("atrás de las migas", src.contains("WaBackIcon(") && src.contains("color = CrmColors.BrandGreen"))
    }

    @Test
    fun `grabacion y audio usan punto e iconos de reproduccion`() {
        val src = mainSrc("AppScreens.kt")
        assertTrue("icono de audio", src.contains("WaAudioIcon(CrmColors.ChatInputPillContent"))
        assertTrue("reproducir", src.contains("WaPlayIcon(CrmColors.BrandGreen"))
        assertTrue("pausar", src.contains("WaPauseIcon(CrmColors.BrandGreen"))
        assertTrue("punto rojo dibujado", src.contains("background(Color(0xFFE53935), CircleShape)"))
        assertFalse("sin punto de texto", src.contains("\"●\""))
    }

    @Test
    fun `el FAB usa el icono vectorial y FIN DEL FLUJO no lleva bandera`() {
        val src = mainSrc("AppScreens.kt")
        assertTrue("FAB con icono", src.contains("WaPlusIcon(Color.White, iconSize = 28.dp)"))
        assertFalse("sin + de texto en el FAB", src.contains("Text(text = \"+\""))
        assertTrue("fin del flujo en texto", src.contains("\"FIN DEL FLUJO\""))
        assertFalse("sin bandera", src.contains("🏁"))
        assertTrue("actual con punto dibujado", src.contains("\"actual\""))
        assertFalse("sin punto de texto en Mover", src.contains("\"● actual\""))
    }

    @Test
    fun `las etiquetas de medios no llevan emoji`() {
        assertEquals("Vídeo", MediaLoader.nonImageLabel("video", "/uploads/m.mp4"))
        assertEquals("Audio", MediaLoader.nonImageLabel("audio", "/uploads/m.ogg"))
        assertEquals("Sticker", MediaLoader.nonImageLabel("sticker", null))
        assertEquals("Documento", MediaLoader.nonImageLabel("document", "/uploads/a.pdf"))
        assertEquals("Contacto", MediaLoader.nonImageLabel("contact", null))
        assertEquals("Encuesta", MediaLoader.nonImageLabel("poll", null))
        assertEquals("Multimedia", MediaLoader.nonImageLabel("text", "/uploads/m.dat"))
        // Vista previa de la lista: un mensaje solo con imagen se
        // lee "Imagen", sin emoji, como en WhatsApp real.
        val store = ChatStore()
        store.applyUsers(
            listOf(ChatUser("528991234567", "Ana", "Hola", "2026-12-05T10:00:00.000Z", 0, true, null, false))
        )
        val msg = ChatMessage(
            id = "wamid.1", text = "", mediaUrl = "/uploads/1.jpg", fromMe = false,
            stepId = null, timestamp = "2026-12-05T10:01:00.000Z", type = "image",
            reaction = null, deleted = false, status = 1
        )
        store.applyEvent(SocketEvent.MessageFull(msg, "528991234567"))
        assertEquals("Imagen", store.chats[0].lastMessage)
    }

    @Test
    fun `la lista sigue con insignia verde y hora en verde si no leido`() {
        val src = mainSrc("AppScreens.kt")
        val row = src.substringAfter("fun ChatRow").substringBefore("fun ChatScreen")
        assertTrue("insignia verde", row.contains("CrmColors.UnreadBadge"))
        assertTrue("hora en verde si no leído", row.contains("if (unread > 0) CrmColors.BrandGreen"))
        assertTrue("avatar de iniciales", row.contains("InitialsAvatar"))
        assertTrue("divisor de WhatsApp", src.contains("Divider(color = CrmColors.Divider)"))
    }

    @Test
    fun `Mover switch y filtros siguen intactos`() {
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        // v2.4.1: "Mover" ya NO es botón de texto en la cabecera
        // (ocupaba mucho junto al switch): es el rayo dentro de la
        // píldora, que abre el mismo diálogo de siempre.
        val header = chat.substringAfter("actions = {").substringBefore("colors = TopAppBarDefaults")
        assertFalse("sin botón Mover en la cabecera", header.contains("\"Mover\""))
        assertTrue("rayo dentro de la píldora", chat.contains("WaBoltIcon("))
        assertTrue("el rayo abre la lista de mover con la diagonal (v2.4.12)", chat.contains("openMovePanel()") && chat.contains("closeMovePanel()"))
        assertTrue("diálogo de mover", chat.contains("\"Mover al cliente\""))
        assertTrue("confirmación de mover", chat.contains("confirmMoveStep"))
        assertTrue("switch de pausa", chat.contains("Switch("))
        assertTrue("subtítulo de estado", chat.contains("Bot activado"))
        assertTrue("chips del filtro", chat.contains("filterOpts"))
        assertTrue("confirmación del filtro", chat.contains("confirmFilter"))
        assertTrue("selector Por niveles/Todas", src.contains("\"Por niveles\"") && src.contains("\"Todas\""))
    }

    @Test
    fun `las palomitas siguen siendo texto con azul de lectura`() {
        assertEquals("✓", Models.ticksFor(1).icon)
        assertEquals("✓✓", Models.ticksFor(2).icon)
        assertEquals("✓✓", Models.ticksFor(3).icon)
        assertTrue(Models.ticksFor(3).blue)
        assertFalse(Models.ticksFor(2).blue)
        assertEquals("FF53BDEB", paletteHex("ticksBlue", true))
        assertEquals("FF53BDEB", paletteHex("ticksBlue", false))
    }

    @Test
    fun `version interna y artefacto fijo de Actions`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(Regex("""versionCode \d+""").containsMatchIn(gradle))
        assertTrue(Regex("""versionName '[0-9]+\.[0-9]+\.[0-9]+'""").containsMatchIn(gradle))
        val workflow = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }

    @Test
    fun `la barra inferior sigue con sus 5 secciones vectoriales`() {
        // Actualizado en v2.4.2: la barra es una píldora flotante SIN
        // texto (solo iconos). El verde del activo vive ahora en
        // BottomBarIcons.kt (icono relleno en blanco), no en la
        // etiqueta, que ya no existe.
        val src = mainSrc("AppScreens.kt")
        val bar = src.substringAfter("fun CrmBottomBar")
        assertTrue("píldora del activo", bar.contains("CrmColors.SelectedIndicator"))
        assertTrue("icono vectorial", bar.contains("SectionIcon(section = section, selected = selected)"))
        assertFalse("sin etiquetas visibles en la píldora", bar.contains("text = section.title"))
        assertTrue("el nombre solo va como descripción de accesibilidad", bar.contains("contentDescription = section.title"))
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue("activo blanco relleno (v2.4.6)", icons.contains("FloatingBarContent"))
        for (section in listOf("Section.CHATS", "Section.FLUJO", "Section.PREGUNTAS", "Section.AGENDA", "Section.CONFIG")) {
            assertTrue("falta $section", icons.contains(section))
        }
    }
}
