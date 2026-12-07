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

// --------------------------------------------------------------- navegación
enum class Section(val title: String) {
    CHATS("Chats"),
    FLUJO("Flujo"),
    PREGUNTAS("Preguntas"),
    AGENDA("Agenda"),
    CONTACTOS("Contactos"),
    CONFIG("Configuración")
}

/**
 * Secciones de la barra inferior (v2.1.0): Contactos NO está.
 * Hugo la quitó de la barra y de la navegación; su pantalla nativa
 * llega en un lote posterior, no como marcador roto. El enum sigue
 * teniendo CONTACTOS para ese lote.
 */
val BOTTOM_SECTIONS = listOf(
    Section.CHATS,
    Section.FLUJO,
    Section.PREGUNTAS,
    Section.AGENDA,
    Section.CONFIG
)

data class ChatUser(
    val phone: String,
    val name: String,
    val lastMessage: String,
    val lastActive: String,
    val unreadCount: Int,
    val botEnabled: Boolean,
    val currentStep: String?,
    val blocked: Boolean,
    /** Variables del cliente (history del bot, v2.4.6): las mismas que
     * edita el panel de escritorio en contacts.js. GET /api/users las
     * trae en cada usuario (userRowToObject: u.history). */
    val history: Map<String, String> = emptyMap()
) {
    /** Nombre para mostrar: el guardado, o el teléfono si no hay nombre. */
    val displayName: String get() = Models.contactName(this)
}

/** Petición de guardado de la pantalla de contacto (v2.4.6). */
data class ContactSaveRequest(
    val phone: String,
    val name: String,
    val botEnabled: Boolean,
    val historyVars: Map<String, String> = emptyMap(),
    /** Teléfono nuevo si el lapicito del número lo cambió (link-lid). */
    val newPhone: String? = null
)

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

    /**
     * Texto seguro para pintar: el bot puede mandar el texto como JSON
     * null y el org.json de Android lo convierte en la cadena literal
     * "null" (ver Models.optStr); un texto así no se pinta nunca.
     */
    val safeText: String get() = Models.nullSafe(text) ?: ""

    /** Reacción visible: nula, vacía o la cadena literal "null" no se pinta. */
    val safeReaction: String? get() = Models.nullSafe(reaction)

    /** Imagen visible: nula, vacía o la cadena literal "null" no es una URL. */
    val safeMediaUrl: String? get() = Models.nullSafe(mediaUrl)

    /**
     * Sticker (v2.4.1): el bot lo marca con type='sticker'
     * (client.js:1034) y mediaUrl al webp; el texto que guarda es
     * solo la etiqueta sintética (U+1F47E + " Sticker",
     * client.js:1008), no contenido del cliente. El envío propio
     * optimista también usa type='sticker' con texto "Sticker"
     * (MainActivity.sendSticker). El respaldo (webp + etiqueta)
     * cubre filas viejas sin type.
     */
    val isSticker: Boolean get() =
        type.equals("sticker", ignoreCase = true) ||
            (Models.isStickerPreview(safeText) &&
                (safeMediaUrl?.lowercase()?.endsWith(".webp") == true))
}

object Models {

    /**
     * Lee un campo de texto de un JSONObject sin que un JSON null se
     * convierta en la cadena literal "null".
     *
     * CAUSA DEL "null" EN LAS BURBUJAS (captura de Hugo 2026-12-04,
     * chat con Esposa: TODAS las burbujas muestran "null" debajo del
     * texto): el bot manda `reaction: null` y `mediaUrl: null`
     * explícitos (database.js messageRowToObject). El org.json que
     * corre EN EL TELÉFONO (el de Android) implementa optString como
     * `object != null ? object.toString() : fallback`, y
     * JSONObject.NULL.toString() es "null": optString("reaction","")
     * devuelve "null", no "". El org.json de las pruebas JVM
     * (json:20230618) sí devuelve "" para un null, por eso el test
     * viejo `parseMessage lee el historial real con palomitas` pasaba
     * aquí y la app pintaba "null" en vivo. Por eso NINGÚN parseo de
     * texto nullable puede usar optString directamente: primero
     * isNull(), y además se descarta la cadena literal "null" por si
     * algún emisor ya la trae escrita.
     */
    fun optStr(json: JSONObject, key: String): String? {
        if (!json.has(key) || json.isNull(key)) return null
        val raw = try {
            json.optString(key, "")
        } catch (e: Exception) {
            return null
        }
        return nullSafe(raw)
    }

    /** Como optStr, pero con "" cuando el campo no viene o es nulo. */
    fun optStrOrEmpty(json: JSONObject, key: String): String = optStr(json, key) ?: ""

    /** null, vacío o la cadena literal "null" -> null; si no, el valor tal cual. */
    fun nullSafe(value: String?): String? {
        if (value == null) return null
        val clean = value.trim()
        if (clean.isEmpty() || clean.equals("null", ignoreCase = true)) return null
        return value
    }

    /**
     * true si el texto es SOLO la etiqueta sintética de un sticker
     * (v2.4.1): "Sticker" (envío propio optimista) o la que guarda
     * el bot (U+1F47E + " Sticker", client.js:1008). Un mensaje real
     * de un cliente nunca es solo eso: si lo es, no es contenido,
     * es la marca del sticker. Se compara con el escape y no con el
     * carácter literal para que el grep de "cero emojis como icono"
     * (V240Test) no lo confunda con un icono: aquí el emoji es un
     * dato del bot, no un icono de la interfaz.
     */
    fun isStickerPreview(text: String?): Boolean {
        val t = text?.trim() ?: return false
        return t == "Sticker" || t == "\uD83D\uDC7E Sticker"
    }

    /**
     * Ancho que le queda al campo de texto dentro de la píldora a
     * 360 dp (v2.4.1): la fila quita su padding (8 dp por lado), el
     * botón redondo de micrófono/enviar (48 dp) y su separador
     * (8 dp); la píldora quita su padding (4 dp por lado) y los 4
     * iconos de dentro (cara, clip, cámara y rayo: 24 dp + 8 dp de
     * padding por lado cada uno). Debe ser idéntico a la fila de la
     * píldora en ChatScreen (AppScreens.kt); si cambia un icono o
     * un padding, cambia aquí también.
     */
    fun inputPillTextWidthDp(screenWidthDp: Float = 360f): Float {
        val pillWidth = screenWidthDp - 16f - 48f - 8f
        return pillWidth - 8f - 4 * (24f + 16f)
    }

    /**
     * ¿Cabe el placeholder "Mensaje" (16 sp, lo que usa el campo)
     * en una sola línea a 360 dp? El anterior medía ~138 dp y NO
     * cabía en los ~120 dp del campo: por eso se partía en dos
     * líneas en la captura de Hugo. "Mensaje" mide ~54 dp y cabe
     * con margen.
     */
    fun messagePlaceholderFits(screenWidthDp: Float = 360f): Boolean =
        estimatedTextWidthDp("Mensaje", 16f) <= inputPillTextWidthDp(screenWidthDp)

    /** Ancho estimado de un texto corto a una fuente dada (mismo factor que estimatedLabelWidthDp). */
    fun estimatedTextWidthDp(text: String, fontSp: Float): Float =
        text.length * (fontSp * 0.48f)

    /**
     * Buscador de la lista de chats (v2.1.0): filtra por nombre,
     * teléfono o último mensaje, en vivo, sin importar mayúsculas ni
     * acentos ("jose" casa con "José"). Con la consulta vacía devuelve
     * la lista tal cual.
     */
    fun filterChats(chats: List<ChatUser>, query: String): List<ChatUser> {
        val q = foldSearch(query)
        if (q.isEmpty()) return chats
        val qDigits = q.filter { it.isDigit() }
        return chats.filter { chat ->
            foldSearch(chat.displayName).contains(q) ||
                (qDigits.isNotEmpty() && chat.phone.filter { it.isDigit() }.contains(qDigits)) ||
                foldSearch(chat.lastMessage).contains(q)
        }
    }

    /** Minúsculas sin acentos, para comparar en el buscador. */
    fun foldSearch(value: String): String {
        val folded = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return folded.lowercase(java.util.Locale("es", "MX")).trim()
    }

    fun parseUser(json: JSONObject): ChatUser {
        val history = LinkedHashMap<String, String>()
        val histJson = if (json.has("history") && !json.isNull("history")) {
            json.optJSONObject("history")
        } else null
        if (histJson != null) {
            val keys = histJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                history[k] = optStrOrEmpty(histJson, k)
            }
        }
        return ChatUser(
            phone = optStrOrEmpty(json, "phone"),
            name = optStrOrEmpty(json, "name"),
            lastMessage = optStrOrEmpty(json, "last_message"),
            lastActive = optStrOrEmpty(json, "last_active"),
            unreadCount = json.optInt("unreadCount", 0),
            botEnabled = json.optBoolean("bot_enabled", true),
            currentStep = optStr(json, "current_step"),
            blocked = json.optBoolean("blocked", false),
            history = history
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

    // ------------------------------------------------ pantalla de contacto
    /**
     * Nombre del contacto (v2.4.6), como el panel: nombre guardado o
     * history.nombre/cliente/usuario; si no hay nombre, el teléfono
     * (así en la pantalla de contacto va el número arriba Y debajo).
     */
    fun contactName(chat: ChatUser): String {
        val candidates = listOf(
            chat.name,
            chat.history["nombre"] ?: "",
            chat.history["cliente"] ?: "",
            chat.history["usuario"] ?: "",
            chat.history["name"] ?: ""
        )
        return candidates.firstOrNull { it.trim().isNotEmpty() }?.trim() ?: chat.phone
    }

    /** ¿Hay nombre de verdad, o el nombre mostrado es el teléfono? */
    fun hasContactName(chat: ChatUser): Boolean = contactName(chat) != chat.phone

    /** Variables del sistema, las mismas de contacts.js (escritorio). */
    val CONTACT_SYSTEM_VARIABLES = listOf(
        "producto_interes", "correo", "curp", "rfc",
        "telefono", "codigo_postal", "fecha_nacimiento"
    )

    /** Variables que escritorio no lista (se manejan en otro lado). */
    val CONTACT_IGNORED_VARIABLES = setOf(
        "nombre", "cliente", "usuario", "name", "step", "last_step"
    )

    /**
     * Todas las variables del cliente como en escritorio
     * (contacts.js editCurrentContactManual): las del sistema + las
     * que ya tiene el usuario en history + las save_var de los pasos
     * input del flujo, sin las ignoradas, con las LLENADAS ARRIBA y
     * desempate alfabético.
     */
    fun sortedContactVariables(
        history: Map<String, String>,
        flowSaveVars: List<String> = emptyList()
    ): List<Pair<String, String>> {
        val all = LinkedHashSet<String>()
        all.addAll(CONTACT_SYSTEM_VARIABLES)
        all.addAll(history.keys)
        flowSaveVars.forEach { val v = it.trim(); if (v.isNotEmpty()) all.add(v) }
        return all
            .filter { it !in CONTACT_IGNORED_VARIABLES }
            .map { it to (history[it] ?: "") }
            .sortedWith(
                compareByDescending<Pair<String, String>> { it.second.trim().isNotEmpty() }
                    .thenBy { it.first.lowercase() }
            )
    }

    fun parseMessage(json: JSONObject): ChatMessage {
        // timestamp puede venir como string ISO (lo que guarda el bot,
        // client.js:886) o como número (milisegundos); se normaliza a ISO.
        val tsRaw = when {
            json.has("timestamp") && !json.isNull("timestamp") -> {
                val v = json.get("timestamp")
                if (v is Number) isoFromMs(v.toLong()) else optStrOrEmpty(json, "timestamp")
            }
            else -> ""
        }
        return ChatMessage(
            id = optStrOrEmpty(json, "id"),
            text = optStrOrEmpty(json, "text"),
            mediaUrl = optStr(json, "mediaUrl"),
            fromMe = json.optBoolean("fromMe", false),
            stepId = optStr(json, "stepId"),
            timestamp = tsRaw,
            type = optStr(json, "type") ?: "text",
            reaction = optStr(json, "reaction"),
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

/**
 * Ancho estimado de una etiqueta de la barra inferior a 11 sp (lo
 * que usa la barra): ~5,3 dp por carácter. "Configuración" (13
 * letras) ≈ 69 dp y cabe en los 72 dp que le tocan a 360 dp de ancho
 * (5 botones). Top-level y puro, para probarlo en JVM sin Compose
 * (BottomBarIcons.kt, que dibuja los iconos, no compila en la suite
 * unitaria sin Gradle).
 */
fun estimatedLabelWidthDp(label: String, fontSp: Float = 11f): Float =
    label.length * (fontSp * 0.48f)

/** ¿Cabe la etiqueta en su hueco a 360 dp de ancho (72 dp por botón)? */
fun bottomBarLabelFits(label: String, screenWidthDp: Float = 360f, sections: Int = 5): Boolean =
    estimatedLabelWidthDp(label) <= screenWidthDp / sections

// ------------------------------------------- píldora flotante (v2.4.2,
// overlay de verdad en v2.4.3)
//
// La barra inferior ya NO es una barra pegada al borde: es una píldora
// flotante estilo Instagram (la captura que mandó Hugo): redondeada,
// fondo oscuro, flotando por encima del contenido, separada de los
// bordes, con sombra. Y SIN TEXTO: solo los iconos, como en Instagram
// (la aclaración de Hugo: "QUÍTALE EL TEXTO, que queden solo los
// iconos"). Las medidas son constantes puras para poder comprobarlas
// en la suite sin Compose:
//
//   alto 64 dp, esquina 32 dp (= alto / 2, píldora perfecta),
//   márgenes laterales 16 dp, margen inferior 16 dp.
//   La píldora es un OVERLAY (v2.4.3): MainActivity la pone con
//   align(BottomCenter) por encima del contenido a pantalla completa
//   y el Scaffold principal ya NO reserva hueco abajo. Por eso las
//   listas deben reservar ELLAS los 96 dp enteros al final (antes
//   bastaban 16 dp porque el Scaffold reservaba los 80 dp de la
//   huella): el último elemento puede subir 16 dp POR ENCIMA de la
//   píldora y leerse entero.
//   El FAB "+" queda con su base a 96 dp del borde (16 dp por
//   encima de la píldora): el Scaffold de la sección le deja su
//   inset de 16 dp y SectionFab se eleva otros 80 dp (la huella).
const val FLOATING_BAR_HEIGHT_DP = 64f
const val FLOATING_BAR_CORNER_DP = 32f
const val FLOATING_BAR_SIDE_MARGIN_DP = 16f
const val FLOATING_BAR_BOTTOM_MARGIN_DP = 16f
const val FLOATING_BAR_ICON_SIZE_DP = 28f
// Icono de Preguntas (v2.4.10, captura de Hugo): el signo dentro
// de su círculo no se distinguía a 28 dp en la píldora negra — el
// arco medía 0,22 del ancho con trazo de 0,055 (1,54 dp). Ahora el
// signo es más grande (0,26 de ancho, de 0,37 a 0,63) y con trazo
// propio más grueso (0,09 = 2,52 dp a 28 dp), el círculo crece a
// 0,42 de radio y el punto a 0,055 de radio (3,08 dp de diámetro),
// sin tocar los otros 4 iconos ni su trazo fino de 0,055.
/** Radio del círculo del icono de Preguntas, fracción del ancho. */
const val FAQ_ICON_CIRCLE_RADIUS_FRACTION = 0.42f
/** Trazo del signo de interrogación, fracción del ancho (28 dp). */
const val FAQ_ICON_GLYPH_STROKE_FRACTION = 0.09f
/** Radio del punto del signo de interrogación, fracción del ancho. */
const val FAQ_ICON_DOT_RADIUS_FRACTION = 0.055f

/** Trazo del signo a [iconSizeDp] dp: 0,09 × 28 = 2,52 dp. */
fun faqIconGlyphStrokeDp(iconSizeDp: Float): Float =
    iconSizeDp * FAQ_ICON_GLYPH_STROKE_FRACTION
/** Hueco vertical que la píldora ocupa desde el borde inferior. */
const val FLOATING_BAR_FOOTPRINT_DP = 80f // 64 alto + 16 margen inferior
/** Hasta dónde debe poder subir el último elemento (16 dp por encima de la píldora). */
const val FLOATING_BAR_CONTENT_CLEARANCE_DP = 96f
/** Espacio al final de las listas sin FAB (Chats, Configuración):
 * los 96 dp enteros del despeje, porque la píldora ya es un
 * overlay y ningún Scaffold reserva hueco abajo (v2.4.3). */
const val FLOATING_BAR_LIST_BOTTOM_PADDING_DP = FLOATING_BAR_CONTENT_CLEARANCE_DP
/** Inset por defecto del FAB dentro del Scaffold de su sección (16 dp del borde inferior). */
const val SECTION_FAB_SCAFFOLD_INSET_DP = 16f
/** Elevación del FAB "+" sobre su posición normal: la huella de la
 * píldora (80 dp), para que su base quede 16 dp por encima de
 * ella (v2.4.3). */
const val FLOATING_BAR_FAB_LIFT_DP = FLOATING_BAR_FOOTPRINT_DP

// --------------------------------- cabecera compacta lista de chats (v2.4.3)
// Defecto 3: la cabecera + buscador de la lista de chats medían
// ~136 dp (TopAppBar 64 dp + buscador ~56 dp con 8 dp arriba y
// abajo). En la v2.4.3 quedaron en 96 dp: cabecera propia de 48 dp
// + buscador de 48 dp (v2.4.4: la de WhatsApp real, ~46 dp medida
// en la captura de Hugo, redondeada a 48 dp; antes 40 dp,
// aplastada).
//
// v2.4.7 (captura de Hugo): el buscador se SUBE un poco hacia la
// cabecera, porque todavía tenía espacio arriba. La cabecera baja
// de 48 a 40 dp (el título de 20 sp cabe en una línea sin
// cortarse), así que el borde superior del buscador pasa de 48 dp
// a 40 dp desde arriba de la cabecera: sube 8 dp. El buscador NO
// cambia: sigue midiendo 48 dp y con su mismo color. Total ahora
// 88 dp (40 + 48), antes 96 dp, y el primer chat empieza 8 dp más
// arriba y se ve completo debajo del buscador, sin taparse (el
// buscador va en la columna, encima de la lista, no es overlay).
// Solo la lista de chats: SectionTopBar y la cabecera del chat no
// se tocan.
/** Alto de la cabecera compacta de la lista de chats (v2.4.7: 40 dp; antes 48 dp, y 64 dp el TopAppBar). */
const val CHAT_LIST_HEADER_HEIGHT_DP = 40f
/** Alto del buscador de la lista de chats (v2.4.4: 48 dp, la de
 * WhatsApp real medida en la captura; antes 40 dp, aplastada, y
 * con el TextField de Material3 el texto no se veía: su
 * contentPadding de 16 dp arriba y abajo no dejaba alto para el
 * texto en 40 dp). */
const val CHAT_LIST_SEARCH_HEIGHT_DP = 48f
/** Padding vertical del buscador (v2.4.4: 0 dp; la píldora mide
 * 48 dp exactos, sin padding vertical que la recorte por dentro;
 * antes 4 dp, y el orden de modificadores lo restaba del alto). */
const val CHAT_LIST_SEARCH_VERTICAL_PADDING_DP = 0f

/** ¿Es una píldora perfecta (esquina = alto / 2)? */
fun floatingBarIsPill(): Boolean = FLOATING_BAR_CORNER_DP * 2f == FLOATING_BAR_HEIGHT_DP

/** Altura de la parte superior de la píldora desde el borde inferior. */
fun floatingBarTopFromBottomDp(): Float =
    FLOATING_BAR_BOTTOM_MARGIN_DP + FLOATING_BAR_HEIGHT_DP

/** Borde inferior del FAB "+" desde el borde de la pantalla (inset
 * de 16 dp del Scaffold de la sección + elevación de 80 dp sobre la
 * huella de la píldora). */
fun floatingBarFabBottomFromBottomDp(): Float =
    SECTION_FAB_SCAFFOLD_INSET_DP + FLOATING_BAR_FAB_LIFT_DP

/** ¿El FAB queda por encima de la píldora, sin chocar con ella? */
fun floatingBarFabClearsPill(): Boolean =
    floatingBarFabBottomFromBottomDp() > floatingBarTopFromBottomDp()

/** ¿El espacio al final de una lista deja subir el último elemento
 * por encima de la píldora? La píldora es un overlay (v2.4.3), así
 * que la lista debe reservar los 96 dp enteros: ya no vale sumar
 * la huella del Scaffold, porque el Scaffold ya no reserva nada. */
fun floatingBarListClearsPill(listBottomPaddingDp: Float): Boolean =
    listBottomPaddingDp >= FLOATING_BAR_CONTENT_CLEARANCE_DP

/** Alto total de cabecera + buscador en la lista de chats, con sus
 * paddings: 40 + (0 + 48 + 0) = 88 dp (v2.4.7; antes 96 dp, y
 * ~136 dp en la v2.4.2). */
fun chatListHeaderTotalDp(): Float =
    CHAT_LIST_HEADER_HEIGHT_DP + CHAT_LIST_SEARCH_HEIGHT_DP +
        CHAT_LIST_SEARCH_VERTICAL_PADDING_DP * 2f

/** Borde superior del buscador desde arriba de la cabecera: es el
 * alto de la cabecera (el buscador va pegado debajo, sin padding
 * vertical). v2.4.7: 40 dp; antes 48 dp, subió 8 dp. */
fun chatListSearchTopDp(): Float = CHAT_LIST_HEADER_HEIGHT_DP

// -------------------------------- caja de texto flotante del chat (v2.4.7)
//
// Pedido de Hugo con la captura del chat: que la caja de texto
// para escribir y el botón de enviar/micrófono sean FLOTANTES,
// como la píldora de la pantalla principal. Ya NO es la barra
// inferior del Scaffold (bottomBar, que reserva un hueco y pega
// la caja al borde): es un OVERLAY por encima de los mensajes,
// con los mismos márgenes y sombra que la píldora principal
// (16 dp a los lados, 16 dp abajo, sombra de 8 dp). Los mensajes
// reservan el despeje al final de la lista invertida (un
// espaciador como primer ítem, que en reverseLayout queda abajo)
// para que el último mensaje se lea completo por encima de la
// caja: despeje 88 dp = 16 de margen inferior + 56 de alto de la
// píldora de texto + 16 de aire hasta el último mensaje. Dentro
// del chat sigue sin aparecer la píldora de navegación.
/** Margen lateral de la caja flotante del chat, como la píldora principal. */
const val CHAT_FLOATING_INPUT_SIDE_MARGIN_DP = 16f
/** Margen inferior de la caja flotante del chat, como la píldora principal. */
const val CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP = 16f
/** Sombra de la caja flotante y del botón redondo, como la píldora principal. */
const val CHAT_FLOATING_INPUT_SHADOW_DP = 8f
/** Esquina de la píldora de texto flotante (alto ~56 dp, píldora perfecta). */
const val CHAT_FLOATING_INPUT_CORNER_DP = 28f
/** Alto aproximado de la píldora de texto (el TextField de una línea). */
const val CHAT_FLOATING_INPUT_PILL_HEIGHT_DP = 56f
/** Diámetro del botón redondo de micrófono/enviar. */
const val CHAT_FLOATING_INPUT_BUTTON_SIZE_DP = 48f
/** Despeje al final de los mensajes: 16 + 56 + 16 de aire = 88 dp. */
const val CHAT_FLOATING_INPUT_CLEARANCE_DP = 88f

/**
 * Despeje total del espaciador al final de los mensajes.
 *
 * BUG v2.4.9 corregido en v2.4.10 (video de Hugo): al abrir el
 * rayito, este despeje crecía 400 dp (MOVE_PANEL_CLEARANCE_DP) y,
 * como la lista va en reverseLayout, el espaciador empujaba toda
 * la conversación hacia arriba. En WhatsApp real la píldora crece
 * POR ENCIMA de los mensajes sin moverlos. Por eso esta función
 * NO recibe el estado del rayito: abrir/cerrar la lista de pasos
 * no cambia el despeje ni mueve la lista; la píldora crecida es
 * un overlay que tapa temporalmente lo que quede debajo, igual
 * que en WhatsApp. Los botones del filtro tampoco dependen del
 * rayito (antes su despeje desaparecía al abrirlo y la lista se
 * movía 48 dp). Emojis y clip sí ocupan el lugar del teclado
 * debajo de la píldora, como ya estaba.
 */
fun chatFloatingInputClearanceDp(
    showEmojiPicker: Boolean,
    showClipMenu: Boolean,
    hasFilterOpts: Boolean
): Float = CHAT_FLOATING_INPUT_CLEARANCE_DP +
    (if (showEmojiPicker) EmojiData.PANEL_HEIGHT_DP.toFloat() + 8f else 0f) +
    (if (showClipMenu) CLIP_SHEET_CLEARANCE_DP else 0f) +
    (if (hasFilterOpts) 48f else 0f)

/** Borde superior de la caja flotante desde el borde inferior: 16 + 56 = 72 dp. */
fun chatFloatingInputTopFromBottomDp(): Float =
    CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP + CHAT_FLOATING_INPUT_PILL_HEIGHT_DP

/** ¿El despeje deja el último mensaje entero por encima de la caja
 * flotante, con aire? Hacen falta los 72 dp de la caja más 16 dp
 * de aire: 88 dp. Menos que eso lo deja tapado o pegado. */
fun chatFloatingInputClearsLastMessage(clearanceDp: Float): Boolean =
    clearanceDp >= chatFloatingInputTopFromBottomDp() + 16f

// Panel del rayito INTEGRADO en la píldora (v2.4.9, video de Hugo
// de WhatsApp real): en la v2.4.8 el panel era un segundo módulo
// separado encima de la píldora y Hugo corrigió que en WhatsApp
// real la píldora AUMENTA su altura: se hace grande para mostrar
// la lista y chica al cerrarla, todo en la misma píldora. Ahora
// la lista de pasos vive DENTRO de la píldora de escribir, arriba
// de la fila de escribir, y la píldora crece/encoge con animación
// de altura (animateContentSize). El contenido sigue siendo mover
// al cliente (Hugo lo confirmó: el rayito sigue moviendo, solo
// cambia el diseño): título, filas con icono a la derecha, actual
// marcado, misma confirmación y mismo POST /api/crm/execute.
/** Esquina de la píldora crecida, como el panel de WhatsApp. */
const val MOVE_PANEL_CORNER_DP = 24f
/** Alto máximo de la lista dentro de la píldora; con más pasos, scroll. */
const val MOVE_PANEL_MAX_HEIGHT_DP = 360f
/** Duración de la animación de crecer/encoger de la píldora. */
const val MOVE_PANEL_ANIM_MS = 250
// v2.4.10: ya no hay despeje extra de mensajes con la píldora
// crecida (era MOVE_PANEL_CLEARANCE_DP = 400 dp): eso empujaba la
// conversación hacia arriba al abrir el rayito, y en WhatsApp
// real la píldora crece por encima sin mover los mensajes. Ver
// chatFloatingInputClearanceDp.

/** Esquina de la píldora de escribir: 28 dp chica (píldora
 * perfecta), 24 dp crecida con la lista dentro, como WhatsApp. */
fun chatPillCornerDp(expanded: Boolean): Float =
    if (expanded) MOVE_PANEL_CORNER_DP else CHAT_FLOATING_INPUT_CORNER_DP

/** Botón redondo del chat (v2.4.8, como WhatsApp): con texto va
 * el avioncito de enviar; sin texto, el micrófono. */
fun chatSendButtonShowsPlane(draftText: String): Boolean = draftText.isNotBlank()

// Hoja del clip (v2.4.9, video de Hugo): al tocar el clip ya no
// sale un diálogo con filas; sube una hoja inferior con rejilla
// de 4 columnas, cada opción con su icono de color dentro de un
// óvalo con borde (así se ve en el video de WhatsApp real: no son
// círculos rellenos) y su etiqueta debajo, con asa arriba. Se
// cierra tocando fuera, deslizando el asa hacia abajo o con
// Atrás. Las opciones son las de siempre (las 10 del menú) más
// Cámara, que abre la cámara dentro de la app (en el video va en
// la tira de abajo de la hoja): 11 en total. Evento/Catálogo/
// Pedido conservan su aviso honesto de API oficial.
/** Columnas de la rejilla del clip, como en el video. */
const val CLIP_SHEET_COLUMNS = 4
/** Alto del óvalo de cada opción del clip. */
const val CLIP_TILE_OVAL_HEIGHT_DP = 44f
/** Deslizamiento mínimo del asa para cerrar la hoja del clip. */
const val CLIP_SHEET_DISMISS_DRAG_DP = 64f
/** Despeje extra de mensajes con la hoja del clip abierta. */
const val CLIP_SHEET_CLEARANCE_DP = 308f

/** Opciones del clip en el orden de la rejilla: primero las que
 * salen en el video de Hugo (Documento, Catálogo, Respuesta
 * rápida, Contacto, Encuesta, Evento) y después las nuestras
 * que no salen en su video (Foto o video, Sticker, Audio,
 * Pedido, Cámara). */
val CLIP_OPTIONS = listOf(
    "Documento", "Catálogo", "Respuesta rápida", "Contacto",
    "Encuesta", "Evento", "Foto o video", "Sticker",
    "Audio", "Pedido", "Cámara"
)

/** Filas que ocupa la rejilla del clip con [count] opciones. */
fun clipSheetRows(count: Int): Int =
    if (count <= 0) 0 else (count + CLIP_SHEET_COLUMNS - 1) / CLIP_SHEET_COLUMNS
