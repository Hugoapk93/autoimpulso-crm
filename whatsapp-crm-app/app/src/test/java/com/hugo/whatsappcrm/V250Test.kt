package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.5.0 — nativa con la estética v27 de escritorio, sin cascarón
 * (Hugo lo eligió el 2026-12-16 tras discutir cascarón vs nativa).
 * Referencia leída: lote whatsapp-botones-interactivos-lote-v27,
 * public/css/styles.css (capa v25/v26/v27) y public/js/flow.js
 * (STEP_ICONS/STEP_TYPES, selector de tipo y destino).
 */
class V250Test {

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

    private fun step(id: String, type: String) = FlowStep(
        id = id, type = type, message = "", nextStep = "",
        options = emptyList(), keywords = emptyList(), saveVar = "", rawJson = "{}"
    )

    // ------------------------------------------ sistema visual v27
    @Test
    fun `tokens v27 medidos en el CSS de escritorio`() {
        assertEquals(16, BotSections.V27_CARD_RADIUS_DP)
        assertEquals(12, BotSections.V27_INPUT_RADIUS_DP)
        assertEquals(64, BotSections.V27_HEADER_MIN_HEIGHT_DP)
        assertEquals(34, BotSections.V27_STEP_ICON_BOX_DP)
        assertEquals(10, BotSections.V27_STEP_ICON_RADIUS_DP)
        assertEquals(30, BotSections.V27_DEST_ICON_BOX_DP)
        assertEquals(46, BotSections.V27_TYPE_SELECTOR_HEIGHT_DP)
        val theme = mainSrc("CrmTheme.kt")
        // Claro v27: global #f0f2f5, tarjeta blanca, primario oscuro
        // #008069, texto secundario AA #54656f, encabezado #f0f2f5.
        for (hex in listOf("0xFFF0F2F5", "0xFF008069", "0xFF54656F", "0xFFEFEAE2", "0xFFD9FDD3")) {
            assertTrue("falta $hex claro", theme.contains(hex))
        }
        // Oscuro v35: global #000, tarjeta #0d0d0d, encabezado
        // #111111, secundario #b3b3b3, icono verde #25d366.
        for (hex in listOf("0xFF000000", "0xFF0D0D0D", "0xFF111111", "0xFFB3B3B3", "0xFF25D366")) {
            assertTrue("falta $hex oscuro", theme.contains(hex))
        }
        assertTrue("formas 9/12/16/20", theme.contains("RoundedCornerShape(9.dp)") &&
            theme.contains("RoundedCornerShape(20.dp)"))
    }

    @Test
    fun `secciones con fondo global encabezado v27 y tarjeta con sombra`() {
        val src = mainSrc("AppScreens.kt")
        assertEquals(6, Regex("containerColor = CrmColors.GlobalBackground").findAll(src).count())
        val topBar = src.substringAfter("private fun SectionTopBar")
            .substringBefore("private fun StepIconBox")
        assertTrue(topBar.contains("SectionHeaderBackground"))
        assertTrue(topBar.contains("V27_HEADER_MIN_HEIGHT_DP"))
        assertTrue("tarjeta con sombra suave", src.contains("defaultElevation = 2.dp"))
        assertTrue("sin marcador", !src.contains("Próximamente en nativo"))
    }

    @Test
    fun `lo pulido por Hugo se conserva`() {
        val src = mainSrc("AppScreens.kt")
        assertTrue("placeholder Mensaje", src.contains("\"Mensaje\""))
        assertTrue("confirmación de mover", mainSrc("Models.kt").contains("¿Mover a \$name a \$step?"))
        val theme = mainSrc("CrmTheme.kt")
        assertTrue("píldora negra", theme.contains("floatingBarBackground = Color(0xFF000000)"))
        assertTrue("cabecera clara verde", theme.contains("headerGreen = Color(0xFF075E54)"))
        assertFalse("sin WebView", src.contains("android.webkit"))
    }

    // ------------------------------------------ iconos de paso
    @Test
    fun `tipos e iconos como STEP_TYPES y STEP_ICONS v26`() {
        assertEquals(
            listOf("menu", "filtro", "input", "message", "cita",
                "cancelar_cita", "espera_catalogo", "fin_bot"),
            BotSections.STEP_TYPES.map { it.first }
        )
        assertEquals("Menú (botones)", BotSections.stepTypeLabel("menu"))
        assertEquals("Cancelar cita", BotSections.stepTypeLabel("cancelar_cita"))
        assertEquals("Mensaje", BotSections.stepTypeLabel("desconocido"))
        assertEquals("message", BotSections.stepIconKind("desconocido"))
        val icons = mainSrc("WaIcons.kt")
        assertTrue(icons.contains("fun StepTypeIcon"))
        for (kind in BotSections.STEP_TYPES.map { it.first } - "message") { // message = rama else
            assertTrue("icono $kind", icons.contains("\"$kind\""))
        }
    }

    @Test
    fun `icono junto al nombre en tarjeta selector y destino`() {
        val src = mainSrc("AppScreens.kt")
        assertTrue("tarjeta", src.contains("StepIconBox(type = step.type)"))
        assertTrue("selector de tipo", src.contains("StepTypeSelector(selected = newType"))
        assertTrue("destino buscable", src.contains("private fun DestinationPicker"))
        assertTrue("destino en siguiente y opciones",
            Regex("DestinationPicker\\(").findAll(src).count() >= 3)
        assertTrue("nombre nuevo = paso nuevo", src.contains("Nombre nuevo = paso nuevo"))
    }

    @Test
    fun `destinos filtrados sin acentos y ordenados`() {
        val steps = listOf(
            step("MENU_PRINCIPAL", "menu"), step("CITA_BANCO", "cita"),
            step("APROBAR", "message")
        )
        assertEquals(listOf("APROBAR", "CITA_BANCO", "MENU_PRINCIPAL"),
            BotSections.filterStepDestinations(steps, "").map { it.id })
        assertEquals(listOf("MENU_PRINCIPAL"),
            BotSections.filterStepDestinations(steps, "menú principal").map { it.id })
        assertEquals("cita", BotSections.destinationIconKind(steps, "cita_banco"))
        assertEquals("message", BotSections.destinationIconKind(steps, "PASO_NUEVO"))
    }

    // ------------------------------------------ paridad: contactos
    @Test
    fun `contactos nativo con endpoints reales de escritorio`() {
        val api = mainSrc("CrmApi.kt")
        assertTrue(api.contains("\"/api/contacts/update\""))
        assertTrue(api.contains("\"/api/contacts/delete\""))
        assertTrue(api.contains("\"/api/contacts\""))
        val src = mainSrc("AppScreens.kt")
        assertTrue(src.contains("fun ContactsScreen"))
        assertTrue("vive en Configuración", src.contains("onOpenContacts"))
        assertFalse("fuera de la píldora", BOTTOM_SECTIONS.contains(Section.CONTACTOS))
        assertEquals(5, BOTTOM_SECTIONS.size)
        assertTrue(BotSections.isValidContactPhone("899 123 4567"))
        assertFalse(BotSections.isValidContactPhone("12345"))
    }

    // ------------------------------------------ paridad: nuevo chat
    @Test
    fun `nuevo chat abre sin enviar como escritorio v27`() {
        val api = mainSrc("CrmApi.kt")
        assertTrue(api.contains("\"/api/chats/lookup\""))
        assertTrue(api.contains("\"/api/chats/open\""))
        val src = mainSrc("AppScreens.kt")
        assertTrue(src.contains("fun NewChatScreen"))
        assertTrue(src.contains("\"Nuevo chat\""))
        assertTrue(src.contains("Sin enviar nada"))
        val parsed = BotSections.parseNewChatResult(
            """{"success":true,"phone":"528991234567","created":true,"current_step":"BIENVENIDA"}"""
        )!!
        assertEquals("528991234567", parsed.phone)
        assertTrue(parsed.created)
        assertEquals("BIENVENIDA", parsed.currentStep)
        assertEquals(null, BotSections.parseNewChatResult("""{"success":false}"""))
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
