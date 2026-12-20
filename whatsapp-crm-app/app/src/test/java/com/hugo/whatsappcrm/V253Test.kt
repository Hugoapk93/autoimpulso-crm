package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.5.4 — Hugo confirma la tarjeta exterior identica a escritorio y
 * pide el interior (editor del paso) identico a sus 3 imagenes del
 * modal «Editar Paso» v27: cabecera, nombre, tipo con ayuda, burbuja
 * editable con opciones, adjuntar imagen, chips de variables,
 * opciones del menu con keywords y Guardar Paso con basura.
 * Medidas y textos de index.html + flow.js + styles.css del lote
 * whatsapp-botones-interactivos-lote-v27.
 */
class V253Test {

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

    private fun editorSrc(): String {
        val screens = mainSrc("AppScreens.kt")
        return screens.substringAfter("private fun FlowStepEditor(")
            .substringBefore("fun FaqScreen(")
    }

    // Flujo como el de Hugo: BIENVENIDA menu con 3 opciones y un paso
    // de captura que guarda modelo_moto (de ahi sale su chip).
    private val flowJson = """
        {
          "BIENVENIDA": {
            "type": "menu",
            "message": "{{saludo}}! 👋\n\nBienvenido a Elektra Motos Reynosa.\n\n¿Qué trámite te interesa realizar?",
            "media": [],
            "options": [
              {"label": "Préstamo en efectivo", "trigger": "Préstamo en efectivo", "next_step": "PRESTAMO_EN_EFECTIVO"},
              {"label": "Préstamo para moto", "trigger": "Préstamo para moto", "next_step": "PRESTAMO_PARA_MOTO"},
              {"label": "Servicios de Banco", "trigger": "Servicios de Banco", "next_step": "SERVICIOS_DE_BANCO"}
            ],
            "keywords": ["hola", "menu"],
            "fallback_step": "BIENVENIDA"
          },
          "PRESTAMO_EN_EFECTIVO": {"type": "input", "message": "¿Qué modelo buscas?", "save_var": "modelo_moto", "next_step": "LISTO"},
          "PRESTAMO_PARA_MOTO": {"type": "menu", "message": "Moto", "options": []},
          "SERVICIOS_DE_BANCO": {"type": "menu", "message": "Banco", "options": []},
          "LISTO": {"type": "fin_bot", "message": "Listo"}
        }
    """.trimIndent()

    private fun steps() = BotSections.parseFlow(flowJson)
    private fun bienvenida() = steps().first { it.id == "BIENVENIDA" }

    // ------------------------------------------ 1-3 cabecera/nombre/tipo
    @Test
    fun `cabecera Editar Paso nombre en verde y tipo con ayuda`() {
        val editor = editorSrc()
        assertTrue(editor.contains("WaEditSquareIcon(color = CrmColors.BrandGreen"))
        assertTrue(editor.contains("text = \"Editar Paso\""))
        // v2.5.4: ya no hay X circular interior; cierra la X de la
        // cabecera de la tarjeta (ver V254Test).
        assertFalse(editor.contains("CrmColors.EditorCloseBackground, CircleShape"))
        assertTrue(editor.contains("EditorLabel(\"Nombre / ID del Paso (Tarjeta)\")"))
        assertTrue(editor.contains("placeholder = \"Ej: OPCION_NO\""))
        assertTrue(editor.contains("textColor = CrmColors.PrimaryDark"))
        assertTrue(editor.contains("EditorLabel(\"Tipo de paso\", semibold = false)"))
        assertTrue(editor.contains("StepTypeSelector(selected = type"))
        assertTrue(editor.contains("BotSections.stepTypeHelp(type)"))
        // Ayudas exactas de flow.js TYPE_HELP.
        assertEquals(
            "Botones tocables. También puede escribir la opción.",
            BotSections.stepTypeHelp("menu")
        )
        assertEquals("Te avisa y espera tu decisión.", BotSections.stepTypeHelp("filtro"))
        assertEquals("Pregunta y guarda la respuesta.", BotSections.stepTypeHelp("input"))
        assertEquals("Manda el mensaje y sigue solo.", BotSections.stepTypeHelp("message"))
        assertEquals("Pregunta día y hora, y agenda.", BotSections.stepTypeHelp("cita"))
        assertEquals("Espera la frase exacta.", BotSections.stepTypeHelp("espera_catalogo"))
        assertEquals("Cancela su cita y libera el lugar.", BotSections.stepTypeHelp("cancelar_cita"))
        assertEquals(
            "Mensaje final. El bot se apaga para este cliente.",
            BotSections.stepTypeHelp("fin_bot")
        )
        // Medidas del modal v27.
        assertEquals(20, BotSections.V27_EDITOR_SHEET_RADIUS_DP)
        assertEquals(24, BotSections.V27_EDITOR_SHEET_PAD_DP)
        assertEquals(36, BotSections.V27_EDITOR_CLOSE_DP)
        assertEquals(42, BotSections.V27_EDITOR_FIELD_HEIGHT_DP)
        assertEquals(16, BotSections.V27_EDITOR_SECTION_PAD_DP)
        assertEquals(50, BotSections.V27_EDITOR_DELETE_BOX_DP)
        // Hoja claro/oscuro del tema (--modal-bg).
        val theme = mainSrc("CrmTheme.kt")
        assertTrue(theme.contains("editorSheetBackground = Color(0xFFFFFFFF)"))
        assertTrue(theme.contains("editorSheetBackground = Color(0xFF1C1C1C)"))
    }

    // ------------------------------------------ 4 burbuja editable
    @Test
    fun `burbuja editable con opciones dentro como la imagen`() {
        val editor = editorSrc()
        val screens = mainSrc("AppScreens.kt")
        assertTrue(editor.contains("WaWhatsAppIcon(color = CrmColors.BrandGreen"))
        assertTrue(editor.contains("text = \"Así lo verá el cliente\""))
        assertTrue(editor.contains("BotSections.clientViewHelp(type)"))
        assertEquals(
            "Escribe en la burbuja. Hasta 3 botones; de 4 a 10, lista.",
            BotSections.clientViewHelp("menu")
        )
        assertEquals(
            "Cada burbuja es un mensaje. Día y hora de ejemplo.",
            BotSections.clientViewHelp("cita")
        )
        // Fondo de chat con garabatos y burbuja saliente al 88%.
        assertTrue(editor.contains("CrmColors.ChatBackground"))
        assertTrue(editor.contains("WaDoodleBackground("))
        assertTrue(screens.contains(".fillMaxWidth(0.88f)"))
        assertTrue(screens.contains("CrmColors.OutgoingBubble"))
        // Pie y filas con flecha curva y etiqueta en verde.
        assertTrue(screens.contains("text = \"Selecciona una opción\""))
        assertTrue(screens.contains("WaReplyIcon(color = CrmColors.PrimaryDark"))
        assertTrue(screens.contains("text = \"Ver opciones\""))
        // Modos de vista previa: 1-3 botones, 4-10 lista, >10 numerado.
        assertEquals(BotSections.MenuPreview.NONE, BotSections.menuPreviewMode(0))
        assertEquals(BotSections.MenuPreview.BUTTONS, BotSections.menuPreviewMode(3))
        assertEquals(BotSections.MenuPreview.LIST, BotSections.menuPreviewMode(4))
        assertEquals(BotSections.MenuPreview.LIST, BotSections.menuPreviewMode(10))
        assertEquals(BotSections.MenuPreview.NUMBERED, BotSections.menuPreviewMode(11))
        // El texto se edita dentro de la burbuja (TextFieldValue con
        // cursor), no en un campo aparte «Mensaje».
        assertTrue(editor.contains("value = messageField"))
        assertFalse(editor.contains("label = \"Mensaje\""))
    }

    @Test
    fun `resaltado de variables y simbolos sin cambiar el texto`() {
        val text = "{{saludo}}! *Hola* {{nombre_primer}} _ok_"
        val segments = BotSections.bubbleSegments(text)
        // Byte a byte: los segmentos reconstruyen el texto exacto.
        assertEquals(text, segments.joinToString("") { it.first })
        val vars = segments.filter { it.second == BotSections.BubbleSegmentKind.VARIABLE }
            .map { it.first }
        assertEquals(listOf("{{saludo}}", "{{nombre_primer}}"), vars)
        val syms = segments.filter { it.second == BotSections.BubbleSegmentKind.SYMBOL }
            .map { it.first }
        assertEquals(listOf("*", "*", "_", "_"), syms)
        // El _ dentro de una variable no se toca.
        assertEquals(
            listOf("{{nombre_primer}}" to BotSections.BubbleSegmentKind.VARIABLE),
            BotSections.bubbleSegments("{{nombre_primer}}")
        )
    }

    // ------------------------------------------ 5 adjuntar imagen
    @Test
    fun `adjuntar imagen sube por el endpoint real y se guarda en media`() {
        val editor = editorSrc()
        assertTrue(editor.contains("text = if (uploading) \"Subiendo imagen…\" else \"Adjuntar imagen\""))
        assertTrue(editor.contains("WaClipIcon(color = CrmColors.PrimaryDark"))
        assertTrue(editor.contains("ChatMedia.validateImageFile(picked.mimeType, picked.sizeBytes)"))
        assertTrue(editor.contains("imagePickerLauncher.launch(arrayOf(\"image/*\"))"))
        val main = mainSrc("MainActivity.kt")
        assertTrue(main.contains("private fun uploadStepImage(file: PickedFile"))
        assertTrue(main.contains("api.uploadMedia("))
        // La URL subida entra en media[] al guardar.
        val step = bienvenida()
        val body = JSONObject(
            BotSections.buildFlowStepSaveBody(
                step,
                BotSections.FlowStepEdit(
                    newId = step.id, type = "menu", message = step.message,
                    media = listOf("/uploads/foto123.jpg"), options = step.options,
                    keywords = "hola, menu"
                )
            )
        )
        val media = body.getJSONObject("stepData").getJSONArray("media")
        assertEquals(1, media.length())
        assertEquals("/uploads/foto123.jpg", media.getString(0))
        // La primera imagen se ve dentro de la burbuja.
        assertTrue(editor.contains("mediaUrl = media.firstOrNull()"))
    }

    // ------------------------------------------ 6 chips de variables
    @Test
    fun `chips son las variables reales en el orden de escritorio`() {
        val vars = BotSections.editorVariables(steps())
        assertEquals(
            listOf(
                "saludo", "nombre_primer", "nombre", "telefono", "correo",
                "fecha_nacimiento", "curp", "rfc", "codigo_postal",
                "producto_interes", "horario_hoy", "negocio", "asesor",
                "ubicacion", "horario", "modelo_moto"
            ),
            vars
        )
        // modelo_moto sale del save_var del flujo, no va fija: sin ese
        // paso no aparece.
        val sinModelo = BotSections.editorVariables(steps().filter { it.saveVar.isBlank() })
        assertFalse(sinModelo.contains("modelo_moto"))
        assertEquals(15, sinModelo.size)
        val editor = editorSrc()
        assertTrue(editor.contains("text = \"Insertar dato:\"") ||
            mainSrc("AppScreens.kt").contains("text = \"Insertar dato:\""))
        assertTrue(editor.contains("EditorHelp(\"{{nombre_primer}} se reemplaza al enviar.\")"))
    }

    @Test
    fun `tocar un chip inserta la variable donde esta el cursor`() {
        // Cursor en medio: inserta ahi y el cursor queda despues.
        val (t1, c1) = BotSections.insertVariableAt("Hola , bienvenido", 5, 5, "nombre_primer")
        assertEquals("Hola {{nombre_primer}}, bienvenido", t1)
        assertEquals(5 + "{{nombre_primer}}".length, c1)
        // Con seleccion: la reemplaza, como insertVariable de escritorio.
        val (t2, c2) = BotSections.insertVariableAt("Hola NOMBRE", 5, 11, "nombre")
        assertEquals("Hola {{nombre}}", t2)
        assertEquals(t2.length, c2)
        // Al final y con cursor fuera de rango (se acota, no revienta).
        val (t3, _) = BotSections.insertVariableAt("Hola", 99, 99, "saludo")
        assertEquals("Hola{{saludo}}", t3)
    }

    // ------------------------------------------ 7 opciones y keywords
    @Test
    fun `opciones del menu numeradas con destino y keywords`() {
        val editor = editorSrc()
        assertTrue(editor.contains("title = if (isMenu) \"Opciones del Menú\""))
        assertTrue(editor.contains("\"Botón → paso destino. Nombre nuevo = paso nuevo.\""))
        assertTrue(editor.contains("text = (index + 1).toString()"))
        assertTrue(editor.contains("placeholder = \"Texto del botón\""))
        assertTrue(editor.contains("label = \"Paso destino\""))
        assertTrue(editor.contains("text = \"+ Opción\""))
        assertTrue(editor.contains("EditorLabel(\"Keywords\")"))
        assertTrue(editor.contains("EditorHelp(\"Si el cliente las escribe, llega a este paso.\")"))
        // Destino con icono del tipo y nombre en verde (dest-pick v27).
        val screens = mainSrc("AppScreens.kt")
        val dest = screens.substringAfter("private fun DestinationPicker(")
            .substringBefore("private fun SectionStateLine")
        assertTrue(dest.contains("BotSections.destinationIconKind(steps, value)"))
        assertTrue(dest.contains("color = CrmColors.PrimaryDark"))
        assertTrue(dest.contains("text = \"Nombre nuevo = paso nuevo\""))
    }

    // ------------------------------------------ 8 guardar y basura
    @Test
    fun `guardar paso ancho con icono y basura en su caja`() {
        val editor = editorSrc()
        assertTrue(editor.contains("WaSaveIcon(color = Color.White"))
        assertTrue(editor.contains("text = \"Guardar Paso\""))
        assertTrue(editor.contains("Modifier.width(BotSections.V27_EDITOR_DELETE_BOX_DP.dp).height(46.dp)"))
        assertTrue(editor.contains("CrmColors.DangerSoft"))
        assertTrue(editor.contains("WaTrashIcon(color = CrmColors.Danger"))
        // Confirmacion de borrado y BIENVENIDA protegida, como escritorio.
        assertTrue(editor.contains("text = \"¿Eliminar Paso?\""))
        assertTrue(editor.contains("text = \"Eliminar de todos modos\""))
        assertEquals(
            "⚠️ BIENVENIDA es el inicio del flujo y no se puede eliminar",
            BotSections.deleteStepWarning("BIENVENIDA")
        )
        assertEquals(null, BotSections.deleteStepWarning("LISTO"))
        // Sin clientes ni tarjetas apuntando: el detalle de escritorio.
        val solo = BotSections.parseFlow(
            """{"SOLO": {"type": "message", "message": "x"}}"""
        )
        assertEquals(
            "Ningún cliente está en este paso y ninguna tarjeta apunta aquí",
            BotSections.deleteStepDetail(solo, "SOLO", 0)
        )
        val detail = BotSections.deleteStepDetail(steps(), "PRESTAMO_PARA_MOTO", 2)
        assertTrue(detail.contains("2 cliente(s) están en este paso"))
        assertTrue(detail.contains("1 tarjeta(s) apuntan aquí: BIENVENIDA"))
    }

    // ------------------------------------------ guardar sin duplicar
    @Test
    fun `guardar sin renombrar manda el mismo id y no duplica`() {
        val step = bienvenida()
        val body = JSONObject(
            BotSections.buildFlowStepSaveBody(
                step,
                BotSections.FlowStepEdit(
                    newId = "BIENVENIDA", type = "menu",
                    message = "{{saludo}}! Texto nuevo",
                    options = step.options, keywords = "hola, menu, inicio"
                )
            )
        )
        assertEquals("BIENVENIDA", body.getString("stepId"))
        val data = body.getJSONObject("stepData")
        assertEquals("menu", data.getString("type"))
        assertEquals("{{saludo}}! Texto nuevo", data.getString("message"))
        // Opciones con label+trigger+next_step, como saveStep.
        val opts = data.getJSONArray("options")
        assertEquals(3, opts.length())
        assertEquals("Préstamo en efectivo", opts.getJSONObject(0).getString("label"))
        assertEquals("Préstamo en efectivo", opts.getJSONObject(0).getString("trigger"))
        assertEquals("PRESTAMO_EN_EFECTIVO", opts.getJSONObject(0).getString("next_step"))
        // Keywords editadas y fallback conservado (no se pierde campo).
        val kw = data.getJSONArray("keywords")
        assertEquals(3, kw.length())
        assertEquals("inicio", kw.getString(2))
        assertEquals("BIENVENIDA", data.getString("fallback_step"))
        // Filas incompletas se descartan, como escritorio (label y destino).
        val body2 = JSONObject(
            BotSections.buildFlowStepSaveBody(
                step,
                BotSections.FlowStepEdit(
                    newId = "BIENVENIDA", type = "menu", message = "x",
                    options = listOf(
                        FlowOption("Sin destino", ""),
                        FlowOption("", "LISTO"),
                        FlowOption("Buena", "listo")
                    )
                )
            )
        )
        val opts2 = body2.getJSONObject("stepData").getJSONArray("options")
        assertEquals(1, opts2.length())
        assertEquals("LISTO", opts2.getJSONObject(0).getString("next_step"))
    }

    @Test
    fun `destino nuevo se crea una vez y renombre reapunta rutas`() {
        val all = steps()
        val edit = BotSections.FlowStepEdit(
            newId = "BIENVENIDA", type = "menu", message = "x",
            options = listOf(
                FlowOption("Nueva", "paso nuevo"),
                FlowOption("Otra", "PASO_NUEVO"),
                FlowOption("Existente", "LISTO"),
                FlowOption("Yo mismo", "BIENVENIDA")
            )
        )
        assertEquals(listOf("PASO_NUEVO"), BotSections.stepsToCreate(all, edit))
        val placeholder = JSONObject(BotSections.buildPlaceholderStepBody("PASO_NUEVO"))
        assertEquals("PASO_NUEVO", placeholder.getString("stepId"))
        assertEquals("message", placeholder.getJSONObject("stepData").getString("type"))
        assertEquals(
            "🚧 Paso creado automáticamente. Edítame.",
            placeholder.getJSONObject("stepData").getString("message")
        )
        // Renombrar PRESTAMO_PARA_MOTO reapunta la opcion de BIENVENIDA.
        val repoints = BotSections.buildRepointBodies(all, "PRESTAMO_PARA_MOTO", "MOTO_NUEVO")
        assertEquals(1, repoints.size)
        val repoint = JSONObject(repoints[0])
        assertEquals("BIENVENIDA", repoint.getString("stepId"))
        val opts = repoint.getJSONObject("stepData").getJSONArray("options")
        assertEquals("MOTO_NUEVO", opts.getJSONObject(1).getString("next_step"))
        assertEquals("PRESTAMO_EN_EFECTIVO", opts.getJSONObject(0).getString("next_step"))
        // Borrar reapunta al siguiente del borrado (o vacio).
        val del = BotSections.buildRepointBodies(all, "LISTO", "")
        assertEquals(1, del.size)
        assertEquals(
            "",
            JSONObject(del[0]).getJSONObject("stepData").getString("next_step")
        )
        // Validacion: vacio y nombre que ya existe no guardan.
        assertEquals(
            "⚠️ El nombre del paso no puede estar vacío",
            BotSections.validateStepEdit(all, "BIENVENIDA", "   ")
        )
        assertEquals(
            "⚠️ Ya existe una tarjeta con el nombre: LISTO",
            BotSections.validateStepEdit(all, "BIENVENIDA", "listo")
        )
        assertEquals(null, BotSections.validateStepEdit(all, "BIENVENIDA", "BIENVENIDA"))
        assertEquals(null, BotSections.validateStepEdit(all, "BIENVENIDA", "inicio nuevo"))
        // normalizeStepId igual que escritorio/servidor.
        assertEquals("PRESTAMO_PARA_MOTO", BotSections.normalizeStepId("Préstamo para moto"))
        assertEquals("OPCION_NO", BotSections.normalizeStepId("  opcion no! "))
    }

    @Test
    fun `cada tipo guarda sus campos sin perder los demas`() {
        val all = steps()
        // input: save_var + next_step.
        val input = all.first { it.id == "PRESTAMO_EN_EFECTIVO" }
        val b1 = JSONObject(
            BotSections.buildFlowStepSaveBody(
                input,
                BotSections.FlowStepEdit(
                    newId = input.id, type = "input", message = "¿Modelo?",
                    saveVar = "modelo_moto", nextStep = "listo"
                )
            )
        ).getJSONObject("stepData")
        assertEquals("modelo_moto", b1.getString("save_var"))
        assertEquals("LISTO", b1.getString("next_step"))
        // cita: burbujas, etiquetas e intervalo.
        val citaStep = BotSections.parseFlow(
            """{"CITA1": {"type": "cita", "message": "Intro", "next_step": "LISTO"}}"""
        ).first()
        val b2 = JSONObject(
            BotSections.buildFlowStepSaveBody(
                citaStep,
                BotSections.FlowStepEdit(
                    newId = "CITA1", type = "cita", message = "Intro",
                    nextStep = "LISTO",
                    msgDate = BotSections.citaField("", "msg_date"),
                    msgTime = BotSections.citaField("", "msg_time"),
                    citaConfirmText = BotSections.citaField("", "cita_confirm_text"),
                    citaConfirmLabel = "✅ Confirmar",
                    citaChangeLabel = "🗓️ Cambiar",
                    citaDayButton = "Ver días",
                    citaHourButton = "Ver horas",
                    interval = "60"
                )
            )
        ).getJSONObject("stepData")
        assertEquals("📅 ¿Para qué día te gustaría agendar?", b2.getString("msg_date"))
        assertEquals("60", b2.getString("interval"))
        assertEquals("Ver días", b2.getString("cita_day_button"))
        // message con casilla: action cancelar_cita; desmarcada la quita.
        val msgStep = BotSections.parseFlow(
            """{"M1": {"type": "message", "message": "x", "action": "cancelar_cita"}}"""
        ).first()
        val b3 = JSONObject(
            BotSections.buildFlowStepSaveBody(
                msgStep,
                BotSections.FlowStepEdit(
                    newId = "M1", type = "message", message = "x", cancelCita = false
                )
            )
        ).getJSONObject("stepData")
        assertFalse(b3.has("action"))
        val b4 = JSONObject(
            BotSections.buildFlowStepSaveBody(
                msgStep,
                BotSections.FlowStepEdit(
                    newId = "M1", type = "message", message = "x", cancelCita = true
                )
            )
        ).getJSONObject("stepData")
        assertEquals("cancelar_cita", b4.getString("action"))
        // espera_catalogo y filtro.
        val b5 = JSONObject(
            BotSections.buildFlowStepSaveBody(
                msgStep,
                BotSections.FlowStepEdit(
                    newId = "M1", type = "espera_catalogo", message = "x",
                    exactPhrase = " Quiero el * ", errorMessage = " No ",
                    nextStep = "LISTO"
                )
            )
        ).getJSONObject("stepData")
        assertEquals("Quiero el *", b5.getString("exact_phrase"))
        assertEquals("No", b5.getString("error_message"))
        val b6 = JSONObject(
            BotSections.buildFlowStepSaveBody(
                bienvenida(),
                BotSections.FlowStepEdit(
                    newId = "BIENVENIDA", type = "filtro", message = "x",
                    options = listOf(FlowOption("Aprobar", "LISTO")),
                    adminNumber = "8991234567"
                )
            )
        ).getJSONObject("stepData")
        assertEquals("8991234567", b6.getString("admin_number"))
        // Secciones por tipo en la pantalla, con textos de escritorio.
        val editor = editorSrc()
        assertTrue(editor.contains("title = \"Dato que se Guarda\""))
        assertTrue(editor.contains("title = \"Configuración de Espera\""))
        assertTrue(editor.contains("title = \"Configuración del Agendador\""))
        assertTrue(editor.contains("title = \"Siguiente Paso\""))
        assertTrue(editor.contains("\"Opciones para Ti (Asesor)\""))
        assertTrue(editor.contains("EditorLabel(\"Tu WhatsApp (Admin Tel)\")"))
        assertTrue(editor.contains("text = \"Introducción (opcional)\""))
        assertTrue(editor.contains("text = \"Pregunta del día\""))
        assertTrue(editor.contains("text = \"Confirmación\""))
    }

    @Test
    fun `la tarjeta se abre en su sitio y el selector de vista no se toco`() {
        val screens = mainSrc("AppScreens.kt")
        val flow = screens.substringAfter("fun FlowScreen(")
            .substringBefore("private fun FlowStepCard")
        assertEquals(1, flow.split("FlowStepCard(").size - 1)
        assertEquals(1, flow.split("FlowStepEditor(").size - 1)
        // Por niveles / Todas intacto.
        assertTrue(flow.contains("label = \"Por niveles\""))
        assertTrue(flow.contains("label = \"Todas\""))
        // Guardar/borrar/cerrar regresan a la lista.
        // v2.6.2: +1 por el gesto atras que cierra el editor.
        assertEquals(4, flow.split("selectedId = null").size - 1)
        // MainActivity: placeholders, renombre y borrado reapuntando.
        val main = mainSrc("MainActivity.kt")
        assertTrue(main.contains("BotSections.stepsToCreate(steps, edit)"))
        assertTrue(main.contains("BotSections.buildRepointBodies(steps, step.id, newId)"))
        assertTrue(main.contains("BotSections.buildRepointBodies(steps, step.id, step.nextStep)"))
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
