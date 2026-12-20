package com.hugo.whatsappcrm

import org.json.JSONArray
import org.json.JSONObject

/**
 * Modelos y parseo de las secciones reales (v2.2.0, pedido 6): Flujo,
 * Preguntas (FAQ/keywords), Agenda y Configuración, contra la API real
 * del bot NUEVO ESM (src/api/routes.js). Todo puro Kotlin (sin Android)
 * para probarlo en JVM contra JSON fiel al del bot.
 *
 * Endpoints verificados en routes.js (no supuestos):
 *  - Flujo: GET /api/flow -> {id: paso}; POST /api/flow/step
 *    {stepId, stepData}; DELETE /api/flow/step/:id. Paso:
 *    {type, message, media[], options[{label, next_step}], next_step,
 *    keywords[], save_var, admin_number, msg_date, msg_time, interval,
 *    exact_phrase, error_message, fallback_step} (public/js/flow.js).
 *  - Preguntas: GET /api/keywords -> [{id, keywords, answer, media[]}];
 *    POST /api/keywords {id?, keywords, answer, media};
 *    DELETE /api/keywords/:id (saveKeyword: con id actualiza, sin id
 *    crea kw_<timestamp>).
 *  - Agenda: GET /api/agenda -> {fecha: [{time, phone, name, jid,
 *    note, created_at, recordatorio_enviado}]}; POST /api/agenda/book
 *    {date, time, phone, name, note} (rechaza fecha pasada, día
 *    cerrado, fuera de horario e intervalos que no sean múltiplos del
 *    intervalo de la cita; el servidor devuelve {success, message});
 *    POST /api/agenda/delete {date, time}. NO hay endpoint de
 *    reagendar: reagendar = book nuevo + delete viejo (en ese orden,
 *    para no perder la cita si el hueco nuevo está ocupado).
 *  - Configuración: GET /api/settings -> {schedule:{active, days},
 *    customVars:{clave:{value, desc, system}}, timezone, scheduler?,
 *    mobilePublicUrl, mobilePublicUrlSource, mobileTunnelAuto,
 *    mobileTunnelPath}; POST /api/settings hace deep merge en el
 *    servidor (routes.js), así que basta mandar el parche con lo que
 *    cambió. GET /api/mobile/status -> {linked, device, qrActive,
 *    qrSecondsLeft, publicUrl, publicUrlSource, tunnel:{state, url,
 *    error, restarts, lastUrlAt}}; POST /api/mobile/tunnel-restart;
 *    POST /api/mobile/unlink.
 *
 * Lo que NO existe y por eso NO se implementa (sin marcadores falsos):
 *  - Marcar leído (grep "unread" en routes.js = 0; ya documentado).
 *  - (v2.5.3: subir imagen a un paso SÍ entró, con el POST
 *    /api/upload que la app ya usaba para el chat.)
 *  - Reagendar directo ni cambiar el intervalo de cita desde la app.
 *    (v2.5.1: el horario por día, variables, errores, recordatorio,
 *    respaldo y exportar SÍ entraron a Configuración.)
 *  - Borrar una variable dinámica: el deep merge de POST
 *    /api/settings fusiona objetos y no puede quitar claves.
 *  - Cerrar la sesión de WhatsApp (POST /api/logout reinicia la
 *    conexión y genera QR nuevo): no se expone en la app para no
 *    romper el bot por un toque.
 */

data class FlowOption(val label: String, val nextStep: String)

data class FlowStep(
    val id: String,
    val type: String,
    val message: String,
    val nextStep: String,
    val options: List<FlowOption>,
    val keywords: List<String>,
    val saveVar: String,
    /** JSON original del paso, para conservar al guardar los campos que
     * la app no edita (fallback_step y cualquier campo futuro). */
    val rawJson: String,
    // v2.5.3: campos que el editor de escritorio v27 sí edita
    // (flow.js renderFields/saveStep), parseados de GET /api/flow.
    val media: List<String> = emptyList(),
    val adminNumber: String = "",
    val exactPhrase: String = "",
    val errorMessage: String = "",
    val action: String = "",
    val msgDate: String = "",
    val msgTime: String = "",
    val citaConfirmText: String = "",
    val citaConfirmLabel: String = "",
    val citaChangeLabel: String = "",
    val citaDayButton: String = "",
    val citaHourButton: String = "",
    val interval: String = ""
) {
    /** Resumen de una línea para la lista (tipo + primer texto). */
    val summary: String get() = when {
        message.isNotBlank() -> message
        options.isNotEmpty() -> options.joinToString(", ") { it.label }
        type == "cita" -> "Pregunta día y hora, luego agenda"
        else -> "Paso $type sin texto"
    }
}

data class KeywordRule(
    val id: String,
    val keywords: String,
    val answer: String
)

data class Appointment(
    val date: String,
    val time: String,
    val phone: String,
    val name: String,
    val note: String,
    val reminded: Boolean
) {
    val displayName: String get() = name.trim().ifEmpty { phone }
}

data class ScheduleDay(
    val day: Int,
    val active: Boolean,
    val start: String,
    val end: String,
    val offlineMessage: String
)

data class CustomVar(
    val key: String,
    val value: String,
    val desc: String,
    val system: Boolean
)

data class ErrorRule(
    val tries: Int,
    val fallback: String,
    val err1: String,
    val err2: String,
    val err3: String
)

data class GlobalErrors(
    val active: Boolean,
    val menu: ErrorRule,
    val name: ErrorRule,
    val date: ErrorRule,
    val mediaAudio: String,
    val mediaImage: String
)

data class BackupFile(
    val name: String,
    val sizeBytes: Long,
    val kind: String
)

data class AppSettings(
    val timezone: String,
    val scheduleActive: Boolean,
    val businessName: String,
    val advisorName: String,
    val address: String,
    val schedulerActive: Boolean,
    val schedulerTime: String,
    val schedulerTargetStep: String,
    val mobilePublicUrl: String,
    val mobileTunnelAuto: Boolean,
    // v2.5.1: paridad Configuración v27.
    val scheduleDays: List<ScheduleDay> = emptyList(),
    val customVars: List<CustomVar> = emptyList(),
    val globalErrors: GlobalErrors? = null,
    val schedulerReactivateBot: Boolean = false,
    val mobileTunnelPath: String = "",
    val mobilePublicUrlSource: String = ""
)

data class MobileStatus(
    val linked: Boolean,
    val deviceId: String,
    val qrActive: Boolean,
    val qrSecondsLeft: Int,
    val publicUrl: String,
    val tunnelState: String,
    val tunnelUrl: String,
    val tunnelError: String,
    // v2.6.2 (paridad v32): fuente de la URL ('manual'/'auto') y
    // ajustes del túnel tal como los anuncia GET /api/mobile/status
    // (tunnel.auto / tunnel.path), para el Guardar inteligente.
    val publicUrlSource: String = "",
    val tunnelAuto: Boolean = true,
    val tunnelPath: String = ""
)

/** Campo de Mensajes del sistema (GET /api/system-messages). */
data class SystemMessageField(
    val key: String,
    val label: String,
    val hint: String = "",
    val vars: List<String> = emptyList()
)

data class SystemMessageGroup(
    val id: String,
    val title: String,
    val fields: List<SystemMessageField>
)

/**
 * Catálogo completo de Mensajes del sistema: grupos/etiquetas/
 * variables y textos por defecto vienen del servidor (mismos que
 * pinta escritorio v29-v32), valores = lo personalizado por Hugo
 * (vacío = texto por defecto). globalErrors viaja en la misma
 * respuesta, como en escritorio.
 */
data class SystemMessagesData(
    val groups: List<SystemMessageGroup>,
    val defaults: Map<String, String>,
    val values: Map<String, String>,
    val globalErrors: GlobalErrors?
)

/** Resultado del buscador de Mensajes del sistema (v2.6.3, v33). */
data class SystemMessageSearchHit(
    val group: SystemMessageGroup,
    val field: SystemMessageField,
    val edited: Boolean
)

/**
 * Pila de navegación de Configuración (v2.6.3, paridad v33):
 * [page] null = menú principal; [mensajesGroup] solo dentro de
 * Mensajes del sistema (id del grupo o «errores» para Errores
 * globales, entrada propia dentro de Validación).
 */
data class ConfigNavState(
    val page: String? = null,
    val mensajesGroup: String? = null
)

object BotSections {

    // ---- v2.5.0: sistema visual v27 de escritorio (medido en
    // public/css/styles.css del lote v27: capa v25/v26/v27).
    const val V27_CARD_RADIUS_DP = 16
    const val V27_INPUT_RADIUS_DP = 12
    const val V27_HEADER_MIN_HEIGHT_DP = 64
    const val V27_STEP_ICON_BOX_DP = 34
    const val V27_STEP_ICON_RADIUS_DP = 10
    const val V27_DEST_ICON_BOX_DP = 30
    const val V27_DEST_ICON_RADIUS_DP = 8
    const val V27_TYPE_SELECTOR_HEIGHT_DP = 46
    // v2.5.2 tarjeta de flujo como escritorio (captura de Hugo +
    // styles.css/flow.js v27): acento izquierdo 5px (.type-*),
    // cabecera 13x16, cuerpo 14x16, pie 12x16, chip 10x14 radio 10,
    // insignia de clientes padding 2x8 radio 12.
    const val V27_FLOW_ACCENT_DP = 5
    const val V27_FLOW_HEADER_PAD_V_DP = 13
    const val V27_FLOW_HEADER_PAD_H_DP = 16
    const val V27_FLOW_BODY_PAD_V_DP = 14
    const val V27_FLOW_BODY_PAD_H_DP = 16
    const val V27_FLOW_FOOTER_PAD_V_DP = 12
    const val V27_FLOW_FOOTER_PAD_H_DP = 16
    const val V27_FLOW_CHIP_PAD_V_DP = 10
    const val V27_FLOW_CHIP_PAD_H_DP = 14
    const val V27_FLOW_CHIP_RADIUS_DP = 10
    const val V27_FLOW_BADGE_PAD_V_DP = 2
    const val V27_FLOW_BADGE_PAD_H_DP = 8
    const val V27_FLOW_BADGE_RADIUS_DP = 12
    // v2.5.3 interior del editor (modal de escritorio v27, medido en
    // index.html + styles.css capa v25/v26/v27): hoja radio 20 y
    // padding 24, cabecera con X circular de 36, campo de nombre
    // padding 11x12 radio 9, selector de tipo 46 radio 12 con icono
    // de 34, burbuja sobre fondo de chat padding 14 radio 12, chip de
    // variable padding 3x10, seccion de opciones padding 16 radio 16,
    // filas con numero de 24, campos de 42 radio 12, destino con
    // icono de 30, boton Guardar Paso pildora y basura en caja de 50.
    const val V27_EDITOR_SHEET_RADIUS_DP = 20
    const val V27_EDITOR_SHEET_PAD_DP = 24
    const val V27_EDITOR_CLOSE_DP = 36
    const val V27_EDITOR_INPUT_RADIUS_DP = 9
    const val V27_EDITOR_FIELD_HEIGHT_DP = 42
    const val V27_EDITOR_FIELD_RADIUS_DP = 12
    const val V27_EDITOR_SECTION_PAD_DP = 16
    const val V27_EDITOR_SECTION_RADIUS_DP = 16
    const val V27_EDITOR_OPT_NUM_DP = 24
    const val V27_EDITOR_CHAT_PAD_DP = 14
    const val V27_EDITOR_CHAT_RADIUS_DP = 12
    const val V27_EDITOR_DELETE_BOX_DP = 50

    /**
     * Clientes por paso (v2.5.2), el mismo conteo de escritorio
     * (flow.js: users.filter(u => u.current_step === k).length).
     * La app ya trae current_step en cada chat de GET /api/users
     * (Models.parseUser), asi que el numero es real, no inventado.
     * Paso sin clientes = sin insignia, como escritorio (userCount>0).
     */
    fun stepClientCounts(chats: List<ChatUser>): Map<String, Int> =
        chats.mapNotNull { it.currentStep?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .groupingBy { it }.eachCount()

    /** Tipos de paso en el orden del selector v26, con su etiqueta. */
    val STEP_TYPES: List<Pair<String, String>> = listOf(
        "menu" to "Menú (botones)",
        "filtro" to "Filtro (asesor)",
        "input" to "Guardar dato",
        "message" to "Mensaje",
        "cita" to "Agendar cita",
        "cancelar_cita" to "Cancelar cita",
        "espera_catalogo" to "Mensaje con Espera",
        "fin_bot" to "Finalizar"
    )

    fun stepTypeLabel(type: String): String =
        STEP_TYPES.firstOrNull { it.first == type }?.second ?: "Mensaje"

    /** Un solo mapa tipo -> icono (STEP_ICONS v25); desconocido = mensaje. */
    fun stepIconKind(type: String): String =
        if (STEP_TYPES.any { it.first == type }) type else "message"

    /**
     * Destinos del selector v27: pasos ordenados que coinciden con lo
     * escrito (sin acentos, guiones bajos como espacios). Escribir un
     * nombre nuevo sigue creando el paso al guardar, como escritorio.
     */
    fun filterStepDestinations(steps: List<FlowStep>, query: String): List<FlowStep> {
        val q = Models.foldSearch(query).replace('_', ' ').trim()
        return steps.sortedBy { it.id }.filter {
            q.isEmpty() || Models.foldSearch(it.id).replace('_', ' ').contains(q)
        }
    }

    /** Tipo del destino escrito (icono v27); nuevo/desconocido = mensaje. */
    fun destinationIconKind(steps: List<FlowStep>, name: String): String =
        stepIconKind(steps.firstOrNull { it.id.equals(name.trim(), ignoreCase = true) }?.type ?: "message")

    // ------------------------------------------- editor de paso v2.5.3
    // Interior identico al modal de escritorio v27 (index.html
    // #editorModal + flow.js renderFields/renderClientView/saveStep).

    /** Ayuda corta bajo el selector de tipo (flow.js TYPE_HELP). */
    val STEP_TYPE_HELP: Map<String, String> = mapOf(
        "menu" to "Botones tocables. También puede escribir la opción.",
        "filtro" to "Te avisa y espera tu decisión.",
        "input" to "Pregunta y guarda la respuesta.",
        "message" to "Manda el mensaje y sigue solo.",
        "cita" to "Pregunta día y hora, y agenda.",
        "espera_catalogo" to "Espera la frase exacta.",
        "cancelar_cita" to "Cancela su cita y libera el lugar.",
        "fin_bot" to "Mensaje final. El bot se apaga para este cliente."
    )

    fun stepTypeHelp(type: String): String = STEP_TYPE_HELP[type] ?: ""

    /** Texto corto de «Así lo verá el cliente» (renderClientView). */
    fun clientViewHelp(type: String): String = when (type) {
        "cita" -> "Cada burbuja es un mensaje. Día y hora de ejemplo."
        "menu" -> "Escribe en la burbuja. Hasta 3 botones; de 4 a 10, lista."
        else -> "Escribe en la burbuja. *negrita* _cursiva_ ~tachado~"
    }

    /** Placeholder de la burbuja por tipo (flow.js MSG_PLACEHOLDER). */
    fun messagePlaceholder(type: String): String = when (type) {
        "menu" -> "Escribe el mensaje que verá el cliente antes de las opciones…"
        "filtro" -> "Escribe el mensaje que recibirá el cliente…"
        "input" -> "Escribe la pregunta que hará el bot…"
        "espera_catalogo" -> "Escribe el mensaje que mandará el bot al recibir la frase…"
        "cancelar_cita" -> "Escribe el mensaje de confirmación, ej. «Tu cita quedó cancelada. ✅»…"
        "fin_bot" -> "Escribe el mensaje final…"
        "cita" -> "Mensaje de introducción (opcional). Toca para escribir…"
        else -> "Escribe el mensaje que enviará el bot…"
    }

    /** Textos de cita por defecto (flow.js CITA_DEFAULTS v27). */
    val CITA_DEFAULTS: Map<String, String> = mapOf(
        "msg_date" to "\uD83D\uDCC5 ¿Para qué día te gustaría agendar?",
        "msg_time" to "Perfecto, para el *{{fecha}}*.\n¿A qué hora puedes venir?",
        "cita_confirm_text" to "Tu cita queda el *{{fecha}}* a las *{{hora}}*.\n¿La confirmamos?",
        "cita_confirm_label" to "✅ Confirmar",
        "cita_change_label" to "\uD83D\uDDD3\uFE0F Cambiar",
        "cita_day_button" to "Ver días",
        "cita_hour_button" to "Ver horas"
    )

    fun citaField(value: String, field: String): String =
        if (value.isNotBlank()) value else (CITA_DEFAULTS[field] ?: "")

    /**
     * Chips «Insertar dato» (flow.js collectVariables): variables de
     * sistema en su orden, {{horario_hoy}} (se calcula al enviar, no
     * vive en settings), las de negocio y los save_var que el propio
     * flujo guarda en pasos de captura (asi sale {{modelo_moto}} en
     * el flujo de Hugo; no va inventada ni fija en el codigo).
     */
    fun editorVariables(steps: List<FlowStep>): List<String> {
        val out = mutableListOf<String>()
        fun push(name: String) {
            val n = name.trim()
            if (n.isNotEmpty() && n !in out) out += n
        }
        listOf(
            "saludo", "nombre_primer", "nombre", "telefono", "correo",
            "fecha_nacimiento", "curp", "rfc", "codigo_postal", "producto_interes"
        ).forEach(::push)
        push("horario_hoy")
        listOf("negocio", "asesor", "ubicacion", "horario").forEach(::push)
        steps.forEach { push(it.saveVar) }
        return out
    }

    /**
     * Inserta {{variable}} donde esta el cursor (flow.js
     * insertVariable): reemplaza la seleccion y deja el cursor
     * despues de la variable. Devuelve texto nuevo y cursor nuevo.
     */
    fun insertVariableAt(text: String, selStart: Int, selEnd: Int, name: String): Pair<String, Int> {
        val start = selStart.coerceIn(0, text.length)
        val end = selEnd.coerceIn(start, text.length)
        val token = "{{" + name + "}}"
        return (text.substring(0, start) + token + text.substring(end)) to (start + token.length)
    }

    /** normalizeStepId de escritorio y del servidor (database.js). */
    fun normalizeStepId(id: String): String {
        val noAccents = java.text.Normalizer.normalize(id, java.text.Normalizer.Form.NFD)
            .replace(Regex("[\\u0300-\\u036f]"), "")
        return noAccents.uppercase().trim()
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^A-Z0-9_]"), "")
    }

    /** Como se previsualizan las opciones en la burbuja (updateMenuOptions). */
    enum class MenuPreview { NONE, BUTTONS, LIST, NUMBERED }

    fun menuPreviewMode(optionCount: Int): MenuPreview = when {
        optionCount <= 0 -> MenuPreview.NONE
        optionCount <= 3 -> MenuPreview.BUTTONS
        optionCount <= 10 -> MenuPreview.LIST
        else -> MenuPreview.NUMBERED
    }

    enum class BubbleSegmentKind { PLAIN, VARIABLE, SYMBOL }

    /**
     * Resaltado de la burbuja editable (flow.js highlightEditable):
     * variables {{...}} como un todo y simbolos de formato
     * (* _ ~ ```) discretos pero visibles, sin tocar el texto.
     */
    fun bubbleSegments(text: String): List<Pair<String, BubbleSegmentKind>> {
        val out = mutableListOf<Pair<String, BubbleSegmentKind>>()
        val varRegex = Regex("\\{\\{[^}]+\\}\\}")
        var last = 0
        fun plain(chunk: String) {
            if (chunk.isEmpty()) return
            val symRegex = Regex("(```|[*_~])")
            var l = 0
            for (m in symRegex.findAll(chunk)) {
                if (m.range.first > l) out += chunk.substring(l, m.range.first) to BubbleSegmentKind.PLAIN
                out += m.value to BubbleSegmentKind.SYMBOL
                l = m.range.last + 1
            }
            if (l < chunk.length) out += chunk.substring(l) to BubbleSegmentKind.PLAIN
        }
        for (m in varRegex.findAll(text)) {
            plain(text.substring(last, m.range.first))
            out += m.value to BubbleSegmentKind.VARIABLE
            last = m.range.last + 1
        }
        plain(text.substring(last))
        return out
    }

    /**
     * Todo lo que el editor puede cambiar de un paso, tal como lo lee
     * saveStep() de escritorio de sus campos. La pantalla lo llena;
     * buildFlowStepSaveBody lo convierte en el cuerpo del POST.
     */
    data class FlowStepEdit(
        val newId: String,
        val type: String,
        val message: String,
        val media: List<String> = emptyList(),
        val nextStep: String = "",
        val options: List<FlowOption> = emptyList(),
        val keywords: String = "",
        val saveVar: String = "",
        val adminNumber: String = "",
        val exactPhrase: String = "",
        val errorMessage: String = "",
        val cancelCita: Boolean = false,
        val msgDate: String = "",
        val msgTime: String = "",
        val citaConfirmText: String = "",
        val citaConfirmLabel: String = "",
        val citaChangeLabel: String = "",
        val citaDayButton: String = "",
        val citaHourButton: String = "",
        val interval: String = "30"
    )

    /** El editor de este tipo trae campo «Siguiente Paso» (stNext). */
    fun editorHasNextStep(type: String): Boolean = type != "menu" && type != "filtro"

    /** El editor de este tipo trae filas de opciones (optsList). */
    fun editorHasOptions(type: String): Boolean = type == "menu" || type == "filtro"

    /**
     * Validacion al guardar (saveStep): nombre vacio o nombre nuevo
     * que ya existe = no se guarda, con el mismo aviso de escritorio.
     */
    fun validateStepEdit(steps: List<FlowStep>, oldId: String, newIdRaw: String): String? {
        val newId = normalizeStepId(newIdRaw)
        if (newId.isEmpty()) return "\u26A0\uFE0F El nombre del paso no puede estar vacío"
        if (newId != oldId && steps.any { it.id == newId }) {
            return "\u26A0\uFE0F Ya existe una tarjeta con el nombre: $newId"
        }
        return null
    }

    /**
     * Destinos escritos que todavia no existen: al guardar se crean
     * como pasos de mensaje (saveStep stepsToCreate), una sola vez
     * aunque varias opciones apunten al mismo nombre nuevo.
     */
    fun stepsToCreate(steps: List<FlowStep>, edit: FlowStepEdit): List<String> {
        val newId = normalizeStepId(edit.newId)
        val existing = steps.map { it.id }.toSet()
        val out = mutableListOf<String>()
        fun consider(raw: String) {
            val n = normalizeStepId(raw)
            if (n.isNotEmpty() && n != newId && n !in existing && n !in out) out += n
        }
        if (editorHasNextStep(edit.type)) consider(edit.nextStep)
        if (editorHasOptions(edit.type)) edit.options.forEach { consider(it.nextStep) }
        return out
    }

    /** Paso placeholder que crea escritorio para un destino nuevo. */
    fun buildPlaceholderStepBody(stepId: String): String =
        buildNewFlowStepBody(stepId, "message", "\uD83D\uDEA7 Paso creado automáticamente. Edítame.")

    /**
     * Tarjetas que apuntan a [targetId] (next_step, fallback_step u
     * opciones), sin contar la propia. Lo usan renombrar y borrar,
     * como saveStep/delStep de escritorio.
     */
    fun inboundSteps(steps: List<FlowStep>, targetId: String): List<FlowStep> =
        steps.filter { s ->
            if (s.id == targetId) return@filter false
            val raw = try { JSONObject(s.rawJson) } catch (e: Exception) { JSONObject() }
            s.nextStep == targetId ||
                Models.optStrOrEmpty(raw, "fallback_step") == targetId ||
                s.options.any { it.nextStep == targetId }
        }

    /**
     * Cuerpos POST para reapuntar las tarjetas que iban a [oldId]
     * hacia [newTarget] (renombre: el nombre nuevo; borrado: el
     * siguiente del paso borrado o vacio). Parte del JSON original
     * de cada tarjeta: no se pierde ningun campo suyo.
     */
    fun buildRepointBodies(steps: List<FlowStep>, oldId: String, newTarget: String): List<String> =
        inboundSteps(steps, oldId).map { s ->
            val data = try { JSONObject(s.rawJson) } catch (e: Exception) { JSONObject() }
            if (Models.optStrOrEmpty(data, "next_step") == oldId) data.put("next_step", newTarget)
            if (Models.optStrOrEmpty(data, "fallback_step") == oldId) data.put("fallback_step", newTarget)
            val arr = data.optJSONArray("options")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (Models.optStrOrEmpty(o, "next_step") == oldId) o.put("next_step", newTarget)
                }
            }
            JSONObject().apply {
                put("stepId", s.id)
                put("stepData", data)
            }.toString()
        }

    /**
     * Aviso de borrado (delStep): BIENVENIDA no se borra; si no, el
     * detalle con clientes en el paso y tarjetas que apuntan aqui.
     * Devuelve null si se puede borrar sin aviso especial... en
     * escritorio la confirmacion se pide SIEMPRE; el detalle es lo
     * que cambia. BIENVENIDA devuelve su aviso y no se borra.
     */
    fun deleteStepWarning(stepId: String): String? =
        if (stepId == "BIENVENIDA") "\u26A0\uFE0F BIENVENIDA es el inicio del flujo y no se puede eliminar" else null

    fun deleteStepDetail(steps: List<FlowStep>, stepId: String, clientCount: Int): String {
        val inbound = inboundSteps(steps, stepId).map { it.id }
        val parts = mutableListOf<String>()
        if (clientCount > 0) parts += "$clientCount cliente(s) están en este paso y se quedarán sin paso"
        if (inbound.isNotEmpty()) {
            parts += "${inbound.size} tarjeta(s) apuntan aquí: ${inbound.joinToString(", ")}"
            parts += "Las tarjetas que apuntaban aquí pasarán al siguiente paso de este, o quedarán sin destino si no tenía"
        }
        if (parts.isEmpty()) parts += "Ningún cliente está en este paso y ninguna tarjeta apunta aquí"
        return parts.joinToString(". ")
    }

    /** Teléfono de contacto nuevo: mínimo 10 dígitos (contacts.js). */
    fun isValidContactPhone(phone: String): Boolean =
        phone.count { it.isDigit() } >= 10

    data class NewChatResult(
        val phone: String,
        val exists: Boolean,
        val created: Boolean,
        val name: String,
        val currentStep: String
    )

    /** Respuesta de POST /api/chats/lookup y /api/chats/open (v27). */
    fun parseNewChatResult(body: String): NewChatResult? {
        val obj = try { JSONObject(body) } catch (e: Exception) { return null }
        if (!obj.optBoolean("success", false)) return null
        val phone = Models.optStrOrEmpty(obj, "phone")
        if (phone.isBlank()) return null
        return NewChatResult(
            phone = phone,
            exists = obj.optBoolean("exists", false),
            created = obj.optBoolean("created", false),
            name = Models.optStrOrEmpty(obj, "name"),
            currentStep = Models.optStrOrEmpty(obj, "current_step")
        )
    }


    /**
     * FAB "+" (v2.2.2, subido a 96 dp en v2.4.3): espacio libre al
     * final de las listas de Flujo, Preguntas y Agenda para que el
     * botón flotante no tape el último ítem. 96 dp = despeje de la
     * píldora (FLOATING_BAR_CONTENT_CLEARANCE_DP): el último ítem
     * sube 16 dp por encima de la píldora y su borde inferior queda
     * a la altura de la base del FAB (96 dp del borde), sin quedar
     * detrás de él. Antes eran 88 dp (FAB 56 + margen 16 + respiro
     * 16), que bastaban cuando el Scaffold principal reservaba los
     * 80 dp de la huella; con la píldora como overlay ya no.
     */
    const val FAB_BOTTOM_PADDING_DP = 97 // v2.5.6: huella pildora a 411 dp + aire

    /**
     * Validación del formulario de crear paso (v2.2.2): el servidor
     * normaliza el id a MAYUSCULAS_CON_GUIONES y el tipo vacío se
     * convierte en "message" en la pantalla, así que lo único
     * obligatorio es un id no vacío. Igual que el formulario
     * en línea de la v2.2.0, que solo pedía el id para activar
     * el botón "Crear paso".
     */
    fun isValidNewFlowStep(stepId: String, type: String): Boolean =
        stepId.isNotBlank()

    /** Validación del formulario de crear respuesta (v2.2.2): los dos
     * campos son obligatorios, igual que el botón "Crear respuesta"
     * de la v2.2.0. */
    fun isValidNewKeyword(keywords: String, answer: String): Boolean =
        keywords.isNotBlank() && answer.isNotBlank()

    /** Validación del formulario de agendar cita (v2.2.2): fecha y hora
     * válidas, teléfono y nombre obligatorios. Igual que el botón
     * "Agendar" de la v2.2.0. La nota es opcional. */
    fun isValidNewAppointment(date: String, time: String, phone: String, name: String): Boolean =
        isValidDate(date) && isValidTime(time) && phone.isNotBlank() && name.isNotBlank()

    // ---------------------------------------------------------------- flujo
    fun parseFlow(body: String): List<FlowStep> {
        val obj = try {
            JSONObject(body)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<FlowStep>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val step = obj.optJSONObject(id) ?: continue
            out += parseFlowStep(id, step)
        }
        // Orden COMO EN LA COMPU (v2.2.1, pedido 2): el panel web NO
        // lista los pasos por orden alfabético por defecto. Su vista
        // normal es "Por Niveles" (public/js/flow.js, isFlowFlatView
        // = false): sigue la secuencia lineal del flujo con
        // getLinearFlowSequence(): empieza en BIENVENIDA, sigue por
        // next_step (o por la primera opción si no hay next_step) y
        // al final añade los pasos que no están en la cadena, por
        // orden alfabético (igual que la vista plana "Ver Todos").
        // La v2.2.0 ordenaba TODO alfabéticamente, así que en la
        // captura de Hugo salían ACTUALIZAR_EXPEDIENTE, AFORE,
        // AGENDA_CONFIRMADA, AHORRO, APROBAR... y no se parecían en
        // nada al orden que él ve en la compu.
        return linearFlowOrder(out)
    }

    /**
     * Secuencia lineal del flujo, igual que getLinearFlowSequence()
     * del panel web (public/js/flow.js): BIENVENIDA primero (o el
     * primer id alfabético si no existe), luego next_step o la
     * primera opción, con tope de 100 pasos y corte si hay un ciclo;
     * los pasos fuera de la cadena van al final, por orden
     * alfabético. Puro Kotlin, probado con el orden real de flow.json.
     */
    fun linearFlowOrder(steps: List<FlowStep>): List<FlowStep> {
        val byId = steps.associateBy { it.id }
        val ordered = mutableListOf<FlowStep>()
        var curr: String? = if (byId.containsKey("BIENVENIDA")) {
            "BIENVENIDA"
        } else {
            steps.sortedBy { it.id }.firstOrNull()?.id
        }
        var safety = 0
        while (curr != null && safety < 100) {
            val step = byId[curr] ?: break
            if (ordered.any { it.id == step.id }) break
            ordered += step
            val next = step.nextStep.ifBlank { step.options.firstOrNull()?.nextStep ?: "" }
            curr = if (next.isBlank() || ordered.any { it.id == next }) null else next
            safety++
        }
        ordered += steps.filter { s -> ordered.none { it.id == s.id } }.sortedBy { it.id }
        return ordered
    }

    // ------------------------------------------- vista Por niveles / Todas
    // (v2.3.0). CORRECCIÓN IMPORTANTE (ver NOTAS.md): la vista "Por
    // Niveles" de la pantalla de Flujo del panel NO es la secuencia
    // lineal de arriba (esa es del cajón del chat, y la app la sigue
    // usando para la lista de "Mover al cliente"). En la pantalla de
    // Flujo, "Por Niveles" es navegación por migas de pan
    // (public/js/flow.js): primero las RAÍCES (findFlowRoots), al
    // tocar una tarjeta se entra a ese paso (se ve solo él) y sus
    // chips (opciones / "Siguiente: X") llevan a los hijos; hay botón
    // atrás y "Inicio". "Ver Todos" (isFlowFlatView=true) lista TODOS
    // los pasos en orden alfabético (Object.keys(flow).sort()).
    // El botón dice "Ver Todos" en niveles y "Por Niveles" en todos.

    /** Vista de la pantalla de Flujo (se guarda en SecureStore). */
    const val FLOW_VIEW_NIVELES = "niveles"
    const val FLOW_VIEW_TODAS = "todas"

    /**
     * Raíces del flujo (flow.js findFlowRoots): pasos a los que NADIE
     * apunta, ni con next_step ni con una opción. Se devuelven en el
     * orden en que vienen los pasos (en el panel, el orden de las
     * claves de flow.json). Un paso que se apunta a sí mismo no es
     * raíz; un paso apuntado solo por un paso que no existe en la
     * lista sí cuenta como apuntado (como en el panel: el Set se
     * llena con todos los next_step, existan o no).
     */
    fun findFlowRoots(steps: List<FlowStep>): List<FlowStep> {
        if (steps.isEmpty()) return emptyList()
        val targeted = mutableSetOf<String>()
        for (s in steps) {
            if (s.nextStep.isNotBlank()) targeted += s.nextStep
            for (o in s.options) {
                if (o.nextStep.isNotBlank()) targeted += o.nextStep
            }
        }
        return steps.filter { it.id !in targeted }
    }

    /** "Ver Todos": todos los pasos en orden alfabético por id. */
    fun alphabeticalFlowOrder(steps: List<FlowStep>): List<FlowStep> =
        steps.sortedBy { it.id }

    /**
     * Hijos de un paso para los chips (flow.js renderFlowList): si
     * tiene opciones, una chip por opción; si no tiene opciones
     * pero sí next_step, una sola chip "Siguiente". v2.5.1 (Hugo):
     * la tarjeta muestra SOLO el botón, nunca a dónde navega; el
     * destino vive en nextStep para entrar al tocar, sin pintarse.
     * Sin opciones ni next_step no hay chips (fin del flujo).
     * Se devuelve como FlowOption con el destino en nextStep; la
     * etiqueta de "Siguiente" la pone la vista.
     */
    fun flowChildren(step: FlowStep): List<FlowOption> {
        if (step.options.isNotEmpty()) return step.options
        if (step.nextStep.isNotBlank()) {
            return listOf(FlowOption("Siguiente", step.nextStep))
        }
        return emptyList()
    }

    /** Entrar a un paso: añade su id al camino (flow.js enterStep). */
    fun enterFlowStep(path: List<String>, stepId: String): List<String> =
        path + stepId

    /** Volver a un paso del camino (flow.js jumpToStep): recorta hasta él. */
    fun jumpFlowTo(path: List<String>, index: Int): List<String> {
        if (index < 0) return emptyList()
        return path.subList(0, minOf(index + 1, path.size))
    }

    /**
     * Pasos a mostrar en la pantalla de Flujo (flow.js renderFlowList):
     *  - "Todas" (flat=true): TODOS, en orden alfabético.
     *  - "Por niveles" con camino vacío: las raíces; si no hay
     *    raíces (ciclo que cubre todo el flujo) y hay pasos, el
     *    primer paso alfabético (como el panel).
     *  - "Por niveles" dentro de un paso: SOLO ese paso.
     * Si el paso del camino ya no existe (se borró), se vuelve a las
     * raíces en vez de dejar la lista vacía.
     */
    fun visibleFlowSteps(steps: List<FlowStep>, path: List<String>, flat: Boolean): List<FlowStep> {
        if (flat) return alphabeticalFlowOrder(steps)
        if (path.isEmpty()) {
            val roots = findFlowRoots(steps)
            if (roots.isNotEmpty()) return roots
            if (steps.isNotEmpty()) return listOf(alphabeticalFlowOrder(steps).first())
            return emptyList()
        }
        val current = steps.find { it.id == path.last() }
        if (current != null) return listOf(current)
        return findFlowRoots(steps)
    }

    fun parseFlowStep(id: String, step: JSONObject): FlowStep {
        val options = mutableListOf<FlowOption>()
        val arr = step.optJSONArray("options")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                options += FlowOption(
                    Models.optStrOrEmpty(o, "label"),
                    Models.optStrOrEmpty(o, "next_step")
                )
            }
        }
        val keywords = mutableListOf<String>()
        val kw = step.optJSONArray("keywords")
        if (kw != null) {
            for (i in 0 until kw.length()) {
                val v = try {
                    kw.optString(i, "")
                } catch (e: Exception) {
                    ""
                }
                if (v.isNotBlank() && !v.equals("null", ignoreCase = true)) keywords += v
            }
        }
        val media = mutableListOf<String>()
        val mediaArr = step.optJSONArray("media")
        if (mediaArr != null) {
            for (i in 0 until mediaArr.length()) {
                val v = try { mediaArr.optString(i, "") } catch (e: Exception) { "" }
                if (v.isNotBlank() && !v.equals("null", ignoreCase = true)) media += v
            }
        }
        return FlowStep(
            id = id,
            type = Models.optStrOrEmpty(step, "type").ifEmpty { "message" },
            message = Models.optStrOrEmpty(step, "message"),
            nextStep = Models.optStrOrEmpty(step, "next_step"),
            options = options,
            keywords = keywords,
            saveVar = Models.optStrOrEmpty(step, "save_var"),
            rawJson = step.toString(),
            media = media,
            adminNumber = Models.optStrOrEmpty(step, "admin_number"),
            exactPhrase = Models.optStrOrEmpty(step, "exact_phrase"),
            errorMessage = Models.optStrOrEmpty(step, "error_message"),
            action = Models.optStrOrEmpty(step, "action"),
            msgDate = Models.optStrOrEmpty(step, "msg_date"),
            msgTime = Models.optStrOrEmpty(step, "msg_time"),
            citaConfirmText = Models.optStrOrEmpty(step, "cita_confirm_text"),
            citaConfirmLabel = Models.optStrOrEmpty(step, "cita_confirm_label"),
            citaChangeLabel = Models.optStrOrEmpty(step, "cita_change_label"),
            citaDayButton = Models.optStrOrEmpty(step, "cita_day_button"),
            citaHourButton = Models.optStrOrEmpty(step, "cita_hour_button"),
            interval = Models.optStrOrEmpty(step, "interval")
        )
    }

    /**
     * Cuerpo de POST /api/flow/step (v2.5.3, saveStep de escritorio):
     * parte del JSON original del paso (conserva fallback_step y
     * cualquier campo que el editor no muestra) y pisa SOLO lo que
     * el editor de ese tipo edita, igual que renderFields:
     *  - siempre: type, message, media.
     *  - menu: options (label+trigger+next_step, solo filas con
     *    etiqueta Y destino, como escritorio) y keywords.
     *  - filtro: options y admin_number.
     *  - input: save_var y next_step.
     *  - espera_catalogo: exact_phrase, error_message, next_step.
     *  - cita: msg_date, msg_time, textos/etiquetas de cita,
     *    interval y next_step.
     *  - message/cancelar_cita/fin_bot: next_step y, si la casilla
     *    va marcada (no en cancelar_cita), action=cancelar_cita;
     *    desmarcada quita esa accion.
     * El stepId va normalizado (normalizeStepId): guardar sin
     * renombrar manda el MISMO id, asi que el servidor reemplaza la
     * misma tarjeta y no se duplica ningun paso.
     */
    fun buildFlowStepSaveBody(step: FlowStep, edit: FlowStepEdit): String {
        val data = try {
            JSONObject(step.rawJson)
        } catch (e: Exception) {
            JSONObject()
        }
        data.put("type", edit.type)
        data.put("message", edit.message)
        data.put("media", JSONArray(edit.media))
        if (editorHasNextStep(edit.type) || edit.nextStep.isNotBlank()) {
            data.put("next_step", normalizeStepId(edit.nextStep))
        }
        if (editorHasOptions(edit.type)) {
            val arr = JSONArray()
            for (o in edit.options) {
                val dest = normalizeStepId(o.nextStep)
                if (o.label.isBlank() || dest.isEmpty()) continue
                arr.put(JSONObject().apply {
                    put("label", o.label)
                    put("trigger", o.label)
                    put("next_step", dest)
                })
            }
            data.put("options", arr)
        }
        when (edit.type) {
            "menu" -> data.put(
                "keywords",
                JSONArray(edit.keywords.split(",").map { it.trim() }.filter { it.isNotEmpty() })
            )
            "filtro" -> data.put("admin_number", edit.adminNumber)
            "input" -> data.put("save_var", edit.saveVar)
            "espera_catalogo" -> {
                data.put("exact_phrase", edit.exactPhrase.trim())
                data.put("error_message", edit.errorMessage.trim())
            }
            "cita" -> {
                data.put("msg_date", edit.msgDate)
                data.put("msg_time", edit.msgTime)
                data.put("cita_confirm_text", edit.citaConfirmText.trim())
                data.put("cita_confirm_label", edit.citaConfirmLabel.trim())
                data.put("cita_change_label", edit.citaChangeLabel.trim())
                data.put("cita_day_button", edit.citaDayButton.trim())
                data.put("cita_hour_button", edit.citaHourButton.trim())
                data.put("interval", edit.interval.ifBlank { "30" })
            }
            "cancelar_cita" -> { /* la accion ya es el tipo; no se toca */ }
            else -> {
                if (edit.cancelCita) data.put("action", "cancelar_cita")
                else if (Models.optStrOrEmpty(data, "action") == "cancelar_cita") data.remove("action")
            }
        }
        return JSONObject().apply {
            put("stepId", normalizeStepId(edit.newId).ifEmpty { step.id })
            put("stepData", data)
        }.toString()
    }

    /**
     * Firma anterior (mensaje, siguiente, opciones): delega en la
     * completa conservando el resto de campos del paso, para que
     * ningun llamador viejo pierda datos.
     */
    fun buildFlowStepSaveBody(step: FlowStep, message: String, nextStep: String, options: List<FlowOption>): String =
        buildFlowStepSaveBody(
            step,
            FlowStepEdit(
                newId = step.id, type = step.type, message = message,
                media = step.media, nextStep = nextStep, options = options,
                keywords = step.keywords.joinToString(", "),
                saveVar = step.saveVar, adminNumber = step.adminNumber,
                exactPhrase = step.exactPhrase, errorMessage = step.errorMessage,
                cancelCita = step.action == "cancelar_cita",
                msgDate = step.msgDate, msgTime = step.msgTime,
                citaConfirmText = step.citaConfirmText,
                citaConfirmLabel = step.citaConfirmLabel,
                citaChangeLabel = step.citaChangeLabel,
                citaDayButton = step.citaDayButton,
                citaHourButton = step.citaHourButton,
                interval = step.interval.ifBlank { "30" }
            )
        )

    /** Paso nuevo de tipo message: lo mínimo que acepta el servidor. */
    fun buildNewFlowStepBody(stepId: String, type: String, message: String): String {
        return JSONObject().apply {
            put("stepId", stepId)
            put("stepData", JSONObject().apply {
                put("type", type)
                put("message", message)
            })
        }.toString()
    }

    // ------------------------------------------------------------- preguntas
    fun parseKeywords(body: String): List<KeywordRule> {
        val arr = try {
            JSONArray(body)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<KeywordRule>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += KeywordRule(
                id = Models.optStrOrEmpty(o, "id"),
                keywords = Models.optStrOrEmpty(o, "keywords"),
                answer = Models.optStrOrEmpty(o, "answer")
            )
        }
        return out.sortedBy { it.keywords.lowercase() }
    }

    /** POST /api/keywords: con id actualiza, sin id el servidor crea. */
    fun buildKeywordSaveBody(id: String?, keywords: String, answer: String): String {
        return JSONObject().apply {
            if (!id.isNullOrBlank()) put("id", id)
            put("keywords", keywords)
            put("answer", answer)
            put("media", JSONArray())
        }.toString()
    }

    // --------------------------------------------------------------- agenda
    fun parseAgenda(body: String): List<Appointment> {
        val obj = try {
            JSONObject(body)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<Appointment>()
        val dates = obj.keys()
        while (dates.hasNext()) {
            val date = dates.next()
            val arr = obj.optJSONArray(date) ?: continue
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                out += Appointment(
                    date = date,
                    time = Models.optStrOrEmpty(c, "time"),
                    phone = Models.optStrOrEmpty(c, "phone"),
                    name = Models.optStrOrEmpty(c, "name"),
                    note = Models.optStrOrEmpty(c, "note"),
                    reminded = c.optBoolean("recordatorio_enviado", false)
                )
            }
        }
        // Próximas primero: por fecha y hora (el servidor ya las da
        // ordenadas por fecha, pero aquí no se confía en el orden).
        return out.sortedWith(compareBy({ it.date }, { it.time }))
    }

    /** Solo las citas de hoy en adelante (las pasadas ya no se tocan). */
    fun upcomingAppointments(all: List<Appointment>, todayIso: String): List<Appointment> =
        all.filter { it.date >= todayIso }

    /** v2.6.0 (Hugo): identidad de la tarjeta de agenda abierta,
     *  como el paso abierto en Flujo. Fecha+hora+telefono: dos
     *  citas a la misma hora de clientes distintos no se confunden. */
    fun appointmentKey(appt: Appointment): String =
        appt.date + "|" + appt.time + "|" + appt.phone

    /** Estado que se ve dentro de la tarjeta abierta. */
    fun appointmentStatusText(reminded: Boolean): String =
        if (reminded) "✓ Recordatorio enviado" else "Recordatorio pendiente"

    fun isValidDate(value: String): Boolean {
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(value.trim())) return false
        val (y, m, d) = value.trim().split("-").map { it.toInt() }
        if (m !in 1..12 || d !in 1..31) return false
        return try {
            val cal = java.util.Calendar.getInstance()
            cal.isLenient = false
            cal.set(y, m - 1, d)
            cal.time
            true
        } catch (e: Exception) {
            false
        }
    }

    fun isValidTime(value: String): Boolean {
        if (!Regex("""\d{2}:\d{2}""").matches(value.trim())) return false
        val (h, m) = value.trim().split(":").map { it.toInt() }
        return h in 0..23 && m in 0..59
    }

    fun buildBookBody(date: String, time: String, phone: String, name: String, note: String): String {
        return JSONObject().apply {
            put("date", date)
            put("time", time)
            put("phone", phone)
            put("name", name)
            if (note.isNotBlank()) put("note", note)
        }.toString()
    }

    fun buildDeleteBody(date: String, time: String): String {
        return JSONObject().apply {
            put("date", date)
            put("time", time)
        }.toString()
    }

    // --------------------------------------------------------- configuración
    private fun customVarValue(settings: JSONObject, key: String): String {
        val vars = settings.optJSONObject("customVars") ?: return ""
        val entry = vars.optJSONObject(key) ?: return ""
        return Models.optStrOrEmpty(entry, "value")
    }

    /** Tema de la app (v2.5.1, panel-sistema): sistema/claro/oscuro. */
    const val THEME_SISTEMA = "sistema"
    const val THEME_CLARO = "claro"
    const val THEME_OSCURO = "oscuro"

    fun resolveDarkTheme(mode: String, systemDark: Boolean): Boolean = when (mode) {
        THEME_OSCURO -> true
        THEME_CLARO -> false
        else -> systemDark
    }

    /** Días en el orden de escritorio: lunes..domingo (1..6,0). */
    val SCHEDULE_DAYS: List<Pair<Int, String>> = listOf(
        1 to "Lunes", 2 to "Martes", 3 to "Miércoles", 4 to "Jueves",
        5 to "Viernes", 6 to "Sábado", 0 to "Domingo"
    )

    /** Zonas del selector de escritorio (panel-sistema), valor->etiqueta. */
    val TIMEZONES: List<Pair<String, String>> = listOf(
        "America/Matamoros" to "Frontera Noreste (Reynosa / Matamoros)",
        "America/Mexico_City" to "Centro de México (Monterrey / CDMX)",
        "America/Mazatlan" to "Pacífico (Mazatlán / Chihuahua)",
        "America/Tijuana" to "Noroeste (Tijuana / Ensenada)",
        "America/Bogota" to "Colombia / Perú / Ecuador",
        "America/Argentina/Buenos_Aires" to "Argentina",
        "UTC" to "Universal (UTC)"
    )

    /** Variables de sistema (settings.js SYSTEM_VARIABLES): no editables. */
    val SYSTEM_VAR_KEYS: Set<String> = setOf(
        "saludo", "nombre_primer", "nombre", "telefono", "correo",
        "fecha_nacimiento", "curp", "rfc", "codigo_postal", "producto_interes"
    )

    /** Variables de negocio (settings.js BUSINESS_VARIABLES). */
    val BUSINESS_VAR_KEYS: Set<String> = setOf("negocio", "asesor", "ubicacion", "horario")

    private fun parseErrorRule(obj: JSONObject?): ErrorRule = ErrorRule(
        tries = obj?.optInt("tries", 3) ?: 3,
        fallback = Models.optStrOrEmpty(obj ?: JSONObject(), "fallback"),
        err1 = Models.optStrOrEmpty(obj ?: JSONObject(), "err1"),
        err2 = Models.optStrOrEmpty(obj ?: JSONObject(), "err2"),
        err3 = Models.optStrOrEmpty(obj ?: JSONObject(), "err3")
    )

    fun parseSettings(body: String): AppSettings? {
        val obj = try {
            JSONObject(body)
        } catch (e: Exception) {
            return null
        }
        val schedule = obj.optJSONObject("schedule")
        val scheduler = obj.optJSONObject("scheduler")
        val daysObj = schedule?.optJSONObject("days")
        val days = SCHEDULE_DAYS.map { (d, _) ->
            val day = daysObj?.optJSONObject(d.toString())
            ScheduleDay(
                day = d,
                active = day?.optBoolean("active", false) ?: false,
                start = Models.optStrOrEmpty(day ?: JSONObject(), "start").ifEmpty { "09:00" },
                end = Models.optStrOrEmpty(day ?: JSONObject(), "end").ifEmpty { "18:00" },
                offlineMessage = Models.optStrOrEmpty(day ?: JSONObject(), "offline_message")
            )
        }
        val varsObj = obj.optJSONObject("customVars")
        val vars = mutableListOf<CustomVar>()
        if (varsObj != null) {
            val keys = varsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = varsObj.optJSONObject(key) ?: continue
                vars += CustomVar(
                    key = key,
                    value = Models.optStrOrEmpty(entry, "value"),
                    desc = Models.optStrOrEmpty(entry, "desc"),
                    system = entry.optBoolean("system", false) || key in SYSTEM_VAR_KEYS
                )
            }
        }
        val ge = obj.optJSONObject("globalErrors")
        val globalErrors = if (ge == null) null else GlobalErrors(
            active = ge.optBoolean("active", true),
            menu = parseErrorRule(ge.optJSONObject("menu")),
            name = parseErrorRule(ge.optJSONObject("name")),
            date = parseErrorRule(ge.optJSONObject("date")),
            mediaAudio = Models.optStrOrEmpty(ge.optJSONObject("media") ?: JSONObject(), "audio"),
            mediaImage = Models.optStrOrEmpty(ge.optJSONObject("media") ?: JSONObject(), "image")
        )
        return AppSettings(
            timezone = Models.optStrOrEmpty(obj, "timezone").ifEmpty { "America/Matamoros" },
            scheduleActive = schedule?.optBoolean("active", false) ?: false,
            businessName = customVarValue(obj, "negocio"),
            advisorName = customVarValue(obj, "asesor"),
            address = customVarValue(obj, "ubicacion"),
            schedulerActive = scheduler?.optBoolean("active", false) ?: false,
            schedulerTime = Models.optStrOrEmpty(scheduler ?: JSONObject(), "time"),
            schedulerTargetStep = Models.optStrOrEmpty(scheduler ?: JSONObject(), "target_step"),
            mobilePublicUrl = Models.optStrOrEmpty(obj, "mobilePublicUrl"),
            mobileTunnelAuto = obj.optBoolean("mobileTunnelAuto", true),
            scheduleDays = days,
            customVars = vars.sortedBy { it.key },
            globalErrors = globalErrors,
            schedulerReactivateBot = scheduler?.optBoolean("reactivar_bot", false) ?: false,
            mobileTunnelPath = Models.optStrOrEmpty(obj, "mobileTunnelPath"),
            mobilePublicUrlSource = Models.optStrOrEmpty(obj, "mobilePublicUrlSource")
        )
    }

    /**
     * Parche de POST /api/settings: solo lo que la app edita. El
     * servidor hace deep merge, así que customVars.{negocio,asesor,
     * ubicacion}.{value} se fusiona con su {desc, system} guardado
     * sin borrarlo, y schedule.{active} no toca schedule.days.
     */
    fun buildSettingsPatchBody(
        timezone: String,
        scheduleActive: Boolean,
        businessName: String,
        advisorName: String,
        address: String
    ): String {
        return JSONObject().apply {
            put("timezone", timezone)
            put("schedule", JSONObject().apply { put("active", scheduleActive) })
            put("customVars", JSONObject().apply {
                put("negocio", JSONObject().apply { put("value", businessName) })
                put("asesor", JSONObject().apply { put("value", advisorName) })
                put("ubicacion", JSONObject().apply { put("value", address) })
            })
        }.toString()
    }

    /** Resumen {{horario}} como saveSettings de escritorio. */
    fun scheduleSummary(days: List<ScheduleDay>): String {
        val names = SCHEDULE_DAYS.toMap()
        val parts = days.filter { it.active }.map {
            "${names[it.day]}: ${it.start.ifEmpty { "09:00" }} a ${it.end.ifEmpty { "18:00" }}"
        }
        return if (parts.isEmpty()) "Horario no especificado" else parts.joinToString(", ")
    }

    /**
     * Horarios por día (panel-horarios): schedule.days completo +
     * customVars.horario recalculado, como escritorio. El deep
     * merge del servidor fusiona cada día sin borrar los demás.
     */
    fun buildSchedulePatchBody(days: List<ScheduleDay>): String {
        val daysJson = JSONObject()
        for (d in days) {
            daysJson.put(d.day.toString(), JSONObject().apply {
                put("active", d.active)
                put("start", d.start)
                put("end", d.end)
                put("offline_message", d.offlineMessage)
            })
        }
        return JSONObject().apply {
            put("schedule", JSONObject().apply {
                put("active", days.any { it.active })
                // v2.6.2: NO se manda schedule.offline_message. El
                // general vive en Mensajes del sistema -> Fuera de
                // horario; mandarlo vacío aquí lo borraba al guardar
                // Horarios sin haberlo tocado. El deep merge lo
                // conserva tal cual.
                put("days", daysJson)
            })
            put("customVars", JSONObject().apply {
                put("horario", JSONObject().apply { put("value", scheduleSummary(days)) })
            })
        }.toString()
    }

    /**
     * Variables dinámicas editables (panel-variables): solo las que
     * no son de sistema ni de negocio. OJO: el deep merge del bot
     * NO puede borrar una clave (fusiona objetos), así que borrar
     * una variable desde la app no es posible sin cambio en el bot;
     * aquí solo se crea/edita. La clave se normaliza como en
     * escritorio (minúsculas, sin espacios).
     */
    fun normalizeVarKey(key: String): String =
        key.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_')

    fun buildCustomVarsPatchBody(vars: List<CustomVar>): String {
        val varsJson = JSONObject()
        for (v in vars) {
            val key = normalizeVarKey(v.key)
            if (key.isEmpty() || key in SYSTEM_VAR_KEYS || key in BUSINESS_VAR_KEYS) continue
            varsJson.put(key, JSONObject().apply {
                put("value", v.value)
                put("desc", v.desc)
                put("system", false)
            })
        }
        return JSONObject().apply { put("customVars", varsJson) }.toString()
    }

    private fun errorRuleJson(rule: ErrorRule): JSONObject = JSONObject().apply {
        put("tries", rule.tries.coerceIn(1, 3))
        put("fallback", rule.fallback.trim().uppercase())
        put("err1", rule.err1.trim())
        put("err2", rule.err2.trim())
        put("err3", rule.err3.trim())
    }

    /** Manejo de errores (panel-errores, saveGlobalErrors). */
    fun buildGlobalErrorsPatchBody(ge: GlobalErrors): String {
        return JSONObject().apply {
            put("globalErrors", JSONObject().apply {
                put("active", ge.active)
                put("menu", errorRuleJson(ge.menu))
                put("name", errorRuleJson(ge.name))
                put("date", errorRuleJson(ge.date))
                put("media", JSONObject().apply {
                    put("audio", ge.mediaAudio.trim())
                    put("image", ge.mediaImage.trim())
                })
            })
        }.toString()
    }

    /**
     * Recordatorio de citas (agenda.js saveSchedulerConfig): el
     * deep merge conserva scheduler.last_run, así que no se
     * duplican recordatorios al guardar desde la app.
     */
    fun buildSchedulerPatchBody(active: Boolean, time: String, targetStep: String, reactivateBot: Boolean): String {
        return JSONObject().apply {
            put("scheduler", JSONObject().apply {
                put("active", active)
                put("time", time)
                put("target_step", targetStep.trim().uppercase())
                put("reactivar_bot", reactivateBot)
            })
        }.toString()
    }

    /** GET /api/backup/list -> {success, backups:[{name,size,kind}]}. */
    fun parseBackupList(body: String): List<BackupFile> {
        val obj = try { JSONObject(body) } catch (e: Exception) { return emptyList() }
        if (!obj.optBoolean("success", false)) return emptyList()
        val arr = obj.optJSONArray("backups") ?: return emptyList()
        val out = mutableListOf<BackupFile>()
        for (i in 0 until arr.length()) {
            val b = arr.optJSONObject(i) ?: continue
            val name = Models.optStrOrEmpty(b, "name")
            if (name.isBlank()) continue
            out += BackupFile(name, b.optLong("size", 0), Models.optStrOrEmpty(b, "kind"))
        }
        return out
    }

    /** URL pública sin repetir: una sola fila, sin partir feo. */
    fun tunnelDisplayState(state: String): String = when (state) {
        "running" -> "Activo"
        "starting", "verifying", "publishing" -> "Publicando…"
        "failed" -> "Falló"
        "idle", "" -> "Apagado"
        else -> state
    }

    fun parseMobileStatus(body: String): MobileStatus? {
        val obj = try {
            JSONObject(body)
        } catch (e: Exception) {
            return null
        }
        val tunnel = obj.optJSONObject("tunnel")
        val device = obj.optJSONObject("device")
        return MobileStatus(
            linked = obj.optInt("linked", 0) == 1,
            deviceId = Models.optStrOrEmpty(device ?: JSONObject(), "deviceId"),
            qrActive = obj.optBoolean("qrActive", false),
            qrSecondsLeft = obj.optInt("qrSecondsLeft", 0),
            publicUrl = Models.optStrOrEmpty(obj, "publicUrl"),
            tunnelState = Models.optStrOrEmpty(tunnel ?: JSONObject(), "state"),
            tunnelUrl = Models.optStrOrEmpty(tunnel ?: JSONObject(), "url"),
            tunnelError = Models.optStrOrEmpty(tunnel ?: JSONObject(), "error"),
            publicUrlSource = Models.optStrOrEmpty(obj, "publicUrlSource"),
            tunnelAuto = tunnel?.optBoolean("auto", true) ?: true,
            tunnelPath = Models.optStrOrEmpty(tunnel ?: JSONObject(), "path")
        )
    }

    // -------------------------------------- mensajes del sistema (v2.6.2)
    // Paridad escritorio v29-v32: GET /api/system-messages trae
    // {groups, defaults, values, globalErrors}; guardar es
    // POST /api/settings {systemMessages:{clave:texto}} por campo,
    // vacío = texto por defecto (el servidor solo acepta claves
    // conocidas, routes.js). Errores globales se guarda entero con
    // buildGlobalErrorsPatchBody, conservando err1 aunque la
    // tarjeta ya no lo edite (el 1er error es el campo principal
    // de Validación; err1 guardado antes se respeta en el motor).

    fun parseSystemMessages(body: String): SystemMessagesData? {
        val obj = try { JSONObject(body) } catch (e: Exception) { return null }
        val groupsArr = obj.optJSONArray("groups") ?: return null
        val groups = mutableListOf<SystemMessageGroup>()
        for (i in 0 until groupsArr.length()) {
            val g = groupsArr.optJSONObject(i) ?: continue
            val fields = mutableListOf<SystemMessageField>()
            val fieldsArr = g.optJSONArray("fields")
            if (fieldsArr != null) {
                for (j in 0 until fieldsArr.length()) {
                    val f = fieldsArr.optJSONObject(j) ?: continue
                    val vars = mutableListOf<String>()
                    val varsArr = f.optJSONArray("vars")
                    if (varsArr != null) {
                        for (k in 0 until varsArr.length()) {
                            val v = try { varsArr.optString(k, "") } catch (e: Exception) { "" }
                            if (v.isNotBlank() && !v.equals("null", ignoreCase = true)) vars += v
                        }
                    }
                    fields += SystemMessageField(
                        key = Models.optStrOrEmpty(f, "key"),
                        label = Models.optStrOrEmpty(f, "label"),
                        hint = Models.optStrOrEmpty(f, "hint"),
                        vars = vars
                    )
                }
            }
            groups += SystemMessageGroup(
                id = Models.optStrOrEmpty(g, "id"),
                title = Models.optStrOrEmpty(g, "title"),
                fields = fields
            )
        }
        fun stringMap(name: String): Map<String, String> {
            val mapObj = obj.optJSONObject(name) ?: return emptyMap()
            val out = mutableMapOf<String, String>()
            val keys = mapObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = Models.optStrOrEmpty(mapObj, k)
            }
            return out
        }
        val ge = obj.optJSONObject("globalErrors")
        val globalErrors = if (ge == null) null else GlobalErrors(
            active = ge.optBoolean("active", true),
            menu = parseErrorRule(ge.optJSONObject("menu")),
            name = parseErrorRule(ge.optJSONObject("name")),
            date = parseErrorRule(ge.optJSONObject("date")),
            mediaAudio = Models.optStrOrEmpty(ge.optJSONObject("media") ?: JSONObject(), "audio"),
            mediaImage = Models.optStrOrEmpty(ge.optJSONObject("media") ?: JSONObject(), "image")
        )
        return SystemMessagesData(groups, stringMap("defaults"), stringMap("values"), globalErrors)
    }

    /** Un campo, como saveSystemMessage de escritorio. */
    fun buildSystemMessagePatchBody(key: String, value: String): String =
        JSONObject().apply {
            put("systemMessages", JSONObject().apply { put(key, value.trim()) })
        }.toString()

    // --------------------------------- mensajes agrupados (v2.6.3, v33)
    // Como settings.js de escritorio: filas con conteo total y
    // editados, editados primero dentro del grupo (orden estable:
    // el resto conserva el orden del catálogo), marca «Editado» y
    // buscador entre todos los grupos sin acentos. Editado = valor
    // guardado no vacío (vacío = texto de siempre).

    fun systemMessageEdited(values: Map<String, String>, key: String): Boolean =
        !values[key].isNullOrBlank()

    fun systemMessageEditedCount(
        group: SystemMessageGroup,
        values: Map<String, String>
    ): Int = group.fields.count { systemMessageEdited(values, it.key) }

    /** «14 mensajes · 1 editados» o «14 mensajes · sin cambios». */
    fun systemMessageGroupSubtitle(
        group: SystemMessageGroup,
        values: Map<String, String>
    ): String {
        val edited = systemMessageEditedCount(group, values)
        return "${group.fields.size} mensajes · " +
            if (edited > 0) "$edited editados" else "sin cambios"
    }

    /** Editados primero, sin reordenar dentro de cada mitad. */
    fun systemMessageFieldsEditedFirst(
        group: SystemMessageGroup,
        values: Map<String, String>
    ): List<SystemMessageField> {
        val (edited, rest) = group.fields.partition {
            systemMessageEdited(values, it.key)
        }
        return edited + rest
    }

    /**
     * Buscador entre todos los grupos (settings.js): etiqueta,
     * grupo, valor guardado y texto por defecto, sin acentos ni
     * mayúsculas. Consulta vacía = sin resultados (se ven las
     * filas de grupos, como escritorio).
     */
    fun searchSystemMessages(
        data: SystemMessagesData,
        query: String
    ): List<SystemMessageSearchHit> {
        val q = Models.foldSearch(query)
        if (q.isEmpty()) return emptyList()
        val hits = mutableListOf<SystemMessageSearchHit>()
        for (group in data.groups) {
            for (field in group.fields) {
                val hay = Models.foldSearch(
                    listOf(
                        field.label, group.title,
                        data.values[field.key] ?: "",
                        data.defaults[field.key] ?: ""
                    ).joinToString(" ")
                )
                if (hay.contains(q)) {
                    hits += SystemMessageSearchHit(
                        group, field,
                        systemMessageEdited(data.values, field.key)
                    )
                }
            }
        }
        return hits
    }

    // --------------------------- retroceso protagonista (v2.6.3, v33)
    /** Dentro de una sección: la píldora se oculta y manda Atrás. */
    fun configSubsectionOpen(state: ConfigNavState): Boolean =
        state.page != null

    /**
     * Atrás baja un nivel cada vez: Errores globales -> Validación
     * -> Mensajes del sistema -> menú de Configuración. Null =
     * ya en el menú: manda el regreso de sección (a Chats), sin
     * romper el regreso por niveles de v2.6.2.
     */
    fun configBack(state: ConfigNavState): ConfigNavState? = when {
        state.mensajesGroup == "errores" ->
            ConfigNavState(page = "mensajes", mensajesGroup = "validacion")
        state.mensajesGroup != null ->
            ConfigNavState(page = "mensajes")
        state.page != null -> ConfigNavState()
        else -> null
    }

    /** Referencia compacta «Del sistema» (settings.js SYSTEM_VARIABLES). */
    val SYSTEM_VAR_REFERENCE: List<Pair<String, String>> = listOf(
        "saludo" to "Saludo dinámico según la hora (Ej: Buenos días / Buenas tardes).",
        "nombre_primer" to "El primer nombre del cliente (ideal para un trato más cercano).",
        "nombre" to "El nombre completo y validado del cliente.",
        "telefono" to "Número de teléfono validado a 10 dígitos.",
        "correo" to "Correo electrónico validado del cliente.",
        "fecha_nacimiento" to "Fecha de nacimiento en formato limpio (DD/MM/AAAA).",
        "curp" to "Clave Única de Registro de Población (CURP) validada.",
        "rfc" to "Registro Federal de Contribuyentes (RFC) validado.",
        "codigo_postal" to "Código Postal validado a 5 dígitos.",
        "producto_interes" to "El producto, servicio u opción del catálogo que el cliente eligió."
    )

    // ------------------------------------------- Cloudflare (v2.6.2, v31/v32)
    /**
     * URL activa de verdad, la única que se puede copiar
     * (mobile.js setMobileActiveUrl): pegada a mano sigue activa;
     * en automático solo con el túnel ya publicado (running),
     * nunca publicándose ni con una URL vieja del campo.
     */
    fun activePublicUrl(mobile: MobileStatus?): String {
        if (mobile == null) return ""
        return when {
            mobile.publicUrlSource == "manual" -> mobile.publicUrl.trim().trimEnd('/')
            mobile.tunnelState == "running" && mobile.tunnelUrl.isNotBlank() ->
                mobile.tunnelUrl.trim().trimEnd('/')
            else -> ""
        }
    }

    /** Copiar solo si el campo trae la URL activa, sin editar. */
    fun canCopyPublicUrl(fieldUrl: String, mobile: MobileStatus?): Boolean {
        val active = activePublicUrl(mobile)
        return active.isNotEmpty() && fieldUrl.trim().trimEnd('/') == active
    }

    data class CloudflareSavePlan(
        val saveTunnel: Boolean,
        val saveUrlAsManual: Boolean
    ) {
        val hasChanges: Boolean get() = saveTunnel || saveUrlAsManual
    }

    /**
     * Guardar inteligente único (mobile.js saveMobileCloudflare):
     * la URL solo se guarda como manual si Hugo la editó (distinta
     * de la conocida del servidor); si el campo trae la del túnel
     * automático, no se toca y el automático sigue mandando. El
     * túnel solo se guarda si cambió el interruptor o la ruta.
     */
    fun cloudflareSavePlan(
        fieldUrl: String,
        knownUrl: String,
        auto: Boolean,
        knownAuto: Boolean,
        path: String,
        knownPath: String
    ): CloudflareSavePlan {
        val url = fieldUrl.trim().trimEnd('/')
        val urlEdited = url.isNotEmpty() && url != knownUrl.trim().trimEnd('/')
        val tunnelChanged = auto != knownAuto || path.trim() != knownPath.trim()
        return CloudflareSavePlan(saveTunnel = tunnelChanged, saveUrlAsManual = urlEdited)
    }

    /** Estado honesto del túnel (mobile.js TUNNEL_STATE_TEXT). */
    fun tunnelStatusText(state: String, error: String = ""): String {
        val base = when (state) {
            "idle" -> "Túnel en espera…"
            "starting" -> "Levantando el túnel…"
            "verifying" -> "Comprobando la URL del túnel…"
            "publishing" -> "Túnel registrado, esperando que Cloudflare publique el nombre. Puede tardar minutos."
            "running" -> "Túnel activo."
            "error" -> "Túnel con error."
            "stopped" -> "Túnel parado."
            "disabled" -> "Túnel automático apagado."
            "failed" -> "Túnel caído (se llegó al máximo de reintentos)."
            "" -> "Sin comprobar"
            else -> "Túnel: $state"
        }
        val withError = if (error.isNotBlank()) "$base $error" else base
        return if (state == "failed" || state == "error") {
            "$withError Pulsa «Reiniciar túnel»."
        } else withError
    }

    /**
     * Interruptor Modo Oscuro directo en el menú (v32): se pinta
     * según el tema real de la app (sistema se resuelve contra el
     * teléfono); al tocarlo queda claro/oscuro fijo, como
     * escritorio. Sin tocarlo, el modo guardado no cambia.
     */
    fun darkModeSwitchChecked(themeMode: String, systemDark: Boolean): Boolean =
        resolveDarkTheme(themeMode, systemDark)

    fun themeModeForDarkSwitch(checked: Boolean): String =
        if (checked) THEME_OSCURO else THEME_CLARO
}
