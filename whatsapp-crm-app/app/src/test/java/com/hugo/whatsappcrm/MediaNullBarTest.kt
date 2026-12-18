package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.1.0 — arreglos de las capturas reales de Hugo (2026-12-04):
 *  1. "null" debajo de cada burbuja del chat con Esposa.
 *  2. Imágenes que no se renderizan (solo "Imagen — toca para ver"
 *     y al tocar abría el navegador).
 *  3. Barra inferior con Contactos y etiquetas partidas.
 *  4. Cabecera con indicador de bot y botón Actualizar; sin buscador.
 *
 * Sobre el "null": el bot manda `reaction: null` y `mediaUrl: null`
 * explícitos (database.js messageRowToObject). El org.json que corre
 * EN EL TELÉFONO (el de Android) hace optString como
 * `object != null ? object.toString() : fallback`, y
 * JSONObject.NULL.toString() es "null": optString("reaction","")
 * devuelve "null", no "". El org.json de estas pruebas JVM
 * (json:20230618) sí devuelve "" para un null, así que el test viejo
 * pasaba aquí y la app pintaba "null" en vivo. Por eso el arreglo es
 * Models.optStr() con isNull() ANTES de optString (válido con los dos
 * org.json), y estos tests lo comprueban con JSON con nulos
 * explícitos, como los manda el bot.
 */
class MediaNullBarTest {

    private fun msgJson(
        text: String,
        mediaUrl: String?,
        type: String = "image",
        fromMe: Boolean = false
    ): JSONObject {
        val media = if (mediaUrl == null) "null" else "\"$mediaUrl\""
        return JSONObject(
            """{"id":"wamid.X","text":"$text","mediaUrl":$media,"fromMe":$fromMe,
                "timestamp":"2026-12-04T17:54:00.000Z","type":"$type",
                "quoted":null,"reaction":null,"deleted":false,"status":1}"""
        )
    }

    @Test
    fun `optStr devuelve null con JSON null explicito`() {
        val json = JSONObject("""{"reaction":null,"mediaUrl":null,"stepId":null,"name":"Ana"}""")
        assertNull(Models.optStr(json, "reaction"))
        assertNull(Models.optStr(json, "mediaUrl"))
        assertNull(Models.optStr(json, "stepId"))
        assertEquals("Ana", Models.optStr(json, "name"))
        assertEquals("", Models.optStrOrEmpty(json, "reaction"))
    }

    @Test
    fun `optStr descarta la cadena literal null`() {
        val json = JSONObject("""{"reaction":"null","mediaUrl":"NULL","text":"null"}""")
        assertNull(Models.optStr(json, "reaction"))
        assertNull(Models.optStr(json, "mediaUrl"))
        assertEquals("", Models.optStrOrEmpty(json, "text"))
        assertNull(Models.nullSafe("null"))
        assertNull(Models.nullSafe("  "))
        assertEquals("❤️", Models.nullSafe("❤️"))
    }

    @Test
    fun `los mensajes de la captura no traen ningun null visible`() {
        // Los 5 mensajes con imagen de la captura del chat con Esposa:
        // "Tiquito", "Dime corazón mío.", "¿Tienes 80 pesos en tu
        // tarjeta?", "Sip" y "?". Todos con reaction null en el JSON.
        val captions = listOf(
            "Tiquito",
            "Dime corazón mío.",
            "¿Tienes 80 pesos en tu tarjeta?",
            "Sip",
            "?"
        )
        for (caption in captions) {
            val m = Models.parseMessage(msgJson(caption, "/uploads/media_1.jpeg"))
            assertNull("reaction de '$caption'", m.reaction)
            assertNull("safeReaction de '$caption'", m.safeReaction)
            assertEquals("/uploads/media_1.jpeg", m.safeMediaUrl)
            assertEquals(caption, m.safeText)
            assertFalse("texto 'null' en '$caption'", m.safeText == "null")
        }
    }

    @Test
    fun `una reaccion real si se muestra`() {
        val json = JSONObject(
            """{"id":"wamid.R","text":"Hola","mediaUrl":null,"fromMe":false,
                "timestamp":"2026-12-04T17:54:00.000Z","type":"text",
                "quoted":null,"reaction":"❤️","deleted":false,"status":1}"""
        )
        val m = Models.parseMessage(json)
        assertEquals("❤️", m.safeReaction)
        assertNull(m.safeMediaUrl)
    }

    @Test
    fun `un mensaje de solo texto sin media no muestra imagen`() {
        val m = Models.parseMessage(msgJson("Hola, ¿qué tal?", null, "text"))
        assertNull(m.safeMediaUrl)
        assertNull(m.safeReaction)
        assertEquals("Hola, ¿qué tal?", m.safeText)
    }

    @Test
    fun `resolveMediaUrl compone la URL absoluta del bot`() {
        val base = "https://abc-123.trycloudflare.com"
        assertEquals(
            "https://abc-123.trycloudflare.com/uploads/media_1.jpeg",
            MediaLoader.resolveMediaUrl(base, "/uploads/media_1.jpeg")
        )
        assertEquals(
            "https://abc-123.trycloudflare.com/uploads/media_1.jpeg",
            MediaLoader.resolveMediaUrl("$base/", "uploads/media_1.jpeg")
        )
        assertEquals(
            "https://otro.com/foto.jpg",
            MediaLoader.resolveMediaUrl(base, "https://otro.com/foto.jpg")
        )
        assertNull(MediaLoader.resolveMediaUrl(base, null))
        assertNull(MediaLoader.resolveMediaUrl(base, ""))
        assertNull(MediaLoader.resolveMediaUrl(base, "null"))
        assertNull(MediaLoader.resolveMediaUrl("", "/uploads/media_1.jpeg"))
    }

    @Test
    fun `isImageMedia distingue imagen de video audio y documento`() {
        assertTrue(MediaLoader.isImageMedia("image", "/uploads/media_1.jpeg"))
        assertTrue(MediaLoader.isImageMedia("sticker", "/uploads/media_1.webp"))
        assertTrue(MediaLoader.isImageMedia(null, "/uploads/foto.png"))
        assertFalse(MediaLoader.isImageMedia("video", "/uploads/media_1.mp4"))
        assertFalse(MediaLoader.isImageMedia("audio", "/uploads/media_1.ogg"))
        assertFalse(MediaLoader.isImageMedia("document", "/uploads/archivo.pdf"))
        assertFalse(MediaLoader.isImageMedia("contact", null))
        assertFalse(MediaLoader.isImageMedia("poll", null))
    }

    @Test
    fun `nonImageLabel nombra el archivo sin abrir el navegador`() {
        assertEquals("Vídeo", MediaLoader.nonImageLabel("video", "/uploads/m.mp4"))
        assertEquals("Audio", MediaLoader.nonImageLabel("audio", "/uploads/m.ogg"))
        assertEquals("Documento", MediaLoader.nonImageLabel("document", "/uploads/a.pdf"))
        assertEquals("Multimedia", MediaLoader.nonImageLabel("text", "/uploads/m.dat"))
    }

    private fun chatsDePrueba(): List<ChatUser> = listOf(
        ChatUser("528994263202", "Esposa ❤️", "Me dormí una siesta", "2026-12-04T17:59:00.000Z", 0, false, null, false),
        ChatUser("528991234567", "José Pérez", "Hola, ¿cuánto es el préstamo?", "2026-12-04T17:00:00.000Z", 1, true, null, false),
        ChatUser("528993313834", "Ma Concepción", "Gracias", "2026-12-04T16:00:00.000Z", 0, true, null, false)
    )

    @Test
    fun `el buscador filtra por nombre telefono y ultimo mensaje`() {
        val chats = chatsDePrueba()
        assertEquals(3, Models.filterChats(chats, "").size)
        assertEquals(3, Models.filterChats(chats, "   ").size)
        val esposa = Models.filterChats(chats, "esposa")
        assertEquals(1, esposa.size)
        assertEquals("Esposa ❤️", esposa[0].displayName)
        // Sin acentos: "jose" casa con "José".
        val jose = Models.filterChats(chats, "jose")
        assertEquals(1, jose.size)
        assertEquals("José Pérez", jose[0].displayName)
        // Por teléfono: basta parte de los dígitos.
        val porTel = Models.filterChats(chats, "8991234567")
        assertEquals(1, porTel.size)
        // Por último mensaje.
        val porMsg = Models.filterChats(chats, "siesta")
        assertEquals(1, porMsg.size)
        assertEquals("Esposa ❤️", porMsg[0].displayName)
        assertTrue(Models.filterChats(chats, "nadie").isEmpty())
    }

    @Test
    fun `MediaLoader download baja los bytes de uploads`() {
        // Servidor mínimo con ServerSocket (sin com.sun): sirve unos
        // bytes como si fueran /uploads/media_1.jpeg y un 404.
        // La decodificación a Bitmap es de Android y no corre en JVM;
        // aquí se comprueba la bajada real con el token en cabecera.
        val body = "FAKEJPEG-BYTES".toByteArray(Charsets.UTF_8)
        val server = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val thread = Thread {
            repeat(4) {
                try {
                    val socket = server.accept()
                    socket.use { s ->
                        val reader = java.io.BufferedReader(java.io.InputStreamReader(s.getInputStream()))
                        var line: String?
                        var path = ""
                        var first = true
                        do {
                            line = reader.readLine()
                            if (first && line != null) path = line.split(" ").getOrNull(1) ?: ""
                            first = false
                        } while (line != null && line.isNotEmpty())
                        val out = s.getOutputStream()
                        if (path == "/uploads/media_1.jpeg") {
                            val head = "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.UTF_8)
                            out.write(head)
                            out.write(body)
                        } else {
                            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.UTF_8))
                        }
                        out.flush()
                    }
                } catch (e: Exception) {
                    // El servidor se cierra al terminar el test.
                }
            }
        }
        thread.start()
        try {
            // En esta VM el cortafuegos intercepta el TCP que sale de
            // un proceso JVM (igual que en HttpTransportSocketTest): si
            // el loopback no llega al servidor, el test se salta aquí
            // y corre de verdad en Actions.
            val loopbackOk = try {
                java.net.Socket().use { s ->
                    s.connect(java.net.InetSocketAddress("127.0.0.1", port), 2000)
                    s.soTimeout = 2000
                    s.getOutputStream().write("GET /uploads/media_1.jpeg HTTP/1.0\r\n\r\n".toByteArray())
                    val buf = ByteArray(64)
                    val n = s.getInputStream().read(buf)
                    n > 0 && String(buf, 0, n, Charsets.UTF_8).startsWith("HTTP/1.")
                }
            } catch (e: Exception) {
                false
            }
            org.junit.Assume.assumeTrue("loopback TCP bloqueado en este entorno", loopbackOk)
            val ok = MediaLoader.download("http://127.0.0.1:$port/uploads/media_1.jpeg", "token-de-prueba")
            assertTrue(ok != null && ok.contentEquals(body))
            assertNull(MediaLoader.download("http://127.0.0.1:$port/uploads/no-existe.jpg", "token-de-prueba"))
        } finally {
            try { server.close() } catch (e: Exception) { }
        }
    }

    @Test
    fun `la barra inferior tiene 5 secciones sin Contactos`() {
        assertEquals(5, BOTTOM_SECTIONS.size)
        assertEquals(
            listOf(Section.CHATS, Section.FLUJO, Section.PREGUNTAS, Section.AGENDA, Section.CONFIG),
            BOTTOM_SECTIONS
        )
        assertFalse(BOTTOM_SECTIONS.contains(Section.CONTACTOS))
        // La etiqueta más larga es "Configuración" (13 letras): a 11 sp
        // mide ~69 dp y cabe en los 72 dp que le tocan a 360 dp de ancho.
        assertEquals(13, Section.CONFIG.title.length)
        for (s in BOTTOM_SECTIONS) assertTrue(s.title.length <= 13)
    }

    @Test
    fun `el tema oscuro existe con los valores de WhatsApp real`() {
        // Paletas en CrmTheme.kt (sin inflar Compose en JVM: se lee el
        // archivo, como hace NoWebViewTest con las pantallas).
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        var theme: File? = null
        while (dir != null && theme == null) {
            val f = File(dir, "app/src/main/java/com/hugo/whatsappcrm/CrmTheme.kt")
            if (f.isFile) theme = f
            dir = dir.parentFile
        }
        val src = theme!!.readText()
        assertTrue(src.contains("isSystemInDarkTheme"))
        assertTrue(src.contains("0xFF0B141A"))
        assertTrue(src.contains("0xFF1F2C34"))
        assertTrue(src.contains("0xFF005C4B"))
        assertTrue(src.contains("0xFFE9EDEF"))
        assertTrue(src.contains("0xFF2A3942"))
        assertTrue(src.contains("0xFFEFEAE2"))
    }

    @Test
    fun `la lista tiene buscador y la cabecera ya no tiene Actualizar`() {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        var screens: File? = null
        while (dir != null && screens == null) {
            val f = File(dir, "app/src/main/java/com/hugo/whatsappcrm/AppScreens.kt")
            if (f.isFile) screens = f
            dir = dir.parentFile
        }
        val src = screens!!.readText()
        val list = src.substringAfter("fun ChatListScreen").substringBefore("fun ChatRow")
        assertTrue(list.contains("Buscar chats"))
        assertTrue(list.contains("Models.filterChatIndex"))
        assertFalse("la lista ya no llama a onRefresh", list.contains("onRefresh"))
        assertFalse("la lista ya no pinta el estado del bot", list.contains("statusText"))
        assertTrue("la barra usa las 5 secciones", src.contains("for (section in BOTTOM_SECTIONS)"))
        // Actualizado en v2.4.2: la barra ya no lleva etiquetas (solo
        // iconos en la píldora flotante), así que ya no hay maxLines
        // ni softWrap en ella; lo que se comprueba es la píldora.
        assertTrue("la barra es la píldora flotante", src.contains("fun CrmBottomBar"))
        assertTrue(src.contains("floatingBarHeightDp(screenWidthDp)"))
        // v2.5.8: el unico ACTION_VIEW es el documento de la burbuja
        // (archivo local con FileProvider), nunca una URL en el navegador.
        assertTrue(src.contains("FileProvider.getUriForFile("))
        assertFalse("nada abre el navegador", src.contains("ACTION_VIEW, Uri.parse"))
    }
}
