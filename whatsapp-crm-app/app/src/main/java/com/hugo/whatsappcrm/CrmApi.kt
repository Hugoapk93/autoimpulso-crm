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
    /** Sin red / sin respuesta: NO desvincula, solo avisa. */
    data class NetworkError(val message: String) : ApiResult<Nothing>()
}

data class BotStatus(val status: String, val isConnected: Boolean, val qr: String? = null)

class CrmApi(private val http: HttpTransport = HttpUrlConnectionTransport()) {

    private fun authHeaders(deviceToken: String): Map<String, String> =
        mapOf("x-api-token" to deviceToken)

    private fun readError(body: String, fallback: String): String {
        return try {
            JSONObject(body).optString("error", "").ifEmpty { fallback }
        } catch (e: Exception) {
            fallback
        }
    }

    fun getUsers(serverUrl: String, deviceToken: String): ApiResult<List<ChatUser>> {
        val resp = try {
            http.get(serverUrl.trimEnd('/') + "/api/users", authHeaders(deviceToken))
        } catch (e: Exception) {
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}")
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
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}")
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
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}")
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
            return ApiResult.NetworkError("Sin conexión con el servidor: ${e.message ?: e.javaClass.simpleName}")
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
                    json.optString("status", ""),
                    json.optBoolean("isConnected", false),
                    json.optString("qr", "").takeIf { it.isNotEmpty() }
                )
            )
        } catch (e: Exception) {
            ApiResult.HttpError(resp.status, "Respuesta inválida del servidor (HTTP ${resp.status})")
        }
    }
}
