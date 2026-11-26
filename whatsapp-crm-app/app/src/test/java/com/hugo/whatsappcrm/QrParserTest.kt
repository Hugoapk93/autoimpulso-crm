package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrParserTest {

    @Test
    fun `qr valido del panel`() {
        val raw = """{"v":1,"u":"https://abc-123.trycloudflare.com","c":"0123456789abcdef0123456789abcdef"}"""
        val r = QrParser.parse(raw)
        assertTrue(r is QrParseResult.Ok)
        val p = (r as QrParseResult.Ok).payload
        assertEquals("https://abc-123.trycloudflare.com", p.serverUrl)
        assertEquals("0123456789abcdef0123456789abcdef", p.code)
    }

    @Test
    fun `qr valido con barra final en la url`() {
        val r = QrParser.parse("""{"v":1,"u":"https://x.trycloudflare.com/","c":"aa"}""")
        assertEquals("https://x.trycloudflare.com", (r as QrParseResult.Ok).payload.serverUrl)
    }

    @Test
    fun `json invalido`() {
        val r = QrParser.parse("esto no es json")
        assertTrue(r is QrParseResult.Error)
    }

    @Test
    fun `sin u`() {
        val r = QrParser.parse("""{"v":1,"c":"aa"}""")
        assertTrue(r is QrParseResult.Error)
    }

    @Test
    fun `sin c`() {
        val r = QrParser.parse("""{"v":1,"u":"https://x.trycloudflare.com"}""")
        assertTrue(r is QrParseResult.Error)
    }

    @Test
    fun `version 2 rechazada`() {
        val r = QrParser.parse("""{"v":2,"u":"https://x.trycloudflare.com","c":"aa"}""")
        assertTrue(r is QrParseResult.Error)
    }

    @Test
    fun `sin version rechazada`() {
        val r = QrParser.parse("""{"u":"https://x.trycloudflare.com","c":"aa"}""")
        assertTrue(r is QrParseResult.Error)
    }

    @Test
    fun `u vacia rechazada`() {
        val r = QrParser.parse("""{"v":1,"u":"","c":"aa"}""")
        assertTrue(r is QrParseResult.Error)
    }

    @Test
    fun `c vacio rechazado`() {
        val r = QrParser.parse("""{"v":1,"u":"https://x.trycloudflare.com","c":""}""")
        assertTrue(r is QrParseResult.Error)
    }

    @Test
    fun `u sin esquema rechazada`() {
        val r = QrParser.parse("""{"v":1,"u":"x.trycloudflare.com","c":"aa"}""")
        assertTrue(r is QrParseResult.Error)
    }
}
