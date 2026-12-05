package com.hugo.whatsappcrm

import org.json.JSONException
import org.json.JSONObject

/**
 * Payload del QR que genera el panel en Configuración > Móvil:
 * {"v":1,"u":"https://xxx.trycloudflare.com","c":"<código 32 hex>"}.
 * Objeto puro Kotlin, sin nada de Android: se prueba en JVM.
 */
data class QrPayload(val serverUrl: String, val code: String)

sealed class QrParseResult {
    data class Ok(val payload: QrPayload) : QrParseResult()
    data class Error(val reason: String) : QrParseResult()
}

object QrParser {

    fun parse(raw: String?): QrParseResult {
        if (raw.isNullOrBlank()) return QrParseResult.Error("QR vacío")
        val json = try {
            JSONObject(raw)
        } catch (e: JSONException) {
            return QrParseResult.Error("El QR no es un JSON válido")
        }
        val v = if (json.has("v")) json.optInt("v", -1) else -1
        if (v != 1) return QrParseResult.Error("Versión de QR no compatible (v=$v)")
        val u = Models.optStrOrEmpty(json, "u").trim()
        if (u.isEmpty()) return QrParseResult.Error("El QR no trae la dirección del servidor (u)")
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            return QrParseResult.Error("La dirección del servidor no es http(s)")
        }
        val c = Models.optStrOrEmpty(json, "c").trim()
        if (c.isEmpty()) return QrParseResult.Error("El QR no trae el código (c)")
        return QrParseResult.Ok(QrPayload(u.trimEnd('/'), c))
    }
}
