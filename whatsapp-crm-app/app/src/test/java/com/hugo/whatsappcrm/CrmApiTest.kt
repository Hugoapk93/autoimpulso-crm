package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CrmApi contra un HttpTransport falso (sin red). El contrato real contra
 * el bot en local está en tests/api-live.test.mjs (20/20).
 */
class CrmApiTest {

    private class FakeHttp(
        private val responses: Map<String, HttpResponse>,
        private val throwOn: Set<String> = emptySet()
    ) : HttpTransport {
        val posts = mutableListOf<Triple<String, String, Map<String, String>>>()
        val gets = mutableListOf<Pair<String, Map<String, String>>>()

        override fun postJson(url: String, jsonBody: String): HttpResponse {
            return postJson(url, jsonBody, emptyMap())
        }

        override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): HttpResponse {
            posts += Triple(url, jsonBody, headers)
            if (url in throwOn) throw java.io.IOException("red caída")
            return responses[url] ?: HttpResponse(404, "{}")
        }

        override fun get(url: String, headers: Map<String, String>): HttpResponse {
            gets += url to headers
            if (url in throwOn) throw java.io.IOException("red caída")
            return responses[url] ?: HttpResponse(404, "{}")
        }
    }

    private val usersJson = """[{"phone":"528991234567","name":"Ana Prueba",
        "last_message":"Hola","last_active":"2026-12-02T18:20:00.000Z","unreadCount":2,
        "bot_enabled":true,"current_step":null,"blocked":false},
        {"phone":"528997654321","name":"Carlos Test","last_message":"Gracias",
        "last_active":"2026-12-02T17:05:00.000Z","unreadCount":0,"bot_enabled":true,
        "current_step":null,"blocked":false}]"""

    private val messagesJson = """[{"id":"wamid.1","text":"Hola","mediaUrl":null,"fromMe":false,
        "timestamp":"2026-12-02T18:18:00.000Z","type":"text","status":1},
        {"id":"wamid.2","text":"El abono es de $350","mediaUrl":null,"fromMe":true,
        "timestamp":"2026-12-02T18:19:00.000Z","type":"text","status":2}]"""

    @Test
    fun `getUsers manda el deviceToken y parsea la lista`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/users" to HttpResponse(200, usersJson))
        )
        val r = CrmApi(http).getUsers("https://srv.example", "tok123")
        assertTrue(r is ApiResult.Ok)
        val users = (r as ApiResult.Ok).value
        assertEquals(2, users.size)
        assertEquals("Ana Prueba", users[0].name)
        assertEquals(2, users[0].unreadCount)
        assertEquals("tok123", http.gets[0].second["x-api-token"])
    }

    @Test
    fun `getUsers con 401 devuelve HttpError`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/users" to HttpResponse(401, """{"error":"No autorizado."}"""))
        )
        val r = CrmApi(http).getUsers("https://srv.example", "malo")
        assertTrue(r is ApiResult.HttpError)
        assertEquals(401, (r as ApiResult.HttpError).status)
    }

    @Test
    fun `getUsers sin red devuelve NetworkError`() {
        val http = FakeHttp(emptyMap(), throwOn = setOf("https://srv.example/api/users"))
        val r = CrmApi(http).getUsers("https://srv.example", "tok123")
        assertTrue(r is ApiResult.NetworkError)
    }

    @Test
    fun `getMessages parsea el historial con palomitas`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/users/528991234567/messages" to HttpResponse(200, messagesJson))
        )
        val r = CrmApi(http).getMessages("https://srv.example", "tok123", "528991234567")
        assertTrue(r is ApiResult.Ok)
        val msgs = (r as ApiResult.Ok).value
        assertEquals(2, msgs.size)
        assertEquals(2, msgs[1].status)
        assertEquals(true, msgs[1].fromMe)
    }

    @Test
    fun `sendMessage 200 success true es Ok y manda phone y text`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/send-message" to HttpResponse(200, """{"success":true}"""))
        )
        val r = CrmApi(http).sendMessage("https://srv.example", "tok123", "528991234567", "Hola")
        assertTrue(r is ApiResult.Ok)
        val body = http.posts[0].second
        assertTrue(body.contains("\"phone\":\"528991234567\""))
        assertTrue(body.contains("\"text\":\"Hola\""))
        assertEquals("tok123", http.posts[0].third["x-api-token"])
    }

    @Test
    fun `sendMessage 503 es BotOffline`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/send-message" to HttpResponse(503, """{"error":"Bot offline"}"""))
        )
        val r = CrmApi(http).sendMessage("https://srv.example", "tok123", "528991234567", "Hola")
        assertTrue(r is ApiResult.HttpError)
        val e = r as ApiResult.HttpError
        assertEquals(503, e.status)
        assertTrue(e.message.contains("offline"))
    }

    @Test
    fun `sendMessage sin red es NetworkError`() {
        val http = FakeHttp(emptyMap(), throwOn = setOf("https://srv.example/api/send-message"))
        val r = CrmApi(http).sendMessage("https://srv.example", "tok123", "528991234567", "Hola")
        assertTrue(r is ApiResult.NetworkError)
    }

    @Test
    fun `getStatus lee isConnected y el QR de WhatsApp`() {
        val http = FakeHttp(
            mapOf(
                "https://srv.example/api/status" to HttpResponse(
                    200,
                    """{"status":"disconnected","isConnected":false,"qr":"1@QR-TEXTO","sessionExists":true}"""
                )
            )
        )
        val r = CrmApi(http).getStatus("https://srv.example", "tok123")
        assertTrue(r is ApiResult.Ok)
        val st = (r as ApiResult.Ok).value
        assertEquals(false, st.isConnected)
        assertEquals("disconnected", st.status)
        assertEquals("1@QR-TEXTO", st.qr)
    }

    @Test
    fun `getStatus conectado sin QR deja qr en null`() {
        val http = FakeHttp(
            mapOf(
                "https://srv.example/api/status" to HttpResponse(
                    200, """{"status":"connected","isConnected":true,"qr":null,"sessionExists":true}"""
                )
            )
        )
        val r = CrmApi(http).getStatus("https://srv.example", "tok123")
        val st = (r as ApiResult.Ok).value
        assertEquals(true, st.isConnected)
        assertEquals(null, st.qr)
    }
}
