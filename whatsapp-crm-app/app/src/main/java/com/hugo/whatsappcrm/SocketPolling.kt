package com.hugo.whatsappcrm

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.concurrent.thread

/**
 * Cliente socket.io por POLLING (EIO=4) con HttpURLConnection puro.
 *
 * No hay cliente socket.io en la caché local de dependencias ni se puede
 * verificar que socket.io-client compile aquí; el transporte polling se
 * implementó a mano y se probó contra el bot real corriendo en local
 * (tests/api-live.test.mjs 20/20 + prueba de evento status por polling).
 *
 * Secuencia verificada en vivo (socket.io 4.7.5, engine.io EIO=4):
 *  1. GET  {u}/socket.io/?EIO=4&transport=polling&token=<deviceToken>
 *     -> "0{\"sid\":\"...\",\"upgrades\":[\"websocket\"],\"pingInterval\":25000,
 *        \"pingTimeout\":20000,\"maxPayload\":1000000}"
 *  2. POST mismo URL con sid y cuerpo "40" (connect del namespace) -> "ok"
 *  3. GET  (long-poll) -> "40{\"sid\":\"...\"}" (connect confirmado)
 *  4. POST "42[\"join_chat\",{\"phone\":\"...\"}]" -> "ok"
 *  5. Bucle GET (long-poll): cada respuesta trae 0..n paquetes separados
 *     por \u001E: "42[\"message\",{...}]", "42[\"status\",{...}]", ...
 *
 * REGLA DE ORO DEL HEARTBEAT (medida: un ping del cliente mata la
 * sesión): en protocolo v4 el ping lo manda el SERVIDOR ("2") y el
 * cliente responde pong ("3"). El código de engine.io del bot
 * (node_modules/engine.io/build/socket.js, onPacket) cierra la sesión
 * con "invalid heartbeat direction" si el cliente manda "2". Este
 * cliente NUNCA manda "2": al recibir "2" responde "3".
 *
 * Si el servidor responde 400 "Session ID unknown" (sesión caducada) o
 * se cae la red, se reintenta con handshake nuevo y backoff 1/2/5/10/30 s.
 * El refresco REST por GET /users al volver a primer plano sigue
 * existiendo como red de seguridad (ChatStore.refreshUsers).
 */
interface SocketListener {
    fun onConnected()
    fun onDisconnected()
    fun onEvent(event: SocketEvent)
}

/** Transporte HTTP mínimo para el polling (inyectable para pruebas). */
interface PollTransport {
    @Throws(IOException::class)
    fun get(url: String, readTimeoutMs: Int): PollResponse

    @Throws(IOException::class)
    fun post(url: String, body: String): PollResponse
}

data class PollResponse(val status: Int, val body: String)

class UrlConnectionPollTransport(
    private val connectTimeoutMs: Int = 10_000
) : PollTransport {

    override fun get(url: String, readTimeoutMs: Int): PollResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "*/*")
        }
        return read(conn)
    }

    override fun post(url: String, body: String): PollResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = connectTimeoutMs
            readTimeout = 15_000
            setRequestProperty("Content-Type", "text/plain;charset=UTF-8")
        }
        conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
        return read(conn)
    }

    private fun read(conn: HttpURLConnection): PollResponse {
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        return PollResponse(status, body)
    }
}

class EngineIoPollingClient(
    private val serverUrl: String,
    private val deviceToken: String,
    private val listener: SocketListener,
    private val transport: PollTransport = UrlConnectionPollTransport()
) {
    @Volatile
    private var running = false
    @Volatile
    private var sid: String? = null
    @Volatile
    private var connected = false
    private var worker: Thread? = null

    private fun baseUrl(): String {
        val token = URLEncoder.encode(deviceToken, "UTF-8")
        return serverUrl.trimEnd('/') + "/socket.io/?EIO=4&transport=polling&token=" + token
    }

    private fun sessionUrl(): String {
        val s = sid ?: return baseUrl()
        return serverUrl.trimEnd('/') + "/socket.io/?EIO=4&transport=polling&sid=" + s
    }

    fun start() {
        if (running) return
        running = true
        worker = thread(name = "socket-polling", isDaemon = true) { runLoop() }
    }

    fun stop() {
        running = false
        try {
            // Cierre limpio del namespace (best effort, sin bloquear).
            sid?.let { transport.post(sessionUrl(), "41") }
        } catch (ignored: Exception) {
        }
        sid = null
        setConnected(false)
        worker?.interrupt()
    }

    /** Emite un evento (solo con sesión conectada; si no, se ignora). */
    fun emitJoinChat(phone: String) {
        if (!connected) return
        try {
            transport.post(sessionUrl(), SocketEvents.buildJoinChat(phone))
        } catch (ignored: Exception) {
        }
    }

    fun emitLeaveChat() {
        if (!connected) return
        try {
            transport.post(sessionUrl(), SocketEvents.buildLeaveChat())
        } catch (ignored: Exception) {
        }
    }

    private fun setConnected(value: Boolean) {
        if (connected == value) return
        connected = value
        try {
            if (value) listener.onConnected() else listener.onDisconnected()
        } catch (ignored: Exception) {
        }
    }

    private fun runLoop() {
        var backoffMs = 1000L
        while (running) {
            try {
                runSession()
                // Sesión cerrada sin error: reintentar con backoff.
                if (!running) break
                Thread.sleep(backoffMs)
                backoffMs = minOf(backoffMs * 2, 30_000L)
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                if (!running) break
                try {
                    Thread.sleep(backoffMs)
                } catch (ie: InterruptedException) {
                    break
                }
                backoffMs = minOf(backoffMs * 2, 30_000L)
            }
        }
        setConnected(false)
    }

    /** Una sesión completa: handshake, connect, bucle de polls. */
    private fun runSession() {
        // 1. Handshake.
        val hs = transport.get(baseUrl(), 15_000)
        if (hs.status != 200) throw IOException("Handshake HTTP ${hs.status}")
        val open = SocketEvents.parseOpen(hs.body)
            ?: throw IOException("Handshake sin paquete open: ${hs.body.take(120)}")
        val newSid = open.optString("sid", "")
        if (newSid.isEmpty()) throw IOException("Handshake sin sid")
        val pingInterval = open.optInt("pingInterval", 25000)
        sid = newSid
        setConnected(false)

        // 2. Connect del namespace.
        val connectResp = transport.post(sessionUrl(), "40")
        if (connectResp.status != 200 || connectResp.body != "ok") {
            throw IOException("Connect HTTP ${connectResp.status}: ${connectResp.body.take(120)}")
        }

        // 3. Bucle de long-poll. El servidor retiene cada GET hasta que
        // haya paquetes o llegue su ping (pingInterval); el readTimeout
        // lleva margen para no cortar el poll antes que el servidor.
        val readTimeout = pingInterval + 20_000 + 15_000
        var sawConnect = false
        var pollsWithoutConnect = 0
        while (running) {
            val poll = transport.get(sessionUrl(), readTimeout)
            if (poll.status == 400 && poll.body.contains("Session ID unknown")) {
                throw IOException("Sesión caducada (Session ID unknown)")
            }
            if (poll.status != 200) throw IOException("Poll HTTP ${poll.status}")
            for (packet in SocketEvents.splitPackets(poll.body)) {
                when {
                    packet == "2" -> {
                        // Ping del servidor -> pong. NUNCA mandar "2".
                        try {
                            transport.post(sessionUrl(), "3")
                        } catch (ignored: Exception) {
                        }
                    }
                    packet == "3" -> Unit // pong del servidor (no se pide)
                    packet == "6" -> Unit // noop
                    packet == "1" -> throw IOException("Servidor cerró la sesión")
                    packet.startsWith("40") -> {
                        sawConnect = true
                        setConnected(true)
                    }
                    packet.startsWith("44") -> throw IOException("Error de conexión socket: ${packet.take(200)}")
                    packet.startsWith("42") -> {
                        val ev = SocketEvents.parseEvent(packet)
                        if (ev != null) {
                            try {
                                listener.onEvent(ev)
                            } catch (ignored: Exception) {
                            }
                        }
                    }
                    packet.startsWith("41") -> throw IOException("Servidor desconectó el namespace")
                    // "0..." fuera del handshake y otros: se ignoran.
                }
            }
            if (!sawConnect) {
                // El "40" llega normalmente en el primer poll tras el
                // "40" del cliente (verificado en vivo); el ping "2" puede
                // adelantarse. Si tras 3 polls no hay connect, la sesión
                // no está lista y se reintenta el ciclo con backoff.
                pollsWithoutConnect++
                if (pollsWithoutConnect >= 3) {
                    throw IOException("Sin paquete 40 de connect")
                }
            }
        }
    }
}
