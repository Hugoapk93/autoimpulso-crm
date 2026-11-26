package com.hugo.whatsappcrm

import org.json.JSONObject

/**
 * Ejecuta el movimiento de un cliente desde un botón de acción de la
 * notificación de filtro: POST {serverUrl}/api/crm/execute con header
 * `x-api-token: <deviceToken>` y body {"phone":..., "stepId":...}.
 * Es el mismo endpoint que ya usa el service worker del panel para los
 * botones de la notificación web.
 *
 * Devuelve true solo si el servidor confirma el movimiento
 * (HTTP 200 + {success:true}); cualquier fallo devuelve false y quien
 * llama muestra el aviso de "No se pudo mover al cliente".
 */
class FilterActionExecutor(private val http: HttpTransport = HttpUrlConnectionTransport()) {

    fun execute(serverUrl: String, deviceToken: String, phone: String, stepId: String): Boolean {
        if (phone.isBlank() || stepId.isBlank()) return false
        val body = JSONObject().apply {
            put("phone", phone)
            put("stepId", stepId)
        }.toString()
        val resp = try {
            http.postJson(
                serverUrl.trimEnd('/') + "/api/crm/execute",
                body,
                mapOf("x-api-token" to deviceToken)
            )
        } catch (e: Exception) {
            return false
        }
        if (resp.status != 200) return false
        return try {
            JSONObject(resp.body).optBoolean("success", false)
        } catch (e: Exception) {
            false
        }
    }
}
