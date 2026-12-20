package com.hugo.whatsappcrm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

/**
 * Actividad única de la app NATIVA v2.2.0.
 *
 *  - Arranque (v2.4.5): SIN pantalla previa de permisos. La
 *    secuencia nueva fuerza los diálogos del sistema en orden:
 *    cámara -> abre la cámara del escáner QR (sin vínculo) ->
 *    notificaciones en automático -> micrófono. Si se niega uno,
 *    la app sigue en lo que pueda.
 *  - Sin vínculo guardado: escáner QR a pantalla completa (Camera1+ZXing).
 *  - Con vínculo: lista de chats nativa (Compose) y chat nativo con
 *    burbujas, palomitas, envío por POST /send-message y pausa del bot
 *    en la cabecera (POST /api/contacts/update, como el panel).
 *  - Flujo / Preguntas / Agenda / Configuración: pantallas NATIVAS
 *    reales contra la API del bot (ver BotSections.kt). Solo Contactos
 *    sigue como marcador (no está en la barra).
 *  - Sin WebView en ninguna pantalla.
 *
 * Vivo por socket.io polling (EngineIoPollingClient, HttpURLConnection
 * puro) + refresco REST al volver a primer plano como red de seguridad.
 *
 * Fallo de red (v2.2.0, pedido 2):
 *  - Host muerto (no resuelve / no conecta: LinkStatus.HOST_DEAD o
 *    NetworkError con kind UNRESOLVABLE/UNREACHABLE): la app va
 *    DIRECTO al escáner QR, SIN borrar el vínculo guardado y SIN
 *    pintar el error en rojo en la lista. El texto del error queda
 *    solo en el registro interno (ConnectionLog + SecureStore, visible
 *    en Configuración > Registro de conexión).
 *  - NOT_LINKED (/api/mobile/me dice no vinculado): se borra el token
 *    y se vuelve al escáner (como en v1.0.2).
 *  - Fallo pasajero (timeout aislado, UNKNOWN): quedarse en la lista,
 *    sin borrar nada y sin ir al escáner.
 */
class MainActivity : ComponentActivity() {

    private lateinit var store: SecureStore
    private val chatStore = ChatStore()
    private val sectionsStore = SectionsStore()
    private val connectionLog = ConnectionLog()
    private val api = CrmApi()
    private val repo = LinkingRepository()
    private val linkChecker = LinkChecker()
    private val fcmRegistrar = FcmTokenRegistrar()
    private var socketClient: EngineIoPollingClient? = null

    private val scannerController = QrScannerController { text -> onQrRead(text) }

    private var screen by mutableStateOf<AppScreen>(AppScreen.Scanner(null))
    private var uiTick by mutableStateOf(0)
    private var linking by mutableStateOf(false)
    private var botToggling by mutableStateOf(false)
    private var lastConnError by mutableStateOf<String?>(null)

    /** Vista de Flujo (v2.3.0): "niveles" o "todas", guardada en SecureStore. */
    private var flowViewMode by mutableStateOf(BotSections.FLOW_VIEW_NIVELES)

    /** Tema (v2.5.1): sistema/claro/oscuro, guardado en SecureStore. */
    private var themeMode by mutableStateOf(BotSections.THEME_SISTEMA)

    /** v2.6.3 (v33): dentro de una sección de Configuración la
     * píldora principal se oculta y manda el botón de regreso
     * minimalista de la cabecera de siempre (v2.6.4), como
     * el lateral oculto de escritorio. */
    private var configSubsectionOpen by mutableStateOf(false)

    /** v2.6.3 (v33): cada entrada a Configuración desde otra
     * sección aterriza en su menú principal (key nueva), nunca
     * atrapado en la subsección donde estaba. */
    private var configEntryTick by mutableStateOf(0)

    /** Contactos guardados del bot (v2.3.0, selector del clip). */
    private var savedContacts by mutableStateOf<List<SavedContact>>(emptyList())

    /** Deep link del chat que pidió una notificación FCM (teléfono). */
    private var fcmPhone: String? = null

    /** La cámara del escáner está abierta en esta sesión (paso 1 de
     * la secuencia v2.4.5, en automático tras el permiso): onResume
     * escáner la abre en automático si el permiso está concedido.
     * Se apaga al volver al escáner por fallo de red/desvinculación
     * fuera de la secuencia. Es estado Compose para que el escáner
     * reaccione al ponerse en la secuencia. */
    private var scannerOpenedByUser by mutableStateOf(false)

    /** Secuencia de permisos v2.4.5 ya corrida (clave nueva en
     * SecureStore: tras actualizar desde la puerta eliminada corre
     * una vez). Mientras sea false, el anfitrión secuencial vive
     * como overlay sobre la pantalla actual, sin pantalla previa. */
    private var startupPermissionSequenceDone by mutableStateOf(true)

    /** Sube en cada onResume: fuerza el re-chequeo de permisos al
     * volver de Ajustes (escáner y secuencia). */
    private var permissionRefreshTick by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SecureStore(this)
        chatStore.onChange = { runOnUiThread { uiTick++ } }
        sectionsStore.onChange = { runOnUiThread { uiTick++ } }
        fcmPhone = intent?.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_PHONE)
            ?.takeIf { it.isNotBlank() }
        lastConnError = store.loadLastConnectionError()
        flowViewMode = store.flowViewMode
        themeMode = store.themeMode

        // v2.4.5: sin pantalla previa de permisos. Se entra directo
        // (lista si hay vínculo, escáner si no) y, si la secuencia
        // nueva aún no corrió, el anfitrión secuencial fuerza los
        // diálogos del sistema en orden sobre esa pantalla:
        // cámara -> escáner QR -> notificaciones -> micrófono.
        startupPermissionSequenceDone = store.startupPermissionSequenceDone
        enterApp()

        setContent {
            // Tema sistema/claro/oscuro (v2.5.1, Configuración).
            CrmTheme(themeMode = themeMode) {
                Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    // v2.6.2: uiTick se LEE para recomponer con datos
                    // nuevos, sin key(): key recreaba toda la
                    // composición en cada cambio del store y se
                    // perdía el estado local (subsección abierta de
                    // Configuración, editor, buscador) al guardar.
                    @Suppress("UNUSED_EXPRESSION") uiTick
                    CrmApp()
                    // Overlay SIN pantalla propia y FUERA de key(uiTick)
                    // para que un refresco de datos no reinicie la
                    // secuencia ni pierda la respuesta de un diálogo.
                    if (!startupPermissionSequenceDone) {
                        StartupPermissionSequenceHost(
                            openScannerAfterCamera = !store.isLinked,
                            permissionRefreshTick = permissionRefreshTick,
                            onOpenScanner = {
                                if (!store.isLinked) {
                                    scannerOpenedByUser = true
                                    screen = AppScreen.Scanner(null)
                                }
                            },
                            onDone = {
                                store.setStartupPermissionSequenceDone()
                                store.setPermissionsAsked()
                                startupPermissionSequenceDone = true
                            },
                            // v2.4.6: la interfaz principal ya abrió
                            // (no estamos en el escáner): justo ahí
                            // se piden notificaciones y micrófono.
                            interfaceOpen = screen !is AppScreen.Scanner
                        )
                    }
                }
            }
        }
    }

    /** Entrada normal a la app, directa y sin pantalla de permisos:
     * escáner si no hay vínculo, lista si lo hay. */
    private fun enterApp() {
        if (store.isLinked) {
            screen = AppScreen.Main(Section.CHATS)
            startSocket()
            refreshAll()
            registerFcmTokenIfLinked()
        } else {
            scannerOpenedByUser = false
            screen = AppScreen.Scanner(null)
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        fcmPhone = intent?.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_PHONE)
            ?.takeIf { it.isNotBlank() }
        if (store.isLinked && fcmPhone != null) {
            openChat(fcmPhone!!)
        }
    }

    override fun onResume() {
        super.onResume()
        // v2.4.5: re-revisar permisos al volver (p. ej. de Ajustes,
        // donde Hugo activó Cámara/Micrófono/Notificaciones a mano):
        // el escáner y la secuencia leen el estado REAL, nunca el
        // viejo de "bloqueado/sin pedir" de la puerta eliminada.
        permissionRefreshTick++
        if (store.isLinked) {
            // Refresco REST al volver a primer plano (red de seguridad del
            // socket) + comprobación del vínculo.
            refreshAll()
            val open = chatStore.openPhone
            if (open != null) socketClient?.emitJoinChat(open)
        } else if (screen is AppScreen.Scanner) {
            // La cámara se reanuda si ya se abrió en esta sesión
            // (en automático tras el permiso) Y el permiso
            // está concedido AHORA (re-chequeo tras Ajustes).
            if (scannerOpenedByUser &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                scannerController.start()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (screen is AppScreen.Scanner) scannerController.stop()
    }

    override fun onDestroy() {
        socketClient?.stop()
        scannerController.release()
        super.onDestroy()
    }

    // ------------------------------------------------------------ Compose
    @OptIn(ExperimentalMaterial3Api::class)
    @androidx.compose.runtime.Composable
    private fun CrmApp() {
        when (val s = screen) {
            is AppScreen.Scanner -> ScannerScreen(
                controller = scannerController,
                message = s.message,
                linking = linking,
                onQrRead = { text -> onQrRead(text) },
                onCameraOpened = { scannerOpenedByUser = true },
                // v2.4.11: sin botón de activar cámara; el escáner
                // abre la cámara en automático tras el permiso.
                permissionRefreshTick = permissionRefreshTick
            )
            is AppScreen.Main -> androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize()
            ) {
                // v2.4.3 (defecto 1): la píldora ya NO va en el
                // bottomBar del Scaffold (eso le reservaba un hueco
                // y el contenido se cortaba contra ella). El
                // contenido va a pantalla completa y la píldora es
                // un OVERLAY de verdad: alineada abajo al centro,
                // POR ENCIMA del contenido. Cada lista reserva 96 dp
                // al final (FLOATING_BAR_CONTENT_CLEARANCE_DP) para
                // que el último elemento suba por encima de ella y
                // se lea entero. Dentro del chat no hay píldora
                // (sigue así: AppScreen.Chat no usa CrmBottomBar).
                // v2.6.2 (bug de Hugo): atrás baja un nivel cada
                // vez. Este manejador es el de la SECCIÓN (va a la
                // lista principal); los de cada pantalla (subsección
                // o lo abierto encima) se componen después y ganan.
                // En Chats (raíz) no hay manejador: atrás sale.
                BackHandler(enabled = s.section != Section.CHATS) {
                    screen = AppScreen.Main(Section.CHATS)
                }
                when (s.section) {
                    Section.CHATS -> ChatListScreen(
                        store = chatStore,
                        onOpenChat = { chat -> openChat(chat.phone) },
                        onNewChat = { loadContacts(); screen = AppScreen.NewChat }
                    )
                    Section.FLUJO -> FlowScreen(
                        sections = sectionsStore,
                        onRefresh = { loadSection(Section.FLUJO) },
                        onSaveStep = { step, edit -> saveFlowStep(step, edit) },
                        onDeleteStep = { step -> deleteFlowStep(step) },
                        onCreateStep = { id, type, msg -> createFlowStep(id, type, msg) },
                        onUploadStepImage = { file, cb -> uploadStepImage(file, cb) },
                        serverUrl = store.loadLink()?.serverUrl ?: "",
                        deviceToken = store.loadLink()?.deviceToken ?: "",
                        flowViewMode = flowViewMode,
                        clientCounts = BotSections.stepClientCounts(chatStore.chats),
                        onFlowViewModeChange = { mode ->
                            store.saveFlowViewMode(mode)
                            flowViewMode = mode
                        }
                    )
                    Section.PREGUNTAS -> FaqScreen(
                        sections = sectionsStore,
                        onRefresh = { loadSection(Section.PREGUNTAS) },
                        onSaveRule = { id, kw, ans -> saveKeyword(id, kw, ans) },
                        onDeleteRule = { rule -> deleteKeyword(rule) }
                    )
                    Section.AGENDA -> AgendaScreen(
                        sections = sectionsStore,
                        onRefresh = { loadSection(Section.AGENDA) },
                        onBook = { date, time, phone, name, note -> bookAppointment(date, time, phone, name, note) },
                        onDelete = { appt -> deleteAppointment(appt) },
                        onReschedule = { appt, date, time -> rescheduleAppointment(appt, date, time) }
                    )
                    Section.CONFIG -> key(configEntryTick) { ConfigScreen(
                        sections = sectionsStore,
                        botConnected = chatStore.botConnected,
                        lastConnError = lastConnError,
                        themeMode = themeMode,
                        onThemeModeChange = { mode ->
                            store.saveThemeMode(mode)
                            themeMode = mode
                        },
                        onRefresh = { loadSection(Section.CONFIG) },
                        onSavePatch = { patch, msg -> saveSettingsPatch(patch, msg) },
                        onSaveSystemMessage = { key, value, onResult ->
                            saveSystemMessage(key, value, onResult)
                        },
                        onSaveGlobalErrors = { ge, onResult ->
                            saveGlobalErrors(ge, onResult)
                        },
                        onRestartTunnel = { restartTunnel() },
                        onSaveCloudflare = { auto, path, url, saveTunnel, saveUrl ->
                            saveCloudflare(auto, path, url, saveTunnel, saveUrl)
                        },
                        onDownloadBackup = { uri -> downloadToUri(uri, "crm.db descargado") { link ->
                            api.downloadBackup(link.serverUrl, link.deviceToken)
                        } },
                        onDownloadBackupFile = { name, uri -> downloadToUri(uri, "$name descargado") { link ->
                            api.downloadBackupFile(link.serverUrl, link.deviceToken, name)
                        } },
                        onRestoreBackup = { uri -> restoreBackupFromUri(uri) },
                        onRestoreLocalBackup = { name -> restoreLocalBackup(name) },
                        onExportContacts = { uri -> downloadToUri(uri, "contactos.xlsx descargado") { link ->
                            api.exportContacts(link.serverUrl, link.deviceToken)
                        } },
                        onRefreshBackups = { loadBackups() },
                        onUnlink = { unlinkMobile() },
                        onOpenContacts = { loadContacts(); screen = AppScreen.Contacts },
                        onSubsectionOpenChange = { configSubsectionOpen = it }
                    ) }
                    Section.CONTACTOS -> ContactsScreen(
                        contacts = savedContacts,
                        saving = sectionsStore.saving,
                        onRefresh = { loadContacts() },
                        onBack = { screen = AppScreen.Main(Section.CONFIG) },
                        onOpenChat = { contact -> openNewChatNumber(contact.phone, contact.name) },
                        onCreate = { name, phone, enable -> createContact(name, phone, enable) },
                        onDelete = { contact -> deleteContact(contact) }
                    )
                }
                // v2.6.3 (v33): dentro de una sección de
                // Configuración no hay píldora (única salida:
                // botón de regreso de la cabecera); en su menú vuelve.
                if (!(s.section == Section.CONFIG && configSubsectionOpen)) {
                    CrmBottomBar(
                        current = s.section,
                        onSelect = { section ->
                            if (section == Section.CONFIG &&
                                s.section != Section.CONFIG
                            ) {
                                configEntryTick++
                                configSubsectionOpen = false
                            }
                            screen = AppScreen.Main(section)
                            loadSection(section)
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
            is AppScreen.Contacts -> ContactsScreen(
                contacts = savedContacts,
                saving = sectionsStore.saving,
                onRefresh = { loadContacts() },
                onBack = { screen = AppScreen.Main(Section.CONFIG) },
                onOpenChat = { contact -> openNewChatNumber(contact.phone, contact.name) },
                onCreate = { name, phone, enable -> createContact(name, phone, enable) },
                onDelete = { contact -> deleteContact(contact) }
            )
            is AppScreen.NewChat -> NewChatScreen(
                contacts = savedContacts,
                chats = chatStore.chats,
                onBack = { screen = AppScreen.Main(Section.CHATS) },
                onOpenExisting = { phone -> openChat(phone) },
                onOpenNumber = { phone -> openNewChatNumber(phone, null) }
            )
            is AppScreen.Chat -> {
                val link = store.loadLink()
                ChatScreen(
                    store = chatStore,
                    phone = s.phone,
                    serverUrl = link?.serverUrl ?: "",
                    deviceToken = link?.deviceToken ?: "",
                    onBack = { closeChat() },
                    onSend = { text -> sendMessage(s.phone, text) },
                    botToggling = botToggling,
                    onToggleBot = { enabled -> toggleBotInChat(s.phone, enabled) },
                    // Poderes del panel de escritorio (v2.3.0).
                    flowSteps = sectionsStore.flowSteps,
                    onExecuteStep = { stepId, reactivate -> executeStepInChat(s.phone, stepId, reactivate) },
                    onSendMedia = { file, caption -> sendMediaFile(s.phone, file, caption) },
                    onSendSticker = { webp -> sendSticker(s.phone, webp) },
                    onSendAudio = { file, seconds -> sendAudio(s.phone, file, seconds) },
                    onSendContact = { contact -> sendContact(s.phone, contact) },
                    onSendPoll = { question, values -> sendPoll(s.phone, question, values) },
                    savedContacts = savedContacts,
                    onRequestContacts = { loadContacts() },
                    onSaveContact = { request, onResult -> saveContact(request, onResult) }
                )
            }
        }
    }

    // ------------------------------------------------------------- vínculo
    private fun onQrRead(text: String) {
        when (val parsed = QrParser.parse(text)) {
            is QrParseResult.Error -> {
                // No bloquearse: avisa y sigue escaneando.
                runOnUiThread {
                    screen = AppScreen.Scanner("Ese QR no es del bot. Sigue buscando el QR de Configuración > Móvil.")
                }
                scannerController.resumeDecoding()
            }
            is QrParseResult.Ok -> {
                linking = true
                thread {
                    val deviceId = DeviceId.getOrCreate(store)
                    val result = repo.pair(parsed.payload.serverUrl, parsed.payload.code, deviceId)
                    runOnUiThread {
                        linking = false
                        when (result) {
                            is PairResult.Ok -> {
                                store.saveLink(parsed.payload.serverUrl, result.deviceToken, deviceId)
                                Toast.makeText(this, R.string.scan_linked, Toast.LENGTH_SHORT).show()
                                screen = AppScreen.Main(Section.CHATS)
                                startSocket()
                                refreshAll()
                                registerFcmTokenIfLinked()
                            }
                            is PairResult.Error -> {
                                screen = AppScreen.Scanner(result.message)
                                scannerController.resumeDecoding()
                            }
                        }
                    }
                }
            }
        }
    }

    /** Guarda el fallo en el registro interno (nunca en la lista). */
    private fun recordConnectionFailure(kind: ConnectionFailureKind, detail: String) {
        connectionLog.record(kind, detail)
        store.saveLastConnectionError("${kind.name}: $detail")
        runOnUiThread { lastConnError = store.loadLastConnectionError() }
    }

    /**
     * Host muerto (v2.2.0, pedido 2): al escáner QR DIRECTO, SIN
     * borrar el vínculo guardado. Lo que murió es el túnel (la URL
     * guardada ya no existe), no la vinculación: al escanear el QR
     * nuevo del panel, el vínculo se reemplaza con el bueno.
     */
    private fun goToScannerKeepLink(reason: String, kind: ConnectionFailureKind, detail: String) {
        recordConnectionFailure(kind, detail)
        socketClient?.stop()
        socketClient = null
        chatStore.closeChat()
        runOnUiThread {
            scannerOpenedByUser = false
            screen = AppScreen.Scanner(reason)
        }
    }

    /** No vinculado (bot reiniciado o desvinculado): borrar y escáner. */
    private fun goToScannerUnlinked() {
        socketClient?.stop()
        socketClient = null
        store.clear()
        chatStore.closeChat()
        runOnUiThread {
            scannerOpenedByUser = false
            screen = AppScreen.Scanner(getString(R.string.relink_needed))
        }
    }

    /** Comprueba GET /mobile/me; si dice no vinculado, vuelve al escáner. */
    private fun checkLinkAsync() {
        val link = store.loadLink() ?: return
        thread {
            when (linkChecker.check(link.serverUrl, link.deviceToken)) {
                LinkStatus.NOT_LINKED -> goToScannerUnlinked()
                LinkStatus.HOST_DEAD -> goToScannerKeepLink(
                    "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                    ConnectionFailureKind.UNRESOLVABLE_HOST,
                    "Host guardado sin resolver: ${link.serverUrl}"
                )
                LinkStatus.UNKNOWN -> runOnUiThread {
                    Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                }
                LinkStatus.LINKED -> Unit
            }
        }
    }

    // -------------------------------------------------------------- datos
    private fun refreshAll() {
        val link = store.loadLink() ?: return
        thread {
            when (linkChecker.check(link.serverUrl, link.deviceToken)) {
                LinkStatus.NOT_LINKED -> goToScannerUnlinked()
                LinkStatus.HOST_DEAD -> goToScannerKeepLink(
                    "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                    ConnectionFailureKind.UNRESOLVABLE_HOST,
                    "Host guardado sin resolver: ${link.serverUrl}"
                )
                LinkStatus.UNKNOWN -> {
                    recordConnectionFailure(
                        ConnectionFailureKind.TRANSIENT,
                        "Fallo pasajero comprobando el vínculo (sin internet o timeout)"
                    )
                    runOnUiThread {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                }
                LinkStatus.LINKED -> {
                    when (val users = api.getUsers(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> {
                            chatStore.applyUsers(users.value)
                            val phone = fcmPhone
                            if (phone != null) {
                                fcmPhone = null
                                runOnUiThread { openChat(phone) }
                            }
                        }
                        is ApiResult.HttpError -> {
                            if (users.status == 401) checkLinkAsync()
                            else chatStore.setError(users.message)
                        }
                        is ApiResult.NetworkError -> {
                            if (ConnectionFailure.shouldOpenScanner(users.kind)) {
                                goToScannerKeepLink(
                                    "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                                    users.kind,
                                    users.message
                                )
                            } else {
                                recordConnectionFailure(users.kind, users.message)
                            }
                        }
                    }
                    when (val st = api.getStatus(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> {
                            chatStore.setBotConnected(st.value.isConnected)
                            chatStore.setWaQr(st.value.qr)
                        }
                        is ApiResult.HttpError -> Unit
                        is ApiResult.NetworkError -> {
                            if (ConnectionFailure.shouldOpenScanner(st.kind)) {
                                goToScannerKeepLink(
                                    "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                                    st.kind,
                                    st.message
                                )
                            } else {
                                recordConnectionFailure(st.kind, st.message)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openChat(phone: String) {
        chatStore.openChat(phone)
        screen = AppScreen.Chat(phone)
        socketClient?.emitJoinChat(phone)
        // v2.3.0: el chat necesita el flujo para "Mover" y para los
        // botones del filtro. Si aún no cargó (no se ha entrado a
        // Flujo), se carga aquí en segundo plano.
        if (sectionsStore.flowSteps.isEmpty()) loadSection(Section.FLUJO)
        refreshMessages(phone)
    }

    /** Recarga el historial de un chat (GET /api/users/:phone/messages). */
    private fun refreshMessages(phone: String) {
        val link = store.loadLink() ?: return
        thread {
            when (val msgs = api.getMessages(link.serverUrl, link.deviceToken, phone)) {
                is ApiResult.Ok -> chatStore.applyMessages(phone, msgs.value)
                is ApiResult.HttpError -> {
                    if (msgs.status == 401) checkLinkAsync()
                    else chatStore.setError(msgs.message)
                }
                is ApiResult.NetworkError -> {
                    if (ConnectionFailure.shouldOpenScanner(msgs.kind)) {
                        goToScannerKeepLink(
                            "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                            msgs.kind,
                            msgs.message
                        )
                    } else {
                        recordConnectionFailure(msgs.kind, msgs.message)
                    }
                }
            }
        }
    }

    /** Recarga solo la lista de chats (tras mover a un cliente). */
    private fun refreshUsers() {
        val link = store.loadLink() ?: return
        thread {
            when (val users = api.getUsers(link.serverUrl, link.deviceToken)) {
                is ApiResult.Ok -> chatStore.applyUsers(users.value)
                is ApiResult.HttpError -> {
                    if (users.status == 401) checkLinkAsync()
                }
                is ApiResult.NetworkError -> {
                    if (ConnectionFailure.shouldOpenScanner(users.kind)) {
                        goToScannerKeepLink(
                            "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                            users.kind,
                            users.message
                        )
                    } else {
                        recordConnectionFailure(users.kind, users.message)
                    }
                }
            }
        }
    }

    private fun closeChat() {
        socketClient?.emitLeaveChat()
        chatStore.closeChat()
        screen = AppScreen.Main(Section.CHATS)
    }

    private fun sendMessage(phone: String, text: String) {
        val link = store.loadLink() ?: return
        thread {
            when (val r = api.sendMessage(link.serverUrl, link.deviceToken, phone, text)) {
                is ApiResult.Ok -> {
                    // Sin burbuja optimista: el mensaje enviado llega por
                    // el socket (eco) y/o por este refresco; el dedupe por
                    // id del store evita duplicados.
                    when (val msgs = api.getMessages(link.serverUrl, link.deviceToken, phone)) {
                        is ApiResult.Ok -> chatStore.applyMessages(phone, msgs.value)
                        else -> Unit
                    }
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    else chatStore.setError(r.message)
                }
                is ApiResult.NetworkError -> {
                    if (ConnectionFailure.shouldOpenScanner(r.kind)) {
                        goToScannerKeepLink(
                            "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                            r.kind,
                            r.message
                        )
                    } else {
                        recordConnectionFailure(r.kind, r.message)
                        runOnUiThread {
                            Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    /**
     * Guardado de la pantalla de contacto (v2.4.6): POST
     * /api/contacts/update con historyVars, como escritorio
     * (contacts.js confirmEditName); si el número cambió, después
     * POST /api/contacts/link-lid y se vuelve a la lista (el chat
     * viejo ya no existe con ese número, igual que en el panel).
     * Solo se confirma a la pantalla si el servidor confirmó.
     */
    private fun saveContact(request: ContactSaveRequest, onResult: (Boolean) -> Unit) {
        val link = store.loadLink()
        if (link == null) {
            onResult(false)
            return
        }
        thread {
            val updated = api.updateContact(
                link.serverUrl, link.deviceToken, request.phone,
                request.name, request.botEnabled, request.historyVars
            )
            when (updated) {
                is ApiResult.Ok -> {
                    val newPhone = request.newPhone
                    if (newPhone.isNullOrBlank()) {
                        refreshUsers()
                        runOnUiThread {
                            Toast.makeText(this, "Perfil actualizado", Toast.LENGTH_SHORT).show()
                            onResult(true)
                        }
                    } else {
                        when (val linked = api.linkContactPhone(
                            link.serverUrl, link.deviceToken, request.phone, newPhone
                        )) {
                            is ApiResult.Ok -> {
                                refreshUsers()
                                runOnUiThread {
                                    Toast.makeText(
                                        this, "Contacto fusionado con número real",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onResult(true)
                                    closeChat()
                                }
                            }
                            is ApiResult.HttpError -> runOnUiThread {
                                if (linked.status == 401) checkLinkAsync()
                                Toast.makeText(this, linked.message, Toast.LENGTH_LONG).show()
                                onResult(false)
                            }
                            is ApiResult.NetworkError -> runOnUiThread {
                                Toast.makeText(this, linked.message, Toast.LENGTH_LONG).show()
                                onResult(false)
                            }
                        }
                    }
                }
                is ApiResult.HttpError -> runOnUiThread {
                    if (updated.status == 401) checkLinkAsync()
                    Toast.makeText(this, updated.message, Toast.LENGTH_LONG).show()
                    onResult(false)
                }
                is ApiResult.NetworkError -> runOnUiThread {
                    Toast.makeText(this, updated.message, Toast.LENGTH_LONG).show()
                    onResult(false)
                }
            }
        }
    }

    // ------------------------------------------------------- pausa del bot
    /**
     * Pausa / reanuda del bot para un chat (v2.2.0, pedido 1): POST
     * /api/contacts/update, el mismo del interruptor del panel. Solo
     * se actualiza el estado local si el servidor confirma; si falla,
     * la cabecera queda como estaba y se avisa con un toast. El socket
     * (user_update) también refleja el cambio en vivo.
     */
    private fun toggleBotInChat(phone: String, enabled: Boolean) {
        val link = store.loadLink() ?: return
        val chat = chatStore.chats.find { it.phone == phone }
        botToggling = true
        thread {
            when (val r = api.toggleBot(link.serverUrl, link.deviceToken, phone, chat?.name, enabled)) {
                is ApiResult.Ok -> {
                    chatStore.setBotEnabled(phone, enabled)
                    runOnUiThread {
                        botToggling = false
                        Toast.makeText(
                            this,
                            if (enabled) "Bot activado para este chat" else "Bot pausado para este chat",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        botToggling = false
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        botToggling = false
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    recordConnectionFailure(r.kind, r.message)
                }
            }
        }
    }

    // ------------------------------------------ poderes del panel (v2.3.0)
    // Clip, audio, contacto, encuesta y mover al cliente, contra la API
    // real del bot (ver ChatMedia.kt). Las burbujas optimistas se
    // pintan al instante (como el panel) y el refresco tras el envío
    // las reemplaza por el mensaje real; si algo falla, se quitan y
    // se avisa con un toast.

    /**
     * Mueve al cliente a un paso: POST /api/crm/execute (el mismo
     * del cajón de flujo, de los botones del filtro y de las
     * notificaciones FCM). Si `reactivateBot` es true (Mover, como
     * executeJump del panel) y el bot estaba pausado para este chat,
     * se vuelve a encender PRIMERO con POST /api/contacts/update.
     * El filtro (executeCrmAction del panel) NO reactiva el bot.
     */
    private fun executeStepInChat(phone: String, stepId: String, reactivateBot: Boolean) {
        val link = store.loadLink() ?: return
        val chat = chatStore.chats.find { it.phone == phone }
        thread {
            if (reactivateBot && chat != null && !chat.botEnabled) {
                when (api.toggleBot(link.serverUrl, link.deviceToken, phone, chat.name, true)) {
                    is ApiResult.Ok -> chatStore.setBotEnabled(phone, true)
                    else -> Unit // si no se pudo reactivar, el execute dirá si el bot está offline
                }
            }
            when (val r = api.executeCrm(link.serverUrl, link.deviceToken, phone, stepId)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        Toast.makeText(this, "Cliente movido a $stepId", Toast.LENGTH_SHORT).show()
                    }
                    refreshUsers()
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    recordConnectionFailure(r.kind, r.message)
                    runOnUiThread {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    /**
     * Envía un cuerpo /api/send-message ya armado (contacto,
     * encuesta, o tras subir un archivo). Espera 500 ms y refresca
     * el historial, como el panel (setTimeout(reloadActivity, 500)).
     * Si falla, quita la burbuja optimista y avisa.
     */
    private fun sendMediaBody(phone: String, tmpId: String, body: String) {
        val link = store.loadLink() ?: return
        thread {
            when (val sent = api.sendMediaMessage(link.serverUrl, link.deviceToken, body)) {
                is ApiResult.Ok -> {
                    Thread.sleep(500)
                    refreshMessages(phone)
                }
                is ApiResult.HttpError -> {
                    if (sent.status == 401) checkLinkAsync()
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    runOnUiThread {
                        Toast.makeText(this, sent.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    recordConnectionFailure(sent.kind, sent.message)
                    runOnUiThread {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    /**
     * Burbuja optimista de un envío multimedia (id `tmp-...`).
     * v2.5.8: [label] es SOLO el pie real (o el nombre del
     * documento/contacto/pregunta); ya no se inventa "Imagen",
     * "Video" o "Audio" como texto de la burbuja, que era lo que
     * Hugo veia debajo de su foto. Sin pie, la burbuja pinta el
     * hueco de la media segun su tipo.
     */
    private fun optimisticMediaMessage(
        phone: String,
        label: String,
        mediaType: String,
        durationSeconds: Int? = null,
        fileName: String? = null
    ): String {
        val tmpId = "tmp-media-" + System.currentTimeMillis()
        chatStore.addOptimisticMessage(
            phone,
            ChatMessage(
                id = tmpId,
                text = label,
                mediaUrl = null,
                fromMe = true,
                stepId = null,
                timestamp = ChatMedia.isoNowUtc(),
                type = mediaType,
                reaction = null,
                deleted = false,
                status = 1,
                fileName = fileName,
                durationSeconds = durationSeconds
            )
        )
        return tmpId
    }

    /**
     * Foto, vídeo o documento (panel: sendPendingMedia /
     * uploadChatDocument): sube a /api/upload y manda con
     * /api/send-message. La foto y el vídeo llevan el pie; el
     * documento no (el panel manda text '') y sí lleva fileName.
     */
    private fun sendMediaFile(phone: String, file: PickedFile, caption: String) {
        val link = store.loadLink() ?: return
        val mediaType = when {
            file.mimeType.startsWith("video/") -> "video"
            file.mimeType.startsWith("image/") -> "image"
            else -> "document"
        }
        val label = if (mediaType == "document") file.fileName else caption
        val tmpId = optimisticMediaMessage(
            phone, label, mediaType,
            fileName = if (mediaType == "document") file.fileName else null
        )
        thread {
            when (val up = api.uploadMedia(link.serverUrl, link.deviceToken, file.fileName, file.mimeType, file.bytes)) {
                is ApiResult.Ok -> {
                    val body = ChatMedia.buildSendMediaBody(
                        phone = phone,
                        text = if (mediaType == "document") "" else caption,
                        mediaUrl = up.value,
                        mediaType = mediaType,
                        mimetype = file.mimeType,
                        fileName = if (mediaType == "document") file.fileName else null
                    )
                    sendMediaBody(phone, tmpId, body)
                }
                is ApiResult.HttpError -> {
                    if (up.status == 401) checkLinkAsync()
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    runOnUiThread {
                        Toast.makeText(this, up.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    recordConnectionFailure(up.kind, up.message)
                    runOnUiThread {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    /** Sticker (panel: uploadChatSticker): webp ya convertido, sin pie. */
    private fun sendSticker(phone: String, webpBytes: ByteArray) {
        val link = store.loadLink() ?: return
        val fileName = ChatMedia.stickerFileName(System.currentTimeMillis())
        val tmpId = optimisticMediaMessage(phone, "", "sticker")
        thread {
            when (val up = api.uploadMedia(link.serverUrl, link.deviceToken, fileName, "image/webp", webpBytes)) {
                is ApiResult.Ok -> {
                    val body = ChatMedia.buildSendMediaBody(phone, "", up.value, "sticker", "image/webp", null)
                    sendMediaBody(phone, tmpId, body)
                }
                is ApiResult.HttpError -> {
                    if (up.status == 401) checkLinkAsync()
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    runOnUiThread {
                        Toast.makeText(this, up.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    recordConnectionFailure(up.kind, up.message)
                    runOnUiThread {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    /**
     * Audio grabado (panel: stopVoiceRecording): AAC .m4a, audio
     * NORMAL (no PTT). El archivo se borra del caché tras enviarlo
     * (o si la subida falla).
     */
    private fun sendAudio(phone: String, file: java.io.File, seconds: Int) {
        val link = store.loadLink() ?: return
        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            null
        }
        if (bytes == null) {
            Toast.makeText(this, "No se pudo leer el audio grabado", Toast.LENGTH_SHORT).show()
            return
        }
        val tmpId = optimisticMediaMessage(phone, "", "audio", durationSeconds = seconds)
        thread {
            when (val up = api.uploadMedia(link.serverUrl, link.deviceToken, file.name, ChatMedia.AUDIO_MIMETYPE, bytes)) {
                is ApiResult.Ok -> {
                    val body = ChatMedia.buildSendMediaBody(phone, "", up.value, "audio", ChatMedia.AUDIO_MIMETYPE, file.name)
                    sendMediaBody(phone, tmpId, body)
                }
                is ApiResult.HttpError -> {
                    if (up.status == 401) checkLinkAsync()
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    runOnUiThread {
                        Toast.makeText(this, up.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    chatStore.removeOptimisticMessage(phone, tmpId)
                    recordConnectionFailure(up.kind, up.message)
                    runOnUiThread {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            try {
                file.delete()
            } catch (ignored: Exception) {
            }
        }
    }

    /** Contacto (panel: sendContact): vCard 3.0, sin subida de archivo. */
    private fun sendContact(phone: String, contact: SavedContact) {
        val name = contact.name.ifBlank { contact.phone }
        val tmpId = optimisticMediaMessage(phone, name, "contact")
        val body = ChatMedia.buildSendMediaBody(phone, "", null, "contact", null, null, contact = contact)
        sendMediaBody(phone, tmpId, body)
    }

    /** Encuesta (panel: sendPoll): pregunta + opciones, sin subida. */
    private fun sendPoll(phone: String, question: String, values: List<String>) {
        val tmpId = optimisticMediaMessage(phone, question, "poll")
        val body = ChatMedia.buildSendMediaBody(phone, "", null, "poll", null, null, poll = question to values)
        sendMediaBody(phone, tmpId, body)
    }

    /** Contactos guardados del bot (GET /api/contacts, selector del clip). */
    private fun loadContacts() {
        val link = store.loadLink() ?: return
        thread {
            when (val r = api.getContacts(link.serverUrl, link.deviceToken)) {
                is ApiResult.Ok -> runOnUiThread { savedContacts = r.value }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    recordConnectionFailure(r.kind, r.message)
                    runOnUiThread {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    /** Crear contacto (v2.5.0): upsert como escritorio y recargar. */
    private fun createContact(name: String, phone: String, enable: Boolean) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val r = api.createContact(link.serverUrl, link.deviceToken, name, phone, enable)
            runOnUiThread {
                sectionsStore.setSaving(false)
                when (r) {
                    is ApiResult.Ok -> { Toast.makeText(this, "Contacto creado", Toast.LENGTH_SHORT).show(); loadContacts() }
                    is ApiResult.HttpError -> Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    is ApiResult.NetworkError -> Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** Borrar contacto (v2.5.0): POST /api/contacts/delete y recargar. */
    private fun deleteContact(contact: SavedContact) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val r = api.deleteContact(link.serverUrl, link.deviceToken, contact.phone)
            runOnUiThread {
                sectionsStore.setSaving(false)
                when (r) {
                    is ApiResult.Ok -> { Toast.makeText(this, "Contacto eliminado", Toast.LENGTH_SHORT).show(); loadContacts() }
                    is ApiResult.HttpError -> Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    is ApiResult.NetworkError -> Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /**
     * Nuevo chat (v2.5.0, paridad v27): POST /api/chats/open abre la
     * conversacion SIN enviar nada; si ya existia no se mueve de paso.
     */
    private fun openNewChatNumber(phone: String, name: String?) {
        val link = store.loadLink() ?: return
        thread {
            val r = api.openNewChat(link.serverUrl, link.deviceToken, phone, name)
            runOnUiThread {
                when (r) {
                    is ApiResult.Ok -> openChat(r.value.phone)
                    is ApiResult.HttpError -> Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    is ApiResult.NetworkError -> Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // -------------------------------------------------- secciones reales
    private fun loadSection(section: Section) {
        val link = store.loadLink() ?: return
        when (section) {
            Section.FLUJO -> {
                sectionsStore.setFlowLoading(true)
                thread {
                    when (val r = api.getFlow(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> sectionsStore.applyFlow(r.value)
                        is ApiResult.HttpError -> {
                            if (r.status == 401) checkLinkAsync()
                            else sectionsStore.setFlowError(r.message)
                        }
                        is ApiResult.NetworkError -> handleSectionNetworkError(r) { sectionsStore.setFlowError("Sin conexión con el servidor.") }
                    }
                }
            }
            Section.PREGUNTAS -> {
                sectionsStore.setKeywordsLoading(true)
                thread {
                    when (val r = api.getKeywords(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> sectionsStore.applyKeywords(r.value)
                        is ApiResult.HttpError -> {
                            if (r.status == 401) checkLinkAsync()
                            else sectionsStore.setKeywordsError(r.message)
                        }
                        is ApiResult.NetworkError -> handleSectionNetworkError(r) { sectionsStore.setKeywordsError("Sin conexión con el servidor.") }
                    }
                }
            }
            Section.AGENDA -> {
                sectionsStore.setAgendaLoading(true)
                thread {
                    when (val r = api.getAgenda(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> sectionsStore.applyAgenda(r.value)
                        is ApiResult.HttpError -> {
                            if (r.status == 401) checkLinkAsync()
                            else sectionsStore.setAgendaError(r.message)
                        }
                        is ApiResult.NetworkError -> handleSectionNetworkError(r) { sectionsStore.setAgendaError("Sin conexión con el servidor.") }
                    }
                }
            }
            Section.CONFIG -> {
                sectionsStore.setSettingsLoading(true)
                thread {
                    when (val r = api.getSettings(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> sectionsStore.applySettings(r.value)
                        is ApiResult.HttpError -> {
                            if (r.status == 401) checkLinkAsync()
                            else sectionsStore.setSettingsError(r.message)
                        }
                        is ApiResult.NetworkError -> handleSectionNetworkError(r) { sectionsStore.setSettingsError("Sin conexión con el servidor.") }
                    }
                    // v2.6.2: Mensajes del sistema (GET
                    // /api/system-messages), como escritorio v29-v32.
                    sectionsStore.setSystemMessagesLoading(true)
                    when (val sm = api.getSystemMessages(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> sectionsStore.applySystemMessages(sm.value)
                        is ApiResult.HttpError -> {
                            if (sm.status == 401) checkLinkAsync()
                            else sectionsStore.setSystemMessagesError(sm.message)
                        }
                        is ApiResult.NetworkError -> handleSectionNetworkError(sm) {
                            sectionsStore.setSystemMessagesError("Sin conexión con el servidor.")
                        }
                    }
                    when (val m = api.getMobileStatus(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> sectionsStore.applyMobileStatus(m.value)
                        is ApiResult.HttpError -> Unit
                        is ApiResult.NetworkError -> handleSectionNetworkError(m) { }
                    }
                    // v2.5.1: pasos para los selectores de errores y
                    // recordatorio, y lista de respaldos automáticos.
                    if (sectionsStore.flowSteps.isEmpty()) {
                        when (val f = api.getFlow(link.serverUrl, link.deviceToken)) {
                            is ApiResult.Ok -> sectionsStore.applyFlow(f.value)
                            else -> Unit
                        }
                    }
                    when (val b = api.listBackups(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> sectionsStore.applyBackups(b.value)
                        else -> Unit
                    }
                }
            }
            else -> Unit
        }
    }

    /** Error de red en una sección: host muerto -> escáner; si no, error local. */
    private fun handleSectionNetworkError(r: ApiResult.NetworkError, onTransient: () -> Unit) {
        if (ConnectionFailure.shouldOpenScanner(r.kind)) {
            goToScannerKeepLink(
                "No se pudo conectar con el servidor guardado (el túnel ya no existe). Escanea el QR nuevo en Configuración > Móvil.",
                r.kind,
                r.message
            )
        } else {
            recordConnectionFailure(r.kind, r.message)
            runOnUiThread { onTransient() }
        }
    }

    /**
     * Guardar paso (v2.5.3, saveStep de escritorio v27), en orden:
     * 1. Crear los destinos nuevos como pasos placeholder.
     * 2. Guardar el paso con su nombre (normalizado): sin renombre
     *    es el MISMO id, el servidor reemplaza la misma tarjeta y
     *    no se duplica nada.
     * 3. Si se renombro: borrar el nombre viejo y reapuntar las
     *    tarjetas que apuntaban a el.
     * Si algo falla a mitad se dice tal cual (sin exito falso): p.
     * ej. guardado con el nombre nuevo pero sin poder borrar el
     * viejo, quedan las dos tarjetas y el aviso lo nombra.
     * OJO: los clientes que estan EN el paso renombrado conservan
     * su current_step viejo; no hay endpoint para moverlos sin
     * mandarles el mensaje (POST /api/contacts/update ignora
     * current_step en el bot v27, y /api/crm/execute manda el paso).
     * Es el mismo limite que hoy tiene escritorio.
     */
    private fun saveFlowStep(step: FlowStep, edit: BotSections.FlowStepEdit) {
        val link = store.loadLink() ?: return
        val steps = sectionsStore.flowSteps
        val newId = BotSections.normalizeStepId(edit.newId)
        sectionsStore.setSaving(true)
        thread {
            fun fail(message: String, status: Int? = null) {
                if (status == 401) checkLinkAsync()
                runOnUiThread {
                    sectionsStore.setSaving(false, message)
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                }
                loadSection(Section.FLUJO)
            }
            // 1. Destinos nuevos = pasos nuevos (placeholder).
            for (name in BotSections.stepsToCreate(steps, edit)) {
                when (val r = api.saveFlowStep(
                    link.serverUrl, link.deviceToken,
                    BotSections.buildPlaceholderStepBody(name)
                )) {
                    is ApiResult.Ok -> Unit
                    is ApiResult.HttpError -> {
                        fail("No se pudo crear el paso $name: ${r.message}", r.status); return@thread
                    }
                    is ApiResult.NetworkError -> {
                        fail("Sin conexión con el servidor."); return@thread
                    }
                }
            }
            // 2. El paso en si.
            val body = BotSections.buildFlowStepSaveBody(step, edit)
            when (val r = api.saveFlowStep(link.serverUrl, link.deviceToken, body)) {
                is ApiResult.Ok -> Unit
                is ApiResult.HttpError -> {
                    fail(r.message, r.status); return@thread
                }
                is ApiResult.NetworkError -> {
                    fail("Sin conexión con el servidor."); return@thread
                }
            }
            // 3. Renombre: borrar el viejo y reapuntar rutas.
            if (newId.isNotEmpty() && newId != step.id) {
                when (val r = api.deleteFlowStep(link.serverUrl, link.deviceToken, step.id)) {
                    is ApiResult.Ok -> Unit
                    is ApiResult.HttpError -> {
                        fail(
                            "Paso guardado como $newId, pero no se pudo borrar ${step.id}: ${r.message}",
                            r.status
                        ); return@thread
                    }
                    is ApiResult.NetworkError -> {
                        fail("Paso guardado como $newId, pero sin conexión no se borró ${step.id}.")
                        return@thread
                    }
                }
                for (repoint in BotSections.buildRepointBodies(steps, step.id, newId)) {
                    when (val r = api.saveFlowStep(link.serverUrl, link.deviceToken, repoint)) {
                        is ApiResult.Ok -> Unit
                        is ApiResult.HttpError -> {
                            fail(
                                "Paso renombrado a $newId, pero una tarjeta que apuntaba a ${step.id} no se actualizó: ${r.message}",
                                r.status
                            ); return@thread
                        }
                        is ApiResult.NetworkError -> {
                            fail("Paso renombrado a $newId, pero sin conexión una ruta quedó apuntando a ${step.id}.")
                            return@thread
                        }
                    }
                }
            }
            runOnUiThread {
                val msg = if (newId.isNotEmpty() && newId != step.id) {
                    "✅ Paso guardado y rutas actualizadas"
                } else {
                    "✅ Paso guardado"
                }
                sectionsStore.setSaving(false, msg)
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            loadSection(Section.FLUJO)
        }
    }

    /**
     * Adjuntar imagen a un paso (v2.5.3): POST /api/upload, el mismo
     * endpoint y campo `images` que ya usa el chat; devuelve la URL
     * '/uploads/...' que se guarda en media[] al guardar el paso.
     */
    private fun uploadStepImage(file: PickedFile, onDone: (String?) -> Unit) {
        val link = store.loadLink()
        if (link == null) {
            onDone(null)
            return
        }
        thread {
            when (val r = api.uploadMedia(
                link.serverUrl, link.deviceToken, file.fileName, file.mimeType, file.bytes
            )) {
                is ApiResult.Ok -> runOnUiThread {
                    Toast.makeText(this, "✅ Imagen guardada con éxito", Toast.LENGTH_SHORT).show()
                    onDone(r.value)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        Toast.makeText(this, "❌ Error al subir la imagen: ${r.message}", Toast.LENGTH_LONG).show()
                        onDone(null)
                    }
                }
                is ApiResult.NetworkError -> runOnUiThread {
                    Toast.makeText(this, "❌ Error al subir la imagen", Toast.LENGTH_LONG).show()
                    onDone(null)
                }
            }
        }
    }

    private fun createFlowStep(stepId: String, type: String, message: String) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val body = BotSections.buildNewFlowStepBody(stepId, type, message)
            when (val r = api.saveFlowStep(link.serverUrl, link.deviceToken, body)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Paso $stepId creado")
                        Toast.makeText(this, "Paso $stepId creado", Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.FLUJO)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    /**
     * Borrar paso (v2.5.3, executeDelStep de escritorio): primero se
     * reapuntan las tarjetas que iban a este paso hacia su siguiente
     * (o quedan sin destino) y despues se borra, para no dejar rutas
     * rotas. La confirmacion y el bloqueo de BIENVENIDA van en el
     * editor, como en escritorio.
     */
    private fun deleteFlowStep(step: FlowStep) {
        val link = store.loadLink() ?: return
        val steps = sectionsStore.flowSteps
        sectionsStore.setSaving(true)
        thread {
            fun fail(message: String, status: Int? = null) {
                if (status == 401) checkLinkAsync()
                runOnUiThread {
                    sectionsStore.setSaving(false, message)
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                }
                loadSection(Section.FLUJO)
            }
            for (repoint in BotSections.buildRepointBodies(steps, step.id, step.nextStep)) {
                when (val r = api.saveFlowStep(link.serverUrl, link.deviceToken, repoint)) {
                    is ApiResult.Ok -> Unit
                    is ApiResult.HttpError -> {
                        fail("No se borró ${step.id}: una tarjeta que apuntaba aquí no se actualizó: ${r.message}", r.status)
                        return@thread
                    }
                    is ApiResult.NetworkError -> {
                        fail("Sin conexión con el servidor."); return@thread
                    }
                }
            }
            when (val r = api.deleteFlowStep(link.serverUrl, link.deviceToken, step.id)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "\uD83D\uDDD1\uFE0F Paso eliminado")
                        Toast.makeText(this, "\uD83D\uDDD1\uFE0F Paso eliminado", Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.FLUJO)
                }
                is ApiResult.HttpError -> fail(r.message, r.status)
                is ApiResult.NetworkError -> fail("Sin conexión con el servidor.")
            }
        }
    }

    private fun saveKeyword(id: String?, keywords: String, answer: String) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val body = BotSections.buildKeywordSaveBody(id, keywords, answer)
            when (val r = api.saveKeyword(link.serverUrl, link.deviceToken, body)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Respuesta guardada")
                        Toast.makeText(this, "Respuesta guardada", Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.PREGUNTAS)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    private fun deleteKeyword(rule: KeywordRule) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            when (val r = api.deleteKeyword(link.serverUrl, link.deviceToken, rule.id)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Respuesta borrada")
                        Toast.makeText(this, "Respuesta borrada", Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.PREGUNTAS)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    private fun bookAppointment(date: String, time: String, phone: String, name: String, note: String) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val body = BotSections.buildBookBody(date, time, phone, name, note)
            when (val r = api.bookAppointment(link.serverUrl, link.deviceToken, body)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.value)
                        Toast.makeText(this, r.value, Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.AGENDA)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    private fun deleteAppointment(appt: Appointment) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val body = BotSections.buildDeleteBody(appt.date, appt.time)
            when (val r = api.deleteAppointment(link.serverUrl, link.deviceToken, body)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Cita cancelada")
                        Toast.makeText(this, "Cita cancelada", Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.AGENDA)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    /**
     * Reagendar: NO hay endpoint directo en el bot, así que es book
     * nuevo + delete viejo, EN ESE ORDEN: si el hueco nuevo está
     * ocupado o el día está cerrado, el book falla y la cita vieja
     * sigue intacta. Si el book pasa pero el delete falla (casi
     * imposible: mismo servidor), quedan las dos y se avisa.
     */
    private fun rescheduleAppointment(old: Appointment, date: String, time: String) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val bookBody = BotSections.buildBookBody(date, time, old.phone, old.name, old.note)
            when (val booked = api.bookAppointment(link.serverUrl, link.deviceToken, bookBody)) {
                is ApiResult.Ok -> {
                    val delBody = BotSections.buildDeleteBody(old.date, old.time)
                    when (api.deleteAppointment(link.serverUrl, link.deviceToken, delBody)) {
                        is ApiResult.Ok -> {
                            runOnUiThread {
                                sectionsStore.setSaving(false, "Cita movida a $date $time")
                                Toast.makeText(this, "Cita movida a $date $time", Toast.LENGTH_SHORT).show()
                            }
                        }
                        else -> {
                            runOnUiThread {
                                sectionsStore.setSaving(false, "La cita nueva se creó pero la vieja no se borró: bórrala en Agenda.")
                                Toast.makeText(this, "La cita nueva se creó pero la vieja no se borró.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    loadSection(Section.AGENDA)
                }
                is ApiResult.HttpError -> {
                    if (booked.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, booked.message)
                        Toast.makeText(this, booked.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(booked) { }
                }
            }
        }
    }

    /** Guardado genérico de Configuración (v2.5.1): parche ya armado
     * por BotSections, toast honesto y recarga de la sección. */
    private fun saveSettingsPatch(patch: String, okMessage: String) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            when (val r = api.saveSettings(link.serverUrl, link.deviceToken, patch)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, okMessage)
                        Toast.makeText(this, okMessage, Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.CONFIG)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    private fun configAction(okMessage: String, block: (LinkData) -> ApiResult<Unit>) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            when (val r = block(link)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, okMessage)
                        Toast.makeText(this, okMessage, Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.CONFIG)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    /**
     * Guardar inteligente de la tarjeta Cloudflare (v2.6.2, como
     * escritorio v32): primero el túnel si cambió y al final la URL
     * solo si Hugo la editó (queda manual); sin edición la URL
     * automática no se toca. Sin cambios no se llama: la pantalla
     * dice «Sin cambios».
     */
    private fun saveCloudflare(
        auto: Boolean, path: String, url: String,
        saveTunnel: Boolean, saveUrl: Boolean
    ) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            var failure: String? = null
            if (saveTunnel) {
                when (val r = api.saveTunnelSettings(link.serverUrl, link.deviceToken, auto, path)) {
                    is ApiResult.Ok -> Unit
                    is ApiResult.HttpError -> failure = r.message
                    is ApiResult.NetworkError -> failure = "Sin conexión con el servidor."
                }
            }
            if (failure == null && saveUrl) {
                when (val r = api.savePublicUrl(link.serverUrl, link.deviceToken, url)) {
                    is ApiResult.Ok -> Unit
                    is ApiResult.HttpError -> failure = r.message
                    is ApiResult.NetworkError -> failure = "Sin conexión con el servidor."
                }
            }
            runOnUiThread {
                if (failure == null) {
                    sectionsStore.setSaving(false, "Guardado")
                    Toast.makeText(this, "Guardado", Toast.LENGTH_SHORT).show()
                } else {
                    sectionsStore.setSaving(false, failure)
                    Toast.makeText(this, failure, Toast.LENGTH_LONG).show()
                }
            }
            loadSection(Section.CONFIG)
        }
    }

    /**
     * Un mensaje del sistema (v2.6.2): POST /api/settings con esa
     * clave, como escritorio. Sin recargar la sección ni toast por
     * campo: la pantalla muestra «Guardado» y Hugo sigue donde
     * estaba; si falla, se dice y el campo conserva su texto.
     */
    private fun saveSystemMessage(key: String, value: String, onResult: (Boolean) -> Unit) {
        val link = store.loadLink() ?: run { onResult(false); return }
        thread {
            val patch = BotSections.buildSystemMessagePatchBody(key, value)
            when (val r = api.saveSettings(link.serverUrl, link.deviceToken, patch)) {
                is ApiResult.Ok -> {
                    sectionsStore.applySystemMessageValue(key, value)
                    runOnUiThread { onResult(true) }
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                        onResult(false)
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread { onResult(false) }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    /** Errores globales enteros, conservando err1 guardado antes. */
    private fun saveGlobalErrors(ge: GlobalErrors, onResult: (Boolean) -> Unit) {
        val link = store.loadLink() ?: run { onResult(false); return }
        thread {
            val patch = BotSections.buildGlobalErrorsPatchBody(ge)
            when (val r = api.saveSettings(link.serverUrl, link.deviceToken, patch)) {
                is ApiResult.Ok -> {
                    sectionsStore.applyGlobalErrors(ge)
                    runOnUiThread { onResult(true) }
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                        onResult(false)
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread { onResult(false) }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    private fun restoreLocalBackup(name: String) =
        configAction("Respaldo restaurado") { link -> api.restoreLocalBackup(link.serverUrl, link.deviceToken, name) }

    private fun loadBackups() {
        val link = store.loadLink() ?: return
        thread {
            when (val r = api.listBackups(link.serverUrl, link.deviceToken)) {
                is ApiResult.Ok -> sectionsStore.applyBackups(r.value)
                is ApiResult.HttpError -> runOnUiThread {
                    Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                }
                is ApiResult.NetworkError -> handleSectionNetworkError(r) { }
            }
        }
    }

    /** Descarga binaria a un archivo elegido con SAF (CreateDocument). */
    private fun downloadToUri(uri: Uri, okMessage: String, block: (LinkData) -> ApiResult<ByteArray>) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            when (val r = block(link)) {
                is ApiResult.Ok -> {
                    val written = try {
                        contentResolver.openOutputStream(uri)?.use { it.write(r.value) }
                        true
                    } catch (e: Exception) {
                        false
                    }
                    runOnUiThread {
                        if (written) {
                            sectionsStore.setSaving(false, okMessage)
                            Toast.makeText(this, okMessage, Toast.LENGTH_SHORT).show()
                        } else {
                            sectionsStore.setSaving(false, "No se pudo escribir el archivo elegido.")
                            Toast.makeText(this, "No se pudo escribir el archivo elegido.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    /** Restaurar desde un crm.db elegido con SAF (OpenDocument). */
    private fun restoreBackupFromUri(uri: Uri) {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            val bytes = try {
                contentResolver.openInputStream(uri)?.use { input ->
                    val data = input.readBytes()
                    if (data.size > 50 * 1024 * 1024) null else data
                }
            } catch (e: Exception) {
                null
            }
            if (bytes == null || bytes.isEmpty()) {
                runOnUiThread {
                    sectionsStore.setSaving(false, "Archivo inválido o mayor de 50 MB.")
                    Toast.makeText(this, "Archivo inválido o mayor de 50 MB.", Toast.LENGTH_LONG).show()
                }
                return@thread
            }
            when (val r = api.restoreBackup(link.serverUrl, link.deviceToken, "crm.db", bytes)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Respaldo restaurado")
                        Toast.makeText(this, "Respaldo restaurado", Toast.LENGTH_SHORT).show()
                    }
                    loadSection(Section.CONFIG)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    private fun restartTunnel() {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            when (val r = api.restartTunnel(link.serverUrl, link.deviceToken)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Túnel reiniciándose")
                        Toast.makeText(this, "Túnel reiniciándose: la URL puede cambiar y habría que escanear de nuevo.", Toast.LENGTH_LONG).show()
                    }
                    loadSection(Section.CONFIG)
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    handleSectionNetworkError(r) { }
                }
            }
        }
    }

    private fun unlinkMobile() {
        val link = store.loadLink() ?: return
        sectionsStore.setSaving(true)
        thread {
            when (val r = api.unlinkMobile(link.serverUrl, link.deviceToken)) {
                is ApiResult.Ok -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Teléfono desvinculado")
                        Toast.makeText(this, "Teléfono desvinculado", Toast.LENGTH_SHORT).show()
                    }
                    goToScannerUnlinked()
                }
                is ApiResult.HttpError -> {
                    if (r.status == 401) checkLinkAsync()
                    runOnUiThread {
                        sectionsStore.setSaving(false, r.message)
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                    }
                }
                is ApiResult.NetworkError -> {
                    runOnUiThread {
                        sectionsStore.setSaving(false, "Sin conexión con el servidor.")
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    recordConnectionFailure(r.kind, r.message)
                }
            }
        }
    }

    // Sin openMedia: las imágenes se ven dentro de la burbuja y en el
    // visor interno de ChatScreen (v2.1.0). Nada abre el navegador.

    // -------------------------------------------------------------- socket
    private fun startSocket() {
        val link = store.loadLink() ?: return
        socketClient?.stop()
        val client = EngineIoPollingClient(
            serverUrl = link.serverUrl,
            deviceToken = link.deviceToken,
            listener = object : SocketListener {
                override fun onConnected() {
                    chatStore.setSocketLive(true)
                    val open = chatStore.openPhone
                    if (open != null) socketClient?.emitJoinChat(open)
                }

                override fun onDisconnected() {
                    chatStore.setSocketLive(false)
                }

                override fun onEvent(event: SocketEvent) {
                    chatStore.applyEvent(event)
                }
            }
        )
        socketClient = client
        client.start()
    }

    // ---------------------------------------------------------------- FCM
    /**
     * Envía el token FCM al servidor (si hay vínculo). Si Firebase no está
     * configurado el token falla y la app sigue funcionando sin
     * notificaciones: no se muestra nada al usuario y no se crashea.
     */
    private fun registerFcmTokenIfLinked() {
        thread {
            val link = store.loadLink() ?: return@thread
            val saved = store.loadFcmToken()
            val token = saved ?: try {
                FcmTokenProvider.getToken()
            } catch (e: Exception) {
                return@thread
            }
            store.saveFcmToken(token)
            fcmRegistrar.register(link.serverUrl, link.deviceToken, token)
        }
    }

}
