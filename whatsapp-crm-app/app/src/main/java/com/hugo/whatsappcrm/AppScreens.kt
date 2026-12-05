package com.hugo.whatsappcrm

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// --------------------------------------------------------------- navegación
// Section y BOTTOM_SECTIONS viven en Models.kt (Kotlin puro, sin
// Compose) para que las pruebas unitarias puedan comprobar la barra
// sin inflar Compose.
sealed class AppScreen {
    /** Puerta de permisos del primer arranque (v2.2.0, pedido 4). */
    object PermissionsGate : AppScreen()
    data class Scanner(val message: String?) : AppScreen()
    data class Main(val section: Section) : AppScreen()
    data class Chat(val phone: String) : AppScreen()
}

val PLACEHOLDER_TEXT = mapOf(
    // v2.2.0: Flujo, Preguntas, Agenda y Configuración ya son nativas
    // de verdad; solo Contactos sigue como marcador (no está en la
    // barra inferior y llega en un lote posterior, no como pantalla rota).
    Section.CONTACTOS to "Los contactos guardados del bot llegarán nativos en el siguiente lote."
)

// ------------------------------------------------------------ componentes
@Composable
fun InitialsAvatar(phone: String, name: String, sizeDp: Int = 48) {
    val color = Color(Models.AVATAR_COLORS[Models.avatarColorIndex(phone)])
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .background(color, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = Models.initials(name.ifBlank { phone }),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// -------------------------------------------------------------- escáner QR
@Composable
fun ScannerScreen(
    controller: QrScannerController,
    message: String?,
    linking: Boolean,
    onQrRead: (String) -> Unit
) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    // El controlador lo crea MainActivity (necesita reanudarlo tras un QR
    // malo); aquí solo se monta su SurfaceView y se arranca/para.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) error = "Sin permiso de cámara no se puede leer el QR."
    }

    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }
    LaunchedEffect(hasCameraPermission) {
        if (hasCameraPermission) {
            if (!controller.hasBackCamera()) {
                error = "Este teléfono no tiene cámara trasera."
            } else {
                controller.start()
            }
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { controller.attach(it) }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        // Marco del escáner.
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(260.dp)
                    .border(3.dp, Color.White, RoundedCornerShape(16.dp))
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Apunta la cámara al QR de Configuración > Móvil del panel",
                color = Color.White,
                fontSize = 17.sp,
                textAlign = TextAlign.Center
            )
            if (message != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = message, color = Color(0xFFFFCDD2), fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            if (error != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = error!!, color = Color(0xFFFFCDD2), fontSize = 15.sp, textAlign = TextAlign.Center)
            }
        }
        if (linking) {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = "Vinculando…", color = Color.White, fontSize = 16.sp)
            }
        }
    }
}

// ------------------------------------------------------- puerta de permisos
/**
 * Puerta de permisos del primer arranque (v2.2.0, pedido 4): explica
 * en español qué se pide y por qué, y lo pide ANTES de llegar al
 * escáner o a la lista. Si el usuario niega, la app sigue (onDone se
 * llama igual) y se le vuelve a pedir el permiso cuando toque usarlo
 * (cámara en el escáner, notificaciones al vincular).
 */
@Composable
fun PermissionsGateScreen(onDone: (Set<String>) -> Unit) {
    val required = remember { AppPermissions.requiredPermissions() }
    var asked by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.filterValues { it }.keys
        if (granted.size < required.size) denied = true
        onDone(granted)
    }
    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            launcher.launch(required.toTypedArray())
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CrmColors.Surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = AppPermissions.EXPLANATION_TITLE,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = CrmColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = AppPermissions.EXPLANATION_BODY,
            fontSize = 16.sp,
            color = CrmColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "📷 ${AppPermissions.CAMERA_LINE}", fontSize = 15.sp, color = CrmColors.TextPrimary)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = "🔔 ${AppPermissions.NOTIFICATIONS_LINE}", fontSize = 15.sp, color = CrmColors.TextPrimary)
        if (denied) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Algún permiso quedó negado: la app sigue funcionando, pero sin cámara no podrás escanear el QR y sin notificaciones no te avisará de clientes nuevos.",
                fontSize = 14.sp,
                color = CrmColors.ErrorRed,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = { launcher.launch(required.toTypedArray()) },
            colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
        ) {
            Text(text = "Permitir", color = Color.White, fontSize = 16.sp)
        }
        Spacer(modifier = Modifier.height(12.dp))
        TextButton(onClick = { onDone(emptySet()) }) {
            Text(text = "Continuar sin permisos", color = CrmColors.BrandGreen, fontSize = 15.sp)
        }
    }
}

// ------------------------------------------------------------ lista de chats
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    store: ChatStore,
    onOpenChat: (ChatUser) -> Unit
) {
    // v2.1.0: la cabecera es solo el título. Sin indicador de bot
    // conectado (punto verde + "Bot conectado") y sin botón
    // "Actualizar": la lista ya se actualiza sola por socket y al
    // volver a primer plano, así que el botón no hacía falta.
    val botConnected = store.botConnected
    var query by remember { mutableStateOf("") }
    val chats = Models.filterChats(store.chats, query)
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val waQr = store.waQr
    LaunchedEffect(waQr) {
        qrBitmap = withContext(Dispatchers.Default) {
            waQr?.let { WaQr.bitmap(it, 512) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(text = "WhatsApp CRM", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                },
                colors = TopAppBarDefaults.smallTopAppBarColors(containerColor = CrmColors.HeaderGreen)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Buscador nativo (v2.1.0): filtra por nombre, teléfono o
            // último mensaje, en vivo al escribir, como en WhatsApp real.
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar chats", color = CrmColors.TextSecondary) },
                leadingIcon = { Text("⌕", color = CrmColors.TextSecondary, fontSize = 20.sp) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        Text(
                            text = "✕",
                            color = CrmColors.TextSecondary,
                            fontSize = 16.sp,
                            modifier = Modifier.clickable { query = "" }
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.textFieldColors(
                    containerColor = CrmColors.SearchBackground,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            // v2.2.0: la lista YA NO pinta el error de conexión en rojo
            // (captura de Hugo: "Sin conexión con el servidor: Unable to
            // resolve host..."). Si el host guardado murió, la app va
            // directo al escáner QR; si es un fallo pasajero, la lista
            // se queda como estaba y el texto del error queda solo en
            // el registro interno (Configuración > Registro de conexión).
            // QR de WhatsApp (Baileys) cuando el bot está desconectado:
            // sin WebView es la única forma de verlo desde el teléfono.
            if (botConnected == false && qrBitmap != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "El bot está desconectado",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = CrmColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Escanea este QR con WhatsApp para conectar el bot.",
                            fontSize = 14.sp,
                            color = CrmColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Image(
                            bitmap = qrBitmap!!.asImageBitmap(),
                            contentDescription = "QR de WhatsApp para conectar el bot",
                            modifier = Modifier.size(220.dp)
                        )
                    }
                }
            }
            if (chats.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (query.isBlank()) "Sin chats todavía" else "Sin resultados para \"$query\"",
                        color = CrmColors.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(chats, key = { it.phone }) { chat ->
                        ChatRow(chat = chat, unread = store.displayUnread(chat), onClick = { onOpenChat(chat) })
                        Divider(color = CrmColors.Divider)
                    }
                }
            }
        }
    }
}

@Composable
fun ChatRow(chat: ChatUser, unread: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InitialsAvatar(phone = chat.phone, name = chat.displayName)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.displayName,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = CrmColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Models.formatSmartDate(chat.lastActive),
                    fontSize = 13.sp,
                    color = if (unread > 0) CrmColors.BrandGreen else CrmColors.TextSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val prefix = if (!chat.botEnabled) "Pausado · " else ""
                Text(
                    text = prefix + chat.lastMessage,
                    fontSize = 15.sp,
                    color = CrmColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (unread > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(CrmColors.UnreadBadge, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unread > 99) "99+" else unread.toString(),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------- chat
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    store: ChatStore,
    phone: String,
    serverUrl: String,
    deviceToken: String,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    // Pausa del bot (v2.2.0, pedido 1): la cabecera muestra el estado
    // y el botón lo cambia con POST /api/contacts/update (el mismo del
    // panel). Mientras cambia, el botón se desactiva.
    botToggling: Boolean = false,
    onToggleBot: ((Boolean) -> Unit)? = null
) {
    val chat = store.chats.find { Models.roomKey(it.phone) == Models.roomKey(phone) }
    val name = chat?.displayName ?: phone
    val botEnabled = chat?.botEnabled ?: true
    val messages = store.openMessages
    var draft by remember { mutableStateOf("") }
    // Visor interno de imágenes (v2.1.0): la foto se abre dentro de
    // la app, nunca en el navegador externo.
    var viewerMsg by remember { mutableStateOf<ChatMessage?>(null) }

    BackHandler {
        if (viewerMsg != null) viewerMsg = null else onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InitialsAvatar(phone = phone, name = name, sizeDp = 40)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(text = name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (chat != null) {
                                Text(
                                    text = if (botEnabled) "Bot activado" else "Bot pausado",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    Text(
                        text = "‹",
                        color = Color.White,
                        fontSize = 32.sp,
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp).clickable { onBack() }
                    )
                },
                // Switch de pausa en la cabecera (v2.2.1, pedido 1):
                // Hugo pidió quitar el botón de texto de la v2.2.0 —
                // ocupaba mucho junto a "Bot activado" — y dejar SOLO
                // un interruptor estético. Hace exactamente lo mismo
                // que el botón (mismo onToggleBot, mismo endpoint
                // POST /api/contacts/update, solo cambia si el
                // servidor confirma; mientras cambia se desactiva).
                // Sin texto junto al switch: el estado se lee en el
                // subtítulo "Bot activado / Bot pausado" de la cabecera.
                actions = {
                    if (onToggleBot != null) {
                        Switch(
                            checked = botEnabled,
                            onCheckedChange = { if (!botToggling) onToggleBot(it) },
                            enabled = !botToggling,
                            modifier = Modifier.padding(end = 12.dp),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = CrmColors.BrandGreen,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFF8696A0),
                                disabledCheckedTrackColor = CrmColors.BrandGreen.copy(alpha = 0.5f),
                                disabledUncheckedTrackColor = Color(0xFF8696A0).copy(alpha = 0.5f)
                            )
                        )
                    }
                },
                colors = TopAppBarDefaults.smallTopAppBarColors(containerColor = CrmColors.HeaderGreen)
            )
        },
        bottomBar = {
            // Píldora de texto con el botón de enviar AFUERA (como en el panel móvil).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CrmColors.InputBarBackground)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Escribe un mensaje", color = CrmColors.TextSecondary) },
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.textFieldColors(
                        containerColor = CrmColors.InputBackground,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    maxLines = 4,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val text = draft.trim()
                        if (text.isEmpty()) return@Button
                        draft = ""
                        onSend(text)
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen),
                    modifier = Modifier.size(48.dp)
                ) {
                    Text(text = "➤", color = Color.White, fontSize = 20.sp)
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(CrmColors.ChatBackground)
        ) {
            if (messages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "Sin historial reciente", color = CrmColors.TextSecondary, fontSize = 15.sp)
                }
            } else {
                // reverseLayout: la lista nace al final (último mensaje)
                // sin repasar de arriba a abajo, como se arregló en el panel.
                val displayItems = remember(messages) { buildDisplayItems(messages) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    reverseLayout = true,
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(displayItems.reversed(), key = { it.key }) { item ->
                        when (item) {
                            is DisplayItem.Day -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item.label,
                                        fontSize = 13.sp,
                                        color = CrmColors.TextPrimary,
                                        modifier = Modifier
                                            .background(CrmColors.DayChipBackground, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            is DisplayItem.Msg -> MessageBubble(
                                msg = item.msg,
                                serverUrl = serverUrl,
                                deviceToken = deviceToken,
                                onViewImage = { viewerMsg = it }
                            )
                        }
                    }
                }
            }
            // Visor interno de la imagen tocada (v2.1.0).
            val viewing = viewerMsg
            if (viewing != null) {
                MediaViewer(
                    msg = viewing,
                    serverUrl = serverUrl,
                    deviceToken = deviceToken,
                    onClose = { viewerMsg = null }
                )
            }
        }
    }
}

/**
 * Visor de imagen dentro de la app (v2.1.0): pantalla completa
 * negra, zoom con dos dedos (pellizco) y arrastre, botón ✕ para
 * cerrar y botón Atrás. Nunca abre el navegador externo.
 */
@Composable
fun MediaViewer(
    msg: ChatMessage,
    serverUrl: String,
    deviceToken: String,
    onClose: () -> Unit
) {
    val absoluteUrl = remember(msg.safeMediaUrl, serverUrl) {
        MediaLoader.resolveMediaUrl(serverUrl, msg.safeMediaUrl)
    }
    var bitmap by remember(absoluteUrl) { mutableStateOf(MediaLoader.cached(absoluteUrl ?: "")) }
    var failed by remember(absoluteUrl) { mutableStateOf(false) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(absoluteUrl) {
        if (absoluteUrl == null || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { MediaLoader.load(absoluteUrl, deviceToken) }
        if (loaded != null) bitmap = loaded else failed = true
    }
    BackHandler { onClose() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = "Imagen ampliada",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                            offset = if (scale <= 1f) Offset.Zero else offset + pan
                        }
                    },
                contentScale = ContentScale.Fit
            )
        } else if (failed) {
            Text(text = "No se pudo cargar la imagen", color = Color.White, fontSize = 16.sp)
        } else {
            CircularProgressIndicator(color = Color.White)
        }
        Text(
            text = "✕",
            color = Color.White,
            fontSize = 24.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 20.dp)
                .clickable { onClose() }
        )
        if (msg.safeText.isNotEmpty()) {
            Text(
                text = msg.safeText,
                color = Color.White,
                fontSize = 15.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp, start = 24.dp, end = 24.dp),
                textAlign = TextAlign.Center
            )
        }
    }
}

sealed class DisplayItem {
    abstract val key: String
    data class Day(val label: String, val dayKey: String) : DisplayItem() {
        override val key: String get() = "day-$dayKey"
    }
    data class Msg(val msg: ChatMessage) : DisplayItem() {
        override val key: String get() = "msg-${msg.id.ifEmpty { msg.timestamp + msg.text.hashCode() }}"
    }
}

/** Agrupa por día (chip Hoy/Ayer/fecha) en orden cronológico. */
fun buildDisplayItems(messages: List<ChatMessage>): List<DisplayItem> {
    val out = mutableListOf<DisplayItem>()
    var lastDay = ""
    val sorted = messages.sortedBy { it.epochMs }
    for (m in sorted) {
        val day = Models.formatDayChip(m.timestamp)
        val dayKey = m.timestamp.take(10)
        if (day.isNotEmpty() && dayKey != lastDay) {
            out += DisplayItem.Day(day, dayKey)
            lastDay = dayKey
        }
        out += DisplayItem.Msg(m)
    }
    return out
}

@Composable
fun MessageBubble(
    msg: ChatMessage,
    serverUrl: String,
    deviceToken: String,
    onViewImage: (ChatMessage) -> Unit
) {
    val fromMe = msg.fromMe
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .clip(
                    RoundedCornerShape(
                        topStart = 12.dp, topEnd = 12.dp,
                        bottomStart = if (fromMe) 12.dp else 2.dp,
                        bottomEnd = if (fromMe) 2.dp else 12.dp
                    )
                )
                .background(if (fromMe) CrmColors.OutgoingBubble else CrmColors.IncomingBubble)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (msg.deleted) {
                Text(
                    text = "Este mensaje fue eliminado",
                    fontStyle = FontStyle.Italic,
                    color = CrmColors.TextSecondary,
                    fontSize = 15.sp
                )
            } else {
                // Imagen DENTRO de la burbuja (v2.1.0): se baja de
                // <serverUrl>/uploads/... y se muestra aquí. Si el
                // archivo no es imagen (vídeo, audio, documento) se
                // pinta solo su etiqueta, sin abrir el navegador.
                val mediaUrl = msg.safeMediaUrl
                if (mediaUrl != null) {
                    if (MediaLoader.isImageMedia(msg.type, mediaUrl)) {
                        MediaImage(
                            msg = msg,
                            serverUrl = serverUrl,
                            deviceToken = deviceToken,
                            onViewImage = onViewImage
                        )
                        if (msg.safeText.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    } else {
                        Text(
                            text = MediaLoader.nonImageLabel(msg.type, mediaUrl),
                            color = CrmColors.Teal,
                            fontSize = 15.sp
                        )
                        if (msg.safeText.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
                if (msg.safeText.isNotEmpty()) {
                    Text(text = msg.safeText, color = CrmColors.TextPrimary, fontSize = 16.sp)
                }
                // Reacción: solo si hay una de verdad. Un campo nulo
                // NO se pinta (el "null" de la captura era la reacción
                // nula pintada como texto; ver Models.optStr).
                val reaction = msg.safeReaction
                if (reaction != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = reaction, fontSize = 13.sp, color = CrmColors.TextSecondary)
                }
            }
            Row(
                modifier = Modifier.align(Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Models.formatBubbleTime(msg.timestamp),
                    fontSize = 12.sp,
                    color = CrmColors.TextSecondary
                )
                if (fromMe && !msg.deleted) {
                    val ticks = Models.ticksFor(msg.status)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = ticks.icon,
                        fontSize = 13.sp,
                        color = if (ticks.blue) CrmColors.TicksBlue else CrmColors.TicksGrey
                    )
                }
            }
        }
    }
}

/**
 * Imagen de una burbuja: se carga en segundo plano con MediaLoader
 * (HttpURLConnection + BitmapFactory, con caché) y se muestra a todo
 * el ancho de la burbuja. Al tocarla se abre el visor interno.
 * Mientras carga se ve un cuadro gris; si falla, un texto gris
 * (nunca un enlace al navegador).
 */
@Composable
fun MediaImage(
    msg: ChatMessage,
    serverUrl: String,
    deviceToken: String,
    onViewImage: (ChatMessage) -> Unit
) {
    val absoluteUrl = remember(msg.safeMediaUrl, serverUrl) {
        MediaLoader.resolveMediaUrl(serverUrl, msg.safeMediaUrl)
    }
    var bitmap by remember(absoluteUrl) { mutableStateOf(MediaLoader.cached(absoluteUrl ?: "")) }
    var failed by remember(absoluteUrl) { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    LaunchedEffect(absoluteUrl, reloadTick) {
        if (absoluteUrl == null || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { MediaLoader.load(absoluteUrl, deviceToken) }
        if (loaded != null) bitmap = loaded else failed = true
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = "Imagen del mensaje",
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onViewImage(msg) },
            contentScale = ContentScale.FillWidth
        )
    } else if (failed) {
        Text(
            text = "📷 Imagen — no se pudo cargar, toca para reintentar",
            color = CrmColors.TextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.clickable { failed = false; reloadTick++ }
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CrmColors.Divider),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "📷", fontSize = 28.sp)
        }
    }
}

// ------------------------------------------- secciones reales (v2.2.0)
// Flujo, Preguntas, Agenda y Configuración ya NO son marcadores: cargan
// datos reales del bot (GET /api/flow, /api/keywords, /api/agenda,
// /api/settings) y guardan con sus POST/DELETE (ver BotSections.kt para
// el contrato verificado). Mientras cargan se ve "Cargando…"; si falla,
// el mensaje de error y la lista queda como estaba (nunca se vacía con
// un error ni se muestran datos falsos).

/**
 * Tarjeta de sección (v2.2.1, pedidos 2-4): LA tarjeta que usan Flujo,
 * Preguntas y Agenda, para que una se distinga de la otra. Antes cada
 * pantalla ponía su propio `Card` con `containerColor = Surface` y
 * `padding(vertical = 4.dp)`: en oscuro Surface (#111B21) ES el fondo
 * del Scaffold y en claro Surface (blanco) ES el fondo, así que las
 * tarjetas eran invisibles y todo se veía como una lista continua
 * (las 3 capturas de Hugo). Esta tarjeta usa SIEMPRE fondo propio
 * (CrmColors.CardBackground, distinto del fondo en los dos temas),
 * borde de 1 dp, esquinas de 16 dp y 8 dp de separación vertical
 * (16 dp entre tarjetas). Los editores desplegables usan el mismo
 * componente con containerColor = SearchBackground, para que también
 * se vean como tarjeta pero distintos de la fila.
 */
@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = CrmColors.CardBackground,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, CrmColors.CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        content()
    }
}

/**
 * Botón flotante "+" (v2.2.2): el mismo en Flujo, Preguntas y Agenda.
 * FAB clásico estilo WhatsApp: círculo verde (#00A884, BrandGreen),
 * "+" blanco grande, fijo en la esquina inferior derecha del Scaffold
 * de la sección. El Scaffold de cada sección vive dentro del Box del
 * Scaffold principal (que ya reserva el hueco de la barra inferior
 * con su padding), así que el FAB queda POR ENCIMA de la lista y
 * NUNCA tapa la barra inferior. Las listas llevan
 * BotSections.FAB_BOTTOM_PADDING_DP de espacio al final para que el
 * último ítem pueda subirse por encima del FAB y no quede detrás.
 * Chats y Configuración NO lo tienen: ahí no se crea nada.
 */
@Composable
private fun SectionFab(onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        shape = CircleShape,
        containerColor = CrmColors.BrandGreen,
        contentColor = Color.White
    ) {
        Text(text = "+", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionTopBar(title: String, onRefresh: () -> Unit) {
    TopAppBar(
        title = {
            Text(text = title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        },
        actions = {
            Text(
                text = "Actualizar",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 16.dp).clickable { onRefresh() }
            )
        },
        colors = TopAppBarDefaults.smallTopAppBarColors(containerColor = CrmColors.HeaderGreen)
    )
}

@Composable
private fun SectionStateLine(loading: Boolean, error: String?, emptyText: String, isEmpty: Boolean) {
    if (loading) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(color = CrmColors.BrandGreen)
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = "Cargando…", color = CrmColors.TextSecondary, fontSize = 15.sp)
        }
    }
    if (error != null) {
        Text(
            text = error,
            color = CrmColors.ErrorRed,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
    if (!loading && error == null && isEmpty) {
        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(text = emptyText, color = CrmColors.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = CrmColors.TextSecondary) },
        singleLine = singleLine,
        shape = RoundedCornerShape(8.dp),
        colors = TextFieldDefaults.textFieldColors(
            containerColor = CrmColors.SearchBackground,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlowScreen(
    sections: SectionsStore,
    onRefresh: () -> Unit,
    onSaveStep: (FlowStep, String, String, List<FlowOption>) -> Unit,
    onDeleteStep: (FlowStep) -> Unit,
    onCreateStep: (String, String, String) -> Unit
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    // Crear paso (v2.2.2): el formulario en línea de la v2.2.0 estaba
    // al final de la lista y había que bajar hasta abajo para crear
    // un paso. Ahora se abre con el FAB "+" y sale en un diálogo con
    // los mismos campos (ID, tipo, mensaje) y la misma validación.
    var showCreate by remember { mutableStateOf(false) }
    val steps = sections.flowSteps
    val selected = steps.find { it.id == selectedId }

    Scaffold(
        topBar = { SectionTopBar("Flujo", onRefresh) },
        floatingActionButton = { SectionFab { showCreate = true } }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            // Espacio al final (v2.2.2): el último paso puede subirse
            // por encima del FAB y no queda tapado por él.
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp
            )
        ) {
            item {
                SectionStateLine(
                    loading = sections.flowLoading,
                    error = sections.flowError,
                    emptyText = "Sin pasos en el flujo todavía. Toca + para crear el primero.",
                    isEmpty = steps.isEmpty()
                )
            }
            items(steps, key = { it.id }) { step ->
                SectionCard(
                    onClick = { selectedId = if (selectedId == step.id) null else step.id }
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = step.id,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = CrmColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(text = step.type, fontSize = 13.sp, color = CrmColors.BrandGreen)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = step.summary, fontSize = 14.sp, color = CrmColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (step.options.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Opciones: " + step.options.joinToString(" · ") { it.label },
                                fontSize = 13.sp,
                                color = CrmColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (selected?.id == step.id) {
                    FlowStepEditor(
                        step = step,
                        saving = sections.saving,
                        onSave = { msg, next, opts -> onSaveStep(step, msg, next, opts) },
                        onDelete = { onDeleteStep(step) },
                        onClose = { selectedId = null }
                    )
                }
            }
        }
    }
    // Diálogo de crear paso (v2.2.2): lo abre el FAB "+". Es el MISMO
    // formulario que estaba al final de la lista en la v2.2.0 (ID,
    // tipo, mensaje) y guarda con el MISMO onCreateStep
    // (POST /api/flow/step); la tarjeta final de agregar ya no
    // existe: el FAB es la única vía para agregar (Hugo, 2026-12-05).
    if (showCreate) {
        CreateFlowStepDialog(
            saving = sections.saving,
            onCreate = { id, type, msg ->
                onCreateStep(id, type, msg)
                showCreate = false
            },
            onDismiss = { showCreate = false }
        )
    }
}

@Composable
private fun CreateFlowStepDialog(
    saving: Boolean,
    onCreate: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var newId by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("message") }
    var newMsg by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Nuevo paso", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
        text = {
            Column {
                SectionTextField(value = newId, onValueChange = { newId = it }, label = "ID del paso (p. ej. BIENVENIDA)")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = newType, onValueChange = { newType = it }, label = "Tipo: message, menu, filtro, cita o input")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = newMsg, onValueChange = { newMsg = it }, label = "Mensaje del paso", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(newId.trim(), newType.trim().ifEmpty { "message" }, newMsg) },
                enabled = BotSections.isValidNewFlowStep(newId, newType) && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
            ) {
                Text(text = "Crear paso", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancelar", color = CrmColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun FlowStepEditor(
    step: FlowStep,
    saving: Boolean,
    onSave: (String, String, List<FlowOption>) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var message by remember(step) { mutableStateOf(step.message) }
    var nextStep by remember(step) { mutableStateOf(step.nextStep) }
    var options by remember(step) { mutableStateOf(step.options) }
    SectionCard(containerColor = CrmColors.SearchBackground) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Text(text = "Editar ${step.id} (${step.type})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CrmColors.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
            SectionTextField(value = message, onValueChange = { message = it }, label = "Mensaje", singleLine = false)
            Spacer(modifier = Modifier.height(8.dp))
            SectionTextField(value = nextStep, onValueChange = { nextStep = it }, label = "Siguiente paso (ID, vacío si no hay)")
            if (step.type == "menu" || step.type == "filtro" || options.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "Opciones", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = CrmColors.TextPrimary)
                options.forEachIndexed { index, opt ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionTextField(
                                value = opt.label,
                                onValueChange = { v ->
                                    options = options.toMutableList().also { it[index] = it[index].copy(label = v) }
                                },
                                label = "Texto del botón"
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SectionTextField(
                                value = opt.nextStep,
                                onValueChange = { v ->
                                    options = options.toMutableList().also { it[index] = it[index].copy(nextStep = v) }
                                },
                                label = "Destino (ID del paso)"
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "✕",
                            color = CrmColors.ErrorRed,
                            fontSize = 18.sp,
                            modifier = Modifier.clickable {
                                options = options.toMutableList().also { it.removeAt(index) }
                            }
                        )
                    }
                }
                TextButton(onClick = { options = options + FlowOption("", "") }) {
                    Text(text = "+ Opción", color = CrmColors.BrandGreen)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSave(message, nextStep, options) },
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "Guardar", color = Color.White)
                }
                Button(
                    onClick = onDelete,
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.ErrorRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "Borrar paso", color = Color.White)
                }
                TextButton(onClick = onClose) {
                    Text(text = "Cerrar", color = CrmColors.TextSecondary)
                }
            }
            if (step.keywords.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Palabras clave: ${step.keywords.joinToString(", ")}", fontSize = 13.sp, color = CrmColors.TextSecondary)
            }
            if (step.saveVar.isNotBlank()) {
                Text(text = "Guarda en variable: ${step.saveVar}", fontSize = 13.sp, color = CrmColors.TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaqScreen(
    sections: SectionsStore,
    onRefresh: () -> Unit,
    onSaveRule: (String?, String, String) -> Unit,
    onDeleteRule: (KeywordRule) -> Unit
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    // Crear respuesta (v2.2.2): el formulario en línea de la v2.2.0
    // estaba al final de la lista. Ahora se abre con el FAB "+" y
    // sale en un diálogo con los mismos campos (palabras clave,
    // respuesta) y la misma validación; la tarjeta final de agregar
    // ya no existe: el FAB es la única vía para agregar.
    var showCreate by remember { mutableStateOf(false) }
    val rules = sections.keywords
    val selected = rules.find { it.id == selectedId }

    Scaffold(
        topBar = { SectionTopBar("Preguntas", onRefresh) },
        floatingActionButton = { SectionFab { showCreate = true } }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp
            )
        ) {
            item {
                SectionStateLine(
                    loading = sections.keywordsLoading,
                    error = sections.keywordsError,
                    emptyText = "Sin respuestas guardadas todavía. Toca + para crear la primera.",
                    isEmpty = rules.isEmpty()
                )
                Text(
                    text = "Cada respuesta se activa cuando el cliente escribe una de sus palabras clave. La pregunta más parecida a lo que escribió el cliente es la que contesta el bot.",
                    fontSize = 13.sp,
                    color = CrmColors.TextSecondary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            items(rules, key = { it.id }) { rule ->
                SectionCard(
                    onClick = { selectedId = if (selectedId == rule.id) null else rule.id }
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(text = rule.keywords, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = rule.answer, fontSize = 14.sp, color = CrmColors.TextSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (selected?.id == rule.id) {
                    FaqRuleEditor(
                        rule = rule,
                        saving = sections.saving,
                        onSave = { kw, ans -> onSaveRule(rule.id, kw, ans) },
                        onDelete = { onDeleteRule(rule) },
                        onClose = { selectedId = null }
                    )
                }
            }
        }
    }
    // Diálogo de crear respuesta (v2.2.2): lo abre el FAB "+". Es el
    // MISMO formulario que estaba al final de la lista en la v2.2.0
    // (palabras clave, respuesta) y guarda con el MISMO onSaveRule
    // con id null (POST /api/keywords, el servidor crea la regla).
    if (showCreate) {
        CreateKeywordDialog(
            saving = sections.saving,
            onCreate = { kw, ans ->
                onSaveRule(null, kw, ans)
                showCreate = false
            },
            onDismiss = { showCreate = false }
        )
    }
}

@Composable
private fun CreateKeywordDialog(
    saving: Boolean,
    onCreate: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var newKeywords by remember { mutableStateOf("") }
    var newAnswer by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Nueva respuesta", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
        text = {
            Column {
                SectionTextField(value = newKeywords, onValueChange = { newKeywords = it }, label = "Palabras clave (separadas por coma)")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = newAnswer, onValueChange = { newAnswer = it }, label = "Respuesta del bot", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(newKeywords.trim(), newAnswer) },
                enabled = BotSections.isValidNewKeyword(newKeywords, newAnswer) && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
            ) {
                Text(text = "Crear respuesta", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancelar", color = CrmColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun FaqRuleEditor(
    rule: KeywordRule,
    saving: Boolean,
    onSave: (String, String) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var keywords by remember(rule) { mutableStateOf(rule.keywords) }
    var answer by remember(rule) { mutableStateOf(rule.answer) }
    SectionCard(containerColor = CrmColors.SearchBackground) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            SectionTextField(value = keywords, onValueChange = { keywords = it }, label = "Palabras clave (separadas por coma)")
            Spacer(modifier = Modifier.height(8.dp))
            SectionTextField(value = answer, onValueChange = { answer = it }, label = "Respuesta del bot", singleLine = false)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSave(keywords, answer) },
                    enabled = keywords.isNotBlank() && answer.isNotBlank() && !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "Guardar", color = Color.White)
                }
                Button(
                    onClick = onDelete,
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.ErrorRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "Borrar", color = Color.White)
                }
                TextButton(onClick = onClose) {
                    Text(text = "Cerrar", color = CrmColors.TextSecondary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(
    sections: SectionsStore,
    onRefresh: () -> Unit,
    onBook: (String, String, String, String, String) -> Unit,
    onDelete: (Appointment) -> Unit,
    onReschedule: (Appointment, String, String) -> Unit
) {
    val todayIso = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale("es", "MX")).format(java.util.Date())
    }
    val upcoming = remember(sections.appointments, todayIso) {
        BotSections.upcomingAppointments(sections.appointments, todayIso)
    }
    var rescheduling by remember { mutableStateOf<Appointment?>(null) }
    var newDate by remember { mutableStateOf("") }
    var newTime by remember { mutableStateOf("") }
    // Agendar cita (v2.2.2): el formulario en línea de la v2.2.0
    // estaba al final de la lista. Ahora se abre con el FAB "+" y
    // sale en un diálogo con los mismos campos (fecha, hora,
    // teléfono, nombre, nota) y la misma validación; la tarjeta
    // final de agregar ya no existe: el FAB es la única vía.
    var showCreate by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { SectionTopBar("Agenda", onRefresh) },
        floatingActionButton = { SectionFab { showCreate = true } }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp
            )
        ) {
            item {
                SectionStateLine(
                    loading = sections.agendaLoading,
                    error = sections.agendaError,
                    emptyText = "Sin citas próximas. Toca + para agendar la primera.",
                    isEmpty = upcoming.isEmpty()
                )
            }
            items(upcoming, key = { it.date + "|" + it.time }) { appt ->
                SectionCard() {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${appt.date} · ${appt.time}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = CrmColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (appt.reminded) {
                                Text(text = "✓ Recordatorio enviado", fontSize = 12.sp, color = CrmColors.BrandGreen)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = appt.displayName, fontSize = 15.sp, color = CrmColors.TextPrimary)
                        if (appt.phone.isNotBlank()) {
                            Text(text = appt.phone, fontSize = 13.sp, color = CrmColors.TextSecondary)
                        }
                        if (appt.note.isNotBlank()) {
                            Text(text = appt.note, fontSize = 13.sp, color = CrmColors.TextSecondary)
                        }
                        if (rescheduling == appt) {
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(value = newDate, onValueChange = { newDate = it }, label = "Nueva fecha (AAAA-MM-DD)")
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(value = newTime, onValueChange = { newTime = it }, label = "Nueva hora (HH:MM, 24 h)")
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (BotSections.isValidDate(newDate) && BotSections.isValidTime(newTime)) {
                                            onReschedule(appt, newDate.trim(), newTime.trim())
                                            rescheduling = null
                                        }
                                    },
                                    enabled = BotSections.isValidDate(newDate) && BotSections.isValidTime(newTime) && !sections.saving,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                                ) {
                                    Text(text = "Mover cita", color = Color.White)
                                }
                                TextButton(onClick = { rescheduling = null }) {
                                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        rescheduling = appt
                                        newDate = appt.date
                                        newTime = appt.time
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                                ) {
                                    Text(text = "Cambiar fecha/hora", color = Color.White)
                                }
                                Button(
                                    onClick = { onDelete(appt) },
                                    enabled = !sections.saving,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.ErrorRed)
                                ) {
                                    Text(text = "Cancelar cita", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    // Diálogo de agendar cita (v2.2.2): lo abre el FAB "+". Es el MISMO
    // formulario que estaba al final de la lista en la v2.2.0 y guarda
    // con el MISMO onBook (POST /api/agenda/book); MainActivity
    // recarga la agenda y la cita nueva aparece en la lista.
    if (showCreate) {
        CreateAppointmentDialog(
            saving = sections.saving,
            onBook = { date, time, phone, name, note ->
                onBook(date, time, phone, name, note)
                showCreate = false
            },
            onDismiss = { showCreate = false }
        )
    }
}

@Composable
private fun CreateAppointmentDialog(
    saving: Boolean,
    onBook: (String, String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var bookDate by remember { mutableStateOf("") }
    var bookTime by remember { mutableStateOf("") }
    var bookPhone by remember { mutableStateOf("") }
    var bookName by remember { mutableStateOf("") }
    var bookNote by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Nueva cita", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "El bot solo agenda en días abiertos y en intervalos de 30 minutos (o el intervalo del paso de cita). Si el día está cerrado o el hueco está ocupado, el servidor lo rechaza y lo dice.",
                    fontSize = 13.sp,
                    color = CrmColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = bookDate, onValueChange = { bookDate = it }, label = "Fecha (AAAA-MM-DD)")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = bookTime, onValueChange = { bookTime = it }, label = "Hora (HH:MM, 24 h)")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = bookPhone, onValueChange = { bookPhone = it }, label = "Teléfono del cliente")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = bookName, onValueChange = { bookName = it }, label = "Nombre del cliente")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = bookNote, onValueChange = { bookNote = it }, label = "Nota (opcional)")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onBook(bookDate.trim(), bookTime.trim(), bookPhone.trim(), bookName.trim(), bookNote.trim())
                },
                enabled = BotSections.isValidNewAppointment(bookDate, bookTime, bookPhone, bookName) && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
            ) {
                Text(text = "Agendar", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancelar", color = CrmColors.TextSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigScreen(
    sections: SectionsStore,
    botConnected: Boolean?,
    lastConnError: String?,
    onRefresh: () -> Unit,
    onSaveSettings: (String, String, String, String, Boolean) -> Unit,
    onRestartTunnel: () -> Unit,
    onUnlink: () -> Unit
) {
    val settings = sections.settings
    val mobile = sections.mobileStatus
    var timezone by remember(settings) { mutableStateOf(settings?.timezone ?: "America/Matamoros") }
    var businessName by remember(settings) { mutableStateOf(settings?.businessName ?: "") }
    var advisorName by remember(settings) { mutableStateOf(settings?.advisorName ?: "") }
    var address by remember(settings) { mutableStateOf(settings?.address ?: "") }
    var scheduleActive by remember(settings) { mutableStateOf(settings?.scheduleActive ?: false) }
    var confirmUnlink by remember { mutableStateOf(false) }

    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text("Desvincular este teléfono") },
            text = {
                Text("El bot dejará de hablar con esta app y tendrás que escanear un QR nuevo en Configuración > Móvil para volver a vincularla. ¿Seguro?")
            },
            confirmButton = {
                TextButton(onClick = { confirmUnlink = false; onUnlink() }) {
                    Text("Desvincular", color = CrmColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnlink = false }) {
                    Text("Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }

    Scaffold(topBar = { SectionTopBar("Configuración", onRefresh) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            item {
                SectionStateLine(
                    loading = sections.settingsLoading,
                    error = sections.settingsError,
                    emptyText = "",
                    isEmpty = settings == null
                )
            }
            item {
                Text(text = "Bot y conexión", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when (botConnected) {
                        true -> "Bot conectado a WhatsApp."
                        false -> "Bot desconectado de WhatsApp: escanea su QR en la lista para conectarlo."
                        null -> "Estado del bot sin comprobar todavía."
                    },
                    fontSize = 14.sp,
                    color = CrmColors.TextSecondary
                )
                if (mobile != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "Vinculado: " + if (mobile.linked) "sí" else "no", fontSize = 14.sp, color = CrmColors.TextSecondary)
                    if (mobile.publicUrl.isNotBlank()) {
                        Text(text = "URL pública: ${mobile.publicUrl}", fontSize = 14.sp, color = CrmColors.TextSecondary)
                    }
                    if (mobile.tunnelState.isNotBlank()) {
                        Text(text = "Túnel: ${mobile.tunnelState}" + if (mobile.tunnelUrl.isNotBlank()) " (${mobile.tunnelUrl})" else "", fontSize = 14.sp, color = CrmColors.TextSecondary)
                    }
                    if (mobile.tunnelError.isNotBlank()) {
                        Text(text = "Error del túnel: ${mobile.tunnelError}", fontSize = 14.sp, color = CrmColors.ErrorRed)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRestartTunnel,
                        enabled = !sections.saving,
                        colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                    ) {
                        Text(text = "Reiniciar túnel", color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Negocio y horario", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = timezone, onValueChange = { timezone = it }, label = "Zona horaria (p. ej. America/Matamoros)")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = businessName, onValueChange = { businessName = it }, label = "Negocio")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = advisorName, onValueChange = { advisorName = it }, label = "Asesor")
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(value = address, onValueChange = { address = it }, label = "Ubicación", singleLine = false)
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Horario de atención activo",
                        fontSize = 15.sp,
                        color = CrmColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = scheduleActive, onCheckedChange = { scheduleActive = it })
                }
                Text(
                    text = "Apagado, el bot no aplica el horario por día. Los horarios por día se editan en el panel web.",
                    fontSize = 13.sp,
                    color = CrmColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { onSaveSettings(timezone.trim(), businessName, advisorName, address, scheduleActive) },
                    enabled = timezone.isNotBlank() && !sections.saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                ) {
                    Text(text = "Guardar ajustes", color = Color.White)
                }
                if (settings != null && settings.schedulerTargetStep.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val schedulerLine = "Recordatorio programado: " +
                        (if (settings.schedulerActive) "activo" else "apagado") +
                        (if (settings.schedulerTime.isNotBlank()) " a las ${settings.schedulerTime}" else "") +
                        " → paso ${settings.schedulerTargetStep}. Se cambia en el panel web."
                    Text(
                        text = schedulerLine,
                        fontSize = 13.sp,
                        color = CrmColors.TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Registro de conexión", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = lastConnError ?: "Sin fallos de conexión registrados en este teléfono.",
                    fontSize = 14.sp,
                    color = if (lastConnError != null) CrmColors.ErrorRed else CrmColors.TextSecondary
                )
                Text(
                    text = "Aquí queda el texto del último fallo (por ejemplo, el host que ya no resolvió). No se muestra en rojo en la lista.",
                    fontSize = 13.sp,
                    color = CrmColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Este teléfono", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { confirmUnlink = true },
                    enabled = !sections.saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.ErrorRed)
                ) {
                    Text(text = "Desvincular este teléfono", color = Color.White)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "La app no cierra la sesión de WhatsApp del bot ni borra datos: eso solo se hace desde el panel web.",
                    fontSize = 13.sp,
                    color = CrmColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

// -------------------------------------------------------------- marcador
@Composable
fun PlaceholderScreen(section: Section) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CrmColors.PlaceholderBg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = section.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Próximamente en nativo",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = CrmColors.BrandGreen
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = PLACEHOLDER_TEXT[section] ?: "",
            fontSize = 15.sp,
            color = CrmColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Sin WebView y sin datos falsos: esta pantalla aún no tiene su versión nativa.",
            fontSize = 14.sp,
            color = CrmColors.TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

// ------------------------------------------------------- barra de navegación
/**
 * Barra inferior (v2.2.0): 5 botones, sin Contactos, con iconos
 * propios dibujados en Canvas (ver BottomBarIcons.kt): globo de
 * diálogo (Chats), tres nodos (Flujo), globo con ? (Preguntas),
 * calendario (Agenda) y engranaje (Configuración). En v2.1.0 eran
 * glifos genéricos de texto ("✉", "↗", "?", "▦", "⚙") y Hugo reportó
 * que se veían genéricos y con la etiqueta "Configuraci..." cortada.
 * Cada etiqueta va en UNA sola línea (maxLines = 1, sin ajuste) a
 * 11 sp: la más larga, "Configuración" (13 letras, ~69 dp), cabe en
 * los 72 dp que le tocan a 360 dp de ancho; el estado activo se marca
 * con la píldora de fondo + icono verde + etiqueta en negrita.
 */
@Composable
fun CrmBottomBar(current: Section, onSelect: (Section) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CrmColors.Surface)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        for (section in BOTTOM_SECTIONS) {
            val selected = current == section
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(section) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            if (selected) CrmColors.SelectedIndicator else Color.Transparent,
                            RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SectionIcon(section = section, selected = selected)
                }
                Text(
                    text = section.title,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) CrmColors.BrandGreen else CrmColors.TextSecondary
                )
            }
        }
    }
}
