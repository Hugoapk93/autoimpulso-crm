package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.6.3 — paridad escritorio v33 + v35: Mensajes del sistema
 * agrupado con buscador y conteos, retroceso protagonista en
 * Configuración y modo oscuro negro de verdad. La cabecera móvil
 * NO se modifica en altura ni alineación (Hugo: funciona
 * perfecto; el punto v34 de escritorio no va en la app). */
class V263Test {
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
    private fun palette(dark: Boolean): String {
        val src = mainSrc("CrmTheme.kt")
        return if (dark) src.substringAfter("val DarkPalette")
        else src.substringAfter("val LightPalette").substringBefore("val DarkPalette")
    }
    private fun paletteHex(field: String, dark: Boolean): String {
        val m = Regex("""$field\s*=\s*Color\(0x([0-9A-Fa-f]+)\)""")
            .find(palette(dark)) ?: throw AssertionError("no hay $field")
        return m.groupValues[1].uppercase()
    }

    /** Catálogo fiel a src/services/systemMessages.js de
     * escritorio v33: Validación 11, Agenda 14, Botones 9,
     * Asesor y sistema 15 (49 en total). */
    private fun catalogo(): SystemMessagesData {
        fun group(id: String, title: String, vararg keys: Pair<String, String>) =
            SystemMessageGroup(id, title, keys.map { SystemMessageField(it.first, it.second) })
        return SystemMessagesData(
            groups = listOf(
                group("validacion", "Validación",
                    "val_nombre" to "Nombre inválido",
                    "val_fecha" to "Fecha inválida",
                    "val_correo" to "Correo inválido",
                    "val_curp" to "CURP inválida",
                    "val_rfc" to "RFC inválido",
                    "val_telefono" to "Teléfono inválido",
                    "val_cp" to "Código postal inválido",
                    "val_generico" to "No entendí (genérico)",
                    "val_menu" to "Menú: respuesta inválida",
                    "val_catalogo" to "Formato indicado (espera)",
                    "val_tercer_error" to "Ayuda desde el 3er error"),
                group("agenda", "Agenda",
                    "ag_no_entendi_dia" to "No entendí el día",
                    "ag_no_entendi_hora" to "No entendí la hora",
                    "ag_dia_lleno" to "Día lleno",
                    "ag_hora_ocupada" to "Hora ocupada",
                    "ag_cerrado" to "Cerrado",
                    "ag_confirmada" to "Cita confirmada (sin paso siguiente)",
                    "ag_dias_disponibles" to "Título: días",
                    "ag_horas_disponibles" to "Título: horas",
                    "ag_mas_horas" to "Fila: más horas",
                    "ag_dia_hoy" to "Etiqueta día: hoy",
                    "ag_dia_manana" to "Etiqueta día: mañana",
                    "ag_dia_otro" to "Etiqueta día: otro",
                    "ag_hora_am" to "Etiqueta hora a. m.",
                    "ag_hora_pm" to "Etiqueta hora p. m."),
                group("botones", "Botones",
                    "btn_pie" to "Pie de menú y botones",
                    "btn_ver_opciones" to "Botón de lista",
                    "btn_seccion" to "Título de sección (lista)",
                    "btn_numerado" to "Formato numerado de respaldo",
                    "btn_cambio" to "Botón viejo: pregunta",
                    "btn_cambio_si" to "Botón viejo: sí",
                    "btn_cambio_no" to "Botón viejo: no",
                    "btn_cambio_agenda" to "Botón viejo de agenda: etiqueta",
                    "btn_cambio_otra" to "Botón viejo sin etiqueta"),
                group("sistema", "Asesor y sistema",
                    "sis_asesor" to "Pide asesor",
                    "sis_faq" to "Pregunta sin respuesta",
                    "sis_cancelar_fallo" to "Fallo al cancelar cita",
                    "sis_fuera_horario" to "Fuera de horario",
                    "sis_bienvenida" to "Bienvenida sin paso BIENVENIDA",
                    "sis_saludo_manana" to "{{saludo}} mañana",
                    "sis_saludo_tarde" to "{{saludo}} tarde",
                    "sis_saludo_noche" to "{{saludo}} noche",
                    "sis_fecha_hoy" to "{{fecha}} hoy",
                    "sis_fecha_manana" to "{{fecha}} mañana",
                    "sis_fecha_proxima" to "{{fecha}} próxima semana",
                    "sis_fecha_otra" to "{{fecha}} otra",
                    "sis_horario_sin" to "{{horario_hoy}} sin horario",
                    "sis_horario_cerrado" to "{{horario_hoy}} día cerrado",
                    "sis_horario_hoy" to "{{horario_hoy}} abierto")
            ),
            defaults = mapOf(
                "ag_hora_ocupada" to "Uy, las *{hora}* se acaban de ocupar",
                "sis_fuera_horario" to "Estamos cerrados"
            ),
            values = mapOf(
                "ag_hora_ocupada" to "Esa hora ya se ocupó",
                "sis_fuera_horario" to "Cerrado por hoy",
                "val_menu" to "   "
            ),
            globalErrors = null
        )
    }

    @Test fun `filas de grupos con conteo total y editados`() {
        val data = catalogo()
        assertEquals(listOf(11, 14, 9, 15), data.groups.map { it.fields.size })
        assertEquals(49, data.groups.sumOf { it.fields.size })
        // Sin cambios / con editados, como settings.js. El valor
        // en blanco no cuenta como editado (vacío = defecto).
        assertEquals("11 mensajes · sin cambios",
            BotSections.systemMessageGroupSubtitle(data.groups[0], data.values))
        assertEquals("14 mensajes · 1 editados",
            BotSections.systemMessageGroupSubtitle(data.groups[1], data.values))
        assertEquals("9 mensajes · sin cambios",
            BotSections.systemMessageGroupSubtitle(data.groups[2], data.values))
        assertEquals("15 mensajes · 1 editados",
            BotSections.systemMessageGroupSubtitle(data.groups[3], data.values))
        assertEquals(1, BotSections.systemMessageEditedCount(data.groups[1], data.values))
        assertFalse(BotSections.systemMessageEdited(data.values, "val_menu"))
        assertTrue(BotSections.systemMessageEdited(data.values, "ag_hora_ocupada"))
        // UI: buscador arriba y filas del menú con su conteo.
        val screens = mainSrc("AppScreens.kt")
        val mensajes = screens.substringAfter("private fun SystemMessagesSection(")
            .substringBefore("private fun SystemMessageGroupIcon(")
        assertTrue(mensajes.contains("Buscar mensaje…"))
        assertTrue(mensajes.contains("BotSections.systemMessageGroupSubtitle("))
        assertTrue(mensajes.contains("ConfigMenuRow("))
        assertTrue(mensajes.contains("Sin mensajes que coincidan."))
    }

    @Test fun `editados primero marca editado y boton original`() {
        val data = catalogo()
        val agenda = data.groups[1]
        val ordered = BotSections.systemMessageFieldsEditedFirst(agenda, data.values)
        // El editado sube; el resto conserva el orden del catálogo.
        assertEquals("ag_hora_ocupada", ordered.first().key)
        assertEquals(
            agenda.fields.map { it.key }.filter { it != "ag_hora_ocupada" },
            ordered.drop(1).map { it.key }
        )
        // Sin editados, el orden es el del catálogo.
        assertEquals(agenda.fields.map { it.key },
            BotSections.systemMessageFieldsEditedFirst(agenda, emptyMap()).map { it.key })
        val screens = mainSrc("AppScreens.kt")
        val editor = screens.substringAfter("private fun SystemMessageFieldEditor(")
            .substringBefore("private fun GlobalErrorsCard(")
        assertTrue(editor.contains("text = \"Editado\""))
        assertTrue(editor.contains("text = \"Original\""))
        // Original vacía y guarda vacío = texto de siempre.
        assertTrue(editor.contains("value = \"\""))
        assertTrue(editor.contains("onSave(\"\")"))
        // El orden se fija al entrar al grupo, no se mueve al editar.
        assertTrue(screens.contains(
            "remember(group.id, group.fields)"))
    }

    @Test fun `buscador entre todos los grupos sin acentos`() {
        val data = catalogo()
        // Por etiqueta, sin acentos ni mayúsculas.
        val hora = BotSections.searchSystemMessages(data, "HORA OCUPADA")
        assertEquals(1, hora.size)
        assertEquals("ag_hora_ocupada", hora[0].field.key)
        assertEquals("agenda", hora[0].group.id)
        assertTrue(hora[0].edited)
        // Por texto por defecto y por valor guardado.
        assertEquals(listOf("ag_hora_ocupada"),
            BotSections.searchSystemMessages(data, "se acaban de ocupar").map { it.field.key })
        assertEquals(listOf("sis_fuera_horario"),
            BotSections.searchSystemMessages(data, "cerrado por hoy").map { it.field.key })
        // Por grupo: los 14 de Agenda + «Botón viejo de agenda»
        // de Botones, como el buscador de escritorio.
        assertEquals(15, BotSections.searchSystemMessages(data, "agenda").size)
        // Consulta vacía: sin resultados, se ven las filas.
        assertTrue(BotSections.searchSystemMessages(data, "  ").isEmpty())
        assertTrue(BotSections.searchSystemMessages(data, "xyz").isEmpty())
        // El resultado lleva al mensaje: grupo + campo con foco.
        val screens = mainSrc("AppScreens.kt")
        assertTrue(screens.contains("onOpenGroup(hit.group.id, hit.field.key)"))
        assertTrue(screens.contains("hit.group.title +"))
        assertTrue(screens.contains("\" · Editado\""))
        assertTrue(screens.contains("bringIntoView.bringIntoView()"))
        assertTrue(screens.contains("focusRequester.requestFocus()"))
    }

    @Test fun `errores globales entrada propia en validacion`() {
        val screens = mainSrc("AppScreens.kt")
        val mensajes = screens.substringAfter("private fun SystemMessagesSection(")
            .substringBefore("private fun SystemMessageGroupIcon(")
        // Entrada solo dentro de Validación, cerrada por defecto:
        // la tarjeta solo se pinta en su propia página.
        val entrada = mensajes.indexOf("if (group.id == \"validacion\")")
        val titulo = mensajes.indexOf("title = \"Errores globales\"", entrada)
        assertTrue(entrada >= 0 && titulo > entrada)
        assertTrue(mensajes.contains(
            "subtitle = \"Límite, mover a y mensajes de 2º/3er error\""))
        assertTrue(mensajes.contains("onOpenGroup(\"errores\", null)"))
        assertTrue(mensajes.contains("if (openGroup == \"errores\")"))
        // Ya no va pegada tras la lista de Validación.
        assertFalse(mensajes.contains("if (group.id == \"validacion\") {\n            GlobalErrorsCard("))
    }

    @Test fun `retroceso protagonista pila de configuracion`() {
        // Errores -> Validación -> Mensajes -> menú -> (sección).
        var state: ConfigNavState? =
            ConfigNavState(page = "mensajes", mensajesGroup = "errores")
        val recorrido = mutableListOf<ConfigNavState?>()
        repeat(4) {
            state = state?.let { BotSections.configBack(it) }
            recorrido += state
        }
        assertEquals(
            listOf(
                ConfigNavState(page = "mensajes", mensajesGroup = "validacion"),
                ConfigNavState(page = "mensajes"),
                ConfigNavState(),
                null
            ),
            recorrido
        )
        // Cualquier subsección regresa al menú en un nivel.
        for (page in listOf("negocio", "horarios", "variables",
            "mensajes", "respaldo", "movil")) {
            assertEquals(ConfigNavState(),
                BotSections.configBack(ConfigNavState(page = page)))
            assertTrue(BotSections.configSubsectionOpen(ConfigNavState(page = page)))
        }
        assertFalse(BotSections.configSubsectionOpen(ConfigNavState()))
        assertNull(BotSections.configBack(ConfigNavState()))
        // UI: píldora oculta dentro, botón de regreso de siempre
        // (v2.6.4 restauró la cabecera v2.6.2), aterrizaje en
        // el menú al entrar desde otra sección.
        val main = mainSrc("MainActivity.kt")
        assertTrue(main.contains(
            "if (!(s.section == Section.CONFIG && configSubsectionOpen))"))
        assertTrue(main.contains("configEntryTick++"))
        assertTrue(main.contains("key(configEntryTick) { ConfigScreen("))
        assertTrue(main.contains("onSubsectionOpenChange = { configSubsectionOpen = it }"))
        val screens = mainSrc("AppScreens.kt")
        assertFalse(screens.contains("bigBack"))
        assertTrue(screens.contains(
            "BackHandler(enabled = query.isNotEmpty() && openGroup == null)"))
        // El regreso de sección de v2.6.2 sigue intacto.
        assertTrue(main.contains("BackHandler(enabled = s.section != Section.CHATS)"))
    }

    @Test fun `cabecera movil sin cambios de altura ni alineacion`() {
        val screens = mainSrc("AppScreens.kt")
        val topBar = screens.substringAfter("private fun SectionTopBar(")
            .substringBefore("private fun StepIconBox(")
        // Misma altura mínima, mismo relleno y mismo eje de siempre.
        assertTrue(topBar.contains(
            ".heightIn(min = BotSections.V27_HEADER_MIN_HEIGHT_DP.dp)"))
        assertTrue(topBar.contains(".padding(horizontal = 16.dp, vertical = 10.dp)"))
        assertTrue(topBar.contains("verticalAlignment = Alignment.CenterVertically"))
        assertEquals(64, BotSections.V27_HEADER_MIN_HEIGHT_DP)
        // Botón minimalista de regreso tal cual v2.6.2 (v2.6.4).
        assertTrue(topBar.contains("WaBackIcon(color = CrmColors.PrimaryDark, iconSize = 22.dp,"))
        assertFalse(topBar.contains("bigBack"))
        assertFalse(topBar.contains("Modifier.height(40.dp)"))
    }

    @Test fun `oscuro negro de verdad sin azulado claro intacto`() {
        // Fondo negro en todas las secciones.
        for (field in listOf("chatBackground", "surface", "globalBackground",
            "inputBarBackground")) {
            assertEquals(field, "FF000000", paletteHex(field, true))
        }
        // Tarjetas apenas por encima; entradas/burbujas un paso más.
        assertEquals("FF0D0D0D", paletteHex("cardBackground", true))
        assertEquals("FF0D0D0D", paletteHex("placeholderBg", true))
        for (field in listOf("incomingBubble", "searchBackground",
            "inputBackground", "dayChipBackground", "flowChipBackground",
            "chatInputPillBackground")) {
            assertEquals(field, "FF1A1A1A", paletteHex(field, true))
        }
        // Cabeceras un paso más arriba que las tarjetas.
        for (field in listOf("headerGreen", "sectionHeaderBackground",
            "chatHeaderBackground")) {
            assertEquals(field, "FF111111", paletteHex(field, true))
        }
        // Editor/modal, bordes/activo, texto y verde intacto.
        assertEquals("FF1C1C1C", paletteHex("editorSheetBackground", true))
        assertEquals("FF262626", paletteHex("cardBorder", true))
        assertEquals("FF262626", paletteHex("divider", true))
        assertEquals("FF262626", paletteHex("floatingBarBorder", true))
        assertEquals("FFF2F2F2", paletteHex("textPrimary", true))
        assertEquals("FFB3B3B3", paletteHex("textSecondary", true))
        assertEquals("FF999999", paletteHex("ticksGrey", true))
        assertEquals("FF00A884", paletteHex("brandGreen", true))
        assertEquals("FF005C4B", paletteHex("outgoingBubble", true))
        assertEquals("FF25D366", paletteHex("unreadBadge", true))
        assertEquals("FF25D366", paletteHex("primaryDark", true))
        // Píldoras con su diseño confirmado: principal negra con
        // iconos blancos; la del chat con botón blanco inverso.
        assertEquals("FF000000", paletteHex("floatingBarBackground", true))
        assertEquals("FFFFFFFF", paletteHex("floatingBarContent", true))
        assertEquals("FFFFFFFF", paletteHex("sendButtonBackground", true))
        assertEquals("FF000000", paletteHex("sendButtonContent", true))
        // Sin tono azulado en la paleta oscura ni en recursos.
        val dark = palette(true)
        for (azul in listOf("0B141A", "111B21", "1F2C34", "202C33",
            "2A3942", "222D34", "182229", "233138", "E9EDEF", "AEBAC1")) {
            assertFalse("azulado $azul en oscuro", dark.contains(azul))
        }
        val night = projectFile("app/src/main/res/values-night/styles.xml").readText()
        assertTrue(night.contains("android:windowBackground\">#000000"))
        assertTrue(night.contains("android:statusBarColor\">#111111"))
        assertEquals(0xFF111111.toInt(), statusBarColorArgb(dark = true))
        // Claro intacto.
        assertEquals("FF075E54", paletteHex("headerGreen", false))
        assertEquals("FFF0F2F5", paletteHex("globalBackground", false))
        assertEquals("FFFFFFFF", paletteHex("cardBackground", false))
        assertEquals("FFFFFFFF", paletteHex("surface", false))
        assertEquals("FFEFEAE2", paletteHex("chatBackground", false))
        assertEquals("FFD9FDD3", paletteHex("outgoingBubble", false))
        assertEquals("FFFFFFFF", paletteHex("floatingBarBackground", false))
        assertEquals("FF000000", paletteHex("floatingBarContent", false))
        assertEquals(0xFF075E54.toInt(), statusBarColorArgb(dark = false))
    }

    @Test fun `version 2_6_3 artefacto fijo workflow sin cambios`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 40"))
        assertTrue(gradle.contains("versionName '2.6.4'"))
        val workflow = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }
}
