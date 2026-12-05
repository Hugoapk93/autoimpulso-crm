package com.hugo.whatsappcrm

import org.json.JSONObject

/**
 * Canje del QR: POST {u}/api/mobile/pair con {code, deviceId}.
 * Contrato del servidor (src/mobile.js del lote whatsapp-movil-vinculacion):
 *  - 200 {success:true, deviceToken:"<64 hex>"}.
 *  - 400/409 {success:false, error:"..."} con el mensaje en español
 *    (código expirado, ya usado, ya hay 1 vinculado, sin QR).
 */
sealed class PairResult {
    data class Ok(val deviceToken: String) : PairResult()
    data class Error(val message: String, val status: Int = -1) : PairResult()
}

class LinkingRepository(private val http: HttpTransport = HttpUrlConnectionTransport()) {

    fun pair(serverUrl: String, code: String, deviceId: String): PairResult {
        val body = JSONObject().apply {
            put("code", code)
            put("deviceId", deviceId)
        }.toString()
        val resp = try {
            http.postJson(serverUrl.trimEnd('/') + "/api/mobile/pair", body)
        } catch (e: Exception) {
            return PairResult.Error(
                "No se pudo conectar con el servidor: ${e.message ?: e.javaClass.simpleName}"
            )
        }
        val json = try {
            JSONObject(resp.body)
        } catch (e: Exception) {
            return PairResult.Error("Respuesta inválida del servidor (HTTP ${resp.status})", resp.status)
        }
        if (resp.status == 200 && json.optBoolean("success", false)) {
            val token = Models.optStrOrEmpty(json, "deviceToken")
            if (token.isNotEmpty()) return PairResult.Ok(token)
            return PairResult.Error("El servidor no devolvió el token", resp.status)
        }
        val msg = Models.optStrOrEmpty(json, "error").ifEmpty {
            "No se pudo vincular (HTTP ${resp.status})"
        }
        return PairResult.Error(msg, resp.status)
    }
}
