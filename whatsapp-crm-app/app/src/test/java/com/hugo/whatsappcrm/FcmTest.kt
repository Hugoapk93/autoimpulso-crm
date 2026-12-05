package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Fake que captura URL, cabeceras y cuerpo del POST con cabeceras. */
class HeaderCapturingTransport(
    private val handler: (url: String, body: String?) -> HttpResponse
) : HttpTransport {
    var lastUrl = ""
    var lastBody: String? = null
    var lastHeaders: Map<String, String> = emptyMap()

    override fun postJson(url: String, jsonBody: String): HttpResponse {
        lastUrl = url
        lastBody = jsonBody
        return handler(url, jsonBody)
    }

    override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): HttpResponse {
        lastUrl = url
        lastBody = jsonBody
        lastHeaders = headers
        return handler(url, jsonBody)
    }

    override fun get(url: String, headers: Map<String, String>): HttpResponse {
        throw IOException("GET no usado en estas pruebas")
    }
}

class FcmPayloadTest {

    private val url = "https://abc-123.trycloudflare.com"
    private val phone = "528991111111"

    // ---------------------------------------------------------- parseo

    @Test
    fun `new_client se parsea con titulo cuerpo telefono y url`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "new_client",
                "title" to "Nuevo cliente: Ana",
                "body" to "Hola, quiero info",
                "phone" to phone,
                "url" to "/#activity?chat=$phone"
            )
        )
        assertEquals("new_client", n?.type)
        assertEquals("Nuevo cliente: Ana", n?.title)
        assertEquals("Hola, quiero info", n?.body)
        assertEquals(phone, n?.phone)
        assertEquals("/#activity?chat=$phone", n?.chatUrl())
        assertTrue(n?.actions.isNullOrEmpty() == true)
    }

    @Test
    fun `filter sin opciones se parsea con 0 acciones`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "filter",
                "title" to "Cliente en filtro: Ana",
                "body" to "Datos del cliente:\nNombre: Ana",
                "phone" to phone,
                "url" to "/#activity?chat=$phone",
                "stepId" to "FILTRO_APROBAR"
            )
        )
        assertEquals("filter", n?.type)
        assertEquals("FILTRO_APROBAR", n?.stepId)
        assertEquals(0, n?.actions?.size)
    }

    @Test
    fun `filter con 1 accion`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "filter",
                "title" to "Cliente en filtro: Ana",
                "body" to "Datos del cliente:",
                "phone" to phone,
                "url" to "/#activity?chat=$phone",
                "stepId" to "FILTRO_APROBAR",
                "opt0_label" to "Aprobar",
                "opt0_step" to "APROBADO"
            )
        )
        assertEquals(1, n?.actions?.size)
        assertEquals("Aprobar", n?.actions?.get(0)?.label)
        assertEquals("APROBADO", n?.actions?.get(0)?.stepId)
    }

    @Test
    fun `filter con 2 acciones`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "filter",
                "title" to "Cliente en filtro: Ana",
                "body" to "Datos del cliente:",
                "phone" to phone,
                "url" to "/#activity?chat=$phone",
                "stepId" to "FILTRO_APROBAR",
                "opt0_label" to "Aprobar",
                "opt0_step" to "APROBADO",
                "opt1_label" to "Rechazar",
                "opt1_step" to "RECHAZADO"
            )
        )
        assertEquals(2, n?.actions?.size)
        assertEquals("Rechazar", n?.actions?.get(1)?.label)
        assertEquals("RECHAZADO", n?.actions?.get(1)?.stepId)
    }

    @Test
    fun `accion incompleta (etiqueta sin paso) no se incluye`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "filter",
                "title" to "t",
                "body" to "b",
                "phone" to phone,
                "url" to "",
                "stepId" to "FILTRO",
                "opt0_label" to "Aprobar",
                "opt0_step" to "",
                "opt1_label" to "",
                "opt1_step" to "RECHAZADO"
            )
        )
        assertEquals(0, n?.actions?.size)
    }

    @Test
    fun `tipo desconocido no se parsea`() {
        assertNull(FcmPayload.parse(mapOf("type" to "otro", "title" to "t", "body" to "b", "phone" to phone)))
    }

    @Test
    fun `sin type no se parsea`() {
        assertNull(FcmPayload.parse(mapOf("title" to "t", "body" to "b", "phone" to phone)))
    }

    @Test
    fun `sin titulo cuerpo o telefono no se parsea`() {
        assertNull(FcmPayload.parse(mapOf("type" to "new_client", "title" to "", "body" to "b", "phone" to phone)))
        assertNull(FcmPayload.parse(mapOf("type" to "new_client", "title" to "t", "body" to "", "phone" to phone)))
        assertNull(FcmPayload.parse(mapOf("type" to "new_client", "title" to "t", "body" to "b", "phone" to "")))
    }

    @Test
    fun `filter sin stepId no se parsea`() {
        assertNull(
            FcmPayload.parse(
                mapOf("type" to "filter", "title" to "t", "body" to "b", "phone" to phone, "url" to "")
            )
        )
    }

    @Test
    fun `chatUrl se construye del telefono si la url viene vacia`() {
        val n = FcmPayload.parse(
            mapOf("type" to "new_client", "title" to "t", "body" to "b", "phone" to phone, "url" to "")
        )
        assertEquals("/#activity?chat=$phone", n?.chatUrl())
    }

    // ------------------------------------------- deep link desde el intent

    @Test
    fun `chatUrlFromExtras usa la url si viene`() {
        assertEquals(
            "/#activity?chat=$phone",
            FcmPayload.chatUrlFromExtras(phone, "/#activity?chat=$phone")
        )
    }

    @Test
    fun `chatUrlFromExtras construye del telefono si no hay url`() {
        assertEquals("/#activity?chat=$phone", FcmPayload.chatUrlFromExtras(phone, null))
        assertEquals("/#activity?chat=$phone", FcmPayload.chatUrlFromExtras(phone, ""))
    }

    @Test
    fun `chatUrlFromExtras sin telefono ni url es null`() {
        assertNull(FcmPayload.chatUrlFromExtras(null, null))
        assertNull(FcmPayload.chatUrlFromExtras("", ""))
    }

    // --------------------------------------- contenido de la notificación

    @Test
    fun `contenido de notificacion trae titulo cuerpo telefono url y canal`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "new_client",
                "title" to "Nuevo cliente: Ana",
                "body" to "Hola",
                "phone" to phone,
                "url" to "/#activity?chat=$phone"
            )
        )!!
        val c = FcmNotificationContent.from(n)
        assertEquals("crm_clientes", c.channelId)
        assertEquals("Nuevo cliente: Ana", c.title)
        assertEquals("Hola", c.body)
        assertEquals(phone, c.phone)
        assertEquals("/#activity?chat=$phone", c.chatUrl)
        // v2.2.0: la notificación de cliente nuevo trae 1 acción visible,
        // "Ver chat" (la pone la app; el bot no manda ninguna).
        assertEquals(1, c.actions.size)
        val only = c.actions[0]
        assertTrue(only is NotificationDisplayAction.OpenChat)
        assertEquals("Ver chat", only.label)
    }

    @Test
    fun `el id de notificacion es estable por telefono`() {
        val n1 = FcmPayload.parse(
            mapOf("type" to "new_client", "title" to "t", "body" to "b", "phone" to phone, "url" to "")
        )!!
        val n2 = FcmPayload.parse(
            mapOf(
                "type" to "filter",
                "title" to "t2",
                "body" to "b2",
                "phone" to phone,
                "url" to "",
                "stepId" to "FILTRO"
            )
        )!!
        // Mismo teléfono: mismo id, así la de filtro reemplaza a la de cliente nuevo.
        assertEquals(
            FcmNotificationContent.from(n1).notificationId,
            FcmNotificationContent.from(n2).notificationId
        )
        val otro = FcmPayload.parse(
            mapOf("type" to "new_client", "title" to "t", "body" to "b", "phone" to "528992222222", "url" to "")
        )!!
        assertTrue(FcmNotificationContent.from(n1).notificationId != FcmNotificationContent.from(otro).notificationId)
    }

    // --------------------------------------------- registro del token FCM

    @Test
    fun `registro del token llama a la ruta con header y body correctos`() {
        val fake = HeaderCapturingTransport { _, _ ->
            HttpResponse(200, """{"success":true}""")
        }
        val r = FcmTokenRegistrar(fake).register(url, "devtok64", "fcm-token-abc")
        assertTrue(r is FcmRegisterResult.Ok)
        assertEquals("$url/api/mobile/fcm-token", fake.lastUrl)
        assertEquals("devtok64", fake.lastHeaders["x-api-token"])
        assertTrue(fake.lastBody!!.contains("\"fcmToken\":\"fcm-token-abc\""))
    }

    @Test
    fun `registro del token quita la barra final de la url`() {
        val fake = HeaderCapturingTransport { _, _ ->
            HttpResponse(200, """{"success":true}""")
        }
        FcmTokenRegistrar(fake).register("$url/", "devtok64", "fcm-token-abc")
        assertEquals("$url/api/mobile/fcm-token", fake.lastUrl)
    }

    @Test
    fun `registro rechazado por el servidor devuelve el error`() {
        val repo = FcmTokenRegistrar(HeaderCapturingTransport { _, _ ->
            HttpResponse(401, """{"success":false,"error":"token no válido"}""")
        })
        val r = repo.register(url, "malo", "fcm-token-abc")
        assertTrue(r is FcmRegisterResult.Error)
        assertEquals(401, (r as FcmRegisterResult.Error).status)
        assertTrue(r.message.contains("token no válido"))
    }

    @Test
    fun `registro sin red devuelve error sin romper`() {
        val repo = FcmTokenRegistrar(object : HttpTransport {
            override fun postJson(url: String, jsonBody: String): HttpResponse {
                throw IOException("timeout de prueba")
            }

            override fun get(url: String, headers: Map<String, String>): HttpResponse {
                throw IOException("timeout de prueba")
            }
        })
        val r = repo.register(url, "devtok64", "fcm-token-abc")
        assertTrue(r is FcmRegisterResult.Error)
        assertTrue((r as FcmRegisterResult.Error).message.contains("No se pudo conectar"))
    }

    @Test
    fun `token vacio no se envia`() {
        val fake = HeaderCapturingTransport { _, _ ->
            HttpResponse(200, """{"success":true}""")
        }
        val r = FcmTokenRegistrar(fake).register(url, "devtok64", "   ")
        assertTrue(r is FcmRegisterResult.Error)
        assertEquals("", fake.lastUrl)
    }

    // ------------------------------------------- ejecución de la acción

    @Test
    fun `accion de filtro llama a crm execute con header y body correctos`() {
        val fake = HeaderCapturingTransport { _, _ ->
            HttpResponse(200, """{"success":true}""")
        }
        val ok = FilterActionExecutor(fake).execute(url, "devtok64", phone, "APROBADO")
        assertTrue(ok)
        assertEquals("$url/api/crm/execute", fake.lastUrl)
        assertEquals("devtok64", fake.lastHeaders["x-api-token"])
        assertTrue(fake.lastBody!!.contains("\"phone\":\"$phone\""))
        assertTrue(fake.lastBody!!.contains("\"stepId\":\"APROBADO\""))
    }

    @Test
    fun `accion rechazada por el servidor es false`() {
        val ok = FilterActionExecutor(
            HeaderCapturingTransport { _, _ ->
                HttpResponse(200, """{"success":false,"error":"paso no válido"}""")
            }
        ).execute(url, "devtok64", phone, "APROBADO")
        assertFalse(ok)
    }

    @Test
    fun `accion con http distinto de 200 es false`() {
        val ok = FilterActionExecutor(
            HeaderCapturingTransport { _, _ ->
                HttpResponse(500, "error")
            }
        ).execute(url, "devtok64", phone, "APROBADO")
        assertFalse(ok)
    }

    @Test
    fun `accion sin red es false`() {
        val ok = FilterActionExecutor(object : HttpTransport {
            override fun postJson(url: String, jsonBody: String): HttpResponse {
                throw IOException("timeout de prueba")
            }

            override fun get(url: String, headers: Map<String, String>): HttpResponse {
                throw IOException("timeout de prueba")
            }
        }).execute(url, "devtok64", phone, "APROBADO")
        assertFalse(ok)
    }

    @Test
    fun `accion sin telefono o paso es false sin llamar`() {
        val fake = HeaderCapturingTransport { _, _ ->
            HttpResponse(200, """{"success":true}""")
        }
        assertFalse(FilterActionExecutor(fake).execute(url, "devtok64", "", "APROBADO"))
        assertFalse(FilterActionExecutor(fake).execute(url, "devtok64", phone, ""))
        assertEquals("", fake.lastUrl)
    }

    // --------------------------------------- token FCM en SecureStore

    private fun store(): Pair<SecureStore, FakePrefs> {
        val fake = FakePrefs()
        val key = TestKeyProvider.newKey()
        val crypto = AesGcmCrypto { key }
        return SecureStore(fake.prefs, crypto) to fake
    }

    @Test
    fun `token FCM se guarda cifrado y se lee`() {
        val (s, fake) = store()
        assertNull(s.loadFcmToken())
        s.saveFcmToken("fcm:token-123")
        assertEquals("fcm:token-123", s.loadFcmToken())
        val raw = fake.map.values.joinToString(" ")
        assertFalse(raw.contains("fcm:token-123"))
    }

    @Test
    fun `token FCM sobrevive a clear (es por instalacion, no por vinculo)`() {
        val (s, _) = store()
        s.saveLink("https://x.trycloudflare.com", "tok123", "dev-1")
        s.saveFcmToken("fcm:token-123")
        s.clear()
        assertNull(s.loadLink())
        assertEquals("fcm:token-123", s.loadFcmToken())
    }
}
