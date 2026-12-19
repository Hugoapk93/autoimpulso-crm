package com.hugo.whatsappcrm

import org.json.JSONObject

/**
 * Cliente REST del bot NUEVO ESM (contrato verificado en vivo 2026-12-02,
 * tests/api-live.test.mjs 20/20). Todo va con el deviceToken del vínculo
 * como `x-api-token` (src/auth/auth.js: el deviceToken vale como
 * credencial en x-api-token, Authorization: Bearer o x-device-token; el
 * API_TOKEN NUNCA va al teléfono).
 *
 *  - GET  /api/users                    lista ligera (sin mensajes)
 *  - GET  /api/users/:phone/messages   historial de un chat (máx. 30:
 *       src/db/database.js:447-449 LIMIT 30; ver NOTAS.md, hueco conocido)
 *  - POST /api/send-message {phone, text} -> {success:true}; 503 si el
 *       bot está offline (routes.js:554)
 *  - GET  /api/status {status, isConnected, qr, sessionExists}
 *
 * HUECO (verificado: grep "unread" en routes.js = 0 resultados): NO hay
 * endpoint para marcar leído. El panel solo pone unreadCount=0 en su
 * memoria al abrir el chat (public/js/main.js:212). La app hace lo mismo
 * en local (ChatStore): el contador se muestra tal cual lo da el servidor
 * y se limpia en la vista al abrir el chat, sin tocar el servidor.
 */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    /** Error HTTP del servidor (status + mensaje legible si lo trae). */
    data class HttpError(val status: Int, val message: String) : ApiResult<Nothing>()
    /**
     * Sin red / sin respuesta: NO desvincula, solo avisa. `kind`
     * clasifica el fallo (v2.2.0): UNRESOLVABLE_HOST / UNREACHABLE_HOST
     * mandan al escáner QR sin borrar el vínculo; TRANSIENT no.
     */
    data class NetworkError(
        val message: String,
        val kind: ConnectionFailureKind = ConnectionFailureKind.TRANSIENT
    ) : ApiResult<Nothing>()
}

data class BotStatus(val status: String, val isConnected: Boolean, val qr: String? = null)

class CrmApi(private val http: HttpTransport = HttpUrlConnectionTransport()) {

    private fun authHeaders(deviceToken: String): Map<String, String> =
        mapOf("x-api-token" to deviceToken)

    private fun readError(body: String, fallback: String): String {
        return try {
            Models.optStrOrEmpty(JSONObject(body), "error").ifEmpty { fallback }
        } catch (e: Exception) {
            fallback
        }
    }

    fun getUsers(serverUrl: String, deviceToken: String): ApiResult<List<ChatUser>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/users", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo cargar la lista (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Models.parseUsers(resp.body))
    }

    fun getMessages(serverUrl: String, deviceToken: String, phone: String): ApiResult<List<ChatMessage>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/users/" + phone.trim() + "/messages", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo cargar el historial (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Models.parseMessages(resp.body))
    }

    fun sendMessage(serverUrl: String, deviceToken: String, phone: String, text: String): ApiResult<Unit> {
        val body = JSONObject().apply {
            put("phone", phone)
            put("text", text)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/send-message", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status == 503) {
            return ApiResult.HttpError(503, "Bot offline: el mensaje no se envió. Inténtalo cuando el bot esté conectado.")
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo enviar (HTTP ${resp.status})"))
        }
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó el envío")
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    fun getStatus(serverUrl: String, deviceToken: String): ApiResult<BotStatus> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/status", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo leer el estado (HTTP ${resp.status})"))
        }
        return try {
            val json = JSONObject(resp.body)
            // `qr` es el QR de WhatsApp (Baileys) para conectar el bot;
            // la app lo dibuja nativo con WaQr cuando el bot está offline.
            ApiResult.Ok(
                BotStatus(
                    Models.optStrOrEmpty(json, "status"),
                    json.optBoolean("isConnected", false),
                    Models.optStr(json, "qr")
                )
            )
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    // ------------------------------------------------------- pausa del bot
    /**
     * Pausa / reanuda el bot para UN chat (v2.2.0, pedido 1).
     *
     * Endpoint real: POST /api/contacts/update, EL MISMO que usa el
     * interruptor del panel web (public/js/chat/chatWindow.js
     * toggleCurrentBot: {phone, name, enable, bot_enabled}). Hace
     * upsert (crea el usuario si no existe) y emite `user_update`, así
     * el cambio se refleja en vivo en el panel y en la app.
     *
     * NO se usa POST /api/contacts/toggle: ese solo toca la tabla de
     * contactos y devuelve {success:false, "Contacto no encontrado"}
     * si el teléfono no está en esa tabla, aunque el chat sí exista.
     */
    fun toggleBot(serverUrl: String, deviceToken: String, phone: String, name: String?, enabled: Boolean): ApiResult<Boolean> {
        val body = JSONObject().apply {
            put("phone", phone)
            if (!name.isNullOrBlank()) put("name", name)
            put("enable", enabled)
            put("bot_enabled", enabled)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/contacts/update", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo cambiar el bot (HTTP ${resp.status})"))
        }
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(true)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó el cambio")
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    // --------------------------------------- pantalla de contacto (v2.4.6)
    /**
     * Guarda nombre y/o variables del cliente, EXACTAMENTE como el
     * panel de escritorio (public/js/contacts.js confirmEditName):
     * POST /api/contacts/update {phone, name, enable, bot_enabled,
     * historyVars}. En el bot (src/api/routes.js:458) historyVars se
     * fusiona en user.history con Object.assign y name en
     * history.nombre; emite user_update. No hay otro endpoint de
     * variables: este es el de escritorio, verificado en el código.
     */
    fun updateContact(
        serverUrl: String, deviceToken: String, phone: String,
        name: String, botEnabled: Boolean, historyVars: Map<String, String>
    ): ApiResult<Unit> {
        val varsJson = JSONObject()
        historyVars.forEach { (k, v) -> varsJson.put(k, v) }
        val body = JSONObject().apply {
            put("phone", phone)
            put("name", name)
            put("enable", botEnabled)
            put("bot_enabled", botEnabled)
            put("historyVars", varsJson)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/contacts/update", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo guardar el contacto (HTTP ${resp.status})"))
        }
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó el guardado")
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    /**
     * Cambia el número del contacto, como escritorio: tras guardar,
     * POST /api/contacts/link-lid {lidPhone: viejo, realPhone: nuevo}
     * (routes.js:491) fusiona el historial en el número nuevo.
     */
    fun linkContactPhone(
        serverUrl: String, deviceToken: String, oldPhone: String, newPhone: String
    ): ApiResult<Unit> {
        val body = JSONObject().apply {
            put("lidPhone", oldPhone)
            put("realPhone", newPhone)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/contacts/link-lid", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            val msg = try {
                Models.optStrOrEmpty(JSONObject(resp.body), "message")
                    .ifEmpty { readError(resp.body, "No se pudo cambiar el número (HTTP ${resp.status})") }
            } catch (e: Exception) {
                "No se pudo cambiar el número (HTTP ${resp.status})"
            }
            return ApiResult.HttpError(resp.status, msg)
        }
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó el cambio de número")
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    // --------------------------------------------- secciones reales (v2.2.0)
    // Flujo / Preguntas / Agenda / Configuración contra la API real del
    // bot nuevo ESM (ver BotSections.kt para el contrato verificado).
    // Todos devuelven ApiResult con el mismo trato de errores que el
    // resto de la clase (401 -> checkLinkAsync en MainActivity).

    fun getFlow(serverUrl: String, deviceToken: String): ApiResult<List<FlowStep>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/flow", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo cargar el flujo (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(BotSections.parseFlow(resp.body))
    }

    /** stepDataJson: cuerpo de POST /api/flow/step (lo arma BotSections). */
    fun saveFlowStep(serverUrl: String, deviceToken: String, stepDataJson: String): ApiResult<Unit> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/flow/step", stepDataJson, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo guardar el paso (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }

    fun deleteFlowStep(serverUrl: String, deviceToken: String, stepId: String): ApiResult<Unit> {
        val resp = try {
            http.delete(serverUrl.trimEnd('/') + "/api/flow/step/" + stepId.trim(), authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo borrar el paso (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }

    fun getKeywords(serverUrl: String, deviceToken: String): ApiResult<List<KeywordRule>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/keywords", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudieron cargar las preguntas (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(BotSections.parseKeywords(resp.body))
    }

    /** bodyJson: lo arma BotSections.buildKeywordSaveBody. */
    fun saveKeyword(serverUrl: String, deviceToken: String, bodyJson: String): ApiResult<KeywordRule?> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/keywords", bodyJson, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo guardar la respuesta (HTTP ${resp.status})"))
        }
        return try {
            val rule = JSONObject(resp.body).optJSONObject("rule")
            ApiResult.Ok(rule?.let { KeywordRule(Models.optStrOrEmpty(it, "id"), Models.optStrOrEmpty(it, "keywords"), Models.optStrOrEmpty(it, "answer")) })
        } catch (e: Exception) {
            ApiResult.Ok(null)
        }
    }

    fun deleteKeyword(serverUrl: String, deviceToken: String, ruleId: String): ApiResult<Unit> {
        val resp = try {
            http.delete(serverUrl.trimEnd('/') + "/api/keywords/" + ruleId.trim(), authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo borrar la respuesta (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }

    fun getAgenda(serverUrl: String, deviceToken: String): ApiResult<List<Appointment>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/agenda", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo cargar la agenda (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(BotSections.parseAgenda(resp.body))
    }

    /** bodyJson: lo arma BotSections.buildBookBody. */
    fun bookAppointment(serverUrl: String, deviceToken: String, bodyJson: String): ApiResult<String> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/agenda/book", bodyJson, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        return try {
            val json = JSONObject(resp.body)
            if (json.optBoolean("success", false)) ApiResult.Ok(json.optString("message", "Cita agendada"))
            else ApiResult.HttpError(resp.status, Models.optStrOrEmpty(json, "message").ifEmpty { "No se pudo agendar (HTTP ${resp.status})" })
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    /** bodyJson: lo arma BotSections.buildDeleteBody. */
    fun deleteAppointment(serverUrl: String, deviceToken: String, bodyJson: String): ApiResult<Unit> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/agenda/delete", bodyJson, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "No se pudo borrar la cita")
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    fun getSettings(serverUrl: String, deviceToken: String): ApiResult<AppSettings> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/settings", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo cargar la configuración (HTTP ${resp.status})"))
        }
        val parsed = BotSections.parseSettings(resp.body)
            ?: return ApiResult.HttpError(resp.status, "Respuesta inválida del servidor")
        return ApiResult.Ok(parsed)
    }

    /**
     * GET /api/system-messages (v2.6.2, paridad v29-v32): grupos,
     * textos por defecto, valores personalizados y errores
     * globales, los mismos que pinta escritorio.
     */
    fun getSystemMessages(serverUrl: String, deviceToken: String): ApiResult<SystemMessagesData> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/system-messages", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudieron cargar los mensajes del sistema (HTTP ${resp.status})"))
        }
        val parsed = BotSections.parseSystemMessages(resp.body)
            ?: return ApiResult.HttpError(resp.status, "Respuesta inválida del servidor")
        return ApiResult.Ok(parsed)
    }

    /** patchJson: lo arma BotSections.buildSettingsPatchBody. */
    fun saveSettings(serverUrl: String, deviceToken: String, patchJson: String): ApiResult<Unit> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/settings", patchJson, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo guardar la configuración (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }

    // -------------------------------------------- multimedia y CRM (v2.3.0)
    // Clip del chat, audio, contacto, encuesta y mover al cliente, contra
    // la API real del bot nuevo ESM (ver ChatMedia.kt para el contrato
    // verificado). Mismo trato de errores que el resto de la clase.

    /**
     * Sube UN archivo a POST /api/upload (multipart, campo `images`)
     * y devuelve la URL que da el servidor ('/uploads/...'). La
     * validación de tamaño/tipo la hace ChatMedia ANTES de llamar
     * aquí (igual que el panel valida antes de subir).
     */
    fun uploadMedia(serverUrl: String, deviceToken: String, fileName: String, mimeType: String, bytes: ByteArray): ApiResult<String> {
        val resp = try {
            http.postMultipart(serverUrl.trimEnd('/') + "/api/upload", "images", fileName, mimeType, bytes, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo subir el archivo (HTTP ${resp.status})"))
        }
        val url = ChatMedia.parseUploadResponse(resp.body)
            ?: return ApiResult.HttpError(resp.status, "El servidor no devolvió la URL del archivo")
        return ApiResult.Ok(url)
    }

    /**
     * Envía un mensaje con multimedia (o contacto / encuesta) con
     * POST /api/send-message. bodyJson lo arma
     * ChatMedia.buildSendMediaBody. 503 si el bot está offline, como
     * en sendMessage.
     */
    fun sendMediaMessage(serverUrl: String, deviceToken: String, bodyJson: String): ApiResult<Unit> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/send-message", bodyJson, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status == 503) {
            return ApiResult.HttpError(503, "Bot offline: el mensaje no se envió. Inténtalo cuando el bot esté conectado.")
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo enviar (HTTP ${resp.status})"))
        }
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó el envío")
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    /**
     * Mueve al cliente a un paso (v2.3.0): POST /api/crm/execute
     * {phone, stepId}. El servidor pone current_step Y ADEMÁS manda
     * el mensaje de ese paso al cliente (sendStepMessage,
     * routes.js:432). Es el MISMO endpoint que usan el cajón de flujo
     * del panel (askJump/executeJump), los botones del filtro
     * (askCrmAction/executeCrmAction) y las notificaciones FCM de
     * filtro (FilterActionExecutor). 503 si el bot está offline: el
     * paso NO se mueve (routes.js comprueba el estado ANTES de
     * mandar el mensaje del paso).
     */
    fun executeCrm(serverUrl: String, deviceToken: String, phone: String, stepId: String): ApiResult<Unit> {
        val body = JSONObject().apply {
            put("phone", phone)
            put("stepId", stepId)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/crm/execute", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status == 503) {
            return ApiResult.HttpError(503, "Bot offline: el cliente no se movió. Inténtalo cuando el bot esté conectado.")
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo mover al cliente (HTTP ${resp.status})"))
        }
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó el movimiento")
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    /**
     * Contactos guardados del bot (v2.3.0, selector del clip):
     * GET /api/contacts -> [{phone, name, ...}] (routes.js:915).
     * Son los mismos que usa el selector del panel
     * (allContactsCache, mediaUi.js renderContactPickerList).
     */
    fun getContacts(serverUrl: String, deviceToken: String): ApiResult<List<SavedContact>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/contacts", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudieron cargar los contactos (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(ChatMedia.parseContacts(resp.body))
    }

    /** Crear contacto = upsert (contacts.js saveNewContact, sin /add). */
    fun createContact(serverUrl: String, deviceToken: String, name: String, phone: String, enable: Boolean): ApiResult<Unit> {
        val body = JSONObject().apply {
            put("name", name); put("phone", phone)
            put("enable", enable); put("bot_enabled", enable)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/contacts/update", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo crear el contacto (HTTP ${resp.status})"))
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó el contacto")
        } catch (e: Exception) { ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})") }
    }

    /** Borrar contacto (contacts.js executeDelete): POST /api/contacts/delete. */
    fun deleteContact(serverUrl: String, deviceToken: String, phone: String): ApiResult<Unit> {
        val body = JSONObject().apply { put("phone", phone) }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/contacts/delete", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo eliminar el contacto (HTTP ${resp.status})"))
        return try {
            if (JSONObject(resp.body).optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, "El servidor no confirmó la eliminación")
        } catch (e: Exception) { ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})") }
    }

    /** Nuevo chat v27: ¿existe el número? POST /api/chats/lookup. */
    fun lookupNewChat(serverUrl: String, deviceToken: String, phone: String): ApiResult<BotSections.NewChatResult> =
        newChatCall(serverUrl, deviceToken, "/api/chats/lookup", phone, null)

    /** Nuevo chat v27: abrir sin enviar nada. POST /api/chats/open. */
    fun openNewChat(serverUrl: String, deviceToken: String, phone: String, name: String?): ApiResult<BotSections.NewChatResult> =
        newChatCall(serverUrl, deviceToken, "/api/chats/open", phone, name)

    private fun newChatCall(serverUrl: String, deviceToken: String, path: String, phone: String, name: String?): ApiResult<BotSections.NewChatResult> {
        val body = JSONObject().apply {
            put("phone", phone)
            if (!name.isNullOrBlank()) put("name", name)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + path, body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            val msg = try {
                Models.optStrOrEmpty(JSONObject(resp.body), "error")
                    .ifEmpty { readError(resp.body, "No se pudo abrir el chat (HTTP ${resp.status})") }
            } catch (e: Exception) { "No se pudo abrir el chat (HTTP ${resp.status})" }
            return ApiResult.HttpError(resp.status, msg)
        }
        val parsed = BotSections.parseNewChatResult(resp.body)
            ?: return ApiResult.HttpError(resp.status, "Respuesta inválida del servidor")
        return ApiResult.Ok(parsed)
    }

    fun getMobileStatus(serverUrl: String, deviceToken: String): ApiResult<MobileStatus> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/mobile/status", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo leer el estado móvil (HTTP ${resp.status})"))
        }
        val parsed = BotSections.parseMobileStatus(resp.body)
            ?: return ApiResult.HttpError(resp.status, "Respuesta inválida del servidor")
        return ApiResult.Ok(parsed)
    }

    fun restartTunnel(serverUrl: String, deviceToken: String): ApiResult<Unit> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/mobile/tunnel-restart", "{}", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo reiniciar el túnel (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }

    /** Desvincula ESTE dispositivo en el servidor (luego hay que borrar el vínculo local). */
    fun unlinkMobile(serverUrl: String, deviceToken: String): ApiResult<Unit> {
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/mobile/unlink", "{}", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo desvincular (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }
    // ---------------- Configuración v27 completa (v2.5.1)
    // Endpoints reales de routes.js v27, mismos que usa el panel:
    // POST /api/mobile/public-url, POST /api/mobile/tunnel-settings,
    // GET /api/backup/download|list|file/:name,
    // POST /api/backup/restore (multipart campo "backup"),
    // POST /api/backup/restore-local, GET /api/contacts/export.
    // El deviceToken vale como credencial de /api (auth.js).

    fun savePublicUrl(serverUrl: String, deviceToken: String, url: String): ApiResult<Unit> {
        val body = JSONObject().apply { put("url", url.trim()) }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/mobile/public-url", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo guardar la URL (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }

    fun saveTunnelSettings(serverUrl: String, deviceToken: String, auto: Boolean, path: String): ApiResult<Unit> {
        val body = JSONObject().apply {
            put("auto", auto)
            if (path.isNotBlank()) put("path", path.trim())
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/mobile/tunnel-settings", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo guardar el túnel (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(Unit)
    }

    private fun downloadBytes(serverUrl: String, deviceToken: String, path: String, fallback: String): ApiResult<ByteArray> {
        val resp = try {
            http.getBytes(serverUrl.trimEnd('/') + path, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.errorBody, "$fallback (HTTP ${resp.status})"))
        }
        if (resp.bytes.isEmpty()) return ApiResult.HttpError(resp.status, fallback)
        return ApiResult.Ok(resp.bytes)
    }

    /** GET /api/backup/download -> crm.db consistente (VACUUM INTO). */
    fun downloadBackup(serverUrl: String, deviceToken: String): ApiResult<ByteArray> =
        downloadBytes(serverUrl, deviceToken, "/api/backup/download", "No se pudo descargar el crm.db")

    /** GET /api/backup/file/:name -> copia automática. */
    fun downloadBackupFile(serverUrl: String, deviceToken: String, name: String): ApiResult<ByteArray> =
        downloadBytes(
            serverUrl, deviceToken,
            "/api/backup/file/" + java.net.URLEncoder.encode(name, "UTF-8"),
            "No se pudo descargar ese respaldo"
        )

    /** GET /api/contacts/export -> contactos.xlsx. */
    fun exportContacts(serverUrl: String, deviceToken: String): ApiResult<ByteArray> =
        downloadBytes(serverUrl, deviceToken, "/api/contacts/export", "No se pudo generar el Excel")

    fun listBackups(serverUrl: String, deviceToken: String): ApiResult<List<BackupFile>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/backup/list", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        if (resp.status != 200) {
            return ApiResult.HttpError(resp.status, readError(resp.body, "No se pudieron listar los respaldos (HTTP ${resp.status})"))
        }
        return ApiResult.Ok(BotSections.parseBackupList(resp.body))
    }

    /** POST /api/backup/restore, multipart campo "backup" (multer). */
    fun restoreBackup(serverUrl: String, deviceToken: String, fileName: String, bytes: ByteArray): ApiResult<Unit> {
        val resp = try {
            http.postMultipart(
                serverUrl.trimEnd('/') + "/api/backup/restore",
                "backup", fileName, "application/octet-stream", bytes, authHeaders(deviceToken)
            )
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        return try {
            val json = JSONObject(resp.body)
            if (resp.status == 200 && json.optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo cargar el respaldo (HTTP ${resp.status})"))
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }

    /** POST /api/backup/restore-local {name}: copia automática. */
    fun restoreLocalBackup(serverUrl: String, deviceToken: String, name: String): ApiResult<Unit> {
        val body = JSONObject().apply { put("name", name) }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/backup/restore-local", body, authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}", ConnectionFailure.classify(e))
        }
        return try {
            val json = JSONObject(resp.body)
            if (resp.status == 200 && json.optBoolean("success", false)) ApiResult.Ok(Unit)
            else ApiResult.HttpError(resp.status, readError(resp.body, "No se pudo restaurar ese respaldo (HTTP ${resp.status})"))
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }
}
