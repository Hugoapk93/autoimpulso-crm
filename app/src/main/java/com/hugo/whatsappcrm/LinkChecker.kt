package com.hugo.whatsappcrm

import org.json.JSONObject

/**
 * Comprobación del vínculo: GET {u}/api/mobile/me con X-Device-Token.
 *  - LINKED: 200 {success:true, linked:1}.
 *  - NOT_LINKED: 200 {success:false, linked:0} (bot reiniciado o desvinculado).
 *  - UNKNOWN: sin red, respuesta no-200 o cuerpo inválido. En este caso la
 *    app NO desvincula: un fallo de red no es una desvinculación.
 */
enum class LinkStatus { LINKED, NOT_LINKED, UNKNOWN }

class LinkChecker(private val http: HttpTransport = HttpUrlConnectionTransport()) {

    fun check(serverUrl: String, deviceToken: String): LinkStatus {
        val resp = try {
            http.get(
                serverUrl.trimEnd('/') + "/api/mobile/me",
                mapOf("X-Device-Token" to deviceToken)
            )
        } catch (e: Exception) {
            return LinkStatus.UNKNOWN
        }
        if (resp.status != 200) return LinkStatus.UNKNOWN
        return try {
            val json = JSONObject(resp.body)
            if (json.optBoolean("success", false) && json.optInt("linked", 0) == 1) {
                LinkStatus.LINKED
            } else {
                LinkStatus.NOT_LINKED
            }
        } catch (e: Exception) {
            LinkStatus.UNKNOWN
        }
    }
}
