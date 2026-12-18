package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.1 — 5 defectos del chat vistos por Hugo en 2 capturas reales
 * de la v2.4.0 (chat con Erick Saúl Granados y con Esposa) y en la
 * captura de referencia de WhatsApp real que mandó después (gato,
 * Bob Esponja y perrito como stickers, barra de texto con el rayo
 * dentro de la píldora, placeholder "Mensaje"):
 *
 *  1. El placeholder "Escribe un mensaje" se partía en dos líneas:
 *     ahora es "Mensaje", como en WhatsApp real, y cabe entero.
 *  2. "Mover" ya no es botón de texto en la cabecera (ocupaba mucho
 *     junto al switch): es el rayo dentro de la píldora, que abre
 *     el mismo diálogo de mover (mismo endpoint).
 *  3. El sticker salía dentro de una burbuja, recortado y con la
 *     etiqueta "Sticker"/"Imagen" debajo: ahora va solo, entero,
 *     sin etiqueta y con la hora en una píldora oscura debajo; la
 *     vista previa de la lista tampoco dice "Sticker".
 *  4. La reacción se veía como una línea de texto debajo del
 *     mensaje: ahora es una píldora pequeña solapada al pie de la
 *     burbuja, con fondo propio y borde.
 *  5. La carita no hacía nada: ahora abre un selector de emojis
 *     dentro de la app que inserta el emoji donde esté el cursor.
 *
 * Lo que NO se comprueba aquí (queda en vivo, con la APK de
 * Actions): que el placeholder se vea entero en el teléfono de
 * Hugo, que el rayo abra el diálogo, que un sticker real se vea
 * entero con su transparencia, que la píldora de reacción se vea
 * como la de WhatsApp al ojo, y que el selector inserte el emoji
 * en el campo real.
 */
class V241Test {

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

    private fun stickerMsg(
        text: String,
        type: String,
        mediaUrl: String?,
        fromMe: Boolean
    ) = ChatMessage(
        id = "wamid.s1", text = text, mediaUrl = mediaUrl, fromMe = fromMe,
        stepId = null, timestamp = "2026-12-05T12:08:00.000Z", type = type,
        reaction = null, deleted = false, status = 1
    )

    // ---------------------------------------------------------- defecto 1
    @Test
    fun `el placeholder es Mensaje y cabe en una linea a 360 dp`() {
        // La píldora deja 116 dp libres para el campo a 360 dp
        // (v2.4.12: márgenes de 8 dp y botón de 52 dp; la fórmula
        // vieja decía 120 dp restando solo 16 dp de márgenes).
        assertEquals(112.38f, Models.inputPillTextWidthDp(360f), 0.01f)
        // "Mensaje" (16 sp) mide ~54 dp: cabe con margen.
        assertTrue(Models.estimatedTextWidthDp("Mensaje", 16f) <= Models.inputPillTextWidthDp(360f))
        assertTrue(Models.messagePlaceholderFits(360f))
        // El anterior, "Escribe un mensaje", medía ~138 dp: NO cabía
        // en los 116 dp, por eso se partía en dos líneas en la captura.
        assertTrue(Models.estimatedTextWidthDp("Escribe un mensaje", 16f) > Models.inputPillTextWidthDp(360f))
        val src = mainSrc("AppScreens.kt")
        assertFalse("sin el placeholder viejo", src.contains("Escribe un mensaje"))
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        assertTrue("placeholder Mensaje en una línea", chat.contains("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder, maxLines = 1)"))
    }

    // ---------------------------------------------------------- defecto 2
    @Test
    fun `sin boton Mover en la cabecera y con rayo dentro de la pildora que abre el mismo dialogo`() {
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        val header = chat.substringAfter("actions = {").substringBefore("colors = TopAppBarDefaults")
        assertFalse("sin botón Mover en la cabecera", header.contains("\"Mover\""))
        assertFalse("la cabecera ya no abre el diálogo", header.contains("showMovePanel"))
        assertTrue("el switch sigue solo en la cabecera", header.contains("Switch("))
        // El rayo va dentro de la píldora, después de la cámara.
        val pillStart = chat.indexOf("WaSmileIcon(")
        val pillEnd = chat.indexOf("Spacer(modifier = Modifier.width(8.dp))", pillStart)
        val pill = chat.substring(pillStart, pillEnd)
        val order = listOf("WaSmileIcon(", "WaClipIcon(", "WaCameraIcon(", "WaBoltIcon(").map { pill.indexOf(it) }
        assertTrue("cara, clip, cámara y rayo dentro de la píldora", order.all { it >= 0 })
        assertEquals("orden: cara, clip, cámara, rayo", order, order.sorted())
        assertTrue("el rayo abre la lista con la diagonal (v2.4.12)", pill.contains("openMovePanel()") && pill.contains("closeMovePanel()"))
        assertTrue("el rayo solo si se puede mover", pill.contains("if (onExecuteStep != null)"))
        assertTrue("el micrófono sigue fuera de la píldora", chat.contains("WaMicIcon(CrmColors.SendButtonContent)"))
        // El diálogo es EL MISMO: lista de pasos, confirmación,
        // mismo endpoint POST /api/crm/execute (onExecuteStep).
        assertTrue(chat.contains("text = \"Mover al cliente\""))
        assertTrue(chat.contains("confirmMoveStep"))
        assertTrue(chat.contains("onExecuteStep?.invoke(moveStep, true)"))
    }

    // ---------------------------------------------------------- defecto 3
    @Test
    fun `el sticker se detecta por type y su etiqueta no es contenido`() {
        // Entrante: el bot guarda type='sticker', texto sintético y webp.
        assertTrue(stickerMsg("👾 Sticker", "sticker", "/uploads/media_1.webp", false).isSticker)
        // Saliente optimista: type='sticker', texto "Sticker".
        assertTrue(stickerMsg("Sticker", "sticker", "/uploads/media_2.webp", true).isSticker)
        // Una foto no es sticker aunque su texto sea una etiqueta.
        assertFalse(stickerMsg("Foto de la moto", "image", "/uploads/media_3.jpeg", false).isSticker)
        assertFalse(stickerMsg("Hola", "text", null, false).isSticker)
        // Respaldo: webp + etiqueta, sin type (filas viejas).
        assertTrue(stickerMsg("Sticker", "text", "/uploads/media_4.webp", false).isSticker)
        // Una foto webp con texto real NO es sticker.
        assertFalse(stickerMsg("Mira", "image", "/uploads/foto.webp", false).isSticker)
        // La etiqueta sintética se reconoce; un texto real, no.
        assertTrue(Models.isStickerPreview("👾 Sticker"))
        assertTrue(Models.isStickerPreview("Sticker"))
        assertTrue(Models.isStickerPreview("  Sticker  "))
        assertFalse(Models.isStickerPreview("Hola"))
        assertFalse(Models.isStickerPreview("Imagen"))
        assertFalse(Models.isStickerPreview("un Sticker"))
        assertFalse(Models.isStickerPreview(null))
        assertFalse(Models.isStickerPreview(""))
        // La lista guarda la etiqueta, pero la fila ya no la pinta.
        val store = ChatStore()
        store.applyUsers(
            listOf(ChatUser("528991234567", "Esposa", "", "2026-12-05T12:00:00.000Z", 0, true, null, false))
        )
        store.applyEvent(SocketEvent.MessageFull(stickerMsg("👾 Sticker", "sticker", "/uploads/media_1.webp", false), "528991234567"))
        assertTrue(Models.isStickerPreview(store.chats[0].lastMessage))
    }

    @Test
    fun `el sticker se pinta solo sin burbuja sin recorte sin etiqueta y con la hora debajo`() {
        val src = mainSrc("AppScreens.kt")
        val bubble = src.substringAfter("fun MessageBubble").substringBefore("fun MediaImage")
        assertTrue("el sticker sale por StickerBubble", bubble.contains("StickerBubble("))
        assertTrue(
            "la rama del sticker va antes de la burbuja",
            bubble.indexOf("if (msg.isSticker)") < bubble.indexOf(".background(bubbleColor)")
        )
        val sticker = src.substringAfter("fun StickerBubble").substringBefore("fun StickerImage")
        assertFalse("sin fondo de burbuja", sticker.contains("background(bubbleColor)"))
        assertFalse("sin etiqueta de texto", sticker.contains("safeText"))
        assertTrue("hora debajo del sticker", sticker.contains("formatBubbleTime"))
        assertTrue("píldora oscura para la hora", sticker.contains("Color.Black.copy(alpha = 0.55f)"))
        assertTrue("palomitas si es mío", sticker.contains("Models.ticksFor(msg.status)"))
        // La imagen: entera, sin recorte, tamaño de WhatsApp (192 dp).
        assertTrue(src.contains("sizeIn(maxWidth = 192.dp, maxHeight = 192.dp)"))
        assertTrue("sin recorte", src.contains("contentScale = ContentScale.Fit"))
        // La foto normal sigue dentro de la burbuja, con su pie.
        assertTrue("la foto sigue con MediaImage en burbuja", bubble.contains("MediaImage("))
        // La vista previa de la lista: icono de sticker, no texto.
        val row = src.substringAfter("fun ChatRow").substringBefore("fun ChatScreen")
        assertTrue(row.contains("Models.isStickerPreview(chat.lastMessage)"))
        assertTrue(row.contains("WaStickerIcon(CrmColors.TextSecondary, iconSize = 20.dp)"))
        // El visor tampoco pone pie a un sticker.
        assertTrue(src.contains("if (msg.caption.isNotEmpty() && !msg.isSticker)"))
    }

    // ---------------------------------------------------------- defecto 4
    @Test
    fun `la reaccion es una pildora solapada y no una linea de texto`() {
        val src = mainSrc("AppScreens.kt")
        assertFalse("sin la reacción como línea de texto", src.contains("Text(text = reaction, fontSize = 13.sp"))
        val bubble = src.substringAfter("fun MessageBubble").substringBefore("fun MediaImage")
        assertTrue("píldora con fondo propio", bubble.contains(".background(CrmColors.SearchBackground, RoundedCornerShape(12.dp))"))
        assertTrue("borde propio", bubble.contains(".border(1.dp, CrmColors.Divider, RoundedCornerShape(12.dp))"))
        assertTrue("solapada al pie de la burbuja", bubble.contains(".offset(y = 10.dp)"))
        assertTrue("en la esquina del remitente", bubble.contains(".align(if (fromMe) Alignment.BottomEnd else Alignment.BottomStart)"))
        assertTrue("hueco debajo para no tapar el siguiente mensaje", bubble.contains("bottom = if (reaction != null) 12.dp else 2.dp"))
        assertTrue("la reacción sigue leyéndose del mensaje", bubble.contains("msg.safeReaction"))
        assertTrue("sin reacción en un mensaje borrado", bubble.contains("if (msg.deleted) null else msg.safeReaction"))
        // También en stickers: su píldora se solapa al pie de la imagen.
        val sticker = src.substringAfter("fun StickerBubble").substringBefore("fun StickerImage")
        assertTrue(sticker.contains("RoundedCornerShape(12.dp)"))
        assertTrue(sticker.contains(".offset(y = 10.dp)"))
    }

    // ---------------------------------------------------------- defecto 5
    @Test
    fun `el selector de emojis inserta en el cursor`() {
        // Vacío: el emoji va solo y el cursor queda detrás.
        assertEquals("😀", EmojiData.insert("", 0, 0, "😀").text)
        assertEquals(2, EmojiData.insert("", 0, 0, "😀").cursor)
        // En medio de la palabra, donde esté el cursor.
        assertEquals("Ho😀la", EmojiData.insert("Hola", 2, 2, "😀").text)
        assertEquals(4, EmojiData.insert("Hola", 2, 2, "😀").cursor)
        // Al principio y al final.
        assertEquals("😀Hola", EmojiData.insert("Hola", 0, 0, "😀").text)
        assertEquals("Hola👍", EmojiData.insert("Hola", 4, 4, "👍").text)
        assertEquals(6, EmojiData.insert("Hola", 4, 4, "👍").cursor)
        // Con selección, la sustituye.
        assertEquals("😂", EmojiData.insert("Hola", 0, 4, "😂").text)
        assertEquals("Ho😂a", EmojiData.insert("Hola", 2, 3, "😂").text)
        // Índices fuera de rango no rompen nada: se ajustan.
        assertEquals("Hola😀", EmojiData.insert("Hola", 99, 99, "😀").text)
        assertEquals("😀Hola", EmojiData.insert("Hola", -3, -3, "😀").text)
        // Varios seguidos, como al escribir.
        val first = EmojiData.insert("", 0, 0, "😀")
        val second = EmojiData.insert(first.text, first.cursor, first.cursor, "👍")
        assertEquals("😀👍", second.text)
        assertEquals(4, second.cursor)
    }

    @Test
    fun `la lista de emojis es amplia y el selector esta conectado a la barra`() {
        assertTrue("más de 100 emojis", EmojiData.EMOJIS.size >= 100)
        assertEquals("sin duplicados", EmojiData.EMOJIS.size, EmojiData.EMOJIS.toSet().size)
        assertTrue("sin entradas vacías ni textos", EmojiData.EMOJIS.all { it.isNotBlank() && it.length <= 4 })
        for (emoji in listOf("😀", "😂", "👍", "❤️", "😍", "🔥")) {
            assertTrue("falta $emoji", EmojiData.EMOJIS.contains(emoji))
        }
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        assertTrue("la carita abre el selector", chat.contains("showEmojiPicker = true"))
        assertTrue("la carita cierra el selector", chat.contains("showEmojiPicker = false"))
        assertTrue("el borrador guarda el cursor", chat.contains("mutableStateOf(TextFieldValue(\"\"))"))
        assertTrue("el emoji se inserta en el cursor", chat.contains("EmojiData.insert("))
        assertTrue("el cursor queda detrás del emoji", chat.contains("TextRange(ins.cursor)"))
        assertTrue("al tocar el campo se cierra el selector", chat.contains(".onFocusChanged { if (it.isFocused) showEmojiPicker = false }"))
        assertTrue("Atrás cierra el selector", chat.contains("showEmojiPicker -> showEmojiPicker = false"))
        assertTrue("el envío sigue mandando el texto", chat.contains("val text = draft.text.trim()"))
        assertTrue("cuadrícula del selector", src.contains("fun EmojiPickerPanel"))
        assertTrue(src.contains("LazyVerticalGrid("))
        assertTrue(src.contains("GridCells.Fixed(EmojiData.COLUMNS)"))
        assertTrue("panel con altura fija", src.contains("EmojiData.PANEL_HEIGHT_DP.dp"))
    }

    // ------------------------------------------------------------- versión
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
