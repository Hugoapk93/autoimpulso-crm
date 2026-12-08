package com.hugo.whatsappcrm

/**
 * Estado de la app nativa (puro Kotlin, sin Compose ni Android): la lista
 * de chats, el chat abierto y el estado del bot. La UI de Compose lo
 * observa con un contador de versión (onChange) y lo lee directamente.
 *
 * Reglas que espejan el panel (public/js/main.js):
 *  - La lista se ordena por last_active descendente (el servidor la
 *    devuelve por rowid; el panel reordena al pintar).
 *  - Resumen (_summary:true): actualiza last_message/last_active de la
 *    fila y sube el contador de no leídos, salvo que ese chat esté
 *    abierto y la app visible (main.js:212-216: abierto -> 0, si no y no
 *    es fromMe -> +1). Cliente nuevo sin fila: se crea la fila con
 *    unreadCount 1 (main.js:231).
 *  - Al abrir un chat, el contador local se pone a 0. NO hay endpoint
 *    para marcar leído en el servidor (grep "unread" en routes.js = 0):
 *    el 0 es solo local, igual que en el panel.
 *  - Al refrescar la lista por REST, el contador local nunca baja por
 *    debajo del que ya se mostró: se toma el máximo entre el local y el
 *    del servidor (el servidor también cuenta los mismos mensajes).
 *  - Mensaje completo en el chat abierto: se añade si su id no está ya
 *    (dedupe por id, como el panel con seenMessageIds).
 *  - message_ack: actualiza el status (palomitas) del mensaje por id.
 *  - user_update: actualiza nombre / bot_enabled de la fila.
 *  - chat_deleted: quita la fila. message_deleted: marca el mensaje.
 *    chat_cleared: vacía el historial del chat abierto.
 */
class ChatStore {

    /** Se llama (desde cualquier hilo) cada vez que cambia el estado. */
    var onChange: (() -> Unit)? = null

    @Volatile
    var chats: List<ChatUser> = emptyList()
        private set

    @Volatile
    var openPhone: String? = null
        private set

    @Volatile
    var openMessages: List<ChatMessage> = emptyList()
        private set

    @Volatile
    var botConnected: Boolean? = null
        private set

    @Volatile
    var socketLive: Boolean = false
        private set

    @Volatile
    var lastError: String? = null
        private set

    /**
     * QR de WhatsApp (Baileys) para conectar el bot, tal cual lo da
     * GET /api/status (`qr`) o el evento socket `qr`. Sin WebView, es la
     * única forma de verlo desde el teléfono: la lista lo muestra como
     * tarjeta cuando el bot está desconectado.
     */
    @Volatile
    var waQr: String? = null
        private set

    fun setWaQr(qr: String?) {
        waQr = qr?.takeIf { it.isNotEmpty() }
        notifyChange()
    }

    /** Contador local de no leídos por teléfono (ver reglas arriba). */
    private val localUnread = mutableMapOf<String, Int>()

    /** Historial cacheado por teléfono (máx. 30 por chat, lo que da el bot). */
    private val messagesCache = mutableMapOf<String, List<ChatMessage>>()

    private fun notifyChange() {
        try {
            onChange?.invoke()
        } catch (ignored: Exception) {
        }
    }

    fun setSocketLive(live: Boolean) {
        socketLive = live
        notifyChange()
    }

    fun setBotConnected(connected: Boolean?) {
        botConnected = connected
        notifyChange()
    }

    /**
     * Pausa / reanuda del bot para un chat (v2.2.0, pedido 1): la llama
     * MainActivity cuando POST /api/contacts/update confirma, y el
     * socket ya lo hacía con el evento user_update. Actualiza la fila
     * y reordena como updateRow.
     */
    fun setBotEnabled(phone: String, enabled: Boolean) {
        updateRow(phone) { it.copy(botEnabled = enabled) }
        notifyChange()
    }

    fun setError(message: String?) {
        lastError = message
        notifyChange()
    }

    /** No leídos a mostrar para una fila (local manda sobre el servidor). */
    fun displayUnread(chat: ChatUser): Int {
        if (openPhone != null && sameChat(openPhone, chat.phone)) return 0
        val local = localUnread[chat.phone]
        return if (local != null) maxOf(local, chat.unreadCount) else chat.unreadCount
    }

    private fun sameChat(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return Models.roomKey(a) == Models.roomKey(b) && a.filter { it.isDigit() }.isNotEmpty()
    }

    /** Lista nueva por REST: conserva el contador local (máximo). */
    fun applyUsers(users: List<ChatUser>) {
        val sorted = users.sortedWith(
            compareByDescending<ChatUser> { Models.parseIsoMs(it.lastActive) }
                .thenBy { it.displayName.lowercase() }
        )
        chats = sorted
        for (u in sorted) {
            val local = localUnread[u.phone]
            if (local != null) localUnread[u.phone] = maxOf(local, u.unreadCount)
        }
        notifyChange()
    }

    fun applyMessages(phone: String, messages: List<ChatMessage>) {
        messagesCache[phone] = messages
        if (sameChat(openPhone, phone)) {
            openMessages = messages
            notifyChange()
        }
    }

    /**
     * Burbuja optimista (v2.3.0, como el panel: addBubble con id
     * `tmp-...` en mediaUi.js/chatInput.js). Se pinta al instante
     * mientras sube el archivo; el refresco tras el envío
     * (applyMessages) la reemplaza por el mensaje real del servidor,
     * y si el envío falla se quita con removeOptimisticMessage.
     * El id temporal nunca choca con un id real (empieza por tmp-).
     */
    fun addOptimisticMessage(phone: String, msg: ChatMessage) {
        val list = (messagesCache[phone] ?: emptyList()).toMutableList()
        list += msg
        messagesCache[phone] = list
        if (sameChat(openPhone, phone)) {
            openMessages = list
            notifyChange()
        }
    }

    fun removeOptimisticMessage(phone: String, tmpId: String) {
        val list = messagesCache[phone] ?: return
        val updated = list.filterNot { it.id == tmpId }
        if (updated.size == list.size) return
        messagesCache[phone] = updated
        if (sameChat(openPhone, phone)) {
            openMessages = updated
            notifyChange()
        }
    }

    /** Abre un chat: pone su contador local a 0 y muestra su historial. */
    fun openChat(phone: String) {
        openPhone = phone
        localUnread[phone] = 0
        openMessages = messagesCache[phone] ?: emptyList()
        notifyChange()
    }

    fun closeChat() {
        openPhone = null
        openMessages = emptyList()
        notifyChange()
    }

    /** Evento de socket aplicado al estado. Devuelve true si cambió algo. */
    fun applyEvent(event: SocketEvent): Boolean {
        var changed = false
        when (event) {
            is SocketEvent.MessageFull -> {
                val phone = event.phone
                val msg = event.message
                val list = (messagesCache[phone] ?: emptyList()).toMutableList()
                if (list.none { it.id.isNotEmpty() && it.id == msg.id }) {
                    list += msg
                    messagesCache[phone] = list
                    if (sameChat(openPhone, phone)) {
                        openMessages = list
                    }
                }
                changed = updateRow(phone) {
                    it.copy(lastMessage = msg.text.ifEmpty { if (msg.mediaUrl != null) "Imagen" else "" }, lastActive = msg.timestamp.ifEmpty { it.lastActive })
                } || changed
                if (!sameChat(openPhone, phone) && !msg.fromMe) {
                    bumpUnread(phone)
                }
                changed = true
            }
            is SocketEvent.MessageSummary -> {
                val phone = event.phone
                val existing = chats.find { sameChat(it.phone, phone) }
                if (existing == null) {
                    val now = isoNow()
                    val created = ChatUser(
                        phone = phone,
                        name = event.senderName ?: phone,
                        lastMessage = event.text.ifEmpty { if (event.hasMedia) "Imagen" else "" },
                        lastActive = now,
                        unreadCount = if (event.fromMe) 0 else 1,
                        botEnabled = true,
                        currentStep = event.stepId,
                        blocked = false
                    )
                    chats = (listOf(created) + chats).sortedWith(
                        compareByDescending<ChatUser> { Models.parseIsoMs(it.lastActive) }
                    )
                    if (!event.fromMe) localUnread[phone] = 1
                } else {
                    changed = updateRow(phone) {
                        it.copy(
                            lastMessage = event.text.ifEmpty { if (event.hasMedia) "Imagen" else it.lastMessage },
                            lastActive = isoNow(),
                            currentStep = event.stepId ?: it.currentStep
                        )
                    } || changed
                    if (!sameChat(openPhone, phone) && !event.fromMe) bumpUnread(phone)
                }
                changed = true
            }
            is SocketEvent.MessageAck -> {
                val phone = event.phone
                val list = messagesCache[phone] ?: return false
                var hit = false
                val updated = list.map {
                    if (it.id.isNotEmpty() && it.id == event.messageId) {
                        hit = true
                        it.copy(status = event.status)
                    } else it
                }
                if (hit) {
                    messagesCache[phone] = updated
                    if (sameChat(openPhone, phone)) openMessages = updated
                    changed = true
                }
            }
            is SocketEvent.MessageDeleted -> {
                val phone = event.phone
                val list = messagesCache[phone] ?: return false
                val updated = list.map {
                    if (it.id.isNotEmpty() && it.id == event.messageId) it.copy(deleted = true) else it
                }
                messagesCache[phone] = updated
                if (sameChat(openPhone, phone)) openMessages = updated
                changed = true
            }
            is SocketEvent.Reaction -> {
                val phone = event.phone
                val list = messagesCache[phone] ?: return false
                val updated = list.map {
                    if (it.id.isNotEmpty() && it.id == event.messageId) it.copy(reaction = event.reaction) else it
                }
                messagesCache[phone] = updated
                if (sameChat(openPhone, phone)) openMessages = updated
                changed = true
            }
            is SocketEvent.ChatCleared -> {
                val phone = event.phone
                messagesCache[phone] = emptyList()
                if (sameChat(openPhone, phone)) openMessages = emptyList()
                changed = true
            }
            is SocketEvent.UserUpdate -> {
                changed = updateRow(event.phone) {
                    it.copy(
                        name = event.name ?: it.name,
                        // v2.4.14: history nuevo reemplaza al viejo
                        // (como el spread de escritorio); así el
                        // nombre que el cliente volvió a dar se ve
                        // en lista, cabecera y contacto sin recargar.
                        history = event.history ?: it.history,
                        botEnabled = event.botEnabled ?: it.botEnabled,
                        // v2.3.0: el paso actual SÍ cambia por socket
                        // (el bot mueve al cliente y emite user_update
                        // con current_step). Sin esto, los botones del
                        // filtro no se actualizaban hasta reabrir el
                        // chat (panelSocket.js:263, renderQuickReplies).
                        currentStep = event.currentStep ?: it.currentStep
                    )
                } || changed
            }
            is SocketEvent.Status -> {
                botConnected = event.status == "connected"
                changed = true
            }
            is SocketEvent.Qr -> {
                setWaQr(event.qr)
            }
            is SocketEvent.ChatDeleted -> {
                val phone = event.phone
                chats = chats.filterNot { sameChat(it.phone, phone) }
                messagesCache.remove(phone)
                if (sameChat(openPhone, phone)) closeChat() else changed = true
            }
            is SocketEvent.Unknown -> Unit
        }
        if (changed) notifyChange()
        return changed
    }

    private fun bumpUnread(phone: String) {
        val current = localUnread[phone]
            ?: chats.find { sameChat(it.phone, phone) }?.unreadCount
            ?: 0
        localUnread[phone] = current + 1
    }

    /** Actualiza una fila y reordena la lista por last_active. */
    private fun updateRow(phone: String, f: (ChatUser) -> ChatUser): Boolean {
        val idx = chats.indexOfFirst { sameChat(it.phone, phone) }
        if (idx < 0) return false
        val updated = f(chats[idx])
        val mutable = chats.toMutableList()
        mutable[idx] = updated
        chats = mutable.sortedWith(
            compareByDescending<ChatUser> { Models.parseIsoMs(it.lastActive) }
        )
        return true
    }

    private fun isoNow(): String {
        return try {
            java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
        } catch (e: Exception) {
            ""
        }
    }
}
