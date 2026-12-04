package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Paquetes socket.io (EIO=4) tal cual los manda el bot real: el evento
 * `status` se recibió en vivo por polling (ver tests/api-live.test.mjs y
 * la prueba de evento por polling). Los resúmenes siguen el formato de
 * buildMessageSummary de panelSocket.js.
 */
class SocketEventsTest {

    @Test
    fun `splitPackets separa por el caracter de registro`() {
        assertEquals(
            listOf("40{\"sid\":\"x\"}", "42[\"status\",{\"status\":\"connected\"}]"),
            SocketEvents.splitPackets("40{\"sid\":\"x\"}\u001e42[\"status\",{\"status\":\"connected\"}]")
        )
        assertEquals(listOf("2"), SocketEvents.splitPackets("2"))
        assertTrue(SocketEvents.splitPackets("").isEmpty())
    }

    @Test
    fun `parseOpen lee sid y pingInterval del handshake real`() {
        val open = SocketEvents.parseOpen(
            "0{\"sid\":\"c-bKkGma2xRM7QjeAAAC\",\"upgrades\":[\"websocket\"]," +
                "\"pingInterval\":25000,\"pingTimeout\":20000,\"maxPayload\":1000000}"
        )!!
        assertEquals("c-bKkGma2xRM7QjeAAAC", open.optString("sid"))
        assertEquals(25000, open.optInt("pingInterval"))
        assertEquals(20000, open.optInt("pingTimeout"))
        assertNull(SocketEvents.parseOpen("40{\"sid\":\"x\"}"))
        assertNull(SocketEvents.parseOpen("basura"))
    }

    @Test
    fun `parseEvent status recibido en vivo por polling`() {
        val ev = SocketEvents.parseEvent("42[\"status\",{\"status\":\"disconnected\"}]")
        assertTrue(ev is SocketEvent.Status)
        assertEquals("disconnected", (ev as SocketEvent.Status).status)
    }

    @Test
    fun `parseEvent message completo en la sala del chat`() {
        val ev = SocketEvents.parseEvent(
            "42[\"message\",{\"id\":\"wamid.1\",\"phone\":\"528991234567\"," +
                "\"text\":\"Hola\",\"fromMe\":false,\"status\":1," +
                "\"timestamp\":\"2026-12-02T18:18:00.000Z\",\"type\":\"text\"}]"
        )
        assertTrue(ev is SocketEvent.MessageFull)
        val full = ev as SocketEvent.MessageFull
        assertEquals("528991234567", full.phone)
        assertEquals("Hola", full.message.text)
        assertEquals(false, full.message.fromMe)
    }

    @Test
    fun `parseEvent resumen ligero para la lista`() {
        val ev = SocketEvents.parseEvent(
            "42[\"message\",{\"_summary\":true,\"id\":\"wamid.2\",\"phone\":\"528991234567\"," +
                "\"text\":\"Gracias\",\"fromMe\":false,\"status\":1,\"isNewClient\":true," +
                "\"senderName\":\"Ana\",\"msgType\":\"text\",\"type\":\"text\"}]"
        )
        assertTrue(ev is SocketEvent.MessageSummary)
        val s = ev as SocketEvent.MessageSummary
        assertEquals("528991234567", s.phone)
        assertEquals("Gracias", s.text)
        assertTrue(s.isNewClient)
        assertEquals("Ana", s.senderName)
    }

    @Test
    fun `parseEvent message_ack actualiza palomitas`() {
        val ev = SocketEvents.parseEvent(
            "42[\"message\",{\"type\":\"message_ack\",\"id\":\"wamid.9\"," +
                "\"phone\":\"528991234567\",\"status\":3}]"
        )
        assertTrue(ev is SocketEvent.MessageAck)
        val ack = ev as SocketEvent.MessageAck
        assertEquals("wamid.9", ack.messageId)
        assertEquals(3, ack.status)
    }

    @Test
    fun `parseEvent message_ack con targetId en vez de id`() {
        val ev = SocketEvents.parseEvent(
            "42[\"message\",{\"type\":\"message_ack\",\"targetId\":\"wamid.8\"," +
                "\"phone\":\"528991234567\",\"status\":2}]"
        )
        assertEquals("wamid.8", (ev as SocketEvent.MessageAck).messageId)
    }

    @Test
    fun `parseEvent message_deleted reaction chat_cleared user_update qr chat_deleted`() {
        assertTrue(
            SocketEvents.parseEvent(
                "42[\"message\",{\"type\":\"message_deleted\",\"id\":\"wamid.1\",\"phone\":\"528991234567\"}]"
            ) is SocketEvent.MessageDeleted
        )
        val reaction = SocketEvents.parseEvent(
            "42[\"message\",{\"type\":\"reaction\",\"id\":\"wamid.1\",\"phone\":\"528991234567\",\"reaction\":\"❤️\"}]"
        ) as SocketEvent.Reaction
        assertEquals("❤️", reaction.reaction)
        assertTrue(
            SocketEvents.parseEvent(
                "42[\"message\",{\"type\":\"chat_cleared\",\"phone\":\"528991234567\"}]"
            ) is SocketEvent.ChatCleared
        )
        val upd = SocketEvents.parseEvent(
            "42[\"user_update\",{\"phone\":\"528991234567\",\"name\":\"Ana\",\"bot_enabled\":false}]"
        ) as SocketEvent.UserUpdate
        assertEquals("Ana", upd.name)
        assertEquals(false, upd.botEnabled)
        assertTrue(
            SocketEvents.parseEvent("42[\"qr\",{\"qr\":\"1@ABC\"}]") is SocketEvent.Qr
        )
        assertTrue(
            SocketEvents.parseEvent("42[\"chat_deleted\",{\"phone\":\"528991234567\"}]") is SocketEvent.ChatDeleted
        )
        assertTrue(
            SocketEvents.parseEvent("42[\"otro\",{}]") is SocketEvent.Unknown
        )
    }

    @Test
    fun `parseEvent ignora lo que no es un evento 42`() {
        assertNull(SocketEvents.parseEvent("40{\"sid\":\"x\"}"))
        assertNull(SocketEvents.parseEvent("2"))
        assertNull(SocketEvents.parseEvent("42no-json"))
        assertNull(SocketEvents.parseEvent(""))
    }

    @Test
    fun `buildJoinChat y buildLeaveChat`() {
        assertEquals(
            "42[\"join_chat\",{\"phone\":\"528991234567\"}]",
            SocketEvents.buildJoinChat("528991234567")
        )
        assertEquals("42[\"leave_chat\",{}]", SocketEvents.buildLeaveChat())
    }
}
