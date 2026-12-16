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
 *  - Subir imágenes a un paso o a una respuesta (POST /api/upload
 *    existe, pero en el teléfono no se suben archivos en este lote).
 *  - Reagendar directo, cambiar el intervalo de cita desde la app ni
 *    editar el horario por día (schedule.days): el panel web lo hace;
 *    la app solo enciende/apaga el horario (schedule.active).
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
     * la app no edita (media, exact_phrase, msg_date...). */
    val rawJson: String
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
    val mobileTunnelAuto: Boolean
)

data class MobileStatus(
    val linked: Boolean,
    val deviceId: String,
    val qrActive: Boolean,
    val qrSecondsLeft: Int,
    val publicUrl: String,
    val tunnelState: String,
    val tunnelUrl: String,
    val tunnelError: String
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
    const val FAB_BOTTOM_PADDING_DP = 96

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
     * tiene opciones, una chip por opción (etiqueta -> destino); si
     * no tiene opciones pero sí next_step, una sola chip "Siguiente:
     * X". Sin opciones ni next_step no hay chips (fin del flujo).
     * Se devuelve como FlowOption con el destino en nextStep; la
     * etiqueta de "Siguiente" la pone la vista.
     */
    fun flowChildren(step: FlowStep): List<FlowOption> {
        if (step.options.isNotEmpty()) return step.options
        if (step.nextStep.isNotBlank()) {
            return listOf(FlowOption("Siguiente: ${step.nextStep}", step.nextStep))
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
        return FlowStep(
            id = id,
            type = Models.optStrOrEmpty(step, "type").ifEmpty { "message" },
            message = Models.optStrOrEmpty(step, "message"),
            nextStep = Models.optStrOrEmpty(step, "next_step"),
            options = options,
            keywords = keywords,
            saveVar = Models.optStrOrEmpty(step, "save_var"),
            rawJson = step.toString()
        )
    }

    /**
     * Cuerpo de POST /api/flow/step: parte del JSON original del paso
     * (conserva media, exact_phrase, msg_date...) y pisa solo lo que
     * la app edita: message, next_step y options. Las opciones con
     * etiqueta vacía se descartan; el servidor normaliza los ids a
     * MAYUSCULAS_CON_GUIONES (database.js normalizeStepId).
     */
    fun buildFlowStepSaveBody(step: FlowStep, message: String, nextStep: String, options: List<FlowOption>): String {
        val data = try {
            JSONObject(step.rawJson)
        } catch (e: Exception) {
            JSONObject()
        }
        data.put("type", step.type)
        data.put("message", message)
        data.put("next_step", nextStep)
        val arr = JSONArray()
        for (o in options) {
            if (o.label.isBlank()) continue
            arr.put(JSONObject().apply {
                put("label", o.label)
                put("next_step", o.nextStep)
            })
        }
        data.put("options", arr)
        return JSONObject().apply {
            put("stepId", step.id)
            put("stepData", data)
        }.toString()
    }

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

    fun parseSettings(body: String): AppSettings? {
        val obj = try {
            JSONObject(body)
        } catch (e: Exception) {
            return null
        }
        val schedule = obj.optJSONObject("schedule")
        val scheduler = obj.optJSONObject("scheduler")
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
            mobileTunnelAuto = obj.optBoolean("mobileTunnelAuto", true)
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
            tunnelError = Models.optStrOrEmpty(tunnel ?: JSONObject(), "error")
        )
    }
}
