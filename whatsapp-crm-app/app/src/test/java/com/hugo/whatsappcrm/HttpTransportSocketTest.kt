package com.hugo.whatsappcrm

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import kotlin.concurrent.thread

/**
 * Canje y chequeo de vínculo contra un servidor HTTP real en el propio
 * test, con el transporte HttpUrlConnectionTransport de producción: esto
 * ejercita el código de red de verdad, no un mock.
 *
 * El servidor es un mini-servidor HTTP propio sobre `java.net.ServerSocket`
 * (disponible en todas partes, sin dependencias): acepta conexiones en un
 * hilo, lee la línea de petición + cabeceras + cuerpo (por Content-Length)
 * y responde `HTTP/1.1 <código>` con `Content-Length` y `Connection: close`.
 *
 * Por qué no el HttpServer incluido en la JDK: ese servidor vive en un
 * módulo de la JDK que NO está en el classpath de las
 * pruebas unitarias de Android, así que en GitHub Actions el test ni
 * compilaba (`Unresolved reference: sun` / `HttpServer`, build v2.0.0
 * fallida en `:app:compileDebugUnitTestKotlin`). Con ServerSocket el
 * mismo test compila y corre en Actions igual que en local.
 *
 * SALTO HONESTO: en el sandbox de esta VM el cortafuegos intercepta
 * TODA conexión TCP que sale de un proceso JVM (devuelve un texto
 * "Other TCP connections is turned off..."), así que aquí estas pruebas
 * se saltan con Assume (quedan como "skipped", no como fallo). En un
 * equipo normal (PC de Hugo, Android Studio, CI) corren de verdad.
 */
class HttpTransportSocketTest {

    private lateinit var serverSocket: ServerSocket
    private var port = 0
    private var baseUrl = ""

    @Volatile
    private var running = false
    private var acceptThread: Thread? = null

    @Before
    fun setUp() {
        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        port = serverSocket.localPort
        baseUrl = "http://127.0.0.1:$port"
        running = true
        acceptThread = thread(isDaemon = true, name = "mini-http-accept") {
            while (running) {
                val client = try {
                    serverSocket.accept()
                } catch (e: Exception) {
                    break // socket cerrado en tearDown
                }
                thread(isDaemon = true, name = "mini-http-conn") {
                    handle(client)
                }
            }
        }
    }

    @After
    fun tearDown() {
        running = false
        try {
            serverSocket.close()
        } catch (e: Exception) {
            // ya cerrado
        }
        acceptThread?.join(1000)
    }

    /** Atiende una conexión: lee petición, enruta y responde, luego cierra. */
    private fun handle(client: Socket) {
        try {
            client.use { socket ->
                val reader = BufferedReader(
                    InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)
                )
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1]

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = reader.readLine() ?: return
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] =
                            line.substring(idx + 1).trim()
                    }
                }
                val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                var body = ""
                if (contentLength > 0) {
                    val buf = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = reader.read(buf, read, contentLength - read)
                        if (n < 0) break
                        read += n
                    }
                    body = String(buf, 0, read)
                }

                val (status, json) = when {
                    method == "POST" && path == "/api/mobile/pair" -> {
                        val code = Regex(""""code"\s*:\s*"([^"]*)"""")
                            .find(body)?.groupValues?.get(1) ?: ""
                        when (code) {
                            "buen-codigo" -> 200 to """{"success":true,"deviceToken":"${"b".repeat(64)}"}"""
                            "caducado" -> 400 to """{"success":false,"error":"El QR caducó (60 s). Genera uno nuevo en Configuración > Móvil."}"""
                            else -> 400 to """{"success":false,"error":"Código inválido."}"""
                        }
                    }
                    method == "GET" && path == "/api/mobile/me" -> {
                        val token = headers["x-device-token"] ?: ""
                        val json = if (token == "b".repeat(64)) {
                            """{"success":true,"linked":1}"""
                        } else {
                            """{"success":false,"linked":0}"""
                        }
                        200 to json
                    }
                    else -> 404 to """{"success":false,"error":"No encontrado."}"""
                }
                val bytes = json.toByteArray(StandardCharsets.UTF_8)
                val head = "HTTP/1.1 $status ${reason(status)}\r\n" +
                    "Content-Type: application/json\r\n" +
                    "Content-Length: ${bytes.size}\r\n" +
                    "Connection: close\r\n\r\n"
                val out: OutputStream = socket.getOutputStream()
                out.write(head.toByteArray(StandardCharsets.UTF_8))
                out.write(bytes)
                out.flush()
            }
        } catch (e: Exception) {
            // cliente desconectado a mitad (p. ej. la sonda de loopback): nada que hacer
        }
    }

    private fun reason(status: Int): String = when (status) {
        200 -> "OK"
        400 -> "Bad Request"
        else -> "Not Found"
    }

    /** true si el loopback TCP llega al servidor (sin interceptor en medio). */
    private fun loopbackWorks(): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 2000)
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
