package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Fake de transporte: reproduce las respuestas del servidor sin red. */
class FakeTransport(
    private val handler: (method: String, url: String, body: String?) -> HttpResponse
) : HttpTransport {
    var lastUrl = ""
    var lastBody: String? = null
    var lastHeaders: Map<String, String> = emptyMap()

    override fun postJson(url: String, jsonBody: String): HttpResponse {
        lastUrl = url
        lastBody = jsonBody
        return handler("POST", url, jsonBody)
    }

    override fun get(url: String, headers: Map<String, String>): HttpResponse {
        lastUrl = url
        lastHeaders = headers
        return handler("GET", url, null)
    }
}

class LinkingRepositoryTest {

    private val url = "https://abc-123.trycloudflare.com"

    @Test
    fun `canje ok devuelve el token`() {
        val repo = LinkingRepository(FakeTransport { _, _, _ ->
            HttpResponse(200, """{"success":true,"deviceToken":"${"a".repeat(64)}"}""")
        })
        val r = repo.pair(url, "c0d1g0", "device-1")
        assertTrue(r is PairResult.Ok)
        assertEquals("a".repeat(64), (r as PairResult.Ok).deviceToken)
    }

    @Test
    fun `canje ok llama a la ruta correcta con code y deviceId`() {
        val fake = FakeTransport { _, _, _ ->
            HttpResponse(200, """{"success":true,"deviceToken":"tok"}""")
        }
        LinkingRepository(fake).pair("$url/", "m1c0d3", "dev-9")
        assertEquals("$url/api/mobile/pair", fake.lastUrl)
        assertTrue(fake.lastBody!!.contains("\"code\":\"m1c0d3\""))
        assertTrue(fake.lastBody!!.contains("\"deviceId\":\"dev-9\""))
    }

    @Test
    fun `codigo expirado 400 trae el mensaje del servidor`() {
        val repo = LinkingRepository(FakeTransport { _, _, _ ->
            HttpResponse(400, """{"success":false,"error":"El QR caducó (60 s). Genera uno nuevo en Configuración > Móvil."}""")
        })
        val r = repo.pair(url, "viejo", "dev-1")
        assertTrue(r is PairResult.Error)
        assertTrue((r as PairResult.Error).message.contains("caducó"))
        assertEquals(400, r.status)
    }

    @Test
    fun `codigo ya usado 400`() {
        val repo = LinkingRepository(FakeTransport { _, _, _ ->
            HttpResponse(400, """{"success":false,"error":"Ese QR ya se usó. Genera uno nuevo en Configuración > Móvil."}""")
        })
        val r = repo.pair(url, "usado", "dev-1")
        assertTrue((r as PairResult.Error).message.contains("ya se usó"))
    }

    @Test
    fun `segundo dispositivo 409`() {
        val repo = LinkingRepository(FakeTransport { _, _, _ ->
            HttpResponse(409, """{"success":false,"error":"Ya hay un dispositivo vinculado. Desvincúlalo primero desde Configuración > Móvil."}""")
        })
        val r = repo.pair(url, "nuevo", "dev-2")
        assertTrue(r is PairResult.Error)
        assertEquals(409, (r as PairResult.Error).status)
        assertTrue(r.message.contains("Ya hay un dispositivo vinculado"))
    }

    @Test
    fun `sin red devuelve error sin romper`() {
        val repo = LinkingRepository(object : HttpTransport {
            override fun postJson(url: String, jsonBody: String): HttpResponse {
                throw IOException("timeout de prueba")
            }

            override fun get(url: String, headers: Map<String, String>): HttpResponse {
                throw IOException("timeout de prueba")
            }
        })
        val r = repo.pair(url, "c", "dev-1")
        assertTrue(r is PairResult.Error)
        assertTrue((r as PairResult.Error).message.contains("No se pudo conectar"))
    }

    @Test
    fun `respuesta no json devuelve error`() {
        val repo = LinkingRepository(FakeTransport { _, _, _ ->
            HttpResponse(500, "<html>error del servidor</html>")
        })
        val r = repo.pair(url, "c", "dev-1")
        assertTrue(r is PairResult.Error)
        assertEquals(500, (r as PairResult.Error).status)
    }
}
