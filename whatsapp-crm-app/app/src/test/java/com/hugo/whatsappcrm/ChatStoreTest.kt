package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ChatStore: las reglas que espejan el panel (public/js/main.js).
 */
class ChatStoreTest {

    private fun user(
        phone: String,
        name: String = "Ana",
        lastMessage: String = "Hola",
        lastActive: String = "2026-12-02T18:20:00.000Z",
        unread: Int = 0,
        botEnabled: Boolean = true
    ) = ChatUser(phone, name, lastMessage, lastActive, unread, botEnabled, null, false)

    private fun msg(
        id: String,
        text: String,
        fromMe: Boolean = false,
        status: Int = 1,
        ts: String = "2026-12-02T18:18:00.000Z"
    ) = ChatMessage(id, text, null, fromMe, null, ts, "text", null, false, status)

    @Test
    fun `applyUsers ordena por last_active descendente`() {
        val store = ChatStore()
        store.applyUsers(
            listOf(
                user("528997654321", "Carlos", "Gracias", "2026-12-02T17:05:00.000Z"),
                user("528991234567", "Ana", "Hola", "2026-12-02T18:20:00.000Z")
            )
        )
        assertEquals("528991234567", store.chats[0].phone)
        assertEquals("528997654321", store.chats[1].phone)
    }

    @Test
    fun `displayUnread muestra el del servidor y abrir el chat lo pone a 0`() {
        val store = ChatStore()
        store.applyUsers(listOf(user("528991234567", unread = 2)))
        assertEquals(2, store.displayUnread(store.chats[0]))
        store.openChat("528991234567")
        assertEquals(0, store.displayUnread(store.chats[0]))
    }

    @Test
    fun `el resumen sube no leidos salvo en el chat abierto`() {
        val store = ChatStore()
        store.applyUsers(listOf(user("528991234567", unread = 2)))
        store.applyEvent(
            SocketEvent.MessageSummary(
                phone = "528991234567", text = "Otro mensaje", fromMe = false,
                hasMedia = false, stepId = null, isNewClient = false, senderName = null
            )
        )
        assertEquals(3, store.displayUnread(store.chats[0]))
        assertEquals("Otro mensaje", store.chats[0].lastMessage)

        store.openChat("528991234567")
        store.applyEvent(
            SocketEvent.MessageSummary(
                phone = "528991234567", text = "Más", fromMe = false,
                hasMedia = false, stepId = null, isNewClient = false, senderName = null
            )
        )
        assertEquals(0, store.displayUnread(store.chats[0]))
    }

    @Test
    fun `el resumen de cliente nuevo crea la fila con 1 no leido`() {
        val store = ChatStore()
        store.applyUsers(emptyList())
        store.applyEvent(
            SocketEvent.MessageSummary(
                phone = "528990000000", text = "Hola, soy nuevo", fromMe = false,
                hasMedia = false, stepId = null, isNewClient = true, senderName = "Nuevo"
            )
        )
        assertEquals(1, store.chats.size)
        assertEquals("Nuevo", store.chats[0].name)
        assertEquals(1, store.displayUnread(store.chats[0]))
    }

    @Test
    fun `el resumen propio no sube no leidos`() {
        val store = ChatStore()
        store.applyUsers(listOf(user("528991234567", unread = 0)))
        store.applyEvent(
            SocketEvent.MessageSummary(
                phone = "528991234567", text = "Yo escribí", fromMe = true,
                hasMedia = false, stepId = null, isNewClient = false, senderName = null
            )
        )
        assertEquals(0, store.displayUnread(store.chats[0]))
    }

    @Test
    fun `mensaje completo se anade al chat abierto y no se duplica por id`() {
        val store = ChatStore()
        store.applyUsers(listOf(user("528991234567")))
        store.applyMessages("528991234567", listOf(msg("wamid.1", "Hola")))
        store.openChat("528991234567")
        assertEquals(1, store.openMessages.size)
        store.applyEvent(SocketEvent.MessageFull(msg("wamid.1", "Hola"), "528991234567"))
        assertEquals(1, store.openMessages.size)
        store.applyEvent(SocketEvent.MessageFull(msg("wamid.2", "¿Qué tal?"), "528991234567"))
        assertEquals(2, store.openMessages.size)
        assertEquals("¿Qué tal?", store.openMessages[1].text)
    }

    @Test
    fun `message_ack actualiza las palomitas del mensaje`() {
        val store = ChatStore()
        store.applyUsers(listOf(user("528991234567")))
        store.applyMessages("528991234567", listOf(msg("wamid.2", "El abono", fromMe = true, status = 1)))
        store.openChat("528991234567")
        store.applyEvent(SocketEvent.MessageAck("wamid.2", 3, "528991234567"))
        assertEquals(3, store.openMessages[0].status)
        // Ack de un mensaje que no está: no rompe nada.
        store.applyEvent(SocketEvent.MessageAck("wamid.inexistente", 3, "528991234567"))
        assertEquals(1, store.openMessages.size)
    }

    @Test
    fun `user_update cambia nombre y bot_enabled`() {
        val store = ChatStore()
        store.applyUsers(listOf(user("528991234567", "Ana", botEnabled = true)))
        store.applyEvent(SocketEvent.UserUpdate("528991234567", "Ana María", false))
        assertEquals("Ana María", store.chats[0].name)
        assertFalse(store.chats[0].botEnabled)
    }

    @Test
    fun `chat_deleted quita la fila y message_deleted marca el mensaje`() {
        val store = ChatStore()
        store.applyUsers(
            listOf(user("528991234567"), user("528997654321", "Carlos"))
        )
        store.applyMessages("528991234567", listOf(msg("wamid.1", "Hola")))
        store.openChat("528991234567")
        store.applyEvent(SocketEvent.MessageDeleted("wamid.1", "528991234567"))
        assertTrue(store.openMessages[0].deleted)
        store.applyEvent(SocketEvent.ChatDeleted("528997654321"))
        assertEquals(1, store.chats.size)
        assertEquals("528991234567", store.chats[0].phone)
    }

    @Test
    fun `status pone botConnected y qr guarda el QR`() {
        val store = ChatStore()
        store.applyEvent(SocketEvent.Status("connected"))
        assertEquals(true, store.botConnected)
        store.applyEvent(SocketEvent.Status("disconnected"))
        assertEquals(false, store.botConnected)
        store.applyEvent(SocketEvent.Qr("1@QR-TEXTO"))
        assertEquals("1@QR-TEXTO", store.waQr)
        store.setWaQr("")
        assertNull(store.waQr)
    }

    @Test
    fun `chat_cleared vacia el historial abierto`() {
        val store = ChatStore()
        store.applyUsers(listOf(user("528991234567")))
        store.applyMessages("528991234567", listOf(msg("wamid.1", "Hola")))
        store.openChat("528991234567")
        store.applyEvent(SocketEvent.ChatCleared("528991234567"))
        assertTrue(store.openMessages.isEmpty())
    }
}
