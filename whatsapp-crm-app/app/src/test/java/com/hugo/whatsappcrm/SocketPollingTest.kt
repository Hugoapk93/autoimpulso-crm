package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * EngineIoPollingClient contra un transporte falso guionado (sin red).
 * El protocolo real contra el bot en local está en
 * tests/api-live.test.mjs (20/20) y en la prueba de evento por polling.
 *
 * Lo crítico que se verifica aquí: el cliente responde pong ("3") al ping
 * del servidor ("2") y NUNCA manda un ping ("2") — el código de
 * engine.io del bot cierra la sesión con "invalid heartbeat direction"
 * si el cliente manda "2" (medido en vivo).
 */
class SocketPollingTest {

    private class ScriptedTransport : PollTransport {
        /** Respuestas GET en orden (String = cuerpo 200, IOException = fallo). */
        val getScript = ArrayDeque<Any>()
        val posts = mutableListOf<String>()
        val getUrls = mutableListOf<String>()
        var postResponse = PollResponse(200, "ok")

        override fun get(url: String, readTimeoutMs: Int): PollResponse {
            getUrls += url
            val next = getScript.removeFirstOrNull()
                ?: throw IOException("guión agotado en GET $url")
            if (next is IOException) throw next
            return PollResponse(200, next as String)
        }

        override fun post(url: String, body: String): PollResponse {
            posts += body
            return postResponse
        }
    }

    private fun await(latch: CountDownLatch, what: String) {
        assertTrue("timeout esperando: $what", latch.await(10, TimeUnit.SECONDS))
    }

    @Test
    fun `handshake, connect, ping-pong y evento status`() {
        val transport = ScriptedTransport()
        transport.getScript += "0{\"sid\":\"SID1\",\"pingInterval\":25000,\"pingTimeout\":20000,\"maxPayload\":1000000}"
        transport.getScript += "40{\"sid\":\"SOCK1\"}"
        transport.getScript += "2" // ping del servidor
        transport.getScript += "42[\"status\",{\"status\":\"connected\"}]"
        transport.getScript += IOException("red caída") // fuerza reconexión
        transport.getScript += "0{\"sid\":\"SID2\",\"pingInterval\":25000,\"pingTimeout\":20000,\"maxPayload\":1000000}"
        transport.getScript += "40{\"sid\":\"SOCK2\"}"
        transport.getScript += IOException("fin del guión")

        val connectedCount = AtomicInteger(0)
        val statusLatch = CountDownLatch(1)
        var seenStatus = ""
        val listener = object : SocketListener {
            override fun onConnected() {
                connectedCount.incrementAndGet()
            }

            override fun onDisconnected() = Unit

            override fun onEvent(event: SocketEvent) {
                if (event is SocketEvent.Status) {
                    seenStatus = event.status
                    statusLatch.countDown()
                }
            }
        }
        val client = EngineIoPollingClient("https://srv.example", "tok123", listener, transport)
        try {
            client.start()
            await(statusLatch, "evento status")
            assertEquals("connected", seenStatus)
            // El cliente mandó "40" (connect) y "3" (pong), nunca "2" (ping).
            assertTrue("falta el 40 de connect", transport.posts.contains("40"))
            assertTrue("falta el pong 3", transport.posts.contains("3"))
            assertFalse("el cliente NUNCA debe mandar ping 2", transport.posts.contains("2"))
            // La reconexión tras la caída hizo un segundo handshake.
            val deadline = System.currentTimeMillis() + 10_000
            var handshakes = 0
            while (System.currentTimeMillis() < deadline) {
                handshakes = transport.getUrls.count { it.contains("EIO=4") && !it.contains("sid=") }
                if (handshakes >= 2) break
                Thread.sleep(200)
            }
            assertTrue("se esperaba re-handshake tras la caída (hubo $handshakes)", handshakes >= 2)
            assertTrue("onConnected debió llamarse al menos 1 vez", connectedCount.get() >= 1)
        } finally {
            client.stop()
        }
    }

    @Test
    fun `Session ID unknown provoca re-handshake`() {
        val transport = ScriptedTransport()
        transport.getScript += "0{\"sid\":\"SID1\",\"pingInterval\":25000,\"pingTimeout\":20000,\"maxPayload\":1000000}"
        transport.getScript += "40{\"sid\":\"SOCK1\"}"
        // El poll con sid caducado: el transporte falso simula el 400 con
        // una IOException que lleva el texto del servidor.
        transport.getScript += IOException("Session ID unknown")
        transport.getScript += "0{\"sid\":\"SID2\",\"pingInterval\":25000,\"pingTimeout\":20000,\"maxPayload\":1000000}"
        transport.getScript += "40{\"sid\":\"SOCK2\"}"
        transport.getScript += IOException("fin del guión")

        val connected = CountDownLatch(2)
        val listener = object : SocketListener {
            override fun onConnected() {
                connected.countDown()
            }

            override fun onDisconnected() = Unit
            override fun onEvent(event: SocketEvent) = Unit
        }
        val client = EngineIoPollingClient("https://srv.example", "tok123", listener, transport)
        try {
            client.start()
            await(connected, "dos onConnected (inicial + tras re-handshake)")
        } finally {
            client.stop()
        }
    }

    @Test
    fun `emitJoinChat manda 42 join_chat con el telefono`() {
        val transport = ScriptedTransport()
        transport.getScript += "0{\"sid\":\"SID1\",\"pingInterval\":25000,\"pingTimeout\":20000,\"maxPayload\":1000000}"
        transport.getScript += "40{\"sid\":\"SOCK1\"}"
        transport.getScript += IOException("fin del guión")
        val connected = CountDownLatch(1)
        val listener = object : SocketListener {
            override fun onConnected() {
                connected.countDown()
            }

            override fun onDisconnected() = Unit
            override fun onEvent(event: SocketEvent) = Unit
        }
        val client = EngineIoPollingClient("https://srv.example", "tok123", listener, transport)
        try {
            client.start()
            await(connected, "onConnected")
            client.emitJoinChat("528991234567")
            // El POST es síncrono en el hilo que llama: ya debe estar registrado.
            assertTrue(
                "posts: ${transport.posts}",
                transport.posts.any { it == "42[\"join_chat\",{\"phone\":\"528991234567\"}]" }
            )
        } finally {
            client.stop()
        }
    }

    @Test
    fun `varios paquetes en un poll se procesan todos`() {
        val transport = ScriptedTransport()
        transport.getScript += "0{\"sid\":\"SID1\",\"pingInterval\":25000,\"pingTimeout\":20000,\"maxPayload\":1000000}"
        transport.getScript += "40{\"sid\":\"SOCK1\"}\u001e42[\"status\",{\"status\":\"connected\"}]\u001e42[\"qr\",{\"qr\":\"1@ABC\"}]"
        transport.getScript += IOException("fin del guión")
        val events = mutableListOf<SocketEvent>()
        val bothLatch = CountDownLatch(2)
        val listener = object : SocketListener {
            override fun onConnected() = Unit
            override fun onDisconnected() = Unit
            override fun onEvent(event: SocketEvent) {
                events += event
                bothLatch.countDown()
            }
        }
        val client = EngineIoPollingClient("https://srv.example", "tok123", listener, transport)
        try {
            client.start()
            await(bothLatch, "los dos eventos del mismo poll")
            assertTrue(events.any { it is SocketEvent.Status })
            assertTrue(events.any { it is SocketEvent.Qr })
        } finally {
            client.stop()
        }
    }
}
