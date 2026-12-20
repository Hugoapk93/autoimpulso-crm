package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.6.0 — Capturas de Hugo: en Configuracion los encabezados de
 * grupo salian repetidos y vacios al final, y la agenda gana
 * lapicito como en Flujo: la tarjeta se abre en su sitio con el
 * estado y los botones dentro. */
class V260Test {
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
    private fun agendaScreen() = mainSrc("AppScreens.kt")
        .substringAfter("fun AgendaScreen(")
        .substringBefore("private fun CreateAppointmentDialog(")

    @Test fun `configuracion trae cada encabezado una sola vez`() {
        val src = mainSrc("AppScreens.kt")
        // Los del menu como escritorio, una vez cada uno.
        for (g in listOf("PREFERENCIAS", "PERSONALIZACIÓN DEL BOT", "DATOS")) {
            val needle = "ConfigGroupTitle(\"$g\")"
            assertEquals(g, 1, src.split(needle).size - 1)
        }
        // Ya no quedan los encabezados viejos de cada seccion, que
        // en el menu salian otra vez vacios debajo de las tarjetas.
        assertFalse(src.contains("if (configPage == null) ConfigGroupTitle"))
        // Las filas del menu y las paginas de cada ajuste siguen.
        // v2.6.2: Movil sin titulo de grupo, Modo Oscuro en el menu.
        assertFalse(src.contains("ConfigGroupTitle(\"MÓVIL\")"))
        assertTrue(src.contains("nav = ConfigNavState(page = \"movil\")"))
        assertTrue(src.contains("if (configPage == \"movil\")"))
        assertTrue(src.contains("text = \"Modo Oscuro\""))
    }

    @Test fun `agenda abre la tarjeta en su sitio con lapiz y equis`() {
        val agenda = agendaScreen()
        // Estado de tarjeta abierta, una sola tarjeta por cita.
        assertTrue(agenda.contains("var expandedKey by remember { mutableStateOf<String?>(null) }"))
        assertTrue(agenda.contains("val expanded = expandedKey == apptKey"))
        assertTrue(agenda.contains("key = { BotSections.appointmentKey(it) }"))
        // Lapiz en reposo, X abierta, mismo sitio como en Flujo.
        val pencil = agenda.indexOf("WaPencilIcon(")
        val close = agenda.indexOf("WaCloseIcon(")
        assertTrue(pencil >= 0 && close >= 0)
        assertTrue(agenda.contains("if (expanded) {"))
        // Tocar cabecera o nombre/numero tambien abre.
        assertTrue(agenda.contains("Modifier.fillMaxWidth().clickable { toggleExpanded() }"))
        assertTrue(agenda.contains("if (!expanded) Modifier.clickable { toggleExpanded() }"))
        // Cerrada: fecha/hora, nombre y numero, sin botones.
        val closedPart = agenda.substringBefore("BotSections.appointmentStatusText")
        assertTrue(closedPart.contains("\${appt.date} · \${appt.time}"))
        assertTrue(closedPart.contains("appt.displayName"))
        assertTrue(closedPart.contains("appt.phone"))
        assertFalse(closedPart.contains("Cambiar fecha/hora"))
        assertFalse(closedPart.contains("Cancelar cita"))
        // Abierta: estado y botones dentro de la misma tarjeta,
        // con las mismas acciones de antes.
        val openPart = agenda.substringAfter("BotSections.appointmentStatusText")
        assertTrue(agenda.contains("BotSections.appointmentStatusText(appt.reminded)"))
        assertTrue(openPart.contains("Text(text = \"Cambiar fecha/hora\""))
        assertTrue(openPart.contains("Text(text = \"Cancelar cita\""))
        assertTrue(openPart.contains("onDelete(appt)"))
        assertTrue(openPart.contains("onReschedule(appt, newDate.trim(), newTime.trim())"))
        // Botones uno arriba de otro a todo el ancho (Hugo),
        // no lado a lado.
        val buttons = openPart.substringAfter("uno arriba de otro").substringBefore("Cancelar cita")
        assertTrue(buttons.contains("Column("))
        // La columna y los dos botones, todos a todo el ancho.
        assertEquals(3, buttons.split("modifier = Modifier.fillMaxWidth()").size - 1)
    }

    @Test fun `estado e identidad de la cita`() {
        assertEquals("✓ Recordatorio enviado", BotSections.appointmentStatusText(true))
        assertEquals("Recordatorio pendiente", BotSections.appointmentStatusText(false))
        val a = Appointment("2026-12-18", "10:30", "528999454742", "Maricela", "", true)
        val b = Appointment("2026-12-18", "10:30", "5289999136036", "Otro", "", false)
        assertEquals("2026-12-18|10:30|528999454742", BotSections.appointmentKey(a))
        // Misma hora, cliente distinto: tarjetas distintas.
        assertFalse(BotSections.appointmentKey(a) == BotSections.appointmentKey(b))
    }

    @Test fun `version y artefacto fijo`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 39"))
        assertTrue(gradle.contains("versionName '2.6.3'"))
        val workflow = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.contains("name: Build WhatsApp CRM Nativa"))
        assertTrue(workflow.contains("name: whatsapp-crm"))
        assertFalse(workflow.contains("whatsapp-crm-2."))
    }
}
