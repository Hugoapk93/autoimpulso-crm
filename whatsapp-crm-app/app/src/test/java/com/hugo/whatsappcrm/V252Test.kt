package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.5.4 — Hugo manda la tarjeta de escritorio BIENVENIDA y pide:
 *  1. La tarjeta de flujo de la app con ese diseno (acento verde,
 *     cabecera con icono+nombre+insignia de clientes+lapiz, texto
 *     recortado y opciones como filas con flecha, sin destino).
 *  2. Al tocarla, esa misma tarjeta se abre para editar: una sola
 *     tarjeta en pantalla, sin la segunda "Editar BIENVENIDA".
 * Medidas de styles.css/flow.js del lote v27 de escritorio.
 */
class V252Test {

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

    private fun chat(phone: String, step: String?) = ChatUser(
        phone = phone, name = "", lastMessage = "", lastActive = "",
        unreadCount = 0, botEnabled = true, currentStep = step, blocked = false
    )

    // ------------------------------------------ conteo real
    @Test
    fun `clientes por paso es el conteo real de current_step`() {
        // El mismo conteo de escritorio: users.filter(current_step).
        val chats = listOf(
            chat("521", "BIENVENIDA"), chat("522", "BIENVENIDA"),
            chat("523", "BIENVENIDA"), chat("524", "LISTO"),
            chat("525", null), chat("526", ""), chat("527", "  ")
        )
        val counts = BotSections.stepClientCounts(chats)
        assertEquals(3, counts["BIENVENIDA"])
        assertEquals(1, counts["LISTO"])
        // Paso sin clientes: sin insignia (null), como userCount>0.
        assertEquals(null, counts["REAGENDAR_CITA"])
        assertEquals(2, counts.size)
        // La app lo alimenta de los chats reales que ya trae.
        assertTrue(mainSrc("MainActivity.kt")
            .contains("clientCounts = BotSections.stepClientCounts(chatStore.chats)"))
        // current_step viene parseado de GET /api/users.
        assertTrue(mainSrc("Models.kt").contains("currentStep = optStr(json, \"current_step\")"))
    }

    // ------------------------------------------ diseno medido
    @Test
    fun `tarjeta con las medidas de escritorio v27`() {
        assertEquals(5, BotSections.V27_FLOW_ACCENT_DP)
        assertEquals(13, BotSections.V27_FLOW_HEADER_PAD_V_DP)
        assertEquals(16, BotSections.V27_FLOW_HEADER_PAD_H_DP)
        assertEquals(14, BotSections.V27_FLOW_BODY_PAD_V_DP)
        assertEquals(16, BotSections.V27_FLOW_BODY_PAD_H_DP)
        assertEquals(12, BotSections.V27_FLOW_FOOTER_PAD_V_DP)
        assertEquals(10, BotSections.V27_FLOW_CHIP_PAD_V_DP)
        assertEquals(14, BotSections.V27_FLOW_CHIP_PAD_H_DP)
        assertEquals(10, BotSections.V27_FLOW_CHIP_RADIUS_DP)
        assertEquals(12, BotSections.V27_FLOW_BADGE_RADIUS_DP)
        val screens = mainSrc("AppScreens.kt")
        val card = screens.substringAfter("private fun FlowStepCard")
            .substringBefore("private fun CreateFlowStepDialog")
        // Cabecera: icono, nombre, insignia solo si hay clientes, lapiz.
        assertTrue(card.contains("StepIconBox(type = step.type)"))
        assertTrue(card.contains("if (clientCount > 0)"))
        assertTrue(card.contains("WaContactIcon(color = Color.White, iconSize = 12.dp)"))
        assertTrue(card.contains("text = clientCount.toString()"))
        assertTrue(card.contains("WaPencilIcon("))
        assertTrue(card.contains("CrmColors.FlowCardHeaderBackground"))
        // Acento izquierdo verde de arriba a abajo.
        assertTrue(card.contains("V27_FLOW_ACCENT_DP"))
        assertTrue(card.contains(".fillMaxHeight()"))
        // Texto recortado a 3 lineas y filas con flecha sin destino.
        assertTrue(card.contains("maxLines = 3"))
        assertTrue(card.contains("WaArrowRightIcon("))
        assertTrue(card.contains("text = child.label,"))
        assertFalse("sin destino en la fila", card.contains("child.nextStep,"))
        assertTrue(card.contains("\"FIN DEL FLUJO\""))
        // Colores claro/oscuro de cabecera y chip en el tema.
        val theme = mainSrc("CrmTheme.kt")
        assertTrue(theme.contains("flowCardHeaderBackground = Color(0xFFE9EDEF)"))
        assertTrue(theme.contains("flowCardHeaderBackground = Color(0xFF090909)"))
        assertTrue(theme.contains("flowChipBackground = Color(0xFFF3F4F4)"))
        assertTrue(theme.contains("flowChipBackground = Color(0xFF1A1A1A)"))
    }

    // ------------------------------------------ sin duplicado
    @Test
    fun `editar abre la misma tarjeta sin segunda tarjeta`() {
        val screens = mainSrc("AppScreens.kt")
        val flow = screens.substringAfter("fun FlowScreen(")
            .substringBefore("private fun FlowStepCard")
        // Una sola tarjeta por paso y el editor va dentro de ella.
        assertEquals(1, flow.split("FlowStepCard(").size - 1)
        assertEquals(1, flow.split("FlowStepEditor(").size - 1)
        assertTrue(flow.indexOf("FlowStepCard(") < flow.indexOf("FlowStepEditor("))
        // Guardar, borrar y cerrar vuelven a la lista (selectedId null).
        // v2.6.2: +1 por el gesto atras que cierra el editor.
        assertEquals(4, flow.split("selectedId = null").size - 1)
        // El editor ya no es otra tarjeta: es el interior «Editar
        // Paso» de escritorio (v2.5.4) dentro de la misma tarjeta.
        val editor = screens.substringAfter("private fun FlowStepEditor(")
            .substringBefore("fun FaqScreen(")
        assertFalse(editor.contains("SectionCard(") || editor.contains("SectionCard {"))
        assertFalse(editor.contains("\"Editar \${step.id}\""))
        assertTrue(editor.contains("text = \"Editar Paso\""))
        // Los campos del editor siguen completos, con los textos de
        // escritorio v27.
        assertTrue(editor.contains("placeholder = \"Texto del botón\""))
        assertTrue(editor.contains("label = \"Paso destino\""))
        assertTrue(editor.contains("text = \"Guardar Paso\""))
        assertTrue(editor.contains("WaTrashIcon("))
        assertTrue(editor.contains("WaCloseIcon("))
        // Expandida: el editor sustituye cuerpo y pie de la tarjeta.
        val card = screens.substringAfter("private fun FlowStepCard")
            .substringBefore("private fun CreateFlowStepDialog")
        assertTrue(card.contains("if (expanded)"))
        assertTrue(card.contains("editor()"))
    }

    @Test
    fun `guardar sigue usando el mismo cuerpo sin duplicar paso`() {
        val step = FlowStep(
            id = "BIENVENIDA", type = "menu", message = "Hola",
            nextStep = "", options = listOf(FlowOption("Efectivo", "PRESTAMO")),
            keywords = emptyList(), saveVar = "", rawJson = "{\"type\":\"menu\"}"
        )
        val body = BotSections.buildFlowStepSaveBody(
            step, "Hola nuevo", "", listOf(FlowOption("Efectivo", "PRESTAMO"))
        )
        assertTrue(body.contains("\"stepId\":\"BIENVENIDA\""))
        assertTrue(body.contains("Hola nuevo"))
    }

    // ------------------------------------------ version
    @Test
    fun `version interna y artefacto fijo de Actions`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(Regex("""versionCode \d+""").containsMatchIn(gradle))
        assertTrue(Regex("""versionName '[0-9]+\.[0-9]+\.[0-9]+'""").containsMatchIn(gradle))
        val workflow = projectFile(".github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }
}
