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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
    data class Scanner(val message: String?) : AppScreen()
    data class Main(val section: Section) : AppScreen()
    data class Chat(val phone: String) : AppScreen()
}

val PLACEHOLDER_TEXT = mapOf(
    Section.FLUJO to "El flujo de conversación del bot (pasos, respuestas y captura de datos) llegará nativo en el siguiente lote.",
    Section.PREGUNTAS to "Las preguntas frecuentes y sus respuestas llegarán nativas en el siguiente lote.",
    Section.AGENDA to "Las citas y la agenda del bot llegarán nativas en el siguiente lote.",
    Section.CONTACTOS to "Los contactos guardados del bot llegarán nativos en el siguiente lote.",
    Section.CONFIG to "Los ajustes del bot (incluido Configuración > Móvil) llegarán nativos en el siguiente lote."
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
            if (store.lastError != null) {
                Text(
                    text = store.lastError!!,
                    color = CrmColors.ErrorRed,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                )
            }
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
    onSend: (String) -> Unit
) {
    val chat = store.chats.find { Models.roomKey(it.phone) == Models.roomKey(phone) }
    val name = chat?.displayName ?: phone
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
                                    text = if (chat.botEnabled) "Bot activado" else "Bot pausado",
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
 * Barra inferior (v2.1.0): 5 botones, sin Contactos. Barra propia
 * (Row con pesos iguales) en vez de NavigationBar: con 6 botones las
 * etiquetas se partían en dos líneas ("Pregunt as", "Contact os",
 * "Configu ración", captura de Hugo 2026-12-04). Aquí cada etiqueta
 * va en UNA sola línea (maxLines = 1, sin ajuste) a 11 sp: la más
 * larga, "Configuración" (13 letras, ~69 dp a 11 sp), cabe en los
 * 72 dp que le tocan a 360 dp de ancho; si el teléfono es más
 * angosto se recorta con "…" pero nunca se parte.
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
                    Text(
                        text = when (section) {
                            Section.CHATS -> "✉"
                            Section.FLUJO -> "↗"
                            Section.PREGUNTAS -> "?"
                            Section.AGENDA -> "▦"
                            Section.CONTACTOS -> "☰"
                            Section.CONFIG -> "⚙"
                        },
                        fontSize = 20.sp,
                        color = if (selected) CrmColors.BrandGreen else CrmColors.TextSecondary
                    )
                }
                Text(
                    text = section.title,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    color = if (selected) CrmColors.BrandGreen else CrmColors.TextSecondary
                )
            }
        }
    }
}
