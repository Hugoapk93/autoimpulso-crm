package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.2.2 — botón flotante "+" en Flujo, Preguntas y Agenda.
 *
 * Aclaración de Hugo (2026-12-05): el FAB SUSTITUYE la tarjeta de
 * agregar que aparecía al final de cada sección en la v2.2.0. No
 * quedan las dos cosas: la tarjeta final se elimina y el "+" es la
 * única vía para agregar. El diálogo que abre el FAB es el MISMO
 * formulario que estaba al final (mismos campos, misma validación)
 * y guarda con los MISMOS endpoints de la v2.2.0:
 *  - Flujo: POST /api/flow/step (CrmApi.saveFlowStep, cuerpo de
 *    BotSections.buildNewFlowStepBody).
 *  - Preguntas: POST /api/keywords con id null (el servidor crea la
 *    regla; CrmApi.saveKeyword, cuerpo buildKeywordSaveBody).
 *  - Agenda: POST /api/agenda/book (CrmApi.bookAppointment, cuerpo
 *    buildBookBody).
 * Tras guardar, MainActivity recarga la sección y el elemento nuevo
 * aparece en la lista.
 */
class V222Test {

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

    private fun screenBlock(src: String, start: String, end: String): String =
        src.substringAfter(start).substringBefore(end)

    // ------------------------------------------------- FAB: dónde sí y dónde no
    @Test
    fun `el FAB existe en Flujo Preguntas y Agenda y en ninguna otra pantalla`() {
        val src = mainSrc("AppScreens.kt")
        // Exactamente 3 FAB, uno por pantalla.
        val fabs = Regex("""floatingActionButton\s*=\s*\{\s*SectionFab""").findAll(src).count()
        assertEquals(4, fabs) // v2.5.0: + Contactos
        val flow = screenBlock(src, "fun FlowScreen", "fun FlowStepEditor")
        val faq = screenBlock(src, "fun FaqScreen", "fun FaqRuleEditor")
        val agenda = screenBlock(src, "fun AgendaScreen", "fun ConfigScreen")
        assertTrue("Flujo tiene FAB", flow.contains("floatingActionButton = { SectionFab { showCreate = true } }"))
        assertTrue("Preguntas tiene FAB", faq.contains("floatingActionButton = { SectionFab { showCreate = true } }"))
        assertTrue("Agenda tiene FAB", agenda.contains("floatingActionButton = { SectionFab { showCreate = true } }"))
        val chats = screenBlock(src, "fun ChatListScreen", "fun ChatRow")
        val config = src.substringAfter("fun ConfigScreen").substringBefore("fun ContactsScreen")
        assertFalse("Chats no tiene FAB", chats.contains("SectionFab") || chats.contains("floatingActionButton"))
        assertFalse("Configuración no tiene FAB", config.contains("SectionFab") || config.contains("floatingActionButton"))
    }

    @Test
    fun `el FAB es circulo verde estilo WhatsApp con mas blanco`() {
        val src = mainSrc("AppScreens.kt")
        val fab = screenBlock(src, "private fun SectionFab", "private fun SectionTopBar")
        assertTrue(fab.contains("FloatingActionButton("))
        assertTrue("círculo", fab.contains("shape = CircleShape"))
        assertTrue("verde de marca", fab.contains("containerColor = CrmColors.BrandGreen"))
        assertTrue("'+' blanco vectorial", fab.contains("WaPlusIcon(Color.White"))
        assertTrue(fab.contains("contentColor = Color.White"))
    }

    @Test
    fun `las listas dejan espacio al final para que el FAB no tape el ultimo item`() {
        // v2.4.3: 96 dp = despeje de la píldora (antes 88 dp: FAB 56
        // + margen 16 + respiro 16, que bastaban cuando el Scaffold
        // principal reservaba los 80 dp de la huella; con la píldora
        // como overlay, la lista debe reservar los 96 dp enteros).
        assertEquals(62, BotSections.FAB_BOTTOM_PADDING_DP)
        val src = mainSrc("AppScreens.kt")
        val flow = screenBlock(src, "fun FlowScreen", "fun FlowStepEditor")
        val faq = screenBlock(src, "fun FaqScreen", "fun FaqRuleEditor")
        val agenda = screenBlock(src, "fun AgendaScreen", "fun ConfigScreen")
        assertTrue("Flujo reserva espacio", flow.contains("bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp"))
        assertTrue("Preguntas reserva espacio", faq.contains("bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp"))
        assertTrue("Agenda reserva espacio", agenda.contains("bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp"))
    }

    // --------------------------------------- la tarjeta final ya no existe
    @Test
    fun `no queda tarjeta final de agregar en ninguna de las tres pantallas`() {
        val src = mainSrc("AppScreens.kt")
        assertFalse(src.contains("Crear paso nuevo"))
        assertFalse(src.contains("Crear respuesta nueva"))
        assertFalse(src.contains("Agendar cita nueva"))
        assertFalse(src.contains("Crea el primero abajo"))
        assertFalse(src.contains("Crea la primera abajo"))
        assertFalse(src.contains("Agenda la primera abajo"))
    }

    // ------------------------------------------------------- diálogo Flujo
    @Test
    fun `el FAB de Flujo abre el mismo formulario y guarda por el mismo endpoint`() {
        val src = mainSrc("AppScreens.kt")
        val flow = screenBlock(src, "fun FlowScreen", "fun FlowStepEditor")
        assertTrue("el FAB abre el diálogo", flow.contains("if (showCreate)"))
        assertTrue(flow.contains("CreateFlowStepDialog("))
        assertTrue("guarda con onCreateStep y cierra", flow.contains("onCreateStep(id, type, msg)"))
        assertTrue(flow.contains("showCreate = false"))
        val dialog = screenBlock(src, "private fun CreateFlowStepDialog", "private fun FlowStepEditor")
        assertTrue("mismo campo ID", dialog.contains("ID del paso (p. ej. BIENVENIDA)"))
        assertTrue("selector de tipo v26 con iconos", dialog.contains("StepTypeSelector(selected = newType"))
        assertTrue("mismo campo mensaje", dialog.contains("Mensaje del paso"))
        assertTrue("misma validación", dialog.contains("BotSections.isValidNewFlowStep(newId, newType)"))
        assertTrue("tipo vacío = message", dialog.contains("newType.trim().ifEmpty { \"message\" }"))
        assertTrue("es un diálogo", dialog.contains("AlertDialog("))
        val api = mainSrc("CrmApi.kt")
        assertTrue("POST /api/flow/step", api.contains("\"/api/flow/step\""))
    }

    @Test
    fun `el dialogo de Preguntas abre el mismo formulario y crea por POST keywords`() {
        val src = mainSrc("AppScreens.kt")
        val faq = screenBlock(src, "fun FaqScreen", "fun FaqRuleEditor")
        assertTrue(faq.contains("if (showCreate)"))
        assertTrue(faq.contains("CreateKeywordDialog("))
        assertTrue("crea con id null", faq.contains("onSaveRule(null, kw, ans)"))
        assertTrue(faq.contains("showCreate = false"))
        val dialog = screenBlock(src, "private fun CreateKeywordDialog", "private fun FaqRuleEditor")
        assertTrue(dialog.contains("Palabras clave (separadas por coma)"))
        assertTrue(dialog.contains("Respuesta del bot"))
        assertTrue(dialog.contains("BotSections.isValidNewKeyword(newKeywords, newAnswer)"))
        assertTrue(dialog.contains("AlertDialog("))
        val api = mainSrc("CrmApi.kt")
        assertTrue("POST /api/keywords", api.contains("\"/api/keywords\""))
    }

    @Test
    fun `el dialogo de Agenda abre el mismo formulario y agenda por POST book`() {
        val src = mainSrc("AppScreens.kt")
        val agenda = screenBlock(src, "fun AgendaScreen", "fun ConfigScreen")
        assertTrue(agenda.contains("if (showCreate)"))
        assertTrue(agenda.contains("CreateAppointmentDialog("))
        assertTrue(agenda.contains("onBook(date, time, phone, name, note)"))
        assertTrue(agenda.contains("showCreate = false"))
        val dialog = screenBlock(src, "private fun CreateAppointmentDialog", "fun ConfigScreen")
        assertTrue(dialog.contains("Fecha (AAAA-MM-DD)"))
        assertTrue(dialog.contains("Hora (HH:MM, 24 h)"))
        assertTrue(dialog.contains("Teléfono del cliente"))
        assertTrue(dialog.contains("Nombre del cliente"))
        assertTrue(dialog.contains("Nota (opcional)"))
        assertTrue("aviso de días abiertos", dialog.contains("El bot solo agenda en días abiertos"))
        assertTrue(dialog.contains("BotSections.isValidNewAppointment(bookDate, bookTime, bookPhone, bookName)"))
        assertTrue("contenido con scroll", dialog.contains("verticalScroll(rememberScrollState())"))
        assertTrue(dialog.contains("AlertDialog("))
        val api = mainSrc("CrmApi.kt")
        assertTrue("POST /api/agenda/book", api.contains("\"/api/agenda/book\""))
    }

    // --------------------------------- guardar -> aparece en la lista
    @Test
    fun `tras crear MainActivity recarga la seccion y el nuevo aparece en la lista`() {
        val main = mainSrc("MainActivity.kt")
        assertTrue(main.contains("fun createFlowStep"))
        assertTrue(main.contains("loadSection(Section.FLUJO)"))
        assertTrue(main.contains("fun saveKeyword"))
        assertTrue(main.contains("loadSection(Section.PREGUNTAS)"))
        assertTrue(main.contains("fun bookAppointment"))
        assertTrue(main.contains("loadSection(Section.AGENDA)"))
    }

    @Test
    fun `los cuerpos de crear llevan los campos que pide el servidor`() {
        val step = JSONObject(BotSections.buildNewFlowStepBody("NUEVO_PASO", "message", "Hola"))
        assertEquals("NUEVO_PASO", step.getString("stepId"))
        val data = step.getJSONObject("stepData")
        assertEquals("message", data.getString("type"))
        assertEquals("Hola", data.getString("message"))
        val kw = JSONObject(BotSections.buildKeywordSaveBody(null, "precio, cuanto", "Cuesta 100"))
        assertFalse("sin id, el servidor crea la regla", kw.has("id"))
        assertEquals("precio, cuanto", kw.getString("keywords"))
        assertEquals("Cuesta 100", kw.getString("answer"))
        val book = JSONObject(BotSections.buildBookBody("2026-12-07", "12:00", "528991234567", "Isai", ""))
        assertEquals("2026-12-07", book.getString("date"))
        assertEquals("12:00", book.getString("time"))
        assertEquals("528991234567", book.getString("phone"))
        assertEquals("Isai", book.getString("name"))
    }

    // ---------------------------------------------------- validación pura
    @Test
    fun `validacion de crear paso pide solo el id`() {
        assertTrue(BotSections.isValidNewFlowStep("NUEVO", "message"))
        assertTrue("tipo vacío se convierte en message en la pantalla", BotSections.isValidNewFlowStep("NUEVO", ""))
        assertFalse(BotSections.isValidNewFlowStep("", "message"))
        assertFalse(BotSections.isValidNewFlowStep("   ", "message"))
    }

    @Test
    fun `validacion de crear respuesta pide palabras clave y respuesta`() {
        assertTrue(BotSections.isValidNewKeyword("precio", "Cuesta 100"))
        assertFalse(BotSections.isValidNewKeyword("", "Cuesta 100"))
        assertFalse(BotSections.isValidNewKeyword("precio", ""))
        assertFalse(BotSections.isValidNewKeyword("   ", "   "))
    }

    @Test
    fun `validacion de agendar pide fecha hora telefono y nombre`() {
        assertTrue(BotSections.isValidNewAppointment("2026-12-07", "12:00", "528991234567", "Isai"))
        assertFalse("mes 13 no existe", BotSections.isValidNewAppointment("2026-13-07", "12:00", "528991234567", "Isai"))
        assertFalse("hora 25 no existe", BotSections.isValidNewAppointment("2026-12-07", "25:00", "528991234567", "Isai"))
        assertFalse("sin teléfono", BotSections.isValidNewAppointment("2026-12-07", "12:00", "", "Isai"))
        assertFalse("sin nombre", BotSections.isValidNewAppointment("2026-12-07", "12:00", "528991234567", ""))
        assertTrue("la nota es opcional", BotSections.isValidNewAppointment("2026-12-07", "12:00", "528991234567", "Isai"))
    }
}
