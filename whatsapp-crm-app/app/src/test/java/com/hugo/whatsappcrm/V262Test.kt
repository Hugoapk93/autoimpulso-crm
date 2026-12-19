package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.6.2 — Configuración igual que escritorio tras v28-v32 y
 * bug de Hugo: el gesto de retroceder se salía de la app desde
 * una subsección. Atrás baja un nivel cada vez en toda la app. */
class V262Test {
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
    private fun config() = mainSrc("AppScreens.kt")
        .substringAfter("fun ConfigScreen(")
        .substringBefore("fun ContactsScreen(")

    @Test fun `atras baja un nivel cada vez y solo sale en la raiz`() {
        // Pila: encima -> subsección -> padre -> raíz (salir).
        assertEquals(BackAction.CLOSE_OVERLAY,
            resolveBackAction(overlayOpen = true, subsectionOpen = true, hasParent = true))
        assertEquals(BackAction.CLOSE_SUBSECTION,
            resolveBackAction(overlayOpen = false, subsectionOpen = true, hasParent = true))
        assertEquals(BackAction.GO_PARENT,
            resolveBackAction(overlayOpen = false, subsectionOpen = false, hasParent = true))
        assertEquals(BackAction.EXIT,
            resolveBackAction(overlayOpen = false, subsectionOpen = false, hasParent = false))
        // Recorrido completo subsección -> sección -> lista -> salir.
        var overlay = true; var subsection = true; var parent = true
        val recorrido = mutableListOf<BackAction>()
        repeat(4) {
            val a = resolveBackAction(overlay, subsection, parent)
            recorrido += a
            when (a) {
                BackAction.CLOSE_OVERLAY -> overlay = false
                BackAction.CLOSE_SUBSECTION -> subsection = false
                BackAction.GO_PARENT -> parent = false
                BackAction.EXIT -> Unit
            }
        }
        assertEquals(
            listOf(BackAction.CLOSE_OVERLAY, BackAction.CLOSE_SUBSECTION,
                BackAction.GO_PARENT, BackAction.EXIT),
            recorrido
        )
    }

    @Test fun `cada pantalla tiene su manejador de atras`() {
        val screens = mainSrc("AppScreens.kt")
        val main = mainSrc("MainActivity.kt")
        // Sección -> lista principal; en Chats (raíz) no hay
        // manejador y atrás sale.
        assertTrue(main.contains("BackHandler(enabled = s.section != Section.CHATS)"))
        assertTrue(main.contains("screen = AppScreen.Main(Section.CHATS)"))
        // Sin key(uiTick): guardar no recrea la composición ni
        // saca de la subsección abierta.
        assertFalse(main.contains("key(uiTick) {"))
        // Configuración: subsección -> menú.
        assertTrue(config().contains("BackHandler(enabled = configPage != null) { configPage = null }"))
        // Flujo: editor -> nivel del camino.
        assertTrue(screens.contains(
            "BackHandler(enabled = selectedId != null || flowPath.isNotEmpty())"))
        assertTrue(screens.contains(
            "flowPath = BotSections.jumpFlowTo(flowPath, flowPath.size - 2)"))
        // Preguntas: editor abierto se cierra.
        assertTrue(screens.contains("BackHandler(enabled = selectedId != null) { selectedId = null }"))
        // Agenda: reagendar -> tarjeta.
        assertTrue(screens.contains(
            "BackHandler(enabled = rescheduling != null || expandedKey != null)"))
        // Buscadores: primero se limpia la búsqueda.
        assertTrue(screens.contains("BackHandler(enabled = query.isNotEmpty()) { query = \"\" }"))
        // Contactos, Nuevo chat y perfil vuelven a su padre.
        assertEquals(2, screens.split(
            "if (query.isNotEmpty()) query = \"\" else onBack()").size - 1)
        // Desplegables del editor se cierran antes que el editor.
        assertTrue(screens.split("BackHandler(enabled = open) { open = false }").size - 1 >= 3)
        assertTrue(screens.contains("BackHandler(enabled = expanded) { expanded = false }"))
        // Chat: lo de encima en orden y solo al final la lista.
        val chat = screens.substringAfter("fun ChatScreen(")
            .substringBefore("fun ChatListScreen(")
        val orden = listOf(
            "viewerMsg != null", "showCamera", "showContactProfile",
            "mediaPreview != null", "showContactPicker", "showPollDialog",
            "showClipMenu", "showEmojiPicker", "showMovePanel",
            "recording", "audioPreview != null", "else -> onBack()"
        )
        var pos = chat.indexOf("BackHandler {")
        for (item in orden) {
            val i = chat.indexOf(item, pos + 1)
            assertTrue("falta o fuera de orden: $item", i > pos)
            pos = i
        }
        // Cámara y visor conservan su propio regreso encima.
        assertTrue(mainSrc("ChatCamera.kt").contains("BackHandler {"))
        assertTrue(screens.contains("BackHandler { onClose() }"))
    }

    @Test fun `preferencias modo oscuro directo horarios con zona y recordatorio`() {
        val c = config()
        assertTrue(c.contains("text = \"Modo Oscuro\""))
        assertTrue(c.contains("BotSections.darkModeSwitchChecked("))
        assertFalse(c.contains("Tema, zona horaria y notificaciones"))
        assertFalse(c.contains("Encendido"))
        // Tema como quedó: sistema se resuelve; tocar fija claro/oscuro.
        assertTrue(BotSections.darkModeSwitchChecked(BotSections.THEME_SISTEMA, true))
        assertFalse(BotSections.darkModeSwitchChecked(BotSections.THEME_SISTEMA, false))
        assertEquals(BotSections.THEME_OSCURO, BotSections.themeModeForDarkSwitch(true))
        assertEquals(BotSections.THEME_CLARO, BotSections.themeModeForDarkSwitch(false))
        // Horarios: zona horaria arriba, días, recordatorio al final.
        val horarios = c.substringAfter("if (configPage == \"horarios\")")
            .substringBefore("if (configPage == \"variables\")")
        val orden = listOf("Zona Horaria", "Guardar zona horaria",
            "Mensaje de ausencia (solo este día)", "Guardar horarios",
            "Recordatorio automático", "Guardar recordatorio")
        var pos = 0
        for (item in orden) {
            val i = horarios.indexOf(item, pos)
            assertTrue("falta o fuera de orden: $item", i >= pos)
            pos = i + item.length
        }
        assertTrue(horarios.contains(
            "se usa el general de Mensajes del sistema → Fuera de horario"))
        // Guardar horarios no borra el mensaje general guardado.
        val patch = JSONObject(BotSections.buildSchedulePatchBody(
            listOf(ScheduleDay(1, true, "09:00", "18:00", ""))
        ))
        assertFalse(patch.getJSONObject("schedule").has("offline_message"))
    }

    @Test fun `variables solo personalizadas y referencia del sistema`() {
        val c = config()
        val variables = c.substringAfter("if (configPage == \"variables\")")
            .substringBefore("if (configPage == \"mensajes\")")
        assertTrue(variables.contains("!it.system && it.key !in BotSections.BUSINESS_VAR_KEYS"))
        assertTrue(variables.contains("ConfigGroupTitle(\"DEL SISTEMA\")"))
        assertTrue(variables.contains("BotSections.SYSTEM_VAR_REFERENCE"))
        assertEquals(10, BotSections.SYSTEM_VAR_REFERENCE.size)
        assertEquals("saludo", BotSections.SYSTEM_VAR_REFERENCE.first().first)
        assertTrue(BotSections.SYSTEM_VAR_REFERENCE.none {
            it.first in BotSections.BUSINESS_VAR_KEYS
        })
    }

    @Test fun `mensajes del sistema completo contra el endpoint real`() {
        // JSON fiel a GET /api/system-messages de escritorio v32.
        val body = """
        {"groups":[
          {"id":"validacion","title":"Validación","fields":[
            {"key":"val_menu","label":"Menú: respuesta inválida",
             "hint":"Vacío = silencio en el menú, como hoy. Solo se manda si escribes un texto."}]},
          {"id":"agenda","title":"Agenda","fields":[
            {"key":"ag_no_entendi_dia","label":"No entendí el día"},
            {"key":"ag_hora_ocupada","label":"Hora ocupada","vars":["hora"]},
            {"key":"ag_confirmada","label":"Cita confirmada (sin paso siguiente)","vars":["fecha","hora"]}]},
          {"id":"botones","title":"Botones","fields":[
            {"key":"btn_pie","label":"Pie de menú y botones"}]},
          {"id":"sistema","title":"Asesor y sistema","fields":[
            {"key":"sis_fuera_horario","label":"Fuera de horario",
             "hint":"General. El de cada día se edita en Horarios de Atención."}]}
        ],
        "defaults":{"val_menu":"No entendí tu respuesta.","ag_hora_ocupada":"Uy, las *{hora}* se acaban de ocupar"},
        "values":{"sis_fuera_horario":"Cerrado por hoy"},
        "globalErrors":{"active":true,
          "menu":{"tries":2,"fallback":"ASESOR","err1":"viejo","err2":"segundo","err3":""},
          "name":{"tries":3,"fallback":"","err1":"","err2":"","err3":""},
          "date":{"tries":3,"fallback":"","err1":"","err2":"","err3":""},
          "media":{"audio":"sin audio","image":""}}}
        """.trimIndent()
        val data = BotSections.parseSystemMessages(body)!!
        assertEquals(listOf("validacion", "agenda", "botones", "sistema"),
            data.groups.map { it.id })
        assertEquals(listOf("hora"), data.groups[1].fields[1].vars)
        assertEquals(listOf("fecha", "hora"), data.groups[1].fields[2].vars)
        assertEquals("Cerrado por hoy", data.values["sis_fuera_horario"])
        assertEquals("viejo", data.globalErrors!!.menu.err1)
        assertEquals(2, data.globalErrors!!.menu.tries)
        // Guardar un campo: misma clave que escritorio, vacío incluido.
        val patch = JSONObject(BotSections.buildSystemMessagePatchBody("val_menu", "  "))
        assertEquals("", patch.getJSONObject("systemMessages").getString("val_menu"))
        // Errores globales conservan err1 aunque ya no se edite.
        val gePatch = JSONObject(BotSections.buildGlobalErrorsPatchBody(data.globalErrors!!))
        assertEquals("viejo",
            gePatch.getJSONObject("globalErrors").getJSONObject("menu").getString("err1"))
        // UI: vacío = defecto en gris, variables visibles, plegable.
        val c = config()
        assertTrue(c.contains("Vacío = texto de siempre."))
        assertTrue(c.contains("placeholder = {"))
        assertTrue(c.contains("field.vars.joinToString"))
        assertTrue(c.contains("Errores globales"))
        assertTrue(c.contains("Mensajes de 2º y 3er error"))
        assertTrue(c.contains("límite y mover a"))
        assertTrue(mainSrc("CrmApi.kt").contains("\"/api/system-messages\""))
    }

    @Test fun `datos respaldo en una tarjeta y copias cargando solas`() {
        val c = config()
        val respaldo = c.substringAfter("if (configPage == \"respaldo\")")
            .substringBefore("if (configPage == \"movil\")")
        for (item in listOf("Descargar crm.db", "Cargar crm.db",
            "No incluye la sesión de WhatsApp", "Copias automáticas",
            "Contactos", "Descargar contactos.xlsx")) {
            assertTrue(item, respaldo.contains(item))
        }
        // La nota de sesión, una sola vez.
        assertEquals(1, respaldo.split("No incluye la sesión de WhatsApp").size - 1)
        assertFalse(respaldo.contains("Actualizar lista"))
        assertTrue(c.contains("if (configPage == \"respaldo\") onRefreshBackups()"))
    }

    @Test fun `movil cloudflare unica copiar y guardar inteligente`() {
        fun mobile(source: String, state: String, url: String, tunnelUrl: String) =
            MobileStatus(true, "dev", false, 0, url, state, tunnelUrl, "",
                publicUrlSource = source, tunnelAuto = true, tunnelPath = "C:\\cloudflared.exe")
        // Copiar solo la URL real activa, sin editar el campo.
        val auto = mobile("auto", "running", "https://a.trycloudflare.com", "https://a.trycloudflare.com")
        assertEquals("https://a.trycloudflare.com", BotSections.activePublicUrl(auto))
        assertTrue(BotSections.canCopyPublicUrl("https://a.trycloudflare.com", auto))
        assertFalse(BotSections.canCopyPublicUrl("https://otra.trycloudflare.com", auto))
        // Publicándose no hay URL activa que copiar.
        val publishing = mobile("auto", "publishing", "", "https://a.trycloudflare.com")
        assertEquals("", BotSections.activePublicUrl(publishing))
        assertFalse(BotSections.canCopyPublicUrl("https://a.trycloudflare.com", publishing))
        // Manual sigue activa aunque el túnel no corra.
        val manual = mobile("manual", "idle", "https://manual.example.com", "")
        assertEquals("https://manual.example.com", BotSections.activePublicUrl(manual))
        // Guardar sin tocar nada: sin cambios, no vuelve manual la automática.
        val sinCambios = BotSections.cloudflareSavePlan(
            "https://a.trycloudflare.com", "https://a.trycloudflare.com",
            true, true, "C:\\cloudflared.exe", "C:\\cloudflared.exe")
        assertFalse(sinCambios.hasChanges)
        // Solo interruptor: guarda túnel, no la URL.
        val soloTunel = BotSections.cloudflareSavePlan(
            "https://a.trycloudflare.com", "https://a.trycloudflare.com",
            false, true, "C:\\cloudflared.exe", "C:\\cloudflared.exe")
        assertTrue(soloTunel.saveTunnel); assertFalse(soloTunel.saveUrlAsManual)
        // URL editada: se guarda como manual.
        val urlEditada = BotSections.cloudflareSavePlan(
            "https://nueva.example.com", "https://a.trycloudflare.com",
            true, true, "C:\\cloudflared.exe", "C:\\cloudflared.exe")
        assertFalse(urlEditada.saveTunnel); assertTrue(urlEditada.saveUrlAsManual)
        // Estado honesto, sin anunciar activa la que publica.
        assertEquals("Túnel activo.", BotSections.tunnelStatusText("running"))
        assertTrue(BotSections.tunnelStatusText("publishing").contains("esperando"))
        // UI: una tarjeta Cloudflare, Copiar/Copiada, un Guardar,
        // reiniciar, token sin valor y sin APK/QR en la app.
        val c = config()
        val movil = c.substringAfter("if (configPage == \"movil\")")
        for (item in listOf("Tu teléfono", "Cloudflare", "\"Copiada\"", "\"Copiar\"",
            "ConfigSaveButton(\"Guardar\"", "Reiniciar túnel",
            "Levantar el túnel solo al arrancar el bot", "Ruta de cloudflared.exe",
            "Token del panel: el valor de API_TOKEN en tu archivo .env. No lo compartas.",
            "Desvincular este teléfono", "Sin cambios.")) {
            assertTrue(item, movil.contains(item))
        }
        assertFalse(movil.contains("Descargar APK\""))
        assertFalse(movil.contains("Generar QR"))
        assertTrue(movil.contains("se hace en el panel de escritorio"))
    }

    @Test fun `version 2_6_2 artefacto fijo workflow sin cambios`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 38"))
        assertTrue(gradle.contains("versionName '2.6.2'"))
        val workflow = projectFile(".github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }
}
