package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.5.1 — Hugo probó la v2.5.0 en vivo (capturas Flujo y
 * Configuración en oscuro, 2026-12-16):
 *  1. Flujo: los chips muestran solo el botón, no a dónde navega.
 *  2. Configuración completa y ordenada como escritorio v27
 *     (auditoría contra index.html settingsMenu + settings.js +
 *     routes.js del lote whatsapp-botones-interactivos-lote-v27).
 * Fixtures con las claves reales de settings.js/routes.js.
 */
class V251Test {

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

    private fun step(id: String, options: List<FlowOption>, next: String = "") = FlowStep(
        id = id, type = "menu", message = "Hola", nextStep = next,
        options = options, keywords = emptyList(), saveVar = "", rawJson = "{}"
    )

    // ------------------------------------------ 1. chips sin destino
    @Test
    fun `chips de flujo solo el boton sin destino`() {
        val conOpciones = step(
            "BIENVENIDA",
            listOf(
                FlowOption("Préstamo en efectivo", "PRESTAMO_EFECTIVO"),
                FlowOption("Servicios de Banco", "SERVICIOS_DE_BANCO")
            )
        )
        assertEquals(
            listOf("Préstamo en efectivo", "Servicios de Banco"),
            BotSections.flowChildren(conOpciones).map { it.label }
        )
        // El destino sigue existiendo para entrar al tocar.
        assertEquals("PRESTAMO_EFECTIVO", BotSections.flowChildren(conOpciones)[0].nextStep)
        val conSiguiente = step("LISTO", emptyList(), next = "REAGENDAR_CITA")
        assertEquals(listOf("Siguiente"), BotSections.flowChildren(conSiguiente).map { it.label })
        assertEquals("REAGENDAR_CITA", BotSections.flowChildren(conSiguiente)[0].nextStep)
        // La tarjeta ya no pinta flecha+destino ni la línea Opciones.
        val screens = mainSrc("AppScreens.kt")
        assertFalse("sin flecha al destino", screens.contains("child.label + \" → \""))
        assertFalse("sin línea Opciones duplicada", screens.contains("\"Opciones: \" + step.options"))
        assertTrue(screens.contains("text = child.label,"))
    }

    // ------------------------------------------ 2. settings completo
    private val settingsJson = """
        {
          "timezone": "America/Matamoros",
          "schedule": {"active": true, "offline_message": "", "days": {
            "1": {"active": true, "start": "09:00", "end": "18:00", "offline_message": "Cerrado hoy"},
            "6": {"active": true, "start": "09:00", "end": "14:00", "offline_message": ""},
            "0": {"active": false, "start": "10:00", "end": "14:00", "offline_message": ""}
          }},
          "customVars": {
            "negocio": {"value": "Elektra Motos Reynosa", "desc": "Nombre", "system": false},
            "asesor": {"value": "Hugo Martinez", "desc": "Asesor", "system": false},
            "ubicacion": {"value": "Reynosa", "desc": "Ubicacion", "system": false},
            "horario": {"value": "Lunes: 09:00 a 18:00", "desc": "Horario", "system": false},
            "catalogo": {"value": "https://ejemplo", "desc": "Catálogo", "system": false},
            "saludo": {"value": "", "desc": "Saludo dinámico", "system": true}
          },
          "globalErrors": {
            "active": true,
            "menu": {"tries": 2, "fallback": "ASESOR", "err1": "No entendí", "err2": "Otra vez", "err3": "Último"},
            "name": {"tries": 3, "fallback": "", "err1": "Nombre mal", "err2": "", "err3": ""},
            "date": {"tries": 1, "fallback": "ASESOR", "err1": "Fecha mal", "err2": "", "err3": ""},
            "media": {"audio": "No escucho audios", "image": "No veo imágenes"}
          },
          "scheduler": {"active": true, "time": "08:30", "target_step": "REAGENDAR_CITA",
                        "reactivar_bot": true, "last_run": "2026-12-16"},
          "mobilePublicUrl": "https://acrobat-her-linda-proudly.trycloudflare.com",
          "mobilePublicUrlSource": "auto",
          "mobileTunnelAuto": true,
          "mobileTunnelPath": "C:\\Users\\Hugo\\Desktop\\cloudflared\\cloudflared.exe"
        }
    """.trimIndent()

    @Test
    fun `parseSettings lee horarios variables errores y recordatorio`() {
        val s = BotSections.parseSettings(settingsJson)!!
        assertEquals(7, s.scheduleDays.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 0), s.scheduleDays.map { it.day })
        val lunes = s.scheduleDays.first { it.day == 1 }
        assertTrue(lunes.active)
        assertEquals("09:00", lunes.start)
        assertEquals("Cerrado hoy", lunes.offlineMessage)
        assertFalse(s.scheduleDays.first { it.day == 0 }.active)
        assertEquals("https://ejemplo", s.customVars.first { it.key == "catalogo" }.value)
        assertTrue(s.customVars.first { it.key == "saludo" }.system)
        val ge = s.globalErrors!!
        assertTrue(ge.active)
        assertEquals(2, ge.menu.tries)
        assertEquals("ASESOR", ge.menu.fallback)
        assertEquals("No escucho audios", ge.mediaAudio)
        assertTrue(s.schedulerReactivateBot)
        assertEquals("auto", s.mobilePublicUrlSource)
        assertTrue(s.mobileTunnelPath.endsWith("cloudflared.exe"))
    }

    @Test
    fun `parche de horarios recalcula horario como escritorio`() {
        val days = BotSections.SCHEDULE_DAYS.map { (d, _) ->
            ScheduleDay(d, d == 1 || d == 6, "09:00", if (d == 6) "14:00" else "18:00", "")
        }
        assertEquals(
            "Lunes: 09:00 a 18:00, Sábado: 09:00 a 14:00",
            BotSections.scheduleSummary(days)
        )
        val patch = JSONObject(BotSections.buildSchedulePatchBody(days))
        assertTrue(patch.getJSONObject("schedule").getBoolean("active"))
        assertEquals(
            "14:00",
            patch.getJSONObject("schedule").getJSONObject("days")
                .getJSONObject("6").getString("end")
        )
        assertEquals(
            "Lunes: 09:00 a 18:00, Sábado: 09:00 a 14:00",
            patch.getJSONObject("customVars").getJSONObject("horario").getString("value")
        )
        val cerrados = days.map { it.copy(active = false) }
        assertEquals("Horario no especificado", BotSections.scheduleSummary(cerrados))
    }

    @Test
    fun `parche de variables excluye sistema y negocio`() {
        val patch = JSONObject(
            BotSections.buildCustomVarsPatchBody(
                listOf(
                    CustomVar("Catálogo Nuevo", "link", "desc", false),
                    CustomVar("saludo", "x", "", true),
                    CustomVar("negocio", "x", "", false)
                )
            )
        )
        val vars = patch.getJSONObject("customVars")
        assertTrue(vars.has("cat_logo_nuevo") || vars.has("catalogo_nuevo") || vars.length() == 1)
        assertEquals(1, vars.length())
        assertFalse(vars.has("saludo"))
        assertFalse(vars.has("negocio"))
        assertEquals("catalogo", BotSections.normalizeVarKey("  Catalogo "))
    }

    @Test
    fun `parche de errores y recordatorio como escritorio`() {
        val ge = GlobalErrors(
            active = false,
            menu = ErrorRule(9, " asesor ", " e1 ", "e2", "e3"),
            name = ErrorRule(3, "", "", "", ""),
            date = ErrorRule(1, "ASESOR", "", "", ""),
            mediaAudio = " audio ",
            mediaImage = "imagen"
        )
        val patch = JSONObject(BotSections.buildGlobalErrorsPatchBody(ge))
            .getJSONObject("globalErrors")
        assertFalse(patch.getBoolean("active"))
        assertEquals(3, patch.getJSONObject("menu").getInt("tries"))
        assertEquals("ASESOR", patch.getJSONObject("menu").getString("fallback"))
        assertEquals("audio", patch.getJSONObject("media").getString("audio"))

        val sch = JSONObject(
            BotSections.buildSchedulerPatchBody(true, "08:30", " reagendar_cita ", true)
        ).getJSONObject("scheduler")
        assertEquals("REAGENDAR_CITA", sch.getString("target_step"))
        assertTrue(sch.getBoolean("reactivar_bot"))
        // Sin last_run: el deep merge del bot lo conserva.
        assertFalse(sch.has("last_run"))
    }

    @Test
    fun `lista de respaldos y estado del tunel`() {
        val backups = BotSections.parseBackupList(
            """{"success":true,"backups":[
              {"name":"crm-2026-12-16.db","size":204800,"kind":"diaria"},
              {"name":"crm-antes.db","size":1024,"kind":"antes-de-restaurar"}]}"""
        )
        assertEquals(2, backups.size)
        assertEquals("antes-de-restaurar", backups[1].kind)
        assertTrue(BotSections.parseBackupList("""{"success":false}""").isEmpty())
        assertEquals("Activo", BotSections.tunnelDisplayState("running"))
        assertEquals("Publicando…", BotSections.tunnelDisplayState("publishing"))
        assertEquals("Apagado", BotSections.tunnelDisplayState(""))
    }

    @Test
    fun `tema sistema claro oscuro`() {
        assertTrue(BotSections.resolveDarkTheme(BotSections.THEME_SISTEMA, true))
        assertFalse(BotSections.resolveDarkTheme(BotSections.THEME_SISTEMA, false))
        assertFalse(BotSections.resolveDarkTheme(BotSections.THEME_CLARO, true))
        assertTrue(BotSections.resolveDarkTheme(BotSections.THEME_OSCURO, false))
        assertEquals(7, BotSections.TIMEZONES.size)
        assertEquals("America/Matamoros", BotSections.TIMEZONES[0].first)
    }

    @Test
    fun `configuracion ordenada como escritorio sin textos sueltos`() {
        val screens = mainSrc("AppScreens.kt")
        val config = screens.substringAfter("fun ConfigScreen")
            .substringBefore("fun ContactsScreen")
        // Grupos y tarjetas de escritorio, en su orden.
        val orden = listOf(
            "PREFERENCIAS", "Sistema y Apariencia", "Información del Negocio",
            "Horarios de Atención", "PERSONALIZACIÓN DEL BOT", "Variables Dinámicas",
            "Manejo de Errores", "Recordatorio de citas", "RESPALDO",
            "Respaldo y Restauración", "Token del panel", "Exportar contactos",
            "MÓVIL", "Bot y conexión", "URL pública de Cloudflare",
            "Túnel automático", "Este teléfono"
        )
        var pos = config.indexOf("v2.5.5 menu como escritorio")
        for (titulo in orden) {
            val i = config.indexOf(titulo, pos + 1)
            assertTrue("falta o fuera de orden: $titulo", i > pos)
            pos = i
        }
        // Contactos se queda en Configuración.
        assertTrue(config.contains("onOpenContacts"))
        // Sin Primeros pasos y sin cerrar sesión de WhatsApp.
        assertFalse(config.contains("Primeros pasos"))
        assertFalse(config.contains("Cerrar sesión"))
        // La URL ya no se repite ni va suelta: una sola fila URL.
        assertFalse(config.contains("URL pública: \${mobile.publicUrl}"))
        assertFalse(config.contains("Túnel: \${mobile.tunnelState}"))
        assertTrue(config.contains("ConfigUrlRow(\"URL pública\", publicUrl)"))
        // Filas etiqueta/valor y tarjetas.
        assertTrue(config.contains("\"Bot de WhatsApp\""))
        assertTrue(config.contains("ConfigRow(\"Este teléfono\""))
        // Controles reales: SAF para respaldo/exportar/restaurar.
        assertTrue(config.contains("ActivityResultContracts.CreateDocument()"))
        assertTrue(config.contains("ActivityResultContracts.OpenDocument()"))
        assertTrue(config.contains("Descargar crm.db"))
        assertTrue(config.contains("Descargar contactos.xlsx"))
        assertTrue(config.contains("Respaldos automáticos"))
        // Token no se muestra, como escritorio v15.
        assertTrue(config.contains("No se muestra aquí por seguridad"))
    }

    @Test
    fun `api de configuracion contra rutas reales v27`() {
        val api = mainSrc("CrmApi.kt")
        for (ruta in listOf(
            "/api/mobile/public-url", "/api/mobile/tunnel-settings",
            "/api/backup/download", "/api/backup/list", "/api/backup/file/",
            "/api/backup/restore", "/api/backup/restore-local",
            "/api/contacts/export"
        )) {
            assertTrue("falta $ruta", api.contains(ruta))
        }
        // Restaurar sube multipart en el campo "backup" (multer).
        assertTrue(api.contains("\"backup\", fileName"))
        val http = mainSrc("Http.kt")
        assertTrue(http.contains("fun getBytes"))
    }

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
