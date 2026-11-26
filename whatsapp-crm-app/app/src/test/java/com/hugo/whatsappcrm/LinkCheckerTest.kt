package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class LinkCheckerTest {

    private val url = "https://abc-123.trycloudflare.com"
    private val token = "t".repeat(64)

    @Test
    fun `vinculado cuando success true y linked 1`() {
        val checker = LinkChecker(FakeTransport { _, _, _ ->
            HttpResponse(200, """{"success":true,"linked":1}""")
        })
        assertEquals(LinkStatus.LINKED, checker.check(url, token))
    }

    @Test
    fun `no vinculado cuando success false (bot reiniciado)`() {
        val checker = LinkChecker(FakeTransport { _, _, _ ->
            HttpResponse(200, """{"success":false,"linked":0}""")
        })
        assertEquals(LinkStatus.NOT_LINKED, checker.check(url, token))
    }

    @Test
    fun `manda el token en X-Device-Token`() {
        val fake = FakeTransport { _, _, _ ->
            HttpResponse(200, """{"success":true,"linked":1}""")
        }
        LinkChecker(fake).check(url, token)
        assertEquals("$url/api/mobile/me", fake.lastUrl)
        assertEquals(token, fake.lastHeaders["X-Device-Token"])
    }

    @Test
    fun `sin red es UNKNOWN no desvincula`() {
        val checker = LinkChecker(object : HttpTransport {
            override fun postJson(url: String, jsonBody: String): HttpResponse {
                throw IOException("sin red")
            }

            override fun get(url: String, headers: Map<String, String>): HttpResponse {
                throw IOException("sin red")
            }
        })
        assertEquals(LinkStatus.UNKNOWN, checker.check(url, token))
    }

    @Test
    fun `error 500 del servidor es UNKNOWN`() {
        val checker = LinkChecker(FakeTransport { _, _, _ ->
            HttpResponse(500, """{"success":false,"error":"x"}""")
        })
        assertEquals(LinkStatus.UNKNOWN, checker.check(url, token))
    }

    @Test
    fun `cuerpo invalido es UNKNOWN`() {
        val checker = LinkChecker(FakeTransport { _, _, _ ->
            HttpResponse(200, "no-json")
        })
        assertEquals(LinkStatus.UNKNOWN, checker.check(url, token))
    }
}
