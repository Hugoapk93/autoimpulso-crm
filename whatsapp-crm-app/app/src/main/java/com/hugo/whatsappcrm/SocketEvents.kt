package com.hugo.whatsappcrm

import org.json.JSONObject

/**
 * Eventos de socket.io del bot NUEVO ESM (src/socket/panelSocket.js).
 *
 * El servidor emite al cliente:
 *  - `message`: mensaje nuevo. Completo solo a la sala del chat abierto
 *    (`chat:<roomKey>`); al resto del panel un resumen con `_summary:true`
 *    (buildMessageSummary). Los tipos de control van completos a los dos:
 *    `type:"message_ack"` = palomitas, `reaction`, `message_deleted`,
 *    `chat_cleared`.
 *  - `user_update`: {phone, name?, bot_enabled?, ...} (panelSocket.js:263).
 *  - `qr`, `status`, `chat_deleted`.
 * El cliente solo emite `join_chat {phone}` y `leave_chat`.
 *
 * Formato en el cable (socket.io sobre engine.io EIO=4, verificado en
 * vivo contra el bot real): el paquete engine.io "4" (message) lleva
 * dentro el paquete socket.io: "40" connect, "42[evento, datos]",
 * "44" error de conexión. Un poll puede traer varios paquetes separados
 * por el carácter de registro \u001E.
 */
sealed class SocketEvent {
    /** Mensaje nuevo completo en la sala del chat abierto. */
    data class MessageFull(val message: ChatMessage, val phone: String) : SocketEvent()
    /** Resumen ligero para la lista (_summary:true). */
    data class MessageSummary(
        val phone: String,
        val text: String,
        val fromMe: Boolean,
        val hasMedia: Boolean,
        val stepId: String?,
        val isNewClient: Boolean,
        val senderName: String?
    ) : SocketEvent()
    /** Palomitas: type:"message_ack" con {id|targetId, status}. */
    data class MessageAck(val messageId: String, val status: Int, val phone: String) : SocketEvent()
    data class MessageDeleted(val messageId: String, val phone: String) : SocketEvent()
    data class Reaction(val messageId: String, val reaction: String?, val phone: String) : SocketEvent()
    data class ChatCleared(val phone: String) : SocketEvent()
    /**
     * user_update: {phone, name?, bot_enabled?, current_step?}
     * (panelSocket.js:263). El current_step SÍ viene en el evento
     * (el panel lo usa para redibujar los botones del filtro en vivo
     * sin salir del chat); la v2.2.2 lo perdía al parsear, así que
     * los botones no se actualizaban hasta reabrir el chat.
     */
    data class UserUpdate(
        val phone: String,
        val name: String?,
        val botEnabled: Boolean?,
        val currentStep: String? = null,
        // v2.4.14: el bot manda history completo en el user_update
        // de la transición (flow.js) y ahí vive el nombre vigente
        // (history.nombre, reemplazado si el cliente lo vuelve a
        // dar). Antes la app lo tiraba al parsear y el nombre
        // viejo se quedaba en el chat.
        val history: Map<String, String>? = null
    ) : SocketEvent()
    data class Status(val status: String) : SocketEvent()
    data class Qr(val qr: String) : SocketEvent()
    data class ChatDeleted(val phone: String) : SocketEvent()
    data class Unknown(val name: String) : SocketEvent()
}

object SocketEvents {

    /** Parte un cuerpo de poll en paquetes engine.io (separador \u001E). */
    fun splitPackets(body: String): List<String> {
        if (body.isEmpty()) return emptyList()
        return body.split('\u001E').filter { it.isNotEmpty() }
    }

    /**
     * Parsea el JSON de apertura del handshake: "0{...}" -> mapa con
     * sid, pingInterval, pingTimeout. null si no es un open válido.
     */
    fun parseOpen(packet: String): JSONObject? {
        if (!packet.startsWith("0{")) return null
        return try {
            JSONObject(packet.substring(1))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Parsea un paquete socket.io "42[nombre, datos]".
     * Devuelve null si no es un evento (connect "40", pong "3", etc.).
     */
    fun parseEvent(packet: String): SocketEvent? {
        if (!packet.startsWith("42[")) return null
        val arr = try {
            org.json.JSONArray(packet.substring(2))
        } catch (e: Exception) {
            return null
        }
        if (arr.length() < 1) return null
        val name = arr.optString(0, "")
        val data = if (arr.length() >= 2) arr.optJSONObject(1) else JSONObject()
        val d = data ?: JSONObject()
        return when (name) {
            "message" -> parseMessageEvent(d)
            "user_update" -> {
                val histJson = if (d.has("history") && !d.isNull("history")) {
                    d.optJSONObject("history")
                } else null
                val history = histJson?.let { hj ->
                    val map = LinkedHashMap<String, String>()
                    val keys = hj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        map[k] = Models.optStrOrEmpty(hj, k)
                    }
                    map
                }
                SocketEvent.UserUpdate(
                    phone = Models.optStrOrEmpty(d, "phone"),
                    // El nombre vigente: el del evento o, si no viene,
                    // history.nombre (el que el bot acaba de guardar).
                    name = Models.optStr(d, "name")
                        ?: history?.get("nombre")?.takeIf { it.isNotBlank() },
                    botEnabled = if (d.has("bot_enabled") && !d.isNull("bot_enabled")) d.optBoolean("bot_enabled") else null,
                    currentStep = Models.optStr(d, "current_step"),
                    history = history
                )
            }
            "status" -> SocketEvent.Status(Models.optStrOrEmpty(d, "status"))
            "qr" -> SocketEvent.Qr(Models.optStrOrEmpty(d, "qr"))
            "chat_deleted" -> SocketEvent.ChatDeleted(Models.optStrOrEmpty(d, "phone"))
            else -> SocketEvent.Unknown(name)
        }
    }

    private fun parseMessageEvent(d: JSONObject): SocketEvent {
        val phone = Models.optStrOrEmpty(d, "phone")
        val type = Models.optStrOrEmpty(d, "type")
        val msgId = Models.optStrOrEmpty(d, "id").ifEmpty { Models.optStrOrEmpty(d, "targetId") }
        return when {
            type == "message_ack" -> SocketEvent.MessageAck(
                messageId = msgId,
                status = d.optInt("status", 1),
                phone = phone
            )
            type == "message_deleted" -> SocketEvent.MessageDeleted(msgId, phone)
            type == "reaction" -> SocketEvent.Reaction(
                messageId = msgId,
                reaction = Models.optStr(d, "reaction"),
                phone = phone
            )
            type == "chat_cleared" -> SocketEvent.ChatCleared(phone)
            d.optBoolean("_summary", false) -> SocketEvent.MessageSummary(
                phone = phone,
                text = Models.optStrOrEmpty(d, "text"),
                fromMe = d.optBoolean("fromMe", false),
                hasMedia = d.optBoolean("mediaUrl", false),
                stepId = Models.optStr(d, "stepId"),
                isNewClient = d.optBoolean("isNewClient", false),
                senderName = Models.optStr(d, "senderName")
            )
            else -> SocketEvent.MessageFull(
                message = Models.parseMessage(d),
                phone = phone
            )
        }
    }

    /** Carga útil para emitir: 42["join_chat",{"phone":"..."}]. */
    fun buildJoinChat(phone: String): String {
        val data = JSONObject().apply { put("phone", phone) }
        return "42[\"join_chat\"," + data.toString() + "]"
    }

    fun buildLeaveChat(): String = "42[\"leave_chat\",{}]"
}
