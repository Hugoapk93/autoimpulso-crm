package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.8 — Hugo mandó un video de WhatsApp Business real y
 * confirmó que el rayito sigue moviendo al cliente, solo con el
 * diseño de WhatsApp; después añadió la imagen de los iconos de
 * su escritorio para la píldora principal:
 *  1. El panel del rayito igualito al de "Respuestas rápidas":
 *     panel redondeado oscuro encima de la píldora, título, filas
 *     con texto e icono a la derecha, separadores finos, se cierra
 *     tocando fuera / X / Atrás. Contenido: pasos para mover, el
 *     actual marcado, misma confirmación y mismo endpoint.
 *  2. La píldora de escribir negra con iconos blancos.
 *  3. Botón de enviar/micrófono blanco con avioncito/micrófono
 *     negros, como WhatsApp.
 *  4. Iconos de la píldora principal como la imagen: globo,
 *     nodos compartidos, ? en círculo, calendario y engranaje
 *     clásico, trazo fino de una sola línea, blancos sobre negro
 *     con el activo en su cuadrado redondeado translúcido.
 */
class V248Test {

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

    private fun iconBlock(icons: String, name: String, next: String?): String {
        val from = icons.substringAfter("fun $name")
        return if (next == null) from else from.substringBefore("fun $next")
    }

    // -------------------------------------- 1. panel del rayito
    @Test
    fun `las medidas del panel lo alinean con la pildora`() {
        assertEquals(24f, MOVE_PANEL_CORNER_DP, 0.01f)
        assertEquals(360f, MOVE_PANEL_MAX_HEIGHT_DP, 0.01f)
        // v2.4.9: ya no hay margen de panel separado; la píldora
        // crecida usa esquina 24 y la chica 28, con animación.
        assertEquals(24f, chatPillCornerDp(true), 0.01f)
        assertEquals(27.81f, chatPillCornerDp(false), 0.01f)
        assertEquals(250, MOVE_PANEL_ANIM_MS)
    }

    @Test
    fun `el rayito abre el panel estilo WhatsApp y ya no un dialogo`() {
        val chat = chatScreen()
        assertTrue("lista dentro de la píldora", chat.contains("MoveStepPanel("))
        assertTrue("la píldora crece y se encoge con animación (v2.4.9)",
            chat.contains("pillHeightAnim.animateTo(") && chat.contains(".height(pillAnimatedHeightDp)"))
        assertTrue("el rayito abre/cierra el panel (v2.4.12: con diagonal)", chat.contains("openMovePanel()") && chat.contains("closeMovePanel()"))
        assertFalse("ya no es AlertDialog de mover", chat.contains("showMoveDialog"))
        val panel = mainSrc("AppScreens.kt").substringAfter("private fun MoveStepPanel(")
            .substringBefore("private fun ClipSheet(")
        assertFalse("sin segundo módulo: sin fondo ni sombra propios",
            panel.contains(".shadow(") || panel.contains("MovePanelBackground"))
        assertTrue("título arriba", panel.contains("text = \"Mover al cliente\""))
        assertTrue("X para cerrar", panel.contains("WaCloseIcon(") && panel.contains("onClose()"))
        assertTrue("separadores finos", panel.contains("Divider(color = CrmColors.ChatInputPillContent.copy(alpha = 0.12f))"))
        assertTrue("lista con scroll y alto máximo",
            panel.contains("LazyColumn") && panel.contains("heightIn(max = MOVE_PANEL_MAX_HEIGHT_DP.dp)"))
    }

    @Test
    fun `las filas llevan paso resumen e icono a la derecha y el actual marcado`() {
        val panel = mainSrc("AppScreens.kt").substringAfter("private fun MoveStepPanel(")
            .substringBefore("private fun ClipSheet(")
        assertTrue("paso en color de la pildora", panel.contains("text = step.id") && panel.contains("color = CrmColors.ChatInputPillContent"))
        assertTrue("resumen en gris", panel.contains("text = step.summary") && panel.contains("CrmColors.ChatInputPillPlaceholder"))
        assertTrue("icono a la derecha", panel.contains("WaBoltIcon(color = CrmColors.ChatInputPillIcon, iconSize = 20.dp)"))
        assertTrue("actual marcado", panel.contains("step.id == currentStepId") &&
            panel.contains("text = \"actual\"") && panel.contains("CrmColors.BrandGreen"))
        assertTrue("tocar una fila elige el paso", panel.contains(".clickable { onPick(step) }"))
        assertTrue("sin pasos avisa", panel.contains("El flujo aún no cargó"))
    }

    @Test
    fun `mover sigue igual confirmacion y mismo endpoint reactivando`() {
        val chat = chatScreen()
        assertTrue("al elegir sale la confirmación",
            chat.contains("confirmMoveStep = step.id"))
        assertTrue("confirmación solo la pregunta (v2.4.14)", chat.contains("moveConfirmQuestion(name, moveStep)"))
        assertTrue("mismo endpoint reactivando el bot",
            chat.contains("onExecuteStep?.invoke(moveStep, true)"))
        val api = mainSrc("CrmApi.kt")
        assertTrue("POST /api/crm/execute", api.contains("/api/crm/execute"))
        assertTrue("el clip abre el mismo panel",
            chat.contains("\"Respuesta rápida\"") && chat.contains("showMovePanel = true"))
    }

    @Test
    fun `el panel se cierra tocando fuera con atras o con el rayito`() {
        val chat = chatScreen()
        assertTrue("tocar fuera cierra",
            chat.contains("if (showMovePanel || showClipMenu) {") &&
                chat.contains("closeMovePanel()"))
        assertTrue("Atrás cierra", chat.contains("showMovePanel -> closeMovePanel()"))
        assertTrue("emojis y panel no conviven",
            chat.contains("showEmojiPicker = false") && chat.contains("closeMovePanel()"))
    }

    // -------------------------------------- 2. píldora negra
    @Test
    fun `la pildora de escribir es como WhatsApp real en claro y oscuro`() {
        val theme = mainSrc("CrmTheme.kt")
        // v2.5.8: claro blanca con texto negro e iconos grises;
        // oscuro #1a1a1a v35 con texto claro. Ya no negra en los dos.
        val light = theme.substringAfter("val LightPalette").substringBefore("val DarkPalette")
        val dark = theme.substringAfter("val DarkPalette")
        assertTrue(light.contains("chatInputPillBackground = Color(0xFFFFFFFF)"))
        assertTrue(light.contains("chatInputPillContent = Color(0xFF111B21)"))
        assertTrue(light.contains("chatInputPillIcon = Color(0xFF54656F)"))
        assertTrue(dark.contains("chatInputPillBackground = Color(0xFF1A1A1A)"))
        assertTrue(dark.contains("chatInputPillContent = Color(0xFFF2F2F2)"))
        val chat = chatScreen()
        // Grabación y vista previa: píldoras negras esquina 28; la
        // de escribir usa la esquina según crezca o no (v2.4.9).
        assertEquals(2, chat.split(
            ".background(CrmColors.ChatInputPillBackground, RoundedCornerShape(CHAT_FLOATING_INPUT_CORNER_DP.dp))"
        ).size - 1)
        assertTrue("píldora de escribir, esquina según crecida",
            chat.contains(".background(CrmColors.ChatInputPillBackground, RoundedCornerShape(chatPillCornerDp(showMovePanel, chatScreenWidthDp).dp))"))
        assertTrue("cara, clip, cámara y rayito en color de icono",
            chat.split("color = CrmColors.ChatInputPillIcon").size - 1 >= 4)
        assertTrue("texto y cursor en color de contenido",
            chat.contains("color = CrmColors.ChatInputPillContent,") &&
                chat.contains("cursorBrush = SolidColor(CrmColors.ChatInputPillContent)"))
        assertTrue("placeholder Mensaje en gris claro",
            chat.contains("Text(\"Mensaje\", color = CrmColors.ChatInputPillPlaceholder, maxLines = 1)"))
        assertTrue("sigue flotante", chat.contains(".align(Alignment.BottomCenter)"))
    }

    // -------------------------------------- 3. botón blanco
    @Test
    fun `el boton es negro en claro y blanco en oscuro segun el texto`() {
        assertTrue(chatSendButtonShowsPlane("hola"))
        assertTrue(chatSendButtonShowsPlane("  hola  "))
        assertFalse(chatSendButtonShowsPlane(""))
        assertFalse(chatSendButtonShowsPlane("   "))
        val theme = mainSrc("CrmTheme.kt")
        val light = theme.substringAfter("val LightPalette").substringBefore("val DarkPalette")
        val dark = theme.substringAfter("val DarkPalette")
        assertTrue(light.contains("sendButtonBackground = Color(0xFF000000)"))
        assertTrue(light.contains("sendButtonContent = Color(0xFFFFFFFF)"))
        assertTrue(dark.contains("sendButtonBackground = Color(0xFFFFFFFF)"))
        assertTrue(dark.contains("sendButtonContent = Color(0xFF000000)"))
        val chat = chatScreen()
        assertTrue("círculo del boton",
            chat.contains("colors = ButtonDefaults.buttonColors(containerColor = CrmColors.SendButtonBackground)"))
        assertTrue("avioncito con texto", chat.contains("WaSendIcon(CrmColors.SendButtonContent)"))
        assertTrue("micrófono sin texto", chat.contains("WaMicIcon(CrmColors.SendButtonContent)"))
        assertTrue("sigue flotante con sombra al lado de la píldora",
            chat.contains("Modifier.size(chatInputButtonSizeDp(chatScreenWidthDp).dp).shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, CircleShape)"))
    }

    @Test
    fun `avioncito y microfono son los de WhatsApp`() {
        val icons = mainSrc("WaIcons.kt")
        val send = icons.substringAfter("fun WaSendIcon").substringBefore("fun WaSmileIcon")
        assertTrue("avioncito relleno con punta a la derecha",
            send.contains("waFilledPath(color)") && send.contains("lineTo(w * 0.90f, h * 0.50f)"))
        val mic = icons.substringAfter("fun WaMicIcon").substringBefore("fun WaSendIcon")
        assertTrue("cápsula del micrófono rellena",
            mic.contains("drawRoundRect(") && !mic.contains("style = waStroke(w)\n        )\n        drawArc"))
    }

    // -------------------------------------- 4. iconos de la imagen
    @Test
    fun `los 5 iconos son los de la imagen de Hugo de una sola linea`() {
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue("trazo fino", icons.contains("Stroke(width = w * 0.055f"))
        assertTrue("seleccionado solido (v2.5.5)", icons.contains("filled: Boolean"))
        assertTrue("blanco activo, blanco al 62 % inactivo",
            icons.contains("if (selected) content else content.copy(alpha = 0.62f)"))
        assertFalse("sin emojis", icons.contains("📎") || icons.contains("🎤"))
        val theme = mainSrc("CrmTheme.kt")
        assertEquals(1, theme.split("floatingBarBackground = Color(0xFF000000)").size - 1)
    }

    @Test
    fun `chats es el globo redondeado con colita`() {
        val chat = iconBlock(mainSrc("BottomBarIcons.kt"), "ChatBubbleIcon", "FlowIcon")
        assertTrue(chat.contains("drawPath(bubble, color, style = fineStroke(w))"))
        assertFalse("sin líneas dentro", chat.contains("drawLine"))
    }

    @Test
    fun `flujo es nodos compartidos izquierda y dos a la derecha`() {
        val flow = iconBlock(mainSrc("BottomBarIcons.kt"), "FlowIcon", "FaqIcon")
        assertTrue(flow.contains("val left = Offset(w * 0.24f, h * 0.50f)"))
        assertTrue(flow.contains("val topRight = Offset(w * 0.76f, h * 0.24f)"))
        assertTrue(flow.contains("val bottomRight = Offset(w * 0.76f, h * 0.76f)"))
        assertEquals("dos líneas", 2, flow.split("drawLine(color, left,").size - 1)
        assertTrue(flow.contains("drawCircle(color, w * 0.12f, center, style = fineStroke(w))"))
    }

    @Test
    fun `preguntas es el signo dentro de un circulo`() {
        // v2.4.10: signo más grande y grueso para que se distinga.
        val faq = iconBlock(mainSrc("BottomBarIcons.kt"), "FaqIcon", "AgendaIcon")
        assertTrue("círculo", faq.contains("FAQ_ICON_CIRCLE_RADIUS_FRACTION"))
        assertTrue("signo dentro", faq.contains("drawPath(") && faq.contains("FAQ_ICON_DOT_RADIUS_FRACTION"))
    }

    @Test
    fun `agenda es el calendario con anillas y linea superior`() {
        val agenda = iconBlock(mainSrc("BottomBarIcons.kt"), "AgendaIcon", "GearIcon")
        assertTrue(agenda.contains("drawRoundRect(color, topLeft = frame, size = frameSize, cornerRadius = corner, style = fineStroke(w))"))
        assertTrue("línea superior", agenda.contains("Offset(w * 0.16f, h * 0.42f)"))
        assertTrue("dos anillas", agenda.contains("Offset(w * 0.36f, h * 0.10f)") &&
            agenda.contains("Offset(w * 0.64f, h * 0.10f)"))
        assertFalse("sin puntos de días", agenda.contains("drawCircle"))
    }

    @Test
    fun `configuracion es el engranaje clasico de 8 dientes`() {
        val gear = iconBlock(mainSrc("BottomBarIcons.kt"), "GearIcon", null)
        assertTrue(gear.contains("val teeth = 8"))
        assertTrue(gear.contains("val outerR = w * 0.42f"))
        assertTrue(gear.contains("val valleyR = w * 0.34f"))
        assertFalse("sin rayos de sol", gear.contains("drawLine"))
        assertTrue("contorno", gear.contains("drawPath(gear, color, style = fineStroke(w))"))
        assertTrue("círculo del centro", gear.contains("drawCircle(color, w * 0.14f"))
    }

    @Test
    fun `el activo va en su cuadrado redondeado translucido como la imagen`() {
        val bar = mainSrc("AppScreens.kt").substringAfter("fun CrmBottomBar")
        assertTrue("ovalo Instagram 62x32", bar.contains("floatingBarOvalWidthDp(screenWidthDp)"))
        assertTrue("ovalo redondeado", bar.contains("RoundedCornerShape(999.dp)"))
        assertTrue("translúcido detrás", bar.contains("CrmColors.SelectedIndicator"))
        assertFalse("solo iconos, sin texto", bar.contains("text = section.title"))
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
