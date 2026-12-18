package com.hugo.whatsappcrm

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.3.0 — "darle al chat los poderes de la versión de escritorio":
 * clip (foto/vídeo, documento, sticker, contacto, encuesta), audio
 * AAC, mover al cliente, botones del filtro y vista Por niveles /
 * Todas en Flujo. Todo contra la API real del bot nuevo ESM, con los
 * hallazgos verificados en el código del panel (ver NOTAS.md):
 *  - POST /api/upload (multipart, campo `images`) -> {urls:[...]}
 *  - POST /api/send-message {phone, text, mediaUrl, mediaType,
 *    mimetype, fileName, contact, poll}
 *  - POST /api/crm/execute {phone, stepId} (mover y filtro: el mismo)
 *  - GET /api/contacts (selector de contactos del clip)
 *  - user_update trae current_step (panelSocket.js:263); la v2.2.2
 *    lo perdía al parsear y los botones del filtro no se actualizaban.
 *  - "Por Niveles" de la pantalla de Flujo es navegación por migas
 *    de pan con raíces (findFlowRoots), NO la secuencia lineal del
 *    cajón del chat (esa sigue para "Mover al cliente").
 */
class V230Test {

    private class FakeHttp(
        private val responses: Map<String, HttpResponse>
    ) : HttpTransport {
        val posts = mutableListOf<Triple<String, String, Map<String, String>>>()
        val gets = mutableListOf<Pair<String, Map<String, String>>>()
        val multiparts = mutableListOf<MultipartCall>()

        data class MultipartCall(
            val url: String,
            val fieldName: String,
            val fileName: String,
            val mimeType: String,
            val bytes: ByteArray,
            val headers: Map<String, String>
        )

        override fun postJson(url: String, jsonBody: String): HttpResponse =
            postJson(url, jsonBody, emptyMap())

        override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): HttpResponse {
            posts += Triple(url, jsonBody, headers)
            return responses[url] ?: HttpResponse(404, "{}")
        }

        override fun get(url: String, headers: Map<String, String>): HttpResponse {
            gets += url to headers
            return responses[url] ?: HttpResponse(404, "{}")
        }

        override fun postMultipart(
            url: String,
            fieldName: String,
            fileName: String,
            mimeType: String,
            bytes: ByteArray,
            headers: Map<String, String>
        ): HttpResponse {
            multiparts += MultipartCall(url, fieldName, fileName, mimeType, bytes, headers)
            return responses[url] ?: HttpResponse(404, "{}")
        }
    }

    private fun step(
        id: String,
        type: String = "message",
        message: String = "",
        nextStep: String = "",
        options: List<FlowOption> = emptyList()
    ): FlowStep = FlowStep(id, type, message, nextStep, options, emptyList(), "", "{}")

    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }

    private fun mainSrc(name: String): String =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/$name").readText()

    // ------------------------------------------------ validación de archivos
    @Test
    fun `imagen de 10 MB pasa y de 10 MB mas 1 falla`() {
        assertNull(ChatMedia.validateImageFile("image/jpeg", 10L * 1024 * 1024))
        assertNull(ChatMedia.validateMediaFile("image/jpeg", 10L * 1024 * 1024))
        val err = ChatMedia.validateImageFile("image/jpeg", 10L * 1024 * 1024 + 1)
        assertNotNull(err)
        assertTrue(err!!.contains("10 MB"))
    }

    @Test
    fun `video de 50 MB pasa y de 50 MB mas 1 falla`() {
        assertNull(ChatMedia.validateMediaFile("video/mp4", 50L * 1024 * 1024))
        val err = ChatMedia.validateMediaFile("video/mp4", 50L * 1024 * 1024 + 1)
        assertNotNull(err)
        assertTrue(err!!.contains("50 MB"))
    }

    @Test
    fun `el video no tiene que ser imagen`() {
        assertNull(ChatMedia.validateMediaFile("video/mp4", 1024))
        assertEquals("video", ChatMedia.mediaTypeFor("video/mp4"))
        assertEquals("image", ChatMedia.mediaTypeFor("image/png"))
    }

    @Test
    fun `un archivo que no es imagen ni video falla`() {
        assertEquals("Solo se permiten imágenes", ChatMedia.validateMediaFile("application/pdf", 100))
        assertEquals("Solo se permiten imágenes", ChatMedia.validateMediaFile(null, 100))
    }

    @Test
    fun `documento de 50 MB pasa y de 50 MB mas 1 falla`() {
        assertNull(ChatMedia.validateDocumentFile(50L * 1024 * 1024))
        val err = ChatMedia.validateDocumentFile(50L * 1024 * 1024 + 1)
        assertNotNull(err)
        assertTrue(err!!.contains("50 MB"))
    }

    // ---------------------------------------------------------------- encuesta
    @Test
    fun `la encuesta exige pregunta y de 2 a 12 opciones`() {
        assertNotNull(ChatMedia.validatePoll("", listOf("Sí", "No")))
        assertNotNull(ChatMedia.validatePoll("¿Te gustó?", listOf("Sí")))
        assertNotNull(ChatMedia.validatePoll("¿Te gustó?", listOf("Sí", "  ", "")))
        assertNull(ChatMedia.validatePoll("¿Te gustó?", listOf("Sí", "No")))
        assertNull(ChatMedia.validatePoll("¿Te gustó?", (1..12).map { "Op$it" }))
        assertNotNull(ChatMedia.validatePoll("¿Te gustó?", (1..13).map { "Op$it" }))
    }

    // ------------------------------------------------------------------ vCard
    @Test
    fun `la vCard es la misma del panel con waid`() {
        val vcard = ChatMedia.buildVCard("Ana Prueba", "528991234567")
        assertEquals(
            "BEGIN:VCARD\nVERSION:3.0\nN:;Ana Prueba;;;\nFN:Ana Prueba\n" +
                "TEL;type=CELL;type=VOICE;waid=528991234567:+528991234567\nEND:VCARD",
            vcard
        )
    }

    // ------------------------------------------------------- cuerpo del envío
    @Test
    fun `send-message de imagen lleva mediaType y mimetype sin fileName`() {
        val body = JSONObject(
            ChatMedia.buildSendMediaBody("528991234567", "Mira", "/uploads/a.jpg", "image", "image/jpeg", null)
        )
        assertEquals("528991234567", body.getString("phone"))
        assertEquals("Mira", body.getString("text"))
        assertEquals("/uploads/a.jpg", body.getString("mediaUrl"))
        assertEquals("image", body.getString("mediaType"))
        assertEquals("image/jpeg", body.getString("mimetype"))
        assertFalse(body.has("fileName"))
        assertFalse(body.has("contact"))
        assertFalse(body.has("poll"))
    }

    @Test
    fun `send-message de documento lleva fileName y texto vacio`() {
        val body = JSONObject(
            ChatMedia.buildSendMediaBody("528991234567", "", "/uploads/a.pdf", "document", "application/pdf", "contrato.pdf")
        )
        assertEquals("document", body.getString("mediaType"))
        assertEquals("contrato.pdf", body.getString("fileName"))
        assertEquals("", body.getString("text"))
    }

    @Test
    fun `send-message de contacto lleva displayName y vcard`() {
        val body = JSONObject(
            ChatMedia.buildSendMediaBody(
                "528991234567", "", null, "contact", null, null,
                contact = SavedContact("Ana Prueba", "528991234567")
            )
        )
        assertEquals("contact", body.getString("mediaType"))
        val contact = body.getJSONObject("contact")
        assertEquals("Ana Prueba", contact.getString("displayName"))
        assertTrue(contact.getString("vcard").contains("waid=528991234567"))
    }

    @Test
    fun `send-message de encuesta lleva name y values`() {
        val body = JSONObject(
            ChatMedia.buildSendMediaBody(
                "528991234567", "", null, "poll", null, null,
                poll = "¿Te gustó?" to listOf("Sí", "No")
            )
        )
        assertEquals("poll", body.getString("mediaType"))
        val poll = body.getJSONObject("poll")
        assertEquals("¿Te gustó?", poll.getString("name"))
        assertEquals(2, poll.getJSONArray("values").length())
        assertEquals("Sí", poll.getJSONArray("values").getString(0))
    }

    // ------------------------------------------------------------- subida
    @Test
    fun `parseUploadResponse devuelve la primera URL`() {
        assertEquals("/uploads/123-a.jpg", ChatMedia.parseUploadResponse("""{"urls":["/uploads/123-a.jpg"]}"""))
        assertNull(ChatMedia.parseUploadResponse("""{"urls":[]}"""))
        assertNull(ChatMedia.parseUploadResponse("""{}"""))
        assertNull(ChatMedia.parseUploadResponse("no-json"))
    }

    @Test
    fun `el cuerpo multipart lleva el campo images con nombre y MIME`() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val body = ChatMedia.buildMultipartBody("B1", "images", "foto.jpg", "image/jpeg", bytes)
        val text = String(body, Charsets.UTF_8)
        assertTrue(text.startsWith("--B1\r\nContent-Disposition: form-data; name=\"images\"; filename=\"foto.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n"))
        assertTrue(text.endsWith("\r\n--B1--\r\n"))
        // Los bytes del archivo van entre la cabecera y el cierre.
        val headLen = "--B1\r\nContent-Disposition: form-data; name=\"images\"; filename=\"foto.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray(Charsets.UTF_8).size
        for (i in bytes.indices) assertEquals(bytes[i], body[headLen + i])
        assertEquals(
            "multipart/form-data; boundary=B1",
            ChatMedia.multipartContentType("B1")
        )
    }

    // --------------------------------------------------------- audio y sticker
    @Test
    fun `el audio nativo es m4a AAC no webm`() {
        assertEquals("audio-123.m4a", ChatMedia.audioFileName(123))
        assertEquals("audio/mp4", ChatMedia.AUDIO_MIMETYPE)
    }

    @Test
    fun `el sticker se llama como en el panel`() {
        assertEquals("sticker-456.webp", ChatMedia.stickerFileName(456))
    }

    @Test
    fun `el temporizador de grabacion es m colon ss`() {
        assertEquals("0:00", ChatMedia.formatRecDuration(0))
        assertEquals("0:05", ChatMedia.formatRecDuration(5))
        assertEquals("1:05", ChatMedia.formatRecDuration(65))
        assertEquals("10:00", ChatMedia.formatRecDuration(600))
    }

    @Test
    fun `la escala del sticker deja el lado mayor en 512`() {
        assertEquals(0.5f, ChatMedia.stickerScale(1024, 768))
        assertEquals(1f, ChatMedia.stickerScale(512, 512))
        assertEquals(1f, ChatMedia.stickerScale(100, 100))
        assertEquals(512 to 384, ChatMedia.stickerTargetSize(1024, 768))
        assertEquals(100 to 100, ChatMedia.stickerTargetSize(100, 100))
    }

    // --------------------------------------------------------------- contactos
    @Test
    fun `parseContacts ignora filas sin telefono`() {
        val list = ChatMedia.parseContacts(
            """[{"phone":"528991234567","name":"Ana"},{"phone":"","name":"Sin tel"},{"name":"Sin phone"}]"""
        )
        assertEquals(1, list.size)
        assertEquals("Ana", list[0].name)
        assertEquals("528991234567", list[0].phone)
        assertEquals(emptyList<SavedContact>(), ChatMedia.parseContacts("no-json"))
    }

    @Test
    fun `el filtro de contactos busca por nombre o telefono y corta en 50`() {
        val contacts = listOf(
            SavedContact("Ana Prueba", "528991234567"),
            SavedContact("Carlos", "528997654321"),
            SavedContact("Anacleto", "528990000000")
        )
        assertEquals(2, ChatMedia.filterContacts(contacts, "ana").size)
        assertEquals(1, ChatMedia.filterContacts(contacts, "7654").size)
        assertEquals(3, ChatMedia.filterContacts(contacts, "").size)
        val many = (1..60).map { SavedContact("C$it", "5289900000$it") }
        assertEquals(50, ChatMedia.filterContacts(many, "").size)
    }

    // ------------------------------------------------------- botones del filtro
    @Test
    fun `filterOptions solo pinta botones en pasos filtro con opciones`() {
        val filtro = step("F", type = "filtro", options = listOf(FlowOption("Sí", "A"), FlowOption("No", "B")))
        assertEquals(2, ChatMedia.filterOptions(filtro).size)
        assertEquals("A", ChatMedia.filterOptions(filtro)[0].nextStep)
        assertEquals(emptyList<FlowOption>(), ChatMedia.filterOptions(step("M", type = "message")))
        assertEquals(emptyList<FlowOption>(), ChatMedia.filterOptions(step("F2", type = "filtro")))
        assertEquals(emptyList<FlowOption>(), ChatMedia.filterOptions(null))
    }

    // -------------------------------------------- raíces y navegación del flujo
    @Test
    fun `findFlowRoots son los pasos que nadie apunta`() {
        val steps = listOf(
            step("BIENVENIDA", nextStep = "A"),
            step("A", nextStep = "B"),
            step("B"),
            step("C"),
            step("D", nextStep = "C"),
            step("E", options = listOf(FlowOption("Ir", "B")))
        )
        // Apuntados: A, B, C. Raíces en orden de entrada: BIENVENIDA, D, E.
        assertEquals(listOf("BIENVENIDA", "D", "E"), BotSections.findFlowRoots(steps).map { it.id })
        assertEquals(emptyList<FlowStep>(), BotSections.findFlowRoots(emptyList()))
    }

    @Test
    fun `un paso apuntado por un paso inexistente no es raiz`() {
        // Como en el panel: el Set se llena con todos los next_step,
        // existan o no en el flujo.
        val steps = listOf(step("A", nextStep = "FANTASMA"), step("FANTASMA"))
        assertEquals(listOf("A"), BotSections.findFlowRoots(steps).map { it.id })
    }

    @Test
    fun `Ver Todos lista todos los pasos en orden alfabetico`() {
        val steps = listOf(step("B"), step("A"), step("C"))
        assertEquals(listOf("A", "B", "C"), BotSections.alphabeticalFlowOrder(steps).map { it.id })
        assertEquals(
            listOf("A", "B", "C"),
            BotSections.visibleFlowSteps(steps, emptyList(), true).map { it.id }
        )
    }

    @Test
    fun `flowChildren da opciones o Siguiente o nada`() {
        val conOpciones = step("M", options = listOf(FlowOption("Uno", "A"), FlowOption("Dos", "B")))
        assertEquals(listOf("Uno", "Dos"), BotSections.flowChildren(conOpciones).map { it.label })
        val conSiguiente = step("M2", nextStep = "X")
        assertEquals(listOf("Siguiente"), BotSections.flowChildren(conSiguiente).map { it.label })
        assertEquals("X", BotSections.flowChildren(conSiguiente)[0].nextStep)
        assertEquals(emptyList<FlowOption>(), BotSections.flowChildren(step("FIN")))
    }

    @Test
    fun `el camino entra salta y se resetea como en el panel`() {
        val path = BotSections.enterFlowStep(emptyList(), "A")
        assertEquals(listOf("A"), path)
        val path2 = BotSections.enterFlowStep(path, "B")
        assertEquals(listOf("A", "B"), path2)
        assertEquals(listOf("A"), BotSections.jumpFlowTo(path2, 0))
        assertEquals(listOf("A", "B"), BotSections.jumpFlowTo(path2, 5))
        assertEquals(emptyList<String>(), BotSections.jumpFlowTo(path2, -1))
    }

    @Test
    fun `visibleFlowSteps en niveles muestra raices o solo el paso actual`() {
        val steps = listOf(
            step("BIENVENIDA", nextStep = "A"),
            step("A", nextStep = "B"),
            step("B"),
            step("C")
        )
        assertEquals(
            listOf("BIENVENIDA", "C"),
            BotSections.visibleFlowSteps(steps, emptyList(), false).map { it.id }
        )
        assertEquals(
            listOf("A"),
            BotSections.visibleFlowSteps(steps, listOf("A"), false).map { it.id }
        )
        // Paso del camino borrado: se vuelve a las raíces, no vacío.
        assertEquals(
            listOf("BIENVENIDA", "C"),
            BotSections.visibleFlowSteps(steps, listOf("BORRADO"), false).map { it.id }
        )
    }

    @Test
    fun `sin raices por ciclo total se muestra el primer paso alfabetico`() {
        val steps = listOf(step("B", nextStep = "A"), step("A", nextStep = "B"))
        assertEquals(listOf("A"), BotSections.visibleFlowSteps(steps, emptyList(), false).map { it.id })
        assertEquals(emptyList<FlowStep>(), BotSections.visibleFlowSteps(emptyList(), emptyList(), false))
    }

    // ------------------------------------------------------------------ CrmApi
    @Test
    fun `uploadMedia sube multipart al campo images con el token`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/upload" to HttpResponse(200, """{"urls":["/uploads/1-a.jpg"]}"""))
        )
        val r = CrmApi(http).uploadMedia("https://srv.example", "tok123", "foto.jpg", "image/jpeg", byteArrayOf(9, 9))
        assertTrue(r is ApiResult.Ok)
        assertEquals("/uploads/1-a.jpg", (r as ApiResult.Ok).value)
        assertEquals(1, http.multiparts.size)
        val call = http.multiparts[0]
        assertEquals("https://srv.example/api/upload", call.url)
        assertEquals("images", call.fieldName)
        assertEquals("foto.jpg", call.fileName)
        assertEquals("image/jpeg", call.mimeType)
        assertEquals("tok123", call.headers["x-api-token"])
    }

    @Test
    fun `uploadMedia sin URL del servidor es HttpError`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/upload" to HttpResponse(200, """{"urls":[]}"""))
        )
        val r = CrmApi(http).uploadMedia("https://srv.example", "tok123", "foto.jpg", "image/jpeg", byteArrayOf(1))
        assertTrue(r is ApiResult.HttpError)
    }

    @Test
    fun `sendMediaMessage manda el cuerpo tal cual a send-message`() {
        val body = ChatMedia.buildSendMediaBody("528991234567", "Hola", "/uploads/a.jpg", "image", "image/jpeg", null)
        val http = FakeHttp(
            mapOf("https://srv.example/api/send-message" to HttpResponse(200, """{"success":true}"""))
        )
        val r = CrmApi(http).sendMediaMessage("https://srv.example", "tok123", body)
        assertTrue(r is ApiResult.Ok)
        assertEquals("https://srv.example/api/send-message", http.posts[0].first)
        assertEquals(body, http.posts[0].second)
        assertEquals("tok123", http.posts[0].third["x-api-token"])
    }

    @Test
    fun `executeCrm manda phone y stepId y el 503 es bot offline`() {
        val http = FakeHttp(
            mapOf("https://srv.example/api/crm/execute" to HttpResponse(200, """{"success":true}"""))
        )
        val r = CrmApi(http).executeCrm("https://srv.example", "tok123", "528991234567", "CITA")
        assertTrue(r is ApiResult.Ok)
        val sent = JSONObject(http.posts[0].second)
        assertEquals("528991234567", sent.getString("phone"))
        assertEquals("CITA", sent.getString("stepId"))
        assertEquals("tok123", http.posts[0].third["x-api-token"])

        val offline = FakeHttp(
            mapOf("https://srv.example/api/crm/execute" to HttpResponse(503, """{"error":"El bot de WhatsApp está offline."}"""))
        )
        val r2 = CrmApi(offline).executeCrm("https://srv.example", "tok123", "528991234567", "CITA")
        assertTrue(r2 is ApiResult.HttpError)
        assertEquals(503, (r2 as ApiResult.HttpError).status)
    }

    @Test
    fun `getContacts manda el token y parsea la lista`() {
        val http = FakeHttp(
            mapOf(
                "https://srv.example/api/contacts" to HttpResponse(
                    200,
                    """[{"phone":"528991234567","name":"Ana"},{"phone":"528997654321","name":"Carlos"}]"""
                )
            )
        )
        val r = CrmApi(http).getContacts("https://srv.example", "tok123")
        assertTrue(r is ApiResult.Ok)
        val contacts = (r as ApiResult.Ok).value
        assertEquals(2, contacts.size)
        assertEquals("Ana", contacts[0].name)
        assertEquals("tok123", http.gets[0].second["x-api-token"])
    }

    // ------------------------------------------------------ persistencia de vista
    @Test
    fun `la vista del flujo es niveles por defecto y se guarda`() {
        val fake = FakePrefs()
        val key = TestKeyProvider.newKey()
        val store = SecureStore(fake.prefs, AesGcmCrypto { key })
        assertEquals(BotSections.FLOW_VIEW_NIVELES, store.flowViewMode)
        store.saveFlowViewMode(BotSections.FLOW_VIEW_TODAS)
        assertEquals(BotSections.FLOW_VIEW_TODAS, store.flowViewMode)
        store.saveFlowViewMode("otra-cosa")
        assertEquals(BotSections.FLOW_VIEW_NIVELES, store.flowViewMode)
    }

    // ------------------------------------------------- user_update con el paso
    @Test
    fun `user_update con current_step se parsea`() {
        val packet = """42["user_update",{"phone":"528991234567","name":"Ana","bot_enabled":true,"current_step":"FILTRO_1"}]"""
        val event = SocketEvents.parseEvent(packet)
        assertTrue(event is SocketEvent.UserUpdate)
        val update = event as SocketEvent.UserUpdate
        assertEquals("FILTRO_1", update.currentStep)
        assertEquals("Ana", update.name)
        assertEquals(true, update.botEnabled)
    }

    @Test
    fun `user_update sin current_step deja el paso como null`() {
        val packet = """42["user_update",{"phone":"528991234567","bot_enabled":false}]"""
        val event = SocketEvents.parseEvent(packet) as SocketEvent.UserUpdate
        assertNull(event.currentStep)
        assertEquals(false, event.botEnabled)
    }

    @Test
    fun `ChatStore actualiza el paso con user_update y no lo borra si no viene`() {
        val store = ChatStore()
        store.applyUsers(
            listOf(
                ChatUser("528991234567", "Ana", "Hola", "2026-12-05T10:00:00.000Z", 0, true, "PASO_A", false)
            )
        )
        store.applyEvent(SocketEvent.UserUpdate("528991234567", null, null, "FILTRO_1"))
        assertEquals("FILTRO_1", store.chats[0].currentStep)
        store.applyEvent(SocketEvent.UserUpdate("528991234567", "Ana Nueva", null, null))
        assertEquals("FILTRO_1", store.chats[0].currentStep)
        assertEquals("Ana Nueva", store.chats[0].name)
    }

    // ----------------------------------------------------- burbuja optimista
    @Test
    fun `la burbuja optimista se pinta y el refresco la reemplaza`() {
        val store = ChatStore()
        store.openChat("528991234567")
        val tmp = ChatMessage(
            id = "tmp-media-1", text = "📷 Imagen", mediaUrl = null, fromMe = true,
            stepId = null, timestamp = ChatMedia.isoNowUtc(), type = "image",
            reaction = null, deleted = false, status = 1
        )
        store.addOptimisticMessage("528991234567", tmp)
        assertEquals(1, store.openMessages.size)
        assertEquals("tmp-media-1", store.openMessages[0].id)
        val real = ChatMessage(
            id = "wamid.9", text = "📷 Imagen", mediaUrl = "/uploads/1.jpg", fromMe = true,
            stepId = null, timestamp = ChatMedia.isoNowUtc(), type = "image",
            reaction = null, deleted = false, status = 1
        )
        store.applyMessages("528991234567", listOf(real))
        assertEquals(1, store.openMessages.size)
        assertEquals("wamid.9", store.openMessages[0].id)
    }

    @Test
    fun `removeOptimisticMessage quita solo la burbuja temporal`() {
        val store = ChatStore()
        store.openChat("528991234567")
        val real = ChatMessage(
            id = "wamid.1", text = "Hola", mediaUrl = null, fromMe = false,
            stepId = null, timestamp = ChatMedia.isoNowUtc(), type = "text",
            reaction = null, deleted = false, status = 1
        )
        val tmp = real.copy(id = "tmp-media-2", text = "🎵 Audio", fromMe = true, type = "audio")
        store.applyMessages("528991234567", listOf(real))
        store.addOptimisticMessage("528991234567", tmp)
        assertEquals(2, store.openMessages.size)
        store.removeOptimisticMessage("528991234567", "tmp-media-2")
        assertEquals(1, store.openMessages.size)
        assertEquals("wamid.1", store.openMessages[0].id)
        store.removeOptimisticMessage("528991234567", "tmp-que-no-existe")
        assertEquals(1, store.openMessages.size)
    }

    // --------------------------------------------------- permisos y cableado
    @Test
    fun `RECORD_AUDIO es el permiso de Android y el Manifest lo declara`() {
        assertEquals("android.permission.RECORD_AUDIO", AppPermissions.RECORD_AUDIO)
        val manifest = projectFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""android.permission.RECORD_AUDIO"""))
    }

    @Test
    fun `ChatScreen tiene clip microfono Mover y botones del filtro`() {
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        assertTrue("botón del clip", chat.contains("WaClipIcon"))
        assertTrue("menú del clip", chat.contains("showClipMenu"))
        assertTrue("las 11 opciones del clip", chat.contains("Respuesta rápida") && chat.contains("Catálogo") && chat.contains("Pedido"))
        assertTrue("aviso de Evento", chat.contains("Los eventos necesitan la API oficial de WhatsApp Business"))
        assertTrue("micrófono", chat.contains("WaMicIcon"))
        assertTrue("botón de enviar", chat.contains("WaSendIcon"))
        assertTrue("permiso al tocar el micrófono", chat.contains("AppPermissions.RECORD_AUDIO"))
        assertTrue("barra de grabación", chat.contains("Grabando"))
        assertTrue("previsualizar audio", chat.contains("Reproducir"))
        assertTrue("botón Mover en la cabecera", chat.contains("\"Mover\""))
        assertTrue("lista de mover", chat.contains("showMovePanel"))
        assertTrue("confirmación de mover", chat.contains("confirmMoveStep"))
        assertTrue("chips del filtro", chat.contains("filterOpts"))
        assertTrue("confirmación del filtro", chat.contains("confirmFilter"))
        assertTrue("vista previa con pie", chat.contains("mediaPreview") && chat.contains("Añade un pie de foto"))
        assertTrue("selector de contacto", chat.contains("showContactPicker"))
        assertTrue("diálogo de encuesta", chat.contains("showPollDialog"))
        assertTrue("el switch del chat sigue intacto", chat.contains("Switch(") && chat.contains("Bot activado"))
    }

    @Test
    fun `FlowScreen tiene selector Por niveles Todas migas y chips`() {
        val src = mainSrc("AppScreens.kt")
        val flow = src.substringAfter("fun FlowScreen").substringBefore("fun CreateFlowStepDialog")
        assertTrue(flow.contains("\"Por niveles\""))
        assertTrue(flow.contains("\"Todas\""))
        assertTrue(flow.contains("Menú Principal"))
        assertTrue(flow.contains("Inicio"))
        assertTrue(flow.contains("flowPath"))
        assertTrue(flow.contains("BotSections.flowChildren"))
        assertTrue(flow.contains("FIN DEL FLUJO"))
        assertTrue("el editor de pasos sigue", flow.contains("FlowStepEditor"))
        assertTrue("el FAB + sigue", flow.contains("SectionFab"))
    }

    @Test
    fun `MainActivity conecta mover multimedia y vista del flujo`() {
        val src = mainSrc("MainActivity.kt")
        assertTrue(src.contains("onExecuteStep = { stepId, reactivate -> executeStepInChat"))
        assertTrue(src.contains("onSendMedia = { file, caption -> sendMediaFile"))
        assertTrue(src.contains("onSendSticker = { webp -> sendSticker"))
        assertTrue(src.contains("onSendAudio = { file, seconds -> sendAudio"))
        assertTrue(src.contains("onSendContact = { contact -> sendContact"))
        assertTrue(src.contains("onSendPoll = { question, values -> sendPoll"))
        assertTrue(src.contains("flowViewMode = flowViewMode"))
        assertTrue(src.contains("store.saveFlowViewMode(mode)"))
        assertTrue(src.contains("api.executeCrm("))
        assertTrue(src.contains("api.uploadMedia("))
        assertTrue(src.contains("api.getContacts("))
        assertTrue(src.contains("loadSection(Section.FLUJO)"))
    }

    @Test
    fun `version interna y artefacto fijo de Actions`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(Regex("""versionCode \d+""").containsMatchIn(gradle))
        assertTrue(Regex("""versionName '[0-9]+\.[0-9]+\.[0-9]+'""").containsMatchIn(gradle))
        val workflow = projectFile(".github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }
}
