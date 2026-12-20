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

/**
 * Regreso nivel por nivel (v2.6.2, bug de Hugo): el gesto/botón
 * atrás cerraba la app desde cualquier subsección porque solo el
 * chat tenía BackHandler. La pila es: lo abierto encima (diálogo,
 * cámara, clip, emojis, rayito, buscador, editor desplegado) ->
 * subsección (p. ej. un ajuste de Configuración, un nivel de
 * Flujo, la tarjeta de Agenda) -> sección/pantalla padre ->
 * lista principal de chats (raíz). Solo en la raíz, sin nada
 * encima, atrás sale de la app (EXIT = sin BackHandler).
 */
enum class BackAction { CLOSE_OVERLAY, CLOSE_SUBSECTION, GO_PARENT, EXIT }

fun resolveBackAction(
    overlayOpen: Boolean,
    subsectionOpen: Boolean,
    hasParent: Boolean
): BackAction = when {
    overlayOpen -> BackAction.CLOSE_OVERLAY
    subsectionOpen -> BackAction.CLOSE_SUBSECTION
    hasParent -> BackAction.GO_PARENT
    else -> BackAction.EXIT
}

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

/** Opcion de un menu interactivo del bot (extra.interactive). */
data class InteractiveOption(val id: String?, val label: String)

/**
 * Menu interactivo tal como lo guarda el bot en extra.interactive
 * (messageSender.js / client.js) y messageRowToObject esparce en el
 * mensaje: {kind, body, footer, buttonText?, options:[{id,label}],
 * selectedId?, selectedLabel?}. Es lo que el cliente ve como filas
 * seleccionables en WhatsApp real y lo que el panel de escritorio ya
 * pinta (chatWindow.js resolveInteractiveMenu); la app no lo leia y
 * pintaba el texto numerado de respaldo.
 */
data class InteractiveMenu(
    val kind: String,
    val body: String,
    val footer: String,
    val buttonText: String?,
    val options: List<InteractiveOption>,
    val selectedId: String? = null,
    val selectedLabel: String? = null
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
    val status: Int,
    // Extras que el bot guarda en `extra` y messageRowToObject
    // esparce en el mensaje (v2.5.8): nombre real del documento,
    // contacto y encuesta. Sin ellos la app solo tenia la etiqueta
    // sintetica del texto y la pintaba como si fuera contenido.
    val fileName: String? = null,
    val contactName: String? = null,
    val contactPhone: String? = null,
    val pollQuestion: String? = null,
    val pollOptions: List<String> = emptyList(),
    // Solo la burbuja optimista de un audio propio lo trae (los
    // segundos grabados); el bot no entrega duracion.
    val durationSeconds: Int? = null,
    // Menu interactivo del bot (v2.5.9): metadatos extra.interactive
    // tal como llegan en el historial/API. interactivePresent
    // distingue "el bot dijo que NO es menu" (interactive: null
    // explicito en mensajes propios nuevos) de "mensaje viejo sin
    // metadatos" (solo texto numerado): igual que el panel, el
    // parseo del texto legacy solo aplica sin metadatos.
    val interactive: InteractiveMenu? = null,
    val interactivePresent: Boolean = false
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

    /** Tipo de media para pintar la burbuja (v2.5.8). */
    val mediaKind: String get() = Models.mediaKind(type, safeMediaUrl)

    /**
     * Pie REAL del mensaje (v2.5.8, captura de Hugo): si el bot
     * guardo su etiqueta sintetica porque no habia pie, el pie es
     * vacio y NO se pinta nada debajo de la foto. Solo se pinta el
     * texto que el cliente/Hugo escribio de verdad.
     * Ver Models.mediaCaption.
     */
    val caption: String get() = Models.mediaCaption(safeText, type, safeMediaUrl)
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
     * Etiquetas sinteticas que el BOT guarda en `text` cuando la
     * media no trae pie (client.js: audio, sticker, video, imagen,
     * documento y multimedia con su emoji delante; messageSender.js
     * repite las de audio/imagen al enviar). Son marca interna para
     * la lista, NO contenido: el panel de escritorio ya las borra
     * antes de pintar (chatWindow.js) y la app no lo hacia: por eso
     * la foto de Hugo llevaba la etiqueta de imagen debajo, texto
     * que el nunca escribio (v2.5.8). Se comparan con escapes para
     * que el grep de "cero emojis como icono" no las confunda: aqui
     * el emoji es un dato del bot, no un icono de la interfaz.
     */
    val BOT_MEDIA_PLACEHOLDERS = setOf(
        "\uD83C\uDFB5 Audio",
        "\uD83D\uDC7E Sticker",
        "\uD83C\uDFA5 Video",
        "\uD83D\uDCF7 Imagen",
        "\uD83D\uDCC4 Documento",
        "\uD83D\uDCCE Multimedia",
        "\uD83D\uDC64 Contacto",
        "\uD83D\uDCCA Encuesta"
    )

    /** true si [text] es solo una etiqueta sintetica del bot. */
    fun isBotMediaPlaceholder(text: String?): Boolean =
        text?.trim() in BOT_MEDIA_PLACEHOLDERS

    /**
     * Pie que se pinta en la burbuja: el texto real, o "" si es la
     * etiqueta sintetica del bot. En documento/contacto/encuesta el
     * texto tambien es marca (nombre de archivo, nombre con emoji o
     * la pregunta): eso va en su tarjeta, no como pie suelto, igual
     * que en el panel de escritorio. Un mensaje de texto normal
     * nunca se toca, aunque diga "Imagen".
     */
    fun mediaCaption(text: String?, type: String?, mediaUrl: String?): String {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return ""
        val kind = mediaKind(type, mediaUrl)
        if (kind == "text") return text ?: ""
        if (isBotMediaPlaceholder(t)) return ""
        if (kind == "document" || kind == "contact" || kind == "poll") return ""
        return text ?: ""
    }

    /**
     * Menu de un mensaje viejo sin metadatos (v2.5.9, mismo patron
     * que parseLegacyInteractiveMenu del panel): el bot guardaba el
     * texto legible numerado al final, "1\uFE0F\u20E3 *Etiqueta*"
     * en orden 1..n (maximo 10), a veces con la frase de tocar una
     * opcion. Sin ese patron exacto al final no hay menu: un texto
     * normal con numeros no se convierte.
     */
    fun parseLegacyInteractiveMenu(text: String?): InteractiveMenu? {
        val lines = (text ?: "").split("\n")
        val options = mutableListOf<InteractiveOption>()
        val nums = mutableListOf<Int>()
        var i = lines.size - 1
        val re = Regex("^(\\d+)\\uFE0F\\u20E3 \\*(.+)\\*$")
        while (i >= 0) {
            val match = re.matchEntire(lines[i]) ?: break
            nums.add(0, match.groupValues[1].toIntOrNull() ?: return null)
            options.add(0, InteractiveOption(null, match.groupValues[2]))
            i--
        }
        if (options.isEmpty() || options.size > 10) return null
        if (!nums.withIndex().all { (idx, n) -> n == idx + 1 }) return null
        val body = lines.subList(0, i + 1)
            .filter { it.trim() != "\uD83D\uDC47 Toca una opción" }
            .joinToString("\n").trim()
        if (body.isEmpty()) return null
        val kind = if (options.size <= 3) "buttons" else "list"
        return InteractiveMenu(
            kind = kind, body = body, footer = "Selecciona una opción",
            buttonText = if (kind == "list") "Ver opciones" else null,
            options = options
        )
    }

    /**
     * Menu que se pinta en la burbuja (v2.5.9, como el panel):
     * solo mensajes propios no borrados; con metadatos manda el
     * metadato (null explicito = no es menu, no se parsea el
     * respaldo numerado); sin metadatos se parsea el texto legacy.
     */
    fun resolveInteractiveMenu(msg: ChatMessage): InteractiveMenu? {
        if (!msg.fromMe || msg.deleted) return null
        if (msg.interactivePresent) {
            val meta = msg.interactive ?: return null
            return if (meta.options.isNotEmpty()) meta else null
        }
        return parseLegacyInteractiveMenu(msg.safeText)
    }

    /** true si esa opcion es la que el cliente ya toco. */
    fun interactiveOptionTapped(menu: InteractiveMenu, opt: InteractiveOption): Boolean =
        (menu.selectedId != null && opt.id != null && menu.selectedId == opt.id) ||
            (menu.selectedLabel != null && menu.selectedLabel == opt.label)

    /**
     * Texto de WhatsApp sin los simbolos de formato (*negrita*,
     * _cursiva_, ~tachado~): en el chat real se ven como formato,
     * no como asteriscos. Solo se quita el par que envuelve texto.
     */
    fun plainWaText(text: String): String =
        text.replace(Regex("\\*([^*\\n]+)\\*"), "$1")
            .replace(Regex("_([^_\\n]+)_"), "$1")
            .replace(Regex("~([^~\\n]+)~"), "$1")

    /**
     * Tipo de media de la burbuja: manda `type` del bot; sin tipo
     * util se decide por la extension, como el panel. "text" si no
     * hay media que pintar.
     */
    fun mediaKind(type: String?, mediaUrl: String?): String {
        when (type?.lowercase()?.trim()) {
            "image", "video", "audio", "document", "contact", "poll", "sticker" ->
                return type.lowercase().trim()
        }
        val lower = mediaUrl?.lowercase().orEmpty()
        if (lower.isEmpty()) return "text"
        return when {
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".gif") -> "image"
            lower.endsWith(".webp") -> "sticker"
            lower.endsWith(".mp4") || lower.endsWith(".mov") ||
                lower.endsWith(".webm") -> "video"
            lower.endsWith(".ogg") || lower.endsWith(".mp3") ||
                lower.endsWith(".opus") || lower.endsWith(".m4a") ||
                lower.endsWith(".aac") || lower.endsWith(".wav") -> "audio"
            else -> "document"
        }
    }

    /**
     * Alturas (0..1) de la onda del audio, como WhatsApp real: el
     * bot no entrega la onda, asi que se deriva del id del mensaje
     * (estable entre recomposiciones y al reabrir el chat, nunca
     * aleatoria en cada pintado). La duracion y el avance si son
     * reales (MediaPlayer).
     */
    fun audioWaveform(seed: String, bars: Int = AUDIO_WAVEFORM_BARS): List<Float> {
        var h = 2166136261L
        for (c in seed) {
            h = (h xor c.code.toLong()) * 16777619L
            h = h and 0xFFFFFFFFL
        }
        return List(bars) {
            h = (h * 1103515245L + 12345L) and 0x7FFFFFFFL
            0.25f + ((h % 1000L) / 1000f) * 0.75f
        }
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
        // v2.4.12: márgenes laterales de 8 dp por lado (antes 16),
        // botón redondo de 52 dp (antes 48) y 8 dp de hueco entre
        // píldora y botón. La fórmula vieja restaba 16 dp en total
        // de márgenes cuando eran 32: sobreestimaba el ancho.
        val pillWidth = screenWidthDp -
            2f * CHAT_FLOATING_INPUT_SIDE_MARGIN_DP -
            chatInputButtonSizeDp(screenWidthDp) - 8f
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
     *
     * v2.4.12 (Hugo): también por el PASO ACTUAL del cliente. Si
     * escribe el nombre del paso en el buscador, aparecen los chats
     * que están en ese paso; antes no aparecían porque el paso no
     * se comparaba. El id del paso trae guiones bajos
     * (MENU_PRINCIPAL): se comparan como espacios en los dos lados,
     * así "menu principal" y "MENU_PRINCIPAL" encuentran lo mismo.
     */
    fun filterChats(chats: List<ChatUser>, query: String): List<ChatUser> =
        filterChatIndex(chatSearchIndex(chats), query)

    /**
     * Entrada del índice del buscador (v2.4.13): los textos del chat
     * ya normalizados (sin acentos, minúsculas, paso con espacios,
     * teléfono solo dígitos), calculados UNA vez por lista y no en
     * cada tecla.
     */
    data class ChatSearchEntry(
        val chat: ChatUser,
        val foldedName: String,
        val foldedLastMessage: String,
        val foldedStep: String?,
        val phoneDigits: String
    )

    /**
     * Índice del buscador de chats (v2.4.13, optimización pedida
     * por Hugo: "busca por letra escrita y eso gasta recursos y se
     * mira lento"). Antes, filterChats normalizaba nombre, último
     * mensaje y paso de CADA chat en CADA tecla (Normalizer + un
     * Regex compilado de nuevo en cada foldSearch), y la lista lo
     * llamaba en cada recomposición sin remember. Medido en JVM con
     * 2.000 chats tecleando "menu principal" (14 teclas): ~106 ms
     * de filtrado por tecleo completo. Ahora la normalización se
     * hace una sola vez al construir el índice (la lista lo guarda
     * con remember(store.chats)) y cada tecla solo compara cadenas
     * ya listas; además la lista espera una pausa corta tras dejar
     * de escribir antes de filtrar (SEARCH_DEBOUNCE_MS).
     */
    fun chatSearchIndex(chats: List<ChatUser>): List<ChatSearchEntry> =
        chats.map { chat ->
            ChatSearchEntry(
                chat = chat,
                foldedName = foldSearch(chat.displayName),
                foldedLastMessage = foldSearch(chat.lastMessage),
                foldedStep = chat.currentStep?.let { foldSearch(it).replace('_', ' ') },
                phoneDigits = chat.phone.filter { it.isDigit() }
            )
        }

    /** Filtra el índice ya normalizado: mismo resultado que filterChats. */
    fun filterChatIndex(index: List<ChatSearchEntry>, query: String): List<ChatUser> {
        val q = foldSearch(query)
        if (q.isEmpty()) return index.map { it.chat }
        val qDigits = q.filter { it.isDigit() }
        val qStep = q.replace('_', ' ')
        return index.filter { entry ->
            entry.foldedName.contains(q) ||
                (qDigits.isNotEmpty() && entry.phoneDigits.contains(qDigits)) ||
                entry.foldedLastMessage.contains(q) ||
                (entry.foldedStep != null && entry.foldedStep.contains(qStep))
        }.map { it.chat }
    }

    /**
     * Pausa tras dejar de escribir antes de filtrar la lista
     * (v2.4.13): teclear rápido ya no filtra en cada tecla; al
     * parar, el resultado sale en 150 ms y se sigue sintiendo
     * inmediato. Borrar la consulta filtra al instante (sin
     * espera), para que la lista completa vuelva sin tardanza.
     */
    const val SEARCH_DEBOUNCE_MS = 150L

    /** Marcas diacríticas tras NFD; compilado una vez, no por llamada. */
    private val DIACRITICS_REGEX = Regex("\\p{M}+")

    /** Minúsculas sin acentos, para comparar en el buscador. */
    fun foldSearch(value: String): String {
        // Vía rápida ASCII: sin acentos que quitar, no hace falta
        // pasar por Normalizer (la mayoría de pasos/teléfonos).
        val needsFold = value.any { it.code > 127 }
        val folded = if (needsFold) {
            java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replace(DIACRITICS_REGEX, "")
        } else {
            value
        }
        return folded.lowercase(java.util.Locale("es", "MX")).trim()
    }

    // ------------------- respuestas rápidas con "/" (v2.4.12)
    // Como el panel de escritorio (public/js/chat/chatInput.js,
    // quickQuery / insertQuickSlash / handleQuickSend, leído sin
    // tocarlo): la diagonal al inicio o tras un espacio, seguida de
    // letras/dígitos/guion bajo hasta el cursor, despliega la lista
    // de pasos filtrada por lo que sigue a la "/". El rayito pinta
    // la "/" en la caja (con un espacio antes si el cursor está
    // pegado a otra palabra) y al ocultarlo la diagonal desaparece.
    // Diferencia con escritorio al elegir: allá confirmQuickStep
    // borra TODA la caja; aquí solo se quita el token "/paso" y se
    // conserva el mensaje que ya estuviera escrito antes, como
    // pidió Hugo. Un "/paso" nunca se manda como texto al cliente.

    /** Diagonal activa: texto tras la "/" y dónde empieza/acaba el token. */
    data class QuickSlash(val query: String, val slashIndex: Int, val tokenEnd: Int)

    /**
     * La diagonal que dispara la lista, o null si no hay ninguna
     * activa antes del cursor. Misma regla que quickQuery() del
     * panel: /(?:^|\s)\/([A-Za-z0-9_]*)$/ sobre el texto hasta el
     * cursor.
     */
    fun quickSlashQuery(text: String, cursor: Int): QuickSlash? {
        val safeCursor = cursor.coerceIn(0, text.length)
        val before = text.substring(0, safeCursor)
        val m = Regex("""(?:^|\s)/([A-Za-z0-9_]*)$""").find(before) ?: return null
        val query = m.groupValues[1]
        return QuickSlash(
            query = query,
            slashIndex = safeCursor - query.length - 1,
            tokenEnd = safeCursor
        )
    }

    /**
     * Pinta la "/" en la caja como insertQuickSlash() del panel:
     * con un espacio antes si el cursor está pegado a otra palabra,
     * reemplazando la selección. Devuelve texto y cursor nuevo.
     * Si ya hay una diagonal activa no pinta otra.
     */
    fun insertQuickSlash(text: String, selStart: Int, selEnd: Int): Pair<String, Int> {
        if (quickSlashQuery(text, selStart) != null) return text to selStart
        val start = selStart.coerceIn(0, text.length)
        val end = selEnd.coerceIn(start, text.length)
        val before = text.substring(0, start)
        val slash = if (before.isNotEmpty() && !before.last().isWhitespace()) " /" else "/"
        val newText = before + slash + text.substring(end)
        return newText to (start + slash.length)
    }

    /**
     * Quita el token "/consulta" activo (y el espacio que lo separa
     * del mensaje anterior, si lo hay), conservando el resto del
     * borrador. Devuelve texto y cursor nuevo. Sin diagonal activa,
     * devuelve el texto tal cual.
     */
    fun removeQuickSlash(text: String, cursor: Int): Pair<String, Int> {
        val slash = quickSlashQuery(text, cursor) ?: return text to cursor
        var from = slash.slashIndex
        if (from > 0 && text[from - 1] == ' ') from -= 1
        val newText = text.substring(0, from) + text.substring(slash.tokenEnd)
        return newText to from
    }

    /**
     * Pasos que coinciden con lo escrito tras la "/": el id del
     * paso contiene la consulta, sin acentos ni mayúsculas y con
     * guiones bajos como espacios ("menu" y "menu principal"
     * encuentran MENU_PRINCIPAL). Consulta vacía: todos, en el
     * orden que traigan (el lineal del cajón de flujo).
     */
    fun filterStepIds(stepIds: List<String>, query: String): List<String> {
        val q = foldSearch(query).replace('_', ' ')
        if (q.isEmpty()) return stepIds
        return stepIds.filter {
            foldSearch(it).replace('_', ' ').contains(q)
        }
    }

    /** Resultado de intentar enviar un texto que puede ser "/paso". */
    data class QuickSend(val handled: Boolean, val stepId: String?, val error: String?)

    /**
     * Como handleQuickSend() del panel: un "/paso" nunca llega al
     * cliente como texto. Solo "/" no envía nada (la lista ya está
     * abierta); "/paso" exacto o con una sola coincidencia mueve a
     * ese paso; con varias, al primero de la lista filtrada (el
     * resaltado en escritorio); con texto extra o paso inexistente,
     * error claro. Sin diagonal, handled=false y se envía normal.
     */
    fun resolveQuickSlashSend(text: String, stepIds: List<String>): QuickSend {
        val trimmed = text.trim()
        if (trimmed == "/") return QuickSend(handled = true, stepId = null, error = null)
        val m = Regex("""(?:^|\s)/(\S+)""").find(text)
            ?: return QuickSend(handled = false, stepId = null, error = null)
        val token = m.groupValues[1]
        if (trimmed != "/$token") {
            return QuickSend(
                handled = true, stepId = null,
                error = "Para mandar al cliente a un paso, escribe solo /PASO, sin texto extra"
            )
        }
        val exact = stepIds.firstOrNull { it.equals(token, ignoreCase = true) }
        if (exact != null) return QuickSend(handled = true, stepId = exact, error = null)
        val matches = filterStepIds(stepIds, token)
        if (matches.isNotEmpty()) {
            return QuickSend(handled = true, stepId = matches.first(), error = null)
        }
        return QuickSend(
            handled = true, stepId = null,
            error = "No existe el paso \"/$token\""
        )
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
        // v2.4.14: history.nombre manda sobre el nombre guardado,
        // como en escritorio (main.js: savedName sale primero de
        // history.nombre). Si el cliente vuelve a dar su nombre, el
        // bot reemplaza history.nombre y la app debe mostrar el
        // nuevo, no el viejo que traía chat.name.
        val candidates = listOf(
            chat.history["nombre"] ?: "",
            chat.name,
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
            status = json.optInt("status", 1),
            fileName = optStr(json, "fileName"),
            contactName = optStr(json, "contactName"),
            contactPhone = optStr(json, "contactPhone"),
            pollQuestion = optStr(json, "pollQuestion"),
            pollOptions = run {
                val arr = json.optJSONArray("pollOptions")
                if (arr == null) emptyList()
                else (0 until arr.length()).mapNotNull { i ->
                    nullSafe(arr.optString(i, ""))
                }
            },
            interactive = parseInteractiveMenu(json.optJSONObject("interactive")),
            interactivePresent = json.has("interactive")
        )
    }

    /** extra.interactive del bot, tal cual; null si no viene o no trae opciones. */
    fun parseInteractiveMenu(json: JSONObject?): InteractiveMenu? {
        if (json == null) return null
        val arr = json.optJSONArray("options") ?: return null
        val options = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val label = optStr(o, "label") ?: return@mapNotNull null
            InteractiveOption(optStr(o, "id"), label)
        }
        if (options.isEmpty()) return null
        return InteractiveMenu(
            kind = optStr(json, "kind") ?: if (options.size <= 3) "buttons" else "list",
            body = optStrOrEmpty(json, "body"),
            footer = optStr(json, "footer") ?: "Selecciona una opción",
            buttonText = optStr(json, "buttonText"),
            options = options,
            selectedId = optStr(json, "selectedId"),
            selectedLabel = optStr(json, "selectedLabel")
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

    // v2.5.6: avatar como WhatsApp real (captura de Hugo): circulo
    // pastel con la silueta de persona en tono oscuro del mismo
    // color, sin iniciales. Pares fondo/monito por indice estable.
    val AVATAR_PASTEL_COLORS = listOf(
        0xFFCBF2EF, 0xFFD2E8FF, 0xFFCAEBFA, 0xFFE7E0FF,
        0xFFFFD8E4, 0xFFD3E8D2, 0xFFFFE8C2, 0xFFE8DEF8
    )
    val AVATAR_PERSON_COLORS = listOf(
        0xFF036B64, 0xFF0B57D0, 0xFF0277BD, 0xFF6750A4,
        0xFFC2185B, 0xFF2E7D32, 0xFFB26A00, 0xFF7B1FA2
    )
    val AVATAR_COLORS = AVATAR_PASTEL_COLORS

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
// v2.5.6: medido de nuevo en la captura de Instagram de Hugo
// (945 px de ancho, mismo telefono): pildora 861x146 px, margenes
// laterales 42 px, borde inferior a 40 px del borde de pantalla,
// icono ~57 px, ovalo del seleccionado ~164x94 px. La v2.5.5 uso
// 116 px de alto y en su telefono se miro muy chiquita. Ahora todo
// es PROPORCION del ancho de pantalla, no dp fijo: a 360 dp queda
// 328x55,6 dp con lados de 16 dp y hueco inferior total de 15,2 dp;
// a 411 dp, 374,5x63,5 dp, lados 18,3 dp, hueco 17,4 dp.
const val FLOATING_BAR_WIDTH_FRACTION = 861f / 945f
const val FLOATING_BAR_HEIGHT_FRACTION = 146f / 945f
const val FLOATING_BAR_SIDE_MARGIN_FRACTION = 42f / 945f
const val FLOATING_BAR_BOTTOM_GAP_FRACTION = 40f / 945f
const val FLOATING_BAR_OVAL_WIDTH_FRACTION = 164f / 945f
const val FLOATING_BAR_OVAL_HEIGHT_FRACTION = 94f / 945f
const val FLOATING_BAR_ICON_FRACTION = 57f / 945f
fun floatingBarHeightDp(screenWidthDp: Float): Float = screenWidthDp * FLOATING_BAR_HEIGHT_FRACTION
fun floatingBarWidthDp(screenWidthDp: Float): Float = screenWidthDp * FLOATING_BAR_WIDTH_FRACTION
fun floatingBarSideMarginDp(screenWidthDp: Float): Float = screenWidthDp * FLOATING_BAR_SIDE_MARGIN_FRACTION
fun floatingBarBottomGapDp(screenWidthDp: Float): Float = screenWidthDp * FLOATING_BAR_BOTTOM_GAP_FRACTION
fun floatingBarOvalWidthDp(screenWidthDp: Float): Float = screenWidthDp * FLOATING_BAR_OVAL_WIDTH_FRACTION
fun floatingBarOvalHeightDp(screenWidthDp: Float): Float = screenWidthDp * FLOATING_BAR_OVAL_HEIGHT_FRACTION
fun floatingBarIconDp(screenWidthDp: Float): Float = screenWidthDp * FLOATING_BAR_ICON_FRACTION
// Valores de referencia a 360 dp (compatibilidad con pruebas viejas)
const val FLOATING_BAR_HEIGHT_DP = 360f * 146f / 945f
const val FLOATING_BAR_CORNER_DP = FLOATING_BAR_HEIGHT_DP / 2f
const val FLOATING_BAR_SIDE_MARGIN_DP = 16f
// v2.5.7 (captura de Hugo): la pildora principal quedaba muy
// abajo, montada sobre el indicador de gestos, porque al hueco
// de Instagram se le restaba el inset de navegacion. El hueco
// medido (40 px en 945) YA es la distancia al borde de pantalla:
// no se le resta nada. A 360 dp son 15,2 dp; a 411 dp, 17,4 dp.
const val FLOATING_BAR_BOTTOM_MARGIN_DP = 360f * 40f / 945f
/** Padding inferior real de la pildora principal: el hueco de
 * Instagram tal cual, sin restar el inset de gestos (v2.5.7). */
fun floatingBarBottomPadDp(screenWidthDp: Float): Float =
    floatingBarBottomGapDp(screenWidthDp)
const val FLOATING_BAR_ICON_SIZE_DP = 360f * 57f / 945f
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
const val FLOATING_BAR_FOOTPRINT_DP = 360f * 186f / 945f // alto + hueco inferior a 360 dp (v2.5.6)
/** Hasta dónde debe poder subir el último elemento (16 dp por encima de la píldora). */
const val FLOATING_BAR_CONTENT_CLEARANCE_DP = 411f * 186f / 945f + 16f // huella a 411 dp + 16 de aire: el ultimo chat no queda tapado
/** Espacio al final de las listas sin FAB (Chats, Configuración):
 * los 96 dp enteros del despeje, porque la píldora ya es un
 * overlay y ningún Scaffold reserva hueco abajo (v2.4.3). */
const val FLOATING_BAR_LIST_BOTTOM_PADDING_DP = FLOATING_BAR_CONTENT_CLEARANCE_DP
/** Inset por defecto del FAB dentro del Scaffold de su sección (16 dp del borde inferior). */
const val SECTION_FAB_SCAFFOLD_INSET_DP = 16f
/** Elevación del FAB "+" sobre su posición normal: la huella de la
 * píldora (80 dp), para que su base quede 16 dp por encima de
 * ella (v2.4.3). */
const val FLOATING_BAR_FAB_LIFT_DP = 411f * 186f / 945f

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
/** Padding vertical del buscador (v2.4.12: 8 dp arriba y abajo,
 * FUERA de la píldora: es margen entre la cabecera y la píldora y
 * entre la píldora y el primer chat. Bug visual que reportó Hugo:
 * con 0 dp la píldora iba pegada a la cabecera y al primer chat, y
 * al hacer scroll el primer chat se veía recortado contra el borde
 * inferior de la píldora, como si lo tapara. La píldora sigue
 * midiendo 48 dp exactos: el padding va antes del alto en los
 * modificadores y no se resta de dentro, como pasaba en la v2.4.3). */
const val CHAT_LIST_SEARCH_VERTICAL_PADDING_DP = 8f

/** ¿Es una píldora perfecta (esquina = alto / 2)? */
fun floatingBarIsPill(): Boolean = FLOATING_BAR_CORNER_DP * 2f == FLOATING_BAR_HEIGHT_DP

/** Altura de la parte superior de la píldora desde el borde inferior. */
fun floatingBarTopFromBottomDp(screenWidthDp: Float = 360f): Float =
    floatingBarBottomGapDp(screenWidthDp) + floatingBarHeightDp(screenWidthDp)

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
 * paddings: 40 + (8 + 48 + 8) = 104 dp (v2.4.12, con el aire del
 * bug visual; 88 dp en la v2.4.7, 96 dp antes, ~136 dp en la
 * v2.4.2). */
fun chatListHeaderTotalDp(): Float =
    CHAT_LIST_HEADER_HEIGHT_DP + CHAT_LIST_SEARCH_HEIGHT_DP +
        CHAT_LIST_SEARCH_VERTICAL_PADDING_DP * 2f

/** Borde superior del buscador desde arriba de la cabecera:
 * cabecera (40 dp) + padding vertical (8 dp) = 48 dp (v2.4.12).
 * En la v2.4.7 eran 40 dp, pegado a la cabecera: ese era el bug
 * visual, sin aire arriba ni abajo. */
fun chatListSearchTopDp(): Float =
    CHAT_LIST_HEADER_HEIGHT_DP + CHAT_LIST_SEARCH_VERTICAL_PADDING_DP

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
// caja: despeje = hueco inferior de la principal + alto de la
// píldora de texto + 16 de aire hasta el último mensaje. Dentro
// del chat sigue sin aparecer la píldora de navegación.
/** Margen lateral de la caja flotante del chat (v2.4.12, Hugo:
 * que la píldora y el botón se estiren más a lo ancho y abarquen
 * más espacio): 8 dp por lado, antes 16 dp. La píldora gana
 * 16 dp de ancho y el botón queda a 8 dp del borde derecho. */
const val CHAT_FLOATING_INPUT_SIDE_MARGIN_DP = 8f
/** Margen inferior de la caja flotante del chat (v2.6.1, Hugo:
 * misma posicion que la pildora principal): el MISMO hueco
 * proporcional al borde inferior que la principal
 * (floatingBarBottomGapDp: 15,2 dp a 360 dp, 17,4 dp a 411 dp),
 * no 16 dp fijos. Ojo: el Scaffold del chat ademas sumaba su
 * inset de navegacion abajo (contentWindowInsets por defecto)
 * y por eso en el telefono la caja quedaba muy arriba aunque
 * el margen dijera 16; eso se quito en AppScreens. */
fun chatFloatingInputBottomMarginDp(screenWidthDp: Float): Float =
    floatingBarBottomGapDp(screenWidthDp)
/** Referencia a 360 dp (compatibilidad con pruebas). */
const val CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP = 360f * 40f / 945f
/** Sombra de la caja flotante y del botón redondo, como la píldora principal. */
const val CHAT_FLOATING_INPUT_SHADOW_DP = 8f
/** Esquina de la píldora de texto flotante a 360 dp: la mitad de
 * su alto (píldora perfecta), como la principal. */
const val CHAT_FLOATING_INPUT_CORNER_DP = 360f * 146f / 945f / 2f
/**
 * Alto base de la píldora de escribir (v2.5.9, pedido de Hugo):
 * el MISMO alto que la píldora principal, proporcional al ancho
 * (146/945 = 15,5 %): 55,6 dp a 360 dp y 63,5 dp a 411 dp. Antes
 * eran 60 dp fijos (56 del TextField de Material3 + 2 + 2 de
 * padding), mas alta que la principal en pantallas de 360 y mas
 * baja en las de 411. La fila de escribir mide este alto con una
 * linea (campo basico sin alto minimo propio) y crece desde aqui
 * con varias lineas o con la lista del rayito. La pildora nace ya
 * en este alto y la primera medicion se aplica sin animacion, asi
 * que no vuelve el crecimiento al entrar de la v2.5.8.
 */
fun chatInputPillBaseHeightDp(screenWidthDp: Float): Float =
    floatingBarHeightDp(screenWidthDp)
/** Alto base de referencia a 360 dp (compatibilidad con pruebas). */
const val CHAT_FLOATING_INPUT_PILL_HEIGHT_DP = 360f * 146f / 945f
/** Diámetro del botón redondo de micrófono/enviar: a la par de la
 * píldora, el mismo alto que ella (v2.5.9; antes 52 dp fijos con
 * 4 dp de padding inferior para centrarlo con la de 60). */
fun chatInputButtonSizeDp(screenWidthDp: Float): Float =
    chatInputPillBaseHeightDp(screenWidthDp)
const val CHAT_FLOATING_INPUT_BUTTON_SIZE_DP = CHAT_FLOATING_INPUT_PILL_HEIGHT_DP
/** Despeje al final de los mensajes a 360 dp: 15,2 de hueco +
 * 55,6 de alto + 16 de aire = 86,8 dp. */
const val CHAT_FLOATING_INPUT_CLEARANCE_DP =
    CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP + CHAT_FLOATING_INPUT_PILL_HEIGHT_DP + 16f

// Controles de la cámara (v2.4.12, captura de Hugo): galería a la
// izquierda y cambiar cámara a la derecha, cada uno en su esquina,
// simétricos: mismo diámetro, mismo icono, misma altura (centrados
// con el disparo) y misma distancia a su borde. Antes la fila era
// [galería][hueco 52][disparo][voltear][hueco 52] con SpaceBetween:
// el de voltear no quedaba en su esquina, quedaba pegado al disparo
// y se veía más chico y desalineado que el de galería.
/** Diámetro de los botones laterales de la cámara (galería y voltear). */
const val CAMERA_SIDE_BUTTON_DP = 52f
/** Icono de los botones laterales de la cámara, el mismo en los dos. */
const val CAMERA_SIDE_ICON_DP = 26f
/** Margen de cada botón lateral a su borde, el mismo en los dos lados. */
const val CAMERA_CONTROLS_SIDE_MARGIN_DP = 28f
/** Diámetro del botón grande de disparo, centrado entre los dos. */
const val CAMERA_SHUTTER_DP = 76f

/** Centro de un botón lateral desde su borde: 28 + 26 = 54 dp,
 * el mismo a la izquierda (galería) que a la derecha (voltear). */
fun cameraSideButtonCenterFromEdgeDp(): Float =
    CAMERA_CONTROLS_SIDE_MARGIN_DP + CAMERA_SIDE_BUTTON_DP / 2f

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
    hasFilterOpts: Boolean,
    screenWidthDp: Float = 360f
): Float = chatFloatingInputTopFromBottomDp(screenWidthDp) + 16f +
    (if (showEmojiPicker) EmojiData.PANEL_HEIGHT_DP.toFloat() + 8f else 0f) +
    (if (showClipMenu) CLIP_SHEET_CLEARANCE_DP else 0f) +
    (if (hasFilterOpts) 48f else 0f)

/** Borde superior de la caja flotante desde el borde inferior:
 * el hueco de la principal + su mismo alto a ese ancho, o sea
 * exactamente donde termina la pildora principal. */
fun chatFloatingInputTopFromBottomDp(screenWidthDp: Float = 360f): Float =
    chatFloatingInputBottomMarginDp(screenWidthDp) + chatInputPillBaseHeightDp(screenWidthDp)

/** ¿El despeje deja el último mensaje entero por encima de la caja
 * flotante, con aire? Hacen falta los 76 dp de la caja más 16 dp
 * de aire: 92 dp. Menos que eso lo deja tapado o pegado. */
fun chatFloatingInputClearsLastMessage(
    clearanceDp: Float,
    screenWidthDp: Float = 360f
): Boolean =
    clearanceDp >= chatFloatingInputTopFromBottomDp(screenWidthDp) + 16f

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

/** Esquina de la píldora de escribir: la mitad de su alto chica
 * (píldora perfecta, como la principal), 24 dp crecida con la
 * lista dentro, como WhatsApp. */
fun chatPillCornerDp(expanded: Boolean, screenWidthDp: Float = 360f): Float =
    if (expanded) MOVE_PANEL_CORNER_DP
    else chatInputPillBaseHeightDp(screenWidthDp) / 2f

/** Botón redondo del chat (v2.4.8, como WhatsApp): con texto va
 * el avioncito de enviar; sin texto, el micrófono. */
fun chatSendButtonShowsPlane(draftText: String): Boolean = draftText.isNotBlank()

/** Iconos de la derecha de la caja de escribir (v2.5.7, video de
 * Hugo de WhatsApp real): con la caja vacia se ven clip, camara y
 * rayito y el boton es microfono; al empezar a escribir, camara
 * y rayito desaparecen, queda solo el clip, el texto gana ese
 * espacio y el boton cambia a enviar. Al borrar todo, regresan.
 * El rayito se queda visible con su lista abierta (la "/" lo
 * despliega escribiendo) para poder cerrarla tocandolo. */
fun chatCameraIconVisible(draftText: String): Boolean = draftText.isEmpty()
fun chatBoltIconVisible(draftText: String, movePanelOpen: Boolean): Boolean =
    draftText.isEmpty() || movePanelOpen

/** Duracion del deslizamiento de camara/rayito al escribir/borrar
 * (v2.5.8, como WhatsApp real): salen hacia la derecha y regresan
 * desde la derecha, con el ancho animado para que el texto gane o
 * pierda el espacio sin saltos. */
const val CHAT_ICON_SLIDE_ANIM_MS = 220

/** Barras de la onda del audio en su burbuja. */
const val AUDIO_WAVEFORM_BARS = 28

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

// --------------------------------------------------------------- v2.4.14
/**
 * Confirmación de mover (pedido de Hugo 2026-12-08): SOLO esta
 * pregunta, con sus dos signos de interrogación, y los botones
 * Cancelar y Mover. Sin título aparte ni texto explicativo.
 */
fun moveConfirmQuestion(name: String, step: String): String =
    "¿Mover a $name a $step?"

/**
 * Burbujas del chat (v2.4.14): antes radio 12 dp arriba y 2 dp en
 * la esquina inferior del remitente, con la cola de 10 dp encima de
 * la esquina redondeada: se veían deformes, casi cuadradas. Como
 * WhatsApp real: radio parejo de 8 dp en tres esquinas y la
 * esquina superior del remitente casi recta (2 dp), de donde sale
 * la cola triangular pequeña de 8 dp pegada arriba.
 */
const val BUBBLE_CORNER_DP = 10f
const val BUBBLE_TAIL_CORNER_DP = 2f
const val BUBBLE_TAIL_SIZE_DP = 8f
const val BUBBLE_MAX_WIDTH_DP = 300f
/** Ancho minimo de la burbuja con menu (v2.5.9): como el panel
 * (min(320px, 85%)) y el telefono, las filas se leen de borde a
 * borde sin encogerse al texto mas corto. */
const val MENU_BUBBLE_MIN_WIDTH_DP = 280f
/** Padding de la burbuja de texto, como WhatsApp real. */
const val BUBBLE_TEXT_PADDING_H_DP = 10f
const val BUBBLE_TEXT_PADDING_V_DP = 7f
/** Marco de color alrededor de la foto/video sin pie: fino, como
 * el real (antes la foto llevaba el padding de texto, 12/8, y se
 * veia un marco verde grueso con la etiqueta inventada debajo). */
const val BUBBLE_MEDIA_PADDING_DP = 4f
/** Radio de la foto/video dentro de la burbuja. */
const val BUBBLE_MEDIA_CORNER_DP = 8f

/**
 * La hora y las palomitas van EN LA MISMA LINEA que el texto, abajo
 * a la derecha, como WhatsApp real, cuando el texto es corto de una
 * linea; si es largo o de varias lineas van debajo a la derecha
 * (la burbuja del menu de las capturas de Hugo). Antes iban siempre
 * en una fila debajo y cada burbuja corta se veia alta y vacia.
 */
fun bubbleMetaInline(text: String): Boolean =
    text.isNotEmpty() && !text.contains('\n') && text.length <= 30

// Fondo de garabatos (v2.5.8, capturas de Hugo de WhatsApp real en
// claro): el patron real es DENSO, con muchos dibujitos grandes
// casi tocandose, no un simbolito por celda de 132 dp como el de
// v2.4.0. La celda lleva DOODLE_GLYPHS_PER_TILE dibujos de
// DOODLE_GLYPH_MIN_DP a DOODLE_GLYPH_MAX_DP; el color es un tono
// tierra tenue en claro y blanco tenue en oscuro, como el real.
const val DOODLE_TILE_DP = 176f
const val DOODLE_GLYPHS_PER_TILE = 14
const val DOODLE_GLYPH_MIN_DP = 16f
const val DOODLE_GLYPH_MAX_DP = 34f
const val DOODLE_ALPHA_LIGHT = 0.16f
const val DOODLE_ALPHA_DARK = 0.07f

/**
 * Barra de estado (v2.4.14, pedido de Hugo): del mismo color que
 * la cabecera de la app en cada tema, no el verde distinto del
 * tema Material por defecto. Claro: cabecera #075E54; oscuro:
 * cabecera #111111 sobre fondo negro (v35). En los dos temas la cabecera es oscura,
 * así que los iconos de la barra van claros (sin
 * LIGHT_STATUS_BAR), legibles sobre ambos colores.
 */
const val STATUS_BAR_LIGHT_ARGB = 0xFF075E54.toInt()
const val STATUS_BAR_DARK_ARGB = 0xFF111111.toInt()
fun statusBarColorArgb(dark: Boolean): Int =
    if (dark) STATUS_BAR_DARK_ARGB else STATUS_BAR_LIGHT_ARGB
/** true = iconos oscuros; aquí siempre claros sobre cabecera oscura. */
fun statusBarLightIcons(dark: Boolean): Boolean = false
