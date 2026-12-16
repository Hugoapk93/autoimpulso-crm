package com.hugo.whatsappcrm

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Capa HTTP mínima con HttpURLConnection (sin OkHttp, para no añadir
 * dependencias). El transporte se inyecta para poder probar la lógica
 * de canje/vínculo con un fake sin tocar la red.
 */
data class HttpResponse(val status: Int, val body: String)

/** Respuesta binaria (v2.5.1: respaldo crm.db y contactos.xlsx). */
data class HttpBytesResponse(val status: Int, val bytes: ByteArray, val errorBody: String = "")

interface HttpTransport {
    @Throws(IOException::class)
    fun postJson(url: String, jsonBody: String): HttpResponse

    /** POST con cabeceras (p. ej. `x-api-token`). Por defecto las ignora
     * para que los fakes de pruebas que solo implementan postJson de 2
     * args sigan compilando; el transporte real sí las envía. */
    @Throws(IOException::class)
    fun postJson(url: String, jsonBody: String, headers: Map<String, String>): HttpResponse {
        return postJson(url, jsonBody)
    }

    @Throws(IOException::class)
    fun get(url: String, headers: Map<String, String> = emptyMap()): HttpResponse

    /** DELETE con cabeceras (p. ej. borrar un paso del flujo o una
     * respuesta). Por defecto no soportado: los fakes de pruebas que
     * no lo necesitan siguen compilando; el transporte real sí lo
     * implementa. */
    @Throws(IOException::class)
    fun delete(url: String, headers: Map<String, String> = emptyMap()): HttpResponse {
        throw IOException("DELETE no soportado por este transporte")
    }

    /** GET binario (descargar respaldo/Excel). Por defecto no
     * soportado, como delete; el transporte real lo implementa. */
    @Throws(IOException::class)
    fun getBytes(url: String, headers: Map<String, String> = emptyMap()): HttpBytesResponse {
        throw IOException("GET binario no soportado por este transporte")
    }

    /**
     * POST multipart con UN archivo (v2.3.0, POST /api/upload, campo
     * `images`). Por defecto no soportado, como delete: los fakes
     * que no lo necesitan siguen compilando; el transporte real lo
     * implementa con el cuerpo de ChatMedia.buildMultipartBody.
     */
    @Throws(IOException::class)
    fun postMultipart(
        url: String,
        fieldName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        headers: Map<String, String> = emptyMap()
    ): HttpResponse {
        throw IOException("multipart no soportado por este transporte")
    }
}

class HttpUrlConnectionTransport(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000
) : HttpTransport {

    override fun postJson(url: String, jsonBody: String): HttpResponse {
        return postJson(url, jsonBody, emptyMap())
    }

    override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): HttpResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        conn.outputStream.use { it.write(jsonBody.toByteArray(StandardCharsets.UTF_8)) }
        return readResponse(conn)
    }

    override fun get(url: String, headers: Map<String, String>): HttpResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return readResponse(conn)
    }

    override fun delete(url: String, headers: Map<String, String>): HttpResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return readResponse(conn)
    }

    override fun postMultipart(
        url: String,
        fieldName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        headers: Map<String, String>
    ): HttpResponse {
        val boundary = "----WACrmBoundary" + System.currentTimeMillis()
        val body = ChatMedia.buildMultipartBody(boundary, fieldName, fileName, mimeType, bytes)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = connectTimeoutMs
            readTimeout = 60_000
            setFixedLengthStreamingMode(body.size)
            setRequestProperty("Content-Type", ChatMedia.multipartContentType(boundary))
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        conn.outputStream.use { it.write(body) }
        return readResponse(conn)
    }

    override fun getBytes(url: String, headers: Map<String, String>): HttpBytesResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            // Respaldo/Excel por el túnel pueden tardar más que un JSON.
            readTimeout = 60_000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val status = conn.responseCode
        return if (status in 200..299) {
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            HttpBytesResponse(status, bytes)
        } else {
            val err = conn.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            conn.disconnect()
            HttpBytesResponse(status, ByteArray(0), err)
        }
    }

    private fun readResponse(conn: HttpURLConnection): HttpResponse {
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        return HttpResponse(status, body)
    }
}
