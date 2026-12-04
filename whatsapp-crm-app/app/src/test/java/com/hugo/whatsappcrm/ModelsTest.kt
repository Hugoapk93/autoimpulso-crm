package com.hugo.whatsappcrm

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

/**
 * Modelos de la API del bot nuevo ESM. Los JSON de ejemplo son respuestas
 * reales del bot en local (tests/api-live.test.mjs): la lista ligera y el
 * historial sembrado en /tmp/bot-test.
 */
class ModelsTest {

    @Before
    fun useUtc() {
        // Las horas esperadas son UTC: sin esto dependen de la zona del equipo.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @Test
    fun `parseUser lee la lista ligera real`() {
        val json = JSONObject(
            """{"phone":"528991234567","history":{},"messages":[],"name":"Ana Prueba",
                "jid":"528991234567@s.whatsapp.net","bot_enabled":true,
                "last_message":"Hola, ¿cuánto es el préstamo?",
                "last_active":"2026-12-02T18:20:00.000Z","unreadCount":2,
                "error_count":0,"blocked":false}"""
        )
        val u = Models.parseUser(json)
        assertEquals("528991234567", u.phone)
        assertEquals("Ana Prueba", u.name)
        assertEquals("Ana Prueba", u.displayName)
        assertEquals("Hola, ¿cuánto es el préstamo?", u.lastMessage)
        assertEquals(2, u.unreadCount)
        assertTrue(u.botEnabled)
        assertNull(u.currentStep)
    }

    @Test
    fun `parseUser sin nombre muestra el telefono`() {
        val u = Models.parseUser(JSONObject("""{"phone":"528991234567"}"""))
        assertEquals("528991234567", u.displayName)
        assertEquals(0, u.unreadCount)
        assertTrue(u.botEnabled)
    }

    @Test
    fun `parseMessage lee el historial real con palomitas`() {
        val json = JSONObject(
            """{"id":"wamid.TEST2","text":"El abono semanal es de $350",
                "mediaUrl":null,"fromMe":true,
                "timestamp":"2026-12-02T18:19:00.000Z","type":"text",
                "quoted":null,"reaction":null,"deleted":false,"status":2}"""
        )
        val m = Models.parseMessage(json)
        assertEquals("wamid.TEST2", m.id)
        assertTrue(m.fromMe)
        assertEquals(2, m.status)
        assertEquals("2026-12-02T18:19:00.000Z", m.timestamp)
        assertNull(m.mediaUrl)
    }

    @Test
    fun `parseMessage con timestamp numerico lo normaliza a ISO`() {
        val json = JSONObject("""{"id":"x","text":"hola","fromMe":false,"timestamp":1796235480000}""")
        val m = Models.parseMessage(json)
        assertEquals("2026-12-02T18:18:00.000Z", m.timestamp)
    }

    @Test
    fun `parseUsers ignora un cuerpo invalido`() {
        assertTrue(Models.parseUsers("esto no es json").isEmpty())
        assertTrue(Models.parseMessages("").isEmpty())
    }

    @Test
    fun `initials de nombre y de telefono`() {
        assertEquals("AP", Models.initials("Ana Prueba"))
        assertEquals("C", Models.initials("Carlos"))
        assertEquals("52", Models.initials("528991234567"))
        assertEquals("#", Models.initials("   "))
    }

    @Test
    fun `roomKey es el espejo exacto del servidor`() {
        // panelSocket.js roomKey: >14 tal cual, >=10 últimos 10.
        assertEquals("8991234567", Models.roomKey("528991234567"))
        assertEquals("123456789012345", Models.roomKey("123456789012345"))
        assertEquals("123456", Models.roomKey("123456"))
        assertEquals("8991234567", Models.roomKey("+52 899 123 4567"))
    }

    @Test
    fun `msgStatus y ticksFor son el espejo del panel`() {
        // chatWindow.js: sin estado válido -> 3; azul solo con 3; doble desde 2.
        assertEquals(1, Models.msgStatus(1))
        assertEquals(2, Models.msgStatus(2))
        assertEquals(3, Models.msgStatus(3))
        assertEquals(3, Models.msgStatus(null))
        assertEquals(3, Models.msgStatus(9))
        assertEquals("✓", Models.ticksFor(1).icon)
        assertEquals(false, Models.ticksFor(1).blue)
        assertEquals("✓✓", Models.ticksFor(2).icon)
        assertEquals(false, Models.ticksFor(2).blue)
        assertEquals("✓✓", Models.ticksFor(3).icon)
        assertEquals(true, Models.ticksFor(3).blue)
        assertEquals("✓✓", Models.ticksFor(null).icon)
        assertEquals(true, Models.ticksFor(null).blue)
    }

    @Test
    fun `formatSmartDate es el espejo de formatSmartDate del panel`() {
        // utils.js:52-68. now = miércoles 2026-12-02 18:00 UTC.
        val now = Models.parseIsoMs("2026-12-02T18:00:00.000Z")
        assertEquals("17:30", Models.formatSmartDate("2026-12-02T17:30:00.000Z", now))
        assertEquals("Ayer", Models.formatSmartDate("2026-12-01T10:00:00.000Z", now))
        assertEquals("Domingo", Models.formatSmartDate("2026-11-29T10:00:00.000Z", now))
        assertEquals("22/11/2026", Models.formatSmartDate("2026-11-22T10:00:00.000Z", now))
        assertEquals("", Models.formatSmartDate("", now))
        assertEquals("", Models.formatSmartDate("basura", now))
    }

    @Test
    fun `formatBubbleTime y formatDayChip`() {
        assertEquals("18:19", Models.formatBubbleTime("2026-12-02T18:19:00.000Z"))
        val now = Models.parseIsoMs("2026-12-02T18:00:00.000Z")
        assertEquals("Hoy", Models.formatDayChip("2026-12-02T09:00:00.000Z", now))
        assertEquals("Ayer", Models.formatDayChip("2026-12-01T09:00:00.000Z", now))
        assertEquals("22/11/2026", Models.formatDayChip("2026-11-22T09:00:00.000Z", now))
    }

    @Test
    fun `parseIsoMs devuelve 0 con basura`() {
        assertEquals(0L, Models.parseIsoMs(""))
        assertEquals(0L, Models.parseIsoMs("no-fecha"))
    }
}
