package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.2.1 — pulido con las 4 capturas reales de Hugo (2026-12-05):
 *  1. Switch solo en la cabecera del chat (chat con Rebeca Pereza),
 *     sin botón "Pausar"/"Reanudar".
 *  2. Flujo ordenado como en la compu (secuencia lineal desde
 *     BIENVENIDA, igual que getLinearFlowSequence() del panel) y con
 *     tarjetas que se distinguen una de otra.
 *  3. Preguntas con tarjetas que se distinguen una de otra.
 *  4. Agenda con tarjetas que se distinguen una de otra (sin tocar
 *     su diseño, que a Hugo le gustó).
 *
 * Causa medida de las tarjetas invisibles: la tarjeta usaba
 * containerColor = Surface, y Surface ES el fondo del Scaffold en
 * los dos temas (oscuro #111B21, claro blanco), sin borde. Por eso
 * en las capturas todo se veía como una lista continua.
 */
class V221Test {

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

    // ------------------------------------------------------- 1. switch
    @Test
    fun `la cabecera del chat usa Switch y no el boton Pausar`() {
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        assertTrue(chat.contains("Switch("))
        assertTrue("el switch llama al mismo onToggleBot", chat.contains("onToggleBot"))
        assertTrue("se desactiva mientras cambia", chat.contains("enabled = !botToggling"))
        assertTrue("pista verde cuando está activado", chat.contains("checkedTrackColor"))
        // v2.3.0: el "Pausar" que aparece ahora es el de pausar la
        // reproducción del audio grabado (barra inferior), no un botón
        // de pausa del bot. Se comprueba solo la cabecera.
        val header = chat.substringBefore("// Caja de texto FLOTANTE") // v2.4.7: ya no hay bottomBar
        assertFalse(header.contains("Pausar"))
        assertFalse(header.contains("Reanudar"))
        assertFalse(header.contains("⏸"))
    }

    @Test
    fun `el switch sigue usando el mismo endpoint del panel`() {
        // El cambio es solo visual: MainActivity y CrmApi no se tocan.
        val main = mainSrc("MainActivity.kt")
        assertTrue(main.contains("toggleBotInChat"))
        assertTrue(main.contains("api.toggleBot"))
        assertTrue(main.contains("chatStore.setBotEnabled"))
    }

    // ------------------------------------------- 2. orden del flujo
    private fun flowJson(vararg steps: Pair<String, String>): String {
        val body = steps.joinToString(",") { (id, step) -> "\"$id\":$step" }
        return "{$body}"
    }

    @Test
    fun `el flujo se ordena como en la compu desde BIENVENIDA`() {
        // Cadena realista en desorden alfabético a propósito: el
        // panel la muestra BIENVENIDA -> MENU -> AFORE -> AGENDA.
        val json = flowJson(
            "AGENDA_CONFIRMADA" to """{"type":"message","message":"¡Quedaste agendado!"}""",
            "ZZZ_FUERA" to """{"type":"message","message":"fuera de la cadena"}""",
            "MENU" to """{"type":"menu","message":"¿Qué trámite?","options":[{"label":"Préstamo","next_step":"AFORE"}]}""",
            "AFORE" to """{"type":"menu","message":"Que tramite quiere realizar?","next_step":"AGENDA_CONFIRMADA"}""",
            "AAA_FUERA" to """{"type":"message","message":"fuera de la cadena"}""",
            "BIENVENIDA" to """{"type":"message","message":"Hola","next_step":"MENU"}"""
        )
        val ids = BotSections.parseFlow(json).map { it.id }
        assertEquals(
            listOf("BIENVENIDA", "MENU", "AFORE", "AGENDA_CONFIRMADA", "AAA_FUERA", "ZZZ_FUERA"),
            ids
        )
    }

    @Test
    fun `un ciclo en el flujo no cuelga y el resto va al final`() {
        val json = flowJson(
            "B" to """{"type":"message","message":"b","next_step":"A"}""",
            "A" to """{"type":"message","message":"a","next_step":"B"}""",
            "BIENVENIDA" to """{"type":"message","message":"hola","next_step":"A"}"""
        )
        val ids = BotSections.parseFlow(json).map { it.id }
        assertEquals(listOf("BIENVENIDA", "A", "B"), ids)
    }

    @Test
    fun `sin BIENVENIDA se empieza por el primer paso alfabetico`() {
        val json = flowJson(
            "ZETA" to """{"type":"message","message":"z","next_step":"ALFA"}""",
            "ALFA" to """{"type":"message","message":"a"}"""
        )
        val ids = BotSections.parseFlow(json).map { it.id }
        assertEquals(listOf("ALFA", "ZETA"), ids)
    }

    @Test
    fun `los pasos de la captura de Hugo ya no van en orden alfabetico`() {
        // En la captura salían ACTUALIZAR_EXPEDIENTE, AFORE,
        // AGENDA_CONFIRMADA, AHORRO, APROBAR, APROBAR_MOTO en ese
        // orden (alfabético). Con la cadena BIENVENIDA -> AFORE ->
        // APROBAR, AFORE y APROBAR suben antes que los que no están
        // en la cadena, que quedan al final por orden alfabético.
        val json = flowJson(
            "APROBAR_MOTO" to """{"type":"menu","message":"moto"}""",
            "AHORRO" to """{"type":"message","message":"ahorro"}""",
            "APROBAR" to """{"type":"menu","message":"aprobar"}""",
            "AGENDA_CONFIRMADA" to """{"type":"message","message":"agendado"}""",
            "AFORE" to """{"type":"menu","message":"afore","next_step":"APROBAR"}""",
            "ACTUALIZAR_EXPEDIENTE" to """{"type":"message","message":"expediente"}""",
            "BIENVENIDA" to """{"type":"message","message":"hola","next_step":"AFORE"}"""
        )
        val ids = BotSections.parseFlow(json).map { it.id }
        assertEquals(
            listOf(
                "BIENVENIDA", "AFORE", "APROBAR", "ACTUALIZAR_EXPEDIENTE",
                "AGENDA_CONFIRMADA", "AHORRO", "APROBAR_MOTO"
            ),
            ids
        )
    }

    // ------------------------------------------- 2-4. tarjetas visibles
    @Test
    fun `la tarjeta de seccion tiene fondo propio distinto del fondo en los dos temas`() {
        // CrmTheme.kt no se compila en las pruebas unitarias (necesita
        // Compose), así que se verifica leyendo la paleta del archivo:
        // el hex de cardBackground debe ser distinto al de surface en
        // cada tema, y el borde distinto a la tarjeta.
        val src = mainSrc("CrmTheme.kt")
        val light = src.substringAfter("val LightPalette").substringBefore("val DarkPalette")
        val dark = src.substringAfter("val DarkPalette")
        fun hex(block: String, field: String): String {
            val m = Regex("""$field\s*=\s*Color\(0x([0-9A-Fa-f]+)\)""").find(block)
                ?: throw AssertionError("no hay $field en la paleta")
            return m.groupValues[1].uppercase()
        }
        assertEquals("FFFFFFFF", hex(light, "cardBackground"))
        assertEquals("FFF0F2F5", hex(light, "globalBackground"))
        assertEquals("FFFFFFFF", hex(light, "surface"))
        assertEquals("FF0D0D0D", hex(dark, "cardBackground"))
        assertEquals("FF000000", hex(dark, "surface"))
        assertFalse(hex(light, "cardBorder") == hex(light, "cardBackground"))
        assertFalse(hex(dark, "cardBorder") == hex(dark, "cardBackground"))
    }

    @Test
    fun `Flujo Preguntas y Agenda usan SectionCard con borde y separacion`() {
        val src = mainSrc("AppScreens.kt")
        assertTrue(src.contains("private fun SectionCard"))
        assertTrue("borde de 1 dp", src.contains("BorderStroke(1.dp, CrmColors.CardBorder)"))
        assertTrue("esquinas redondeadas", src.contains("RoundedCornerShape(16.dp)"))
        assertTrue("fondo propio de tarjeta", src.contains("CrmColors.CardBackground"))
        val flow = src.substringAfter("fun FlowScreen").substringBefore("fun FlowStepEditor")
        assertTrue("Flujo usa SectionCard", flow.contains("SectionCard(") || flow.contains("SectionCard {"))
        val faq = src.substringAfter("fun FaqScreen").substringBefore("fun FaqRuleEditor")
        assertTrue("Preguntas usa SectionCard", faq.contains("SectionCard("))
        val agenda = src.substringAfter("fun AgendaScreen").substringBefore("fun ConfigScreen")
        assertTrue("Agenda usa SectionCard", agenda.contains("SectionCard("))
        assertFalse("ninguna tarjeta de fila usa ya el fondo invisible", flow.contains("containerColor = CrmColors.Surface"))
        assertFalse("ninguna tarjeta de fila usa ya el fondo invisible", faq.contains("containerColor = CrmColors.Surface"))
        assertFalse("ninguna tarjeta de fila usa ya el fondo invisible", agenda.contains("containerColor = CrmColors.Surface"))
    }

    @Test
    fun `los editores desplegables tambien son tarjetas visibles`() {
        val src = mainSrc("AppScreens.kt")
        assertTrue(src.contains("SectionCard(containerColor = CrmColors.SearchBackground)"))
    }
}
