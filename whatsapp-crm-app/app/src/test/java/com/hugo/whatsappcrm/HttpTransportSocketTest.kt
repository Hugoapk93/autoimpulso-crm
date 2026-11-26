package com.hugo.whatsappcrm

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

/**
 * Canje y chequeo de vínculo contra un servidor HTTP real en el propio
 * test (com.sun.net.httpserver.HttpServer de la JDK), con el transporte
 * HttpUrlConnectionTransport de producción: esto ejercita el código de
 * red de verdad, no un mock.
 *
 * SALTO HONESTO: en el sandbox de esta VM el cortafuegos intercepta
 * TODA conexión TCP que sale de un proceso JVM (devuelve un texto
 * "Other TCP connections is turned off..."), así que aquí estas pruebas
 * se saltan con Assume (quedan como "skipped", no como fallo). En un
 * equipo normal (PC de Hugo, Android Studio, CI) corren de verdad.
 */
class HttpTransportSocketTest {

    private lateinit var server: HttpServer
    private var baseUrl = ""

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/mobile/pair") { ex ->
            val body = ex.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            val code = Regex(""""code"\s*:\s*"([^"]*)"""").find(body)?.groupValues?.get(1) ?: ""
            val (status, json) = when (code) {
                "buen-codigo" -> 200 to """{"success":true,"deviceToken":"${"b".repeat(64)}"}"""
                "caducado" -> 400 to """{"success":false,"error":"El QR caducó (60 s). Genera uno nuevo en Configuración > Móvil."}"""
                else -> 400 to """{"success":false,"error":"Código inválido."}"""
            }
            val bytes = json.toByteArray(StandardCharsets.UTF_8)
            ex.responseHeaders.set("Content-Type", "application/json")
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { out: OutputStream -> out.write(bytes) }
        }
        server.createContext("/api/mobile/me") { ex ->
            val token = ex.requestHeaders.getFirst("X-Device-Token") ?: ""
            val json = if (token == "b".repeat(64)) {
                """{"success":true,"linked":1}"""
            } else {
                """{"success":false,"linked":0}"""
            }
            val bytes = json.toByteArray(StandardCharsets.UTF_8)
            ex.responseHeaders.set("Content-Type", "application/json")
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { out: OutputStream -> out.write(bytes) }
        }
        server.executor = null
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    /** true si el loopback TCP llega al servidor (sin interceptor en medio). */
    private fun loopbackWorks(): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", server.address.port), 2000)
                s.soTimeout = 2000
                s.getOutputStream().write("GET /api/mobile/me HTTP/1.0\r\n\r\n".toByteArray())
                val buf = ByteArray(64)
                val n = s.getInputStream().read(buf)
                if (n <= 0) return false
                val head = String(buf, 0, n, StandardCharsets.UTF_8)
                head.startsWith("HTTP/1.")
            }
        } catch (e: Exception) {
            false
        }
    }

    @Test
    fun `canje ok contra servidor real`() {
        assumeTrue("loopback TCP bloqueado en este entorno", loopbackWorks())
        val r = LinkingRepository(HttpUrlConnectionTransport()).pair(baseUrl, "buen-codigo", "dev-1")
        assertTrue(r is PairResult.Ok)
        assertEquals("b".repeat(64), (r as PairResult.Ok).deviceToken)
    }

    @Test
    fun `codigo caducado contra servidor real`() {
        assumeTrue("loopback TCP bloqueado en este entorno", loopbackWorks())
        val r = LinkingRepository(HttpUrlConnectionTransport()).pair(baseUrl, "caducado", "dev-1")
        assertTrue(r is PairResult.Error)
        assertTrue((r as PairResult.Error).message.contains("caducó"))
    }

    @Test
    fun `me vinculado contra servidor real`() {
        assumeTrue("loopback TCP bloqueado en este entorno", loopbackWorks())
        val status = LinkChecker(HttpUrlConnectionTransport()).check(baseUrl, "b".repeat(64))
        assertEquals(LinkStatus.LINKED, status)
    }

    @Test
    fun `me no vinculado con token viejo contra servidor real`() {
        assumeTrue("loopback TCP bloqueado en este entorno", loopbackWorks())
        val status = LinkChecker(HttpUrlConnectionTransport()).check(baseUrl, "token-viejo")
        assertEquals(LinkStatus.NOT_LINKED, status)
    }
}
