package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.5.9 — Capturas de Hugo (su app y WhatsApp real, mismo chat):
 * la pildora del chat a la misma altura que la principal y las
 * opciones del bot como filas seleccionables, no numeradas. */
class V259Test {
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

    @Test fun `la pildora del chat mide lo mismo que la principal`() {
        // Principal: 146/945 del ancho = 55,6 dp a 360 y 63,5 a 411.
        assertEquals(floatingBarHeightDp(360f), chatInputPillBaseHeightDp(360f), 0.001f)
        assertEquals(floatingBarHeightDp(411f), chatInputPillBaseHeightDp(411f), 0.001f)
        assertEquals(55.62f, chatInputPillBaseHeightDp(360f), 0.01f)
        assertEquals(63.50f, chatInputPillBaseHeightDp(411f), 0.01f)
        // Boton circular a la par, esquina mitad del alto.
        assertEquals(chatInputPillBaseHeightDp(360f), chatInputButtonSizeDp(360f), 0.001f)
        assertEquals(chatInputPillBaseHeightDp(411f), chatInputButtonSizeDp(411f), 0.001f)
        assertEquals(27.81f, chatPillCornerDp(false, 360f), 0.01f)
        assertEquals(31.75f, chatPillCornerDp(false, 411f), 0.01f)
        assertEquals(24f, chatPillCornerDp(true, 411f), 0.01f)
        // Despeje acorde a cada ancho: hueco principal + alto + 16.
        assertEquals(86.86f, chatFloatingInputClearanceDp(false, false, false, 360f), 0.01f)
        assertEquals(96.90f, chatFloatingInputClearanceDp(false, false, false, 411f), 0.01f)
        assertTrue(chatFloatingInputClearsLastMessage(96.90f, 411f))
        assertFalse(chatFloatingInputClearsLastMessage(86.86f, 411f))
        // Nace en ese alto y la primera medicion va de golpe: no
        // vuelve el crecimiento al entrar de la v2.5.8. La fila
        // mide el alto base con una linea y crece desde ahi.
        val chat = chatScreen()
        assertTrue(chat.contains("val chatPillBaseHeightDp = chatInputPillBaseHeightDp(chatScreenWidthDp)"))
        assertTrue(chat.contains("Animatable(chatPillBaseHeightDp)"))
        assertTrue(chat.contains("mutableStateOf(chatPillBaseHeightDp)"))
        assertTrue(chat.contains("pillHeightAnim.snapTo(pillContentHeightDp)"))
        assertTrue(chat.contains(".heightIn(min = chatPillBaseHeightDp.dp)"))
        assertTrue(chat.contains("screenWidthDp = chatScreenWidthDp"))
        assertTrue(chat.contains(".size(chatInputButtonSizeDp(chatScreenWidthDp).dp)"))
        // Campo basico sin alto minimo de 56 que peleaba con el
        // alto proporcional; placeholder solo Mensaje.
        assertTrue(chat.contains("BasicTextField("))
        assertTrue(chat.contains("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder, maxLines = 1)"))
        assertFalse(chat.contains("placeholder = { Text(\"Mensaje\""))
    }

    @Test fun `menu con metadatos se pinta como filas sin numeros ni asteriscos`() {
        // Mensaje tal como lo entrega el bot (extra.interactive
        // esparcido por messageRowToObject) con el texto numerado
        // de respaldo en text, como en la captura de Hugo.
        val msg = Models.parseMessage(JSONObject(
            """{"id":"m1","text":"¿Qué trámite te interesa realizar?\n\n1️⃣ *Préstamo en efectivo*\n2️⃣ *Préstamo para moto*\n3️⃣ *Servicios de Banco*","fromMe":true,"timestamp":"2026-12-18T17:21:00.000Z","type":"text","status":3,"interactive":{"kind":"buttons","body":"¡Buenas tardes! 👋\n\n¿Qué trámite te interesa realizar?","footer":"Selecciona una opción","options":[{"id":"opt:1","label":"Préstamo en efectivo"},{"id":"opt:2","label":"Préstamo para moto"},{"id":"opt:3","label":"Servicios de Banco"}]}}"""
        ))
        assertTrue(msg.interactivePresent)
        val menu = Models.resolveInteractiveMenu(msg)
        assertTrue(menu != null)
        assertEquals("buttons", menu!!.kind)
        assertEquals("Selecciona una opción", menu.footer)
        assertEquals(
            listOf("Préstamo en efectivo", "Préstamo para moto", "Servicios de Banco"),
            menu.options.map { it.label }
        )
        assertFalse(menu.body.contains("1️⃣"))
        assertFalse(menu.options.any { it.label.contains("*") })
        // La burbuja pinta cuerpo, pie con hora y filas con flecha
        // curva y etiqueta verde; tocar no manda nada.
        val bubble = mainSrc("AppScreens.kt").substringAfter("fun MessageBubble(")
            .substringBefore("fun StickerBubble(")
        assertTrue(bubble.contains("Models.resolveInteractiveMenu(msg)"))
        assertTrue(bubble.contains("InteractiveMenuContent(msg = msg, menu = menu)"))
        val content = mainSrc("AppScreens.kt")
            .substringAfter("private fun InteractiveMenuContent(")
            .substringBefore("fun MessageBubble(")
        assertTrue(content.contains("menu.footer"))
        assertTrue(content.contains("BubbleMeta(msg)"))
        assertTrue(content.contains("WaReplyIcon(rowColor"))
        assertTrue(content.contains("CrmColors.PrimaryDark"))
        assertTrue(content.contains("Divider(color = CrmColors.Divider"))
        assertFalse(content.contains("onSend"))
        // Lista de 4-10: fila Ver opciones que despliega.
        assertTrue(content.contains("menu.kind == \"list\""))
        assertTrue(content.contains("WaMenuListIcon("))
        assertTrue(content.contains("expanded = !expanded"))
    }

    @Test fun `menu viejo sin metadatos se parsea y el texto normal queda intacto`() {
        // Viejo: solo el texto numerado guardado por el bot.
        val viejo = Models.parseMessage(JSONObject(
            """{"id":"m2","text":"¿Qué trámite te interesa realizar?\n\n1️⃣ *Préstamo en efectivo*\n2️⃣ *Préstamo para moto*","fromMe":true,"timestamp":"2026-12-18T17:21:00.000Z","type":"text","status":3}"""
        ))
        assertFalse(viejo.interactivePresent)
        val menu = Models.resolveInteractiveMenu(viejo)
        assertTrue(menu != null)
        assertEquals("¿Qué trámite te interesa realizar?", menu!!.body)
        assertEquals(listOf("Préstamo en efectivo", "Préstamo para moto"),
            menu.options.map { it.label })
        // Con la frase vieja de tocar una opcion tambien.
        val conFrase = Models.parseLegacyInteractiveMenu(
            "Elige:\n👇 Toca una opción\n1️⃣ *Sí*\n2️⃣ *No*"
        )
        assertEquals("Elige:", conFrase!!.body)
        assertEquals(2, conFrase.options.size)
        // Texto normal con numeros: NO se convierte en menu.
        assertNull(Models.parseLegacyInteractiveMenu("Te mando 1. pan\n2. leche"))
        assertNull(Models.parseLegacyInteractiveMenu("Quedan 3 lugares\n1️⃣ *Uno* suelto y sigue texto"))
        assertNull(Models.parseLegacyInteractiveMenu("1️⃣ *Sin cuerpo*"))
        assertNull(Models.parseLegacyInteractiveMenu("Cuerpo\n2️⃣ *Empieza en dos*"))
        assertNull(Models.parseLegacyInteractiveMenu("Buenas tardes, deje reviso."))
        // Mensaje del cliente nunca es menu, aunque traiga el patron.
        val cliente = Models.parseMessage(JSONObject(
            """{"id":"m3","text":"Elige:\n1️⃣ *Sí*","fromMe":false,"timestamp":"2026-12-18T17:21:00.000Z","type":"text","status":1}"""
        ))
        assertNull(Models.resolveInteractiveMenu(cliente))
        // Propio nuevo con interactive null explicito: no es menu
        // y no se parsea el respaldo numerado, como el panel.
        val noMenu = Models.parseMessage(JSONObject(
            """{"id":"m4","text":"Elige:\n1️⃣ *Sí*\n2️⃣ *No*","fromMe":true,"timestamp":"2026-12-18T17:21:00.000Z","type":"text","status":3,"interactive":null}"""
        ))
        assertTrue(noMenu.interactivePresent)
        assertNull(Models.resolveInteractiveMenu(noMenu))
        // Formato de WhatsApp sin simbolos a la vista.
        assertEquals("Préstamo en efectivo", Models.plainWaText("*Préstamo en efectivo*"))
        assertEquals("hola mundo", Models.plainWaText("_hola_ ~mundo~"))
        assertEquals("2 * 3 = 6", Models.plainWaText("2 * 3 = 6"))
    }

    @Test fun `lista de opciones y opcion ya tocada`() {
        val msg = Models.parseMessage(JSONObject(
            """{"id":"m5","text":"respaldo","fromMe":true,"timestamp":"2026-12-18T17:21:00.000Z","type":"text","status":3,"interactive":{"kind":"list","body":"¿Para qué día?","footer":"Selecciona una opción","buttonText":"Ver días","options":[{"id":"d1","label":"Lunes"},{"id":"d2","label":"Martes"},{"id":"d3","label":"Miércoles"},{"id":"d4","label":"Jueves"}],"selectedId":"d2","selectedLabel":"Martes"}}"""
        ))
        val menu = Models.resolveInteractiveMenu(msg)!!
        assertEquals("list", menu.kind)
        assertEquals("Ver días", menu.buttonText)
        assertEquals(4, menu.options.size)
        assertFalse(Models.interactiveOptionTapped(menu, menu.options[0]))
        assertTrue(Models.interactiveOptionTapped(menu, menu.options[1]))
    }

    @Test fun `version 2_5_9 artefacto fijo`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 39"))
        assertTrue(gradle.contains("versionName '2.6.3'"))
        val wf = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(wf.contains("name: Build WhatsApp CRM Nativa"))
        assertTrue(wf.contains("name: whatsapp-crm"))
        assertFalse(wf.contains("whatsapp-crm-2."))
    }
}
