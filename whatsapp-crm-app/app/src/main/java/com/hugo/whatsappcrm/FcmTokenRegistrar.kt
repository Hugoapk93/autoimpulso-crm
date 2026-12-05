package com.hugo.whatsappcrm

import org.json.JSONObject

/**
 * Registro del token FCM en el servidor:
 * POST {serverUrl}/api/mobile/fcm-token, header `x-api-token: <deviceToken>`
 * (el token del vínculo, el mismo que usa el puente getApiToken),
 * body JSON {"fcmToken":"..."}.
 * Respuesta {success:true} o {success:false, error}.
 */
sealed class FcmRegisterResult {
    object Ok : FcmRegisterResult()
    data class Error(val message: String, val status: Int = -1) : FcmRegisterResult()
}

class FcmTokenRegistrar(private val http: HttpTransport = HttpUrlConnectionTransport()) {

    fun register(serverUrl: String, deviceToken: String, fcmToken: String): FcmRegisterResult {
        if (fcmToken.isBlank()) return FcmRegisterResult.Error("Token FCM vacío")
        val body = JSONObject().apply { put("fcmToken", fcmToken) }.toString()
        val resp = try {
            http.postJson(
                serverUrl.trimEnd('/') + "/api/mobile/fcm-token",
                body,
                mapOf("x-api-token" to deviceToken)
            )
        } catch (e: Exception) {
            return FcmRegisterResult.Error(
                "No se pudo conectar con el servidor: ${e.message ?: e.javaClass.simpleName}"
            )
        }
        if (resp.status != 200) {
            return FcmRegisterResult.Error(
                readError(resp.body, "No se pudo registrar el token FCM (HTTP ${resp.status})"),
                resp.status
            )
        }
        return try {
            val json = JSONObject(resp.body)
            if (json.optBoolean("success", false)) FcmRegisterResult.Ok
            else FcmRegisterResult.Error(
                Models.optStr(json, "error") ?: "El servidor rechazó el token FCM",
                resp.status
            )
        } catch (e: Exception) {
            FcmRegisterResult.Error("Respuesta inválida del servidor (HTTP ${resp.status})", resp.status)
        }
    }

    private fun readError(body: String, fallback: String): String {
        return try {
            Models.optStrOrEmpty(JSONObject(body), "error").ifEmpty { fallback }
        } catch (e: Exception) {
            fallback
        }
    }
}
