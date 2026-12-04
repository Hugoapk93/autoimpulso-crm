package com.hugo.whatsappcrm

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Modelos de la API del bot NUEVO ESM (verificado en vivo 2026-12-02 contra
 * el bot real en local, tests/api-live.test.mjs 20/20).
 *
 * Usuario (src/db/database.js userRowToObject, líneas 261-281; la lista
 * ligera GET /users trae messages:[] y el historial aparte):
 *   {phone, name, jid, lid, current_step, bot_enabled, archived,
 *    last_message, last_active, unreadCount, error_count, blocked,
 *    history, messages}
 * Mensaje (messageRowToObject, líneas 240-259):
 *   {id, text, mediaUrl, fromMe, stepId, timestamp, type, quoted,
 *    reaction, deleted, status}
 *
 * Sin endpoint de avatar: el panel usa iniciales/nombre y la app igual
 * (círculo con iniciales, sin fotos inventadas).
 */

data class ChatUser(
    val phone: String,
    val name: String,
    val lastMessage: String,
    val lastActive: String,
    val unreadCount: Int,
    val botEnabled: Boolean,
    val currentStep: String?,
    val blocked: Boolean
) {
    /** Nombre para mostrar: el guardado, o el teléfono si no hay nombre. */
    val displayName: String get() = name.trim().ifEmpty { phone }
}

data class ChatMessage(
    val id: String,
    val text: String,
    val mediaUrl: String?,
    val fromMe: Boolean,
    val stepId: String?,
    val timestamp: String,
    val type: String,
    val reaction: String?,
    val deleted: Boolean,
    val status: Int
) {
    /** Milisegundos desde epoch del timestamp ISO (0 si no se puede leer). */
    val epochMs: Long get() = Models.parseIsoMs(timestamp)
}

object Models {

    fun parseUser(json: JSONObject): ChatUser {
        return ChatUser(
            phone = json.optString("phone", ""),
            name = json.optString("name", ""),
            lastMessage = json.optString("last_message", ""),
            lastActive = json.optString("last_active", ""),
            unreadCount = json.optInt("unreadCount", 0),
            botEnabled = json.optBoolean("bot_enabled", true),
            currentStep = json.optString("current_step", "").takeIf { it.isNotEmpty() },
            blocked = json.optBoolean("blocked", false)
        )
    }

    fun parseUsers(body: String): List<ChatUser> {
        val arr = try {
            org.json.JSONArray(body)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<ChatUser>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out += parseUser(obj)
        }
        return out
    }

    fun parseMessage(json: JSONObject): ChatMessage {
        // timestamp puede venir como string ISO (lo que guarda el bot,
        // client.js:886) o como número (milisegundos); se normaliza a ISO.
        val tsRaw = when {
            json.has("timestamp") && !json.isNull("timestamp") -> {
                val v = json.get("timestamp")
                if (v is Number) isoFromMs(v.toLong()) else json.optString("timestamp", "")
            }
            else -> ""
        }
        return ChatMessage(
            id = json.optString("id", ""),
            text = json.optString("text", ""),
            mediaUrl = json.optString("mediaUrl", "").takeIf { it.isNotEmpty() },
            fromMe = json.optBoolean("fromMe", false),
            stepId = json.optString("stepId", "").takeIf { it.isNotEmpty() },
            timestamp = tsRaw,
            type = json.optString("type", "text"),
            reaction = json.optString("reaction", "").takeIf { it.isNotEmpty() },
            deleted = json.optBoolean("deleted", false),
            // status: la BD ya trae 1 por defecto si falta (database.js:257);
            // aquí se guarda tal cual y la vista aplica msgStatus() del panel.
            status = json.optInt("status", 1)
        )
    }

    fun parseMessages(body: String): List<ChatMessage> {
        val arr = try {
            org.json.JSONArray(body)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<ChatMessage>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out += parseMessage(obj)
        }
        return out
    }

    /**
     * Iniciales para el círculo de avatar: primera letra de las dos
     * primeras palabras del nombre (o del teléfono si no hay nombre).
     * Un teléfono es una sola palabra de dígitos: se toman sus 2
     * primeros dígitos para que el círculo no quede con un solo número.
     */
    fun initials(nameOrPhone: String): String {
        val clean = nameOrPhone.trim()
        if (clean.isEmpty()) return "#"
        val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size == 1 && words[0].all { it.isDigit() } && words[0].length >= 2) {
            return words[0].take(2)
        }
        val first = words.getOrNull(0)?.firstOrNull()?.uppercaseChar() ?: return "#"
        val second = words.getOrNull(1)?.firstOrNull()?.uppercaseChar()
        return if (second != null) "$first$second" else "$first"
    }

    /** Color estable del círculo por teléfono (paleta pequeña, sin fotos). */
    fun avatarColorIndex(phone: String): Int {
        var h = 0
        for (c in phone) h = (h * 31 + c.code) and 0x7FFFFFFF
        return h % AVATAR_COLORS.size
    }

    val AVATAR_COLORS = listOf(
        0xFF008069, 0xFF7F6AC4, 0xFF128C7E, 0xFF00A884, 0xFF6B7C93,
        0xFF9B6B4F, 0xFF5B7DB1, 0xFF8E44AD
    )

    /**
     * Sala de socket.io del chat. Espejo EXACTO de roomKey de
     * src/socket/panelSocket.js: solo dígitos; si >14 se devuelve tal cual;
     * si >=10 los últimos 10; si menos, tal cual.
     */
    fun roomKey(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        if (digits.length > 14) return digits
        if (digits.length >= 10) return digits.takeLast(10)
        return digits
    }

    // ------------------------------------------------------------ palomitas
    /**
     * Estado de un mensaje guardado. Espejo EXACTO de msgStatus de
     * public/js/chat/chatWindow.js:243-245: 1 enviado, 2 entregado,
     * 3 leído; sin estado válido se pinta 3 (como hacía el código viejo
     * con su 3 fijo). La BD ya trae 1 por defecto, así que el 3 solo
     * aparece en ecos en vivo sin ack todavía.
     */
    fun msgStatus(status: Int?): Int {
        val n = status ?: return 3
        return if (n in 1..3) n else 3
    }

    data class Ticks(val icon: String, val blue: Boolean)

    /**
     * Espejo de ticksFor (chatWindow.js:249-252): azul #53bdeb solo con 3
     * (leído); doble palomita desde 2, sencilla con 1.
     */
    fun ticksFor(status: Int?): Ticks {
        val s = msgStatus(status)
        return Ticks(icon = if (s >= 2) "✓✓" else "✓", blue = s >= 3)
    }

    // ---------------------------------------------------------------- horas
    private val isoParser = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    private val isoParserNoMs = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    fun parseIsoMs(iso: String): Long {
        if (iso.isBlank()) return 0L
        // Con zona +00:00 u otras variantes: recortar a lo que entiende el parser.
        val norm = iso.trim()
        return try {
            isoParser.get()?.parse(norm)?.time
                ?: isoParserNoMs.get()?.parse(norm)?.time
                ?: 0L
        } catch (e: Exception) {
            try {
                isoParserNoMs.get()?.parse(norm)?.time ?: 0L
            } catch (e2: Exception) {
                0L
            }
        }
    }

    private fun isoFromMs(ms: Long): String {
        return try {
            isoParser.get()?.format(java.util.Date(ms)) ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun hourMinute(ms: Long): String {
        return try {
            SimpleDateFormat("HH:mm", Locale("es", "MX")).format(java.util.Date(ms))
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Hora de la lista. Espejo EXACTO de formatSmartDate de
     * public/js/utils.js:52-68: hoy HH:mm (24 h), ayer "Ayer", menos de
     * 7 días el día de la semana en español, si no dd/MM/yyyy.
     */
    fun formatSmartDate(iso: String, nowMs: Long = System.currentTimeMillis()): String {
        val ms = parseIsoMs(iso)
        if (ms == 0L) return ""
        val cal = Calendar.getInstance()
        cal.timeInMillis = ms
        val msgDay = Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val today = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val diffDays = ((today - msgDay) / (1000L * 3600 * 24)).toInt()
        return when {
            diffDays == 0 -> hourMinute(ms)
            diffDays == 1 -> "Ayer"
            diffDays in 2..6 -> {
                val dias = arrayOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
                dias[cal.get(Calendar.DAY_OF_WEEK) - 1]
            }
            else -> try {
                SimpleDateFormat("dd/MM/yyyy", Locale("es", "MX")).format(java.util.Date(ms))
            } catch (e: Exception) {
                ""
            }
        }
    }

    /** Hora de la burbuja: HH:mm 24 h (chatWindow.js:287-288). */
    fun formatBubbleTime(iso: String): String {
        val ms = parseIsoMs(iso)
        return if (ms == 0L) "" else hourMinute(ms)
    }

    /**
     * Etiqueta del chip de fecha del chat (chatWindow.js:220-235):
     * "Hoy", "Ayer" o dd/MM/yyyy.
     */
    fun formatDayChip(iso: String, nowMs: Long = System.currentTimeMillis()): String {
        val ms = parseIsoMs(iso)
        if (ms == 0L) return ""
        val cal = Calendar.getInstance()
        cal.timeInMillis = ms
        val msgDay = Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val today = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val diffDays = ((today - msgDay) / (1000L * 3600 * 24)).toInt()
        return when (diffDays) {
            0 -> "Hoy"
            1 -> "Ayer"
            else -> try {
                SimpleDateFormat("dd/MM/yyyy", Locale("es", "MX")).format(java.util.Date(ms))
            } catch (e: Exception) {
                ""
            }
        }
    }
}
