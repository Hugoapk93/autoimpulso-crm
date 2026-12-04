package com.hugo.whatsappcrm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.concurrent.thread

/**
 * Actividad única de la app NATIVA v2.0.0.
 *
 *  - Sin vínculo guardado: escáner QR a pantalla completa (Camera1+ZXing).
 *  - Con vínculo: lista de chats nativa (Compose) y chat nativo con
 *    burbujas, palomitas y envío por POST /send-message.
 *  - Flujo / Preguntas / Agenda / Contactos / Configuración: pantalla
 *    marcador "Próximamente en nativo" (sin WebView escondido).
 *  - Sin WebView en ninguna pantalla: no hay WebView, ni puente JS,
 *    ni layout con WebView. La v1.1.0 era WebView del panel.
 *
 * Vivo por socket.io polling (EngineIoPollingClient, HttpURLConnection
 * puro) + refresco REST al volver a primer plano como red de seguridad.
 * Fallo de red NO desvincula: solo avisa (LinkStatus.UNKNOWN).
 * Si /mobile/me dice no vinculado, se borra el token y se vuelve al
 * escáner (como en v1.0.2).
 */
class MainActivity : ComponentActivity() {

    private lateinit var store: SecureStore
    private val chatStore = ChatStore()
    private val api = CrmApi()
    private val repo = LinkingRepository()
    private val linkChecker = LinkChecker()
    private val fcmRegistrar = FcmTokenRegistrar()
    private var socketClient: EngineIoPollingClient? = null

    private val scannerController = QrScannerController { text -> onQrRead(text) }

    private var screen by mutableStateOf<AppScreen>(AppScreen.Scanner(null))
    private var uiTick by mutableStateOf(0)
    private var linking by mutableStateOf(false)

    /** Deep link del chat que pidió una notificación FCM (teléfono). */
    private var fcmPhone: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SecureStore(this)
        chatStore.onChange = { runOnUiThread { uiTick++ } }
        fcmPhone = intent?.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_PHONE)
            ?.takeIf { it.isNotBlank() }

        if (store.isLinked) {
            screen = AppScreen.Main(Section.CHATS)
            startSocket()
            refreshAll()
            requestNotificationPermissionIfNeeded()
            registerFcmTokenIfLinked()
        } else {
            screen = AppScreen.Scanner(null)
        }

        setContent {
            MaterialTheme(colorScheme = CrmColorScheme) {
                key(uiTick) {
                    CrmApp()
                }
            }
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
        if (store.isLinked) {
            // Refresco REST al volver a primer plano (red de seguridad del
            // socket) + comprobación del vínculo.
            refreshAll()
            val open = chatStore.openPhone
            if (open != null) socketClient?.emitJoinChat(open)
        } else if (screen is AppScreen.Scanner) {
            scannerController.start()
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
                onQrRead = { text -> onQrRead(text) }
            )
            is AppScreen.Main -> Scaffold(
                bottomBar = {
                    CrmBottomBar(current = s.section) { section ->
                        screen = AppScreen.Main(section)
                    }
                }
            ) { padding ->
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.padding(padding)
                ) {
                    if (s.section == Section.CHATS) {
                        ChatListScreen(
                            store = chatStore,
                            onOpenChat = { chat -> openChat(chat.phone) },
                            onRefresh = { refreshAll() },
                            onOpenMedia = { url -> openMedia(url) }
                        )
                    } else {
                        PlaceholderScreen(section = s.section)
                    }
                }
            }
            is AppScreen.Chat -> ChatScreen(
                store = chatStore,
                phone = s.phone,
                onBack = { closeChat() },
                onSend = { text -> sendMessage(s.phone, text) },
                onOpenMedia = { url -> openMedia(url) }
            )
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
                                requestNotificationPermissionIfNeeded()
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

    /** Comprueba GET /mobile/me; si dice no vinculado, vuelve al escáner. */
    private fun checkLinkAsync() {
        val link = store.loadLink() ?: return
        thread {
            when (linkChecker.check(link.serverUrl, link.deviceToken)) {
                LinkStatus.NOT_LINKED -> runOnUiThread {
                    socketClient?.stop()
                    socketClient = null
                    store.clear()
                    chatStore.closeChat()
                    screen = AppScreen.Scanner(getString(R.string.relink_needed))
                }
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
                LinkStatus.NOT_LINKED -> runOnUiThread {
                    socketClient?.stop()
                    socketClient = null
                    store.clear()
                    chatStore.closeChat()
                    screen = AppScreen.Scanner(getString(R.string.relink_needed))
                }
                LinkStatus.UNKNOWN -> {
                    chatStore.setError(getString(R.string.no_connection))
                }
                LinkStatus.LINKED -> {
                    chatStore.setError(null)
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
                        is ApiResult.NetworkError -> chatStore.setError(users.message)
                    }
                    when (val st = api.getStatus(link.serverUrl, link.deviceToken)) {
                        is ApiResult.Ok -> {
                            chatStore.setBotConnected(st.value.isConnected)
                            chatStore.setWaQr(st.value.qr)
                        }
                        is ApiResult.HttpError -> Unit
                        is ApiResult.NetworkError -> Unit
                    }
                }
            }
        }
    }

    private fun openChat(phone: String) {
        chatStore.openChat(phone)
        screen = AppScreen.Chat(phone)
        socketClient?.emitJoinChat(phone)
        val link = store.loadLink() ?: return
        thread {
            when (val msgs = api.getMessages(link.serverUrl, link.deviceToken, phone)) {
                is ApiResult.Ok -> chatStore.applyMessages(phone, msgs.value)
                is ApiResult.HttpError -> {
                    if (msgs.status == 401) checkLinkAsync()
                    else chatStore.setError(msgs.message)
                }
                is ApiResult.NetworkError -> chatStore.setError(msgs.message)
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
                is ApiResult.NetworkError -> chatStore.setError(r.message)
            }
        }
    }

    private fun openMedia(url: String) {
        val link = store.loadLink()
        val absolute = when {
            url.startsWith("http://") || url.startsWith("https://") -> url
            link != null -> link.serverUrl.trimEnd('/') + "/" + url.trimStart('/')
            else -> url
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(absolute)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
        }
    }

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

    /** Android 13+: permiso para mostrar notificaciones. */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQ_NOTIFICATIONS
            )
        }
    }

    companion object {
        private const val REQ_NOTIFICATIONS = 1003
    }
}
