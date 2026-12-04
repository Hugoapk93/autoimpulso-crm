package com.hugo.whatsappcrm

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.graphics.Color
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
enum class Section(val title: String) {
    CHATS("Chats"),
    FLUJO("Flujo"),
    PREGUNTAS("Preguntas"),
    AGENDA("Agenda"),
    CONTACTOS("Contactos"),
    CONFIG("Configuración")
}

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
    onOpenChat: (ChatUser) -> Unit,
    onRefresh: () -> Unit,
    onOpenMedia: (String) -> Unit
) {
    val botConnected = store.botConnected
    val statusText = when (botConnected) {
        true -> "Bot conectado"
        false -> "Bot sin conexión"
        null -> "Comprobando…"
    }
    val statusColor = when (botConnected) {
        true -> Color(0xFF25D366)
        false -> Color(0xFFFF5252)
        null -> Color(0xFFFFC107)
    }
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
                    Column {
                        Text(text = "WhatsApp CRM", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).background(statusColor, CircleShape))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = statusText, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                        }
                    }
                },
                actions = {
                    Text(
                        text = "Actualizar",
                        color = Color.White,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .clickable { onRefresh() }
                    )
                },
                colors = TopAppBarDefaults.smallTopAppBarColors(containerColor = CrmColors.HeaderGreen)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (store.lastError != null) {
                Text(
                    text = store.lastError!!,
                    color = Color(0xFFB00020),
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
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
            val chats = store.chats
            if (chats.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Sin chats todavía",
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
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onOpenMedia: (String) -> Unit
) {
    val chat = store.chats.find { Models.roomKey(it.phone) == Models.roomKey(phone) }
    val name = chat?.displayName ?: phone
    val messages = store.openMessages
    var draft by remember { mutableStateOf("") }

    BackHandler { onBack() }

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
                    .background(Color(0xFFF0F2F5))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Escribe un mensaje", color = CrmColors.TextSecondary) },
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.textFieldColors(
                        containerColor = Color.White,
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
                                            .background(Color(0xFFFFFFFF), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            is DisplayItem.Msg -> MessageBubble(msg = item.msg, onOpenMedia = onOpenMedia)
                        }
                    }
                }
            }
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
fun MessageBubble(msg: ChatMessage, onOpenMedia: (String) -> Unit) {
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
                if (msg.mediaUrl != null) {
                    Text(
                        text = "📷 Imagen — toca para ver",
                        color = CrmColors.Teal,
                        fontSize = 15.sp,
                        modifier = Modifier.clickable { onOpenMedia(msg.mediaUrl) }
                    )
                    if (msg.text.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
                if (msg.text.isNotEmpty()) {
                    Text(text = msg.text, color = CrmColors.TextPrimary, fontSize = 16.sp)
                }
                if (msg.reaction != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = msg.reaction, fontSize = 13.sp, color = CrmColors.TextSecondary)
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrmBottomBar(current: Section, onSelect: (Section) -> Unit) {
    NavigationBar(containerColor = Color.White) {
        for (section in Section.values()) {
            NavigationBarItem(
                selected = current == section,
                onClick = { onSelect(section) },
                icon = {
                    Text(
                        text = when (section) {
                            Section.CHATS -> "✉"
                            Section.FLUJO -> "↗"
                            Section.PREGUNTAS -> "?"
                            Section.AGENDA -> "▦"
                            Section.CONTACTOS -> "☰"
                            Section.CONFIG -> "⚙"
                        },
                        fontSize = 20.sp
                    )
                },
                label = { Text(text = section.title, fontSize = 11.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CrmColors.BrandGreen,
                    selectedTextColor = CrmColors.BrandGreen,
                    indicatorColor = Color(0xFFE6F4F1)
                )
            )
        }
    }
}
