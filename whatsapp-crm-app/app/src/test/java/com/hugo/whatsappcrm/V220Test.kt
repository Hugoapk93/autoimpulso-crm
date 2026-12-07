package com.hugo.whatsappcrm

import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.2.0 — los 6 pedidos de Hugo (capturas reales 2026-12-05):
 *  1. Pausa del bot dentro del chat (cabecera con César 528146943453).
 *  2. Host muerto -> escáner QR directo, sin error rojo en la lista y
 *     sin borrar la vinculación por un timeout aislado.
 *  3. Iconos propios en la barra inferior + etiquetas completas a 360 dp.
 *  4. Permisos al arrancar (cámara + notificaciones en Android 13+).
 *  5. Tres botones en las notificaciones.
 *  6. Flujo, Preguntas, Agenda y Configuración nativas de verdad.
 *
 * Todo contra JSON fiel al del bot nuevo ESM (routes.js / fcm.js) y
 * contra fakes de HttpTransport, sin red.
 */
class V220Test {

    // ------------------------------------------------------------ fakes
    private class FakeApiHttp(
        private val responses: Map<String, HttpResponse> = emptyMap(),
        private val throwOn: Map<String, Throwable> = emptyMap()
    ) : HttpTransport {
        val posts = mutableListOf<Triple<String, String, Map<String, String>>>()
        val gets = mutableListOf<Pair<String, Map<String, String>>>()
        val deletes = mutableListOf<Pair<String, Map<String, String>>>()

        override fun postJson(url: String, jsonBody: String): HttpResponse =
            postJson(url, jsonBody, emptyMap())

        override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): HttpResponse {
            posts += Triple(url, jsonBody, headers)
            throwOn[url]?.let { throw it }
            return responses[url] ?: HttpResponse(404, "{}")
        }

        override fun get(url: String, headers: Map<String, String>): HttpResponse {
            gets += url to headers
            throwOn[url]?.let { throw it }
            return responses[url] ?: HttpResponse(404, "{}")
        }

        override fun delete(url: String, headers: Map<String, String>): HttpResponse {
            deletes += url to headers
            throwOn[url]?.let { throw it }
            return responses[url] ?: HttpResponse(404, "{}")
        }
    }

    private val url = "https://abc-123.trycloudflare.com"
    private val token = "tok123"
    private val cesar = "528146943453"

    private fun projectFile(vararg rel: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            for (r in rel) {
                val f = File(dir, r)
                if (f.isFile) return f
            }
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: ${rel.joinToString()}")
    }

    private fun mainSrc(name: String): String =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/$name").readText()

    // ------------------------------------------------------- 1. pausa
    @Test
    fun `toggleBot llama a contacts update como el panel con bot_enabled`() {
        val http = FakeApiHttp(
            mapOf("$url/api/contacts/update" to HttpResponse(200, """{"success":true}"""))
        )
        val r = CrmApi(http).toggleBot(url, token, cesar, "César", false)
        assertTrue(r is ApiResult.Ok)
        assertEquals("$url/api/contacts/update", http.posts[0].first)
        assertEquals(token, http.posts[0].third["x-api-token"])
        val body = JSONObject(http.posts[0].second)
        assertEquals(cesar, body.getString("phone"))
        assertEquals("César", body.getString("name"))
        assertFalse(body.getBoolean("bot_enabled"))
        assertFalse(body.getBoolean("enable"))
    }

    @Test
    fun `toggleBot reanudar manda bot_enabled true`() {
        val http = FakeApiHttp(
            mapOf("$url/api/contacts/update" to HttpResponse(200, """{"success":true}"""))
        )
        val r = CrmApi(http).toggleBot(url, token, cesar, "César", true)
        assertTrue(r is ApiResult.Ok)
        assertTrue(JSONObject(http.posts[0].second).getBoolean("bot_enabled"))
    }

    @Test
    fun `toggleBot sin red es NetworkError y no cambia nada local`() {
        val http = FakeApiHttp(
            throwOn = mapOf("$url/api/contacts/update" to IOException("timeout de prueba"))
        )
        val r = CrmApi(http).toggleBot(url, token, cesar, "César", false)
        assertTrue(r is ApiResult.NetworkError)
        assertEquals(ConnectionFailureKind.TRANSIENT, (r as ApiResult.NetworkError).kind)
    }

    @Test
    fun `toggleBot 401 es HttpError para que MainActivity compruebe el vinculo`() {
        val http = FakeApiHttp(
            mapOf("$url/api/contacts/update" to HttpResponse(401, """{"error":"No autorizado."}"""))
        )
        val r = CrmApi(http).toggleBot(url, token, cesar, "César", false)
        assertTrue(r is ApiResult.HttpError)
        assertEquals(401, (r as ApiResult.HttpError).status)
    }

    @Test
    fun `ChatStore setBotEnabled cambia la fila del chat`() {
        val store = ChatStore()
        store.applyUsers(
            listOf(
                ChatUser(cesar, "César", "Buenos días para un préstamo", "2026-12-05T08:29:00.000Z", 0, true, "BIENVENIDA", false)
            )
        )
        assertTrue(store.chats[0].botEnabled)
        store.setBotEnabled(cesar, false)
        assertFalse(store.chats[0].botEnabled)
        store.setBotEnabled(cesar, true)
        assertTrue(store.chats[0].botEnabled)
    }

    @Test
    fun `la cabecera del chat tiene solo un switch de pausa, sin boton Pausar ni Reanudar`() {
        val src = mainSrc("AppScreens.kt")
        val chat = src.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        assertTrue("el switch está en la cabecera", chat.contains("Switch("))
        assertTrue(chat.contains("onToggleBot"))
        assertTrue(chat.contains("botToggling"))
        assertTrue(chat.contains("Bot activado"))
        assertTrue(chat.contains("Bot pausado"))
        // v2.3.0: el "Pausar" que aparece ahora en ChatScreen es el
        // de PAUSAR LA REPRODUCCIÓN del audio grabado (barra inferior),
        // no un botón de pausa del bot. La cabecera sigue sin botón
        // Pausar/Reanudar: se comprueba solo hasta la barra inferior.
        val header = chat.substringBefore("// Caja de texto FLOTANTE") // v2.4.7: ya no hay bottomBar
        assertFalse("ya no hay botón Pausar", header.contains("Pausar"))
        assertFalse("ya no hay botón Reanudar", header.contains("Reanudar"))
    }

    @Test
    fun `MainActivity usa contacts update y actualiza el store solo si confirma`() {
        val src = mainSrc("MainActivity.kt")
        assertTrue(src.contains("toggleBotInChat"))
        assertTrue(src.contains("api.toggleBot"))
        assertTrue(src.contains("chatStore.setBotEnabled"))
        assertTrue("sin optimistic update: solo se actualiza en Ok", src.contains("is ApiResult.Ok ->"))
    }

    // ------------------------------------------- 2. host muerto -> escáner
    @Test
    fun `UnknownHostException es host irresoluble y manda al escaner`() {
        val e = UnknownHostException(
            "Unable to resolve host \"featured-began-terminal-adapter.trycloudflare.com\": No address associated with hostname"
        )
        assertEquals(ConnectionFailureKind.UNRESOLVABLE_HOST, ConnectionFailure.classify(e))
        assertTrue(ConnectionFailure.shouldOpenScanner(e))
    }

    @Test
    fun `el mensaje de la captura se clasifica por texto aunque no sea UnknownHost`() {
        val e = IOException("Unable to resolve host featured-began-terminal-adapter.trycloudflare.com")
        assertEquals(ConnectionFailureKind.UNRESOLVABLE_HOST, ConnectionFailure.classify(e))
        assertTrue(ConnectionFailure.shouldOpenScanner(e))
    }

    @Test
    fun `Connection refused es inalcanzable y manda al escaner`() {
        val e = ConnectException("Connection refused")
        assertEquals(ConnectionFailureKind.UNREACHABLE_HOST, ConnectionFailure.classify(e))
        assertTrue(ConnectionFailure.shouldOpenScanner(e))
    }

    @Test
    fun `un timeout aislado es pasajero y NO manda al escaner`() {
        val e = SocketTimeoutException("timeout")
        assertEquals(ConnectionFailureKind.TRANSIENT, ConnectionFailure.classify(e))
        assertFalse(ConnectionFailure.shouldOpenScanner(e))
    }

    @Test
    fun `un fallo generico sin senal es pasajero por defecto`() {
        assertEquals(ConnectionFailureKind.TRANSIENT, ConnectionFailure.classify(IOException("sin red")))
        assertFalse(ConnectionFailure.shouldOpenScanner(IOException("sin red")))
        assertEquals(ConnectionFailureKind.TRANSIENT, ConnectionFailure.classify(null))
        assertFalse(ConnectionFailure.shouldOpenScanner(null))
    }

    @Test
    fun `LinkChecker host muerto es HOST_DEAD y timeout es UNKNOWN`() {
        val dead = LinkChecker(object : HttpTransport {
            override fun postJson(url: String, jsonBody: String): HttpResponse {
                throw IOException("no usado")
            }

            override fun get(url: String, headers: Map<String, String>): HttpResponse {
                throw UnknownHostException("Unable to resolve host \"x.trycloudflare.com\"")
            }
        })
        assertEquals(LinkStatus.HOST_DEAD, dead.check(url, token))
        val slow = LinkChecker(object : HttpTransport {
            override fun postJson(url: String, jsonBody: String): HttpResponse {
                throw IOException("no usado")
            }

            override fun get(url: String, headers: Map<String, String>): HttpResponse {
                throw SocketTimeoutException("timeout")
            }
        })
        assertEquals(LinkStatus.UNKNOWN, slow.check(url, token))
    }

    @Test
    fun `getUsers con host muerto trae el kind para ir al escaner`() {
        val http = FakeApiHttp(
            throwOn = mapOf(
                "$url/api/users" to UnknownHostException("Unable to resolve host \"x.trycloudflare.com\"")
            )
        )
        val r = CrmApi(http).getUsers(url, token)
        assertTrue(r is ApiResult.NetworkError)
        assertEquals(ConnectionFailureKind.UNRESOLVABLE_HOST, (r as ApiResult.NetworkError).kind)
        assertTrue(ConnectionFailure.shouldOpenScanner(r.kind))
    }

    @Test
    fun `el registro interno guarda el fallo y se queda en los ultimos 20`() {
        val log = ConnectionLog()
        assertTrue(log.isEmpty())
        log.record(UnknownHostException("Unable to resolve host \"x.trycloudflare.com\""))
        assertEquals(ConnectionFailureKind.UNRESOLVABLE_HOST, log.last?.kind)
        assertTrue(log.last!!.detail.contains("Unable to resolve host"))
        repeat(25) { i -> log.record(ConnectionFailureKind.TRANSIENT, "fallo $i", 1000L + i) }
        assertEquals(20, log.all().size)
        assertEquals("fallo 24", log.last?.detail)
    }

    @Test
    fun `ir al escaner por host muerto NO borra el vinculo y NOT_LINKED si`() {
        val src = mainSrc("MainActivity.kt")
        // goToScannerKeepLink: sin store.clear(); goToScannerUnlinked: con store.clear().
        val keep = src.substringAfter("private fun goToScannerKeepLink").substringBefore("private fun goToScannerUnlinked")
        assertFalse("host muerto no debe borrar el vínculo", keep.contains("store.clear()"))
        assertTrue(keep.contains("AppScreen.Scanner"))
        val unlinked = src.substringAfter("private fun goToScannerUnlinked").substringBefore("/** Comprueba GET /mobile/me")
        assertTrue(unlinked.contains("store.clear()"))
        assertTrue(src.contains("LinkStatus.HOST_DEAD"))
    }

    @Test
    fun `la lista ya no pinta el error en rojo`() {
        val src = mainSrc("AppScreens.kt")
        val list = src.substringAfter("fun ChatListScreen").substringBefore("fun ChatRow")
        assertFalse("la lista no muestra lastError", list.contains("store.lastError"))
        assertFalse("la lista no pinta ErrorRed", list.contains("ErrorRed"))
    }

    // ------------------------------------------------ 3. barra inferior
    @Test
    fun `las 5 etiquetas caben en una linea a 360 dp`() {
        for (s in BOTTOM_SECTIONS) {
            assertTrue("${s.title} cabe a 360 dp", bottomBarLabelFits(s.title, 360f, 5))
        }
        // La más larga: "Configuración", 13 letras, ~69 dp en 72 dp.
        assertEquals(13, Section.CONFIG.title.length)
        val width = estimatedLabelWidthDp("Configuración")
        assertTrue("Configuración ~69 dp, hueco 72 dp", width <= 72f && width > 60f)
    }

    @Test
    fun `la barra usa iconos propios de Canvas y marca el activo en negrita`() {
        // Actualizado en v2.4.2: la barra ya NO lleva etiquetas (Hugo
        // pidió quitar el texto, solo iconos, como en Instagram) y el
        // activo ya no se marca con negrita sino con icono RELLENO
        // verde + píldora de fondo. Lo que sigue valiendo: iconos
        // propios de Canvas, sin glifos de texto, 5 secciones.
        val screens = mainSrc("AppScreens.kt")
        val bar = screens.substringAfter("fun CrmBottomBar")
        assertTrue(bar.contains("SectionIcon(section = section"))
        assertFalse("ya no hay glifos genéricos de texto", bar.contains("\"✉\""))
        assertFalse(bar.contains("\"↗\""))
        assertFalse(bar.contains("\"▦\""))
        assertTrue("píldora del activo", bar.contains("SelectedIndicator"))
        assertFalse("sin etiquetas visibles en la píldora", bar.contains("text = section.title"))
        assertTrue("el nombre solo va como descripción de accesibilidad", bar.contains("contentDescription = section.title"))
        val icons = mainSrc("BottomBarIcons.kt")
        for (name in listOf("ChatBubbleIcon", "FlowIcon", "FaqIcon", "AgendaIcon", "GearIcon")) {
            assertTrue("falta el icono $name", icons.contains(name))
        }
        assertTrue(icons.contains("Canvas"))
        assertFalse("sin librería nueva de iconos", icons.contains("material-icons"))
    }

    // ------------------------------------------------------ 4. permisos
    @Test
    fun `en Android 13 se piden camara notificaciones y microfono, antes camara y microfono`() {
        // v2.4.5: orden cámara -> notificaciones -> micrófono.
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS", "android.permission.RECORD_AUDIO"),
            AppPermissions.requiredPermissions(33)
        )
        assertEquals(listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"), AppPermissions.requiredPermissions(30))
        assertEquals(listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"), AppPermissions.requiredPermissions(24))
    }

    @Test
    fun `el orden de peticion es camara notificaciones y microfono en Android 13`() {
        // v2.4.5 (pedido de Hugo): primero CÁMARA y abre el escáner
        // QR, después NOTIFICACIONES en automático y luego
        // MICRÓFONO. En SDK menor no hay permiso de notificaciones.
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS", "android.permission.RECORD_AUDIO"),
            AppPermissions.permissionRequestOrder(33)
        )
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"),
            AppPermissions.permissionRequestOrder(30)
        )
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"),
            AppPermissions.permissionRequestOrder(24)
        )
        assertEquals(
            setOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS", "android.permission.RECORD_AUDIO"),
            AppPermissions.requiredPermissions(33).toSet()
        )
    }

    @Test
    fun `anyMissing detecta el permiso que falta`() {
        assertFalse(AppPermissions.anyMissing(setOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS", "android.permission.RECORD_AUDIO"), 33))
        assertTrue(AppPermissions.anyMissing(setOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS"), 33))
        assertFalse(AppPermissions.anyMissing(setOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"), 30))
    }

    @Test
    fun `ya no hay puerta de permisos y la secuencia no bloquea si se niega`() {
        // v2.4.5: Hugo eliminó la pantalla principal de permisos.
        val activity = mainSrc("MainActivity.kt")
        assertFalse(activity.contains("AppScreen.PermissionsGate"))
        assertFalse(activity.contains("PermissionsGateScreen"))
        assertTrue(activity.contains("StartupPermissionSequenceHost"))
        assertTrue(activity.contains("store.startupPermissionSequenceDone"))
        val host = mainSrc("AppScreens.kt").substringAfter("fun StartupPermissionSequenceHost").substringBefore("// ------------------------------------------------------------ lista de chats")
        assertFalse(host.contains("Continuar sin permisos"))
        // De uno en uno (RequestPermission, no RequestMultiplePermissions).
        assertTrue(host.contains("RequestPermission()"))
        assertFalse("no se piden juntos", host.contains("RequestMultiplePermissions"))
        assertTrue(host.contains("AppPermissions.permissionRequestOrder()"))
        assertFalse("sin pantalla previa ni botón Permitir", host.contains("\"Permitir\""))
    }

    @Test
    fun `el flag de permisos se guarda y sobrevive a desvincular`() {
        val fake = FakePrefs()
        val key = TestKeyProvider.newKey()
        val store = SecureStore(fake.prefs, AesGcmCrypto { key })
        assertFalse(store.permissionsAsked)
        store.setPermissionsAsked()
        assertTrue(store.permissionsAsked)
        store.saveLink("https://x.trycloudflare.com", "tok123", "dev-1")
        store.clear()
        assertNull(store.loadLink())
        assertTrue("preguntar una vez basta", store.permissionsAsked)
    }

    @Test
    fun `el ultimo error de conexion se guarda cifrado y se lee`() {
        val fake = FakePrefs()
        val key = TestKeyProvider.newKey()
        val store = SecureStore(fake.prefs, AesGcmCrypto { key })
        assertNull(store.loadLastConnectionError())
        store.saveLastConnectionError("UNRESOLVABLE_HOST: Unable to resolve host x.trycloudflare.com")
        assertEquals(
            "UNRESOLVABLE_HOST: Unable to resolve host x.trycloudflare.com",
            store.loadLastConnectionError()
        )
        val raw = fake.map.values.joinToString(" ")
        assertFalse(raw.contains("trycloudflare"))
    }

    // ------------------------------------------- 5. tres botones en el aviso
    @Test
    fun `una etiqueta larga se acorta en el hueco de palabra con puntos suspensivos`() {
        assertEquals("Aprobar", NotificationActions.shortenLabel("Aprobar"))
        assertEquals("Sí, quiero…", NotificationActions.shortenLabel("Sí, quiero agendar una cita"))
        assertEquals("Rechazar", NotificationActions.shortenLabel("Rechazar"))
        assertTrue(NotificationActions.shortenLabel("Sí, quiero agendar una cita").length <= 15)
    }

    private fun filterNotification(): FcmNotification {
        return FcmPayload.parse(
            mapOf(
                "type" to "filter",
                "title" to "Cliente en filtro: Servando de la Cruz Bautista",
                "body" to "Datos del cliente:\nNombre: Servando",
                "phone" to "528991111111",
                "url" to "/#activity?chat=528991111111",
                "stepId" to "FILTRO_APROBAR",
                "opt0_label" to "Aprobar",
                "opt0_step" to "APROBADO",
                "opt1_label" to "Rechazar",
                "opt1_step" to "RECHAZADO"
            )
        )!!
    }

    @Test
    fun `el filtro trae 3 acciones visibles, 2 del bot mas Ver chat`() {
        val actions = NotificationActions.displayActionsFor(filterNotification())
        assertEquals(3, actions.size)
        val first = actions[0] as NotificationDisplayAction.Filter
        assertEquals("Aprobar", first.label)
        assertEquals("APROBADO", first.stepId)
        val second = actions[1] as NotificationDisplayAction.Filter
        assertEquals("Rechazar", second.label)
        assertEquals("RECHAZADO", second.stepId)
        val third = actions[2]
        assertTrue(third is NotificationDisplayAction.OpenChat)
        assertEquals("Ver chat", third.label)
    }

    @Test
    fun `cliente nuevo trae solo Ver chat y nunca mas de 3 acciones`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "new_client",
                "title" to "Nuevo cliente: Ana",
                "body" to "Hola",
                "phone" to "528991111111",
                "url" to ""
            )
        )!!
        val actions = NotificationActions.displayActionsFor(n)
        assertEquals(1, actions.size)
        assertEquals("Ver chat", actions[0].label)
        assertTrue(actions.size <= NotificationActions.MAX_ACTIONS)
        assertEquals(3, NotificationActions.MAX_ACTIONS)
    }

    @Test
    fun `el contenido de la notificacion de filtro trae las 3 acciones`() {
        val c = FcmNotificationContent.from(filterNotification())
        assertEquals(3, c.actions.size)
        assertEquals("Ver chat", c.actions[2].label)
    }

    @Test
    fun `el servicio construye los 3 botones con intents distintos`() {
        val src = mainSrc("MyFirebaseMessagingService.kt")
        assertTrue(src.contains("NotificationDisplayAction.Filter"))
        assertTrue(src.contains("NotificationDisplayAction.OpenChat"))
        assertTrue(src.contains("FilterActionReceiver"))
        assertTrue(src.contains("EXTRA_FCM_PHONE"))
        assertTrue(src.contains("addAction"))
    }

    // --------------------------------------- 6. secciones reales (parseo)
    private val flowJson = """{
        "BIENVENIDA": {"type":"message","message":"Hola, ¿en qué te ayudo?","next_step":"MENU_PRINCIPAL","media":[]},
        "MENU_PRINCIPAL": {"type":"menu","message":"Elige una opción","options":[{"label":"Agendar cita","next_step":"CITA"},{"label":"Precios","next_step":"PRECIOS"}],"keywords":["hola","info"]},
        "CITA": {"type":"cita","msg_date":"¿Qué día te gustaría agendar?","msg_time":"¿A qué hora te queda mejor?","interval":"30","next_step":"FIN"}
    }"""

    @Test
    fun `parseFlow lee pasos menu con opciones y cita con intervalo`() {
        val steps = BotSections.parseFlow(flowJson)
        assertEquals(3, steps.size)
        val menu = steps.find { it.id == "MENU_PRINCIPAL" }!!
        assertEquals("menu", menu.type)
        assertEquals(2, menu.options.size)
        assertEquals("Agendar cita", menu.options[0].label)
        assertEquals("CITA", menu.options[0].nextStep)
        assertEquals(listOf("hola", "info"), menu.keywords)
        val cita = steps.find { it.id == "CITA" }!!
        assertEquals("cita", cita.type)
        assertTrue(cita.rawJson.contains("30"))
    }

    @Test
    fun `guardar un paso conserva los campos que la app no edita`() {
        val steps = BotSections.parseFlow(flowJson)
        val menu = steps.find { it.id == "MENU_PRINCIPAL" }!!
        val body = JSONObject(BotSections.buildFlowStepSaveBody(menu, "Elige:", "FIN", listOf(FlowOption("Agendar", "CITA"))))
        assertEquals("MENU_PRINCIPAL", body.getString("stepId"))
        val data = body.getJSONObject("stepData")
        assertEquals("Elige:", data.getString("message"))
        assertEquals("FIN", data.getString("next_step"))
        assertEquals("Agendar", data.getJSONArray("options").getJSONObject(0).getString("label"))
        // keywords no las edita la app: siguen en el cuerpo guardado.
        assertEquals("hola", data.getJSONArray("keywords").getString(0))
    }

    @Test
    fun `parseKeywords lee reglas y el guardado crea o actualiza por id`() {
        val rules = BotSections.parseKeywords(
            """[{"id":"kw_1","keywords":"cuánto es el préstamo, precio","answer":"El abono es de 350 pesos.","media":[]},
                {"id":"kw_2","keywords":"horario","answer":"De 9 a 6."}]"""
        )
        assertEquals(2, rules.size)
        assertEquals("cuánto es el préstamo, precio", rules[0].keywords)
        val create = JSONObject(BotSections.buildKeywordSaveBody(null, "horario", "De 9 a 6."))
        assertFalse(create.has("id"))
        val update = JSONObject(BotSections.buildKeywordSaveBody("kw_2", "horario", "De 9 a 7."))
        assertEquals("kw_2", update.getString("id"))
        assertEquals("De 9 a 7.", update.getString("answer"))
    }

    private val agendaJson = """{
        "2026-12-07": [{"time":"12:00","phone":"528991111111","name":"Isai Aguilar","note":"","recordatorio_enviado":false}],
        "2026-12-05": [{"time":"09:00","phone":"528992222222","name":"Ana","note":"Primera cita"}],
        "2026-12-04": [{"time":"10:00","phone":"528993333333","name":"Vieja","note":""}]
    }"""

    @Test
    fun `parseAgenda ordena por fecha y hora y upcoming quita las pasadas`() {
        val all = BotSections.parseAgenda(agendaJson)
        assertEquals(3, all.size)
        assertEquals("2026-12-04", all[0].date)
        assertEquals("Isai Aguilar", all[2].name)
        val upcoming = BotSections.upcomingAppointments(all, "2026-12-05")
        assertEquals(2, upcoming.size)
        assertEquals("2026-12-05", upcoming[0].date)
    }

    @Test
    fun `isValidDate e isValidTime rechazan lo que el servidor rechaza`() {
        assertTrue(BotSections.isValidDate("2026-12-07"))
        assertFalse(BotSections.isValidDate("07/12/2026"))
        assertFalse(BotSections.isValidDate("2026-13-01"))
        assertFalse(BotSections.isValidDate("2026-02-30"))
        assertTrue(BotSections.isValidTime("12:00"))
        assertTrue(BotSections.isValidTime("09:30"))
        assertFalse(BotSections.isValidTime("9:00"))
        assertFalse(BotSections.isValidTime("24:00"))
        assertFalse(BotSections.isValidTime("12:60"))
    }

    @Test
    fun `parseSettings lee zona negocio asesor y horario`() {
        val s = BotSections.parseSettings(
            """{"timezone":"America/Matamoros",
                "schedule":{"active":true,"days":{"1":{"active":true,"start":"09:00","end":"18:00"}}},
                "customVars":{"negocio":{"value":"Elektra Motos","desc":"Negocio","system":false},
                "asesor":{"value":"Hugo","desc":"Asesor","system":false},
                "ubicacion":{"value":"Reynosa","desc":"Ubicación","system":false}},
                "scheduler":{"active":true,"time":"07:00","target_step":"RECORDATORIO"},
                "mobilePublicUrl":"https://abc.trycloudflare.com","mobileTunnelAuto":true}"""
        )
        assertNotNull(s)
        assertEquals("America/Matamoros", s!!.timezone)
        assertTrue(s.scheduleActive)
        assertEquals("Elektra Motos", s.businessName)
        assertEquals("Hugo", s.advisorName)
        assertEquals("Reynosa", s.address)
        assertTrue(s.schedulerActive)
        assertEquals("07:00", s.schedulerTime)
        assertEquals("RECORDATORIO", s.schedulerTargetStep)
        assertEquals("https://abc.trycloudflare.com", s.mobilePublicUrl)
    }

    @Test
    fun `el parche de settings solo manda lo que la app edita`() {
        val patch = JSONObject(
            BotSections.buildSettingsPatchBody("America/Matamoros", true, "Elektra Motos", "Hugo", "Reynosa")
        )
        assertEquals("America/Matamoros", patch.getString("timezone"))
        assertTrue(patch.getJSONObject("schedule").getBoolean("active"))
        assertFalse("el parche no manda los días", patch.getJSONObject("schedule").has("days"))
        assertEquals("Hugo", patch.getJSONObject("customVars").getJSONObject("asesor").getString("value"))
    }

    @Test
    fun `parseMobileStatus lee vinculo url y tunel`() {
        val m = BotSections.parseMobileStatus(
            """{"success":true,"linked":1,"device":{"deviceId":"dev-1"},
                "qrActive":false,"qrSecondsLeft":0,"publicUrl":"https://abc.trycloudflare.com",
                "publicUrlSource":"auto",
                "tunnel":{"auto":true,"path":"cloudflared.exe","state":"running","url":"https://abc.trycloudflare.com","error":null,"restarts":0,"lastUrlAt":0}}"""
        )
        assertNotNull(m)
        assertTrue(m!!.linked)
        assertEquals("dev-1", m.deviceId)
        assertEquals("running", m.tunnelState)
        assertEquals("https://abc.trycloudflare.com", m.tunnelUrl)
    }

    // --------------------------------------- 6. secciones reales (API)
    @Test
    fun `getFlow y getKeywords llaman a sus rutas con el token`() {
        val http = FakeApiHttp(
            mapOf(
                "$url/api/flow" to HttpResponse(200, flowJson),
                "$url/api/keywords" to HttpResponse(
                    200,
                    """[{"id":"kw_1","keywords":"horario","answer":"De 9 a 6."}]"""
                )
            )
        )
        val api = CrmApi(http)
        val flow = api.getFlow(url, token)
        assertTrue(flow is ApiResult.Ok)
        assertEquals(3, (flow as ApiResult.Ok).value.size)
        assertEquals(token, http.gets[0].second["x-api-token"])
        val kw = api.getKeywords(url, token)
        assertTrue(kw is ApiResult.Ok)
        assertEquals(1, (kw as ApiResult.Ok).value.size)
    }

    @Test
    fun `saveFlowStep y deleteFlowStep usan POST y DELETE a la ruta del paso`() {
        val http = FakeApiHttp(
            mapOf(
                "$url/api/flow/step" to HttpResponse(200, """{"success":true}"""),
                "$url/api/flow/step/BIENVENIDA" to HttpResponse(200, """{"success":true}""")
            )
        )
        val api = CrmApi(http)
        val saved = api.saveFlowStep(url, token, """{"stepId":"BIENVENIDA","stepData":{"type":"message","message":"Hola"}}""")
        assertTrue(saved is ApiResult.Ok)
        assertEquals("$url/api/flow/step", http.posts[0].first)
        val deleted = api.deleteFlowStep(url, token, "BIENVENIDA")
        assertTrue(deleted is ApiResult.Ok)
        assertEquals("$url/api/flow/step/BIENVENIDA", http.deletes[0].first)
        assertEquals(token, http.deletes[0].second["x-api-token"])
    }

    @Test
    fun `bookAppointment rechaza el hueco ocupado con el mensaje del servidor`() {
        val http = FakeApiHttp(
            mapOf(
                "$url/api/agenda/book" to HttpResponse(200, """{"success":false,"message":"Horario ocupado"}""")
            )
        )
        val r = CrmApi(http).bookAppointment(url, token, BotSections.buildBookBody("2026-12-07", "12:00", "528991111111", "Isai", ""))
        assertTrue(r is ApiResult.HttpError)
        assertTrue((r as ApiResult.HttpError).message.contains("ocupado"))
    }

    @Test
    fun `bookAppointment ok y deleteAppointment usan sus rutas`() {
        val http = FakeApiHttp(
            mapOf(
                "$url/api/agenda/book" to HttpResponse(200, """{"success":true,"message":"Cita agendada correctamente"}"""),
                "$url/api/agenda/delete" to HttpResponse(200, """{"success":true}""")
            )
        )
        val api = CrmApi(http)
        val booked = api.bookAppointment(url, token, BotSections.buildBookBody("2026-12-07", "12:00", "528991111111", "Isai", ""))
        assertTrue(booked is ApiResult.Ok)
        assertEquals("Cita agendada correctamente", (booked as ApiResult.Ok).value)
        assertTrue(api.deleteAppointment(url, token, BotSections.buildDeleteBody("2026-12-07", "12:00")) is ApiResult.Ok)
        assertEquals("$url/api/agenda/delete", http.posts[1].first)
    }

    @Test
    fun `getSettings getMobileStatus restartTunnel y unlink usan sus rutas`() {
        val http = FakeApiHttp(
            mapOf(
                "$url/api/settings" to HttpResponse(200, """{"timezone":"America/Matamoros","schedule":{"active":false},"customVars":{}}"""),
                "$url/api/mobile/status" to HttpResponse(200, """{"success":true,"linked":1,"tunnel":{"state":"running"}}"""),
                "$url/api/mobile/tunnel-restart" to HttpResponse(200, """{"success":true}"""),
                "$url/api/mobile/unlink" to HttpResponse(200, """{"success":true,"linked":0}""")
            )
        )
        val api = CrmApi(http)
        assertTrue(api.getSettings(url, token) is ApiResult.Ok)
        val mobile = api.getMobileStatus(url, token)
        assertTrue(mobile is ApiResult.Ok)
        assertTrue((mobile as ApiResult.Ok).value.linked)
        assertTrue(api.restartTunnel(url, token) is ApiResult.Ok)
        assertTrue(api.unlinkMobile(url, token) is ApiResult.Ok)
        assertTrue(http.posts.any { it.first == "$url/api/mobile/tunnel-restart" })
        assertTrue(http.posts.any { it.first == "$url/api/mobile/unlink" })
    }

    @Test
    fun `SectionsStore no vacia la lista cuando llega un error`() {
        val store = SectionsStore()
        store.applyFlow(BotSections.parseFlow(flowJson))
        assertEquals(3, store.flowSteps.size)
        store.setFlowError("Sin conexión con el servidor.")
        assertEquals(3, store.flowSteps.size)
        assertEquals("Sin conexión con el servidor.", store.flowError)
        store.applyAgenda(BotSections.parseAgenda(agendaJson))
        assertEquals(3, store.appointments.size)
        store.setAgendaError("Sin conexión.")
        assertEquals(3, store.appointments.size)
    }

    @Test
    fun `MainActivity carga cada seccion al entrar y reagenda con book antes que delete`() {
        val src = mainSrc("MainActivity.kt")
        assertTrue(src.contains("loadSection(Section.FLUJO)"))
        assertTrue(src.contains("loadSection(Section.PREGUNTAS)"))
        assertTrue(src.contains("loadSection(Section.AGENDA)"))
        assertTrue(src.contains("loadSection(Section.CONFIG)"))
        assertTrue(src.contains("fun rescheduleAppointment"))
        // Orden: primero book, luego delete (para no perder la cita).
        val reschedule = src.substringAfter("fun rescheduleAppointment")
        assertTrue(reschedule.indexOf("bookAppointment") < reschedule.indexOf("deleteAppointment"))
    }
}
