package com.hugo.whatsappcrm

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.app.Activity
import android.media.MediaPlayer
import android.view.View
import android.view.SurfaceView
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// --------------------------------------------------------------- navegación
// Section y BOTTOM_SECTIONS viven en Models.kt (Kotlin puro, sin
// Compose) para que las pruebas unitarias puedan comprobar la barra
// sin inflar Compose.
sealed class AppScreen {
    // v2.4.5: ya NO hay pantalla previa de permisos (la puerta
    // de permisos previa se eliminó). Los permisos
    // se piden con los diálogos del sistema en secuencia al
    // arrancar: cámara -> escáner QR -> notificaciones -> micrófono
    // (ver StartupPermissionSequenceHost).
    data class Scanner(val message: String?) : AppScreen()
    data class Main(val section: Section) : AppScreen()
    data class Chat(val phone: String) : AppScreen()
    // v2.5.0: Contactos (desde Configuracion) y Nuevo chat (desde
    // la lista), nativos, sin tocar la pildora de 5 secciones.
    object Contacts : AppScreen()
    object NewChat : AppScreen()
}


// ------------------------------------------------------------ componentes
@Composable
fun ContactAvatar(phone: String, sizeDp: Int = 48) {
    // v2.5.6: como WhatsApp real (captura de Hugo): circulo pastel
    // con la silueta de persona (monito) en tono oscuro del mismo
    // color, sin iniciales. Color estable por telefono.
    val idx = Models.avatarColorIndex(phone)
    val bg = Color(Models.AVATAR_PASTEL_COLORS[idx])
    val person = Color(Models.AVATAR_PERSON_COLORS[idx])
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(sizeDp.dp)) {
            val w = size.width; val h = size.height
            // Cabeza
            drawCircle(person, radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.40f))
            // Hombros: arco inferior recortado por el circulo
            drawCircle(person, radius = w * 0.30f, center = Offset(w * 0.50f, h * 0.98f))
        }
    }
}

// -------------------------------------------------------------- escáner QR
/**
 * Escáner QR (v2.4.5, botón eliminado en v2.4.11): la cámara se
 * abre EN AUTOMÁTICO en cuanto el permiso de cámara está
 * concedido, sin botón intermedio. Hugo pidió eliminar el botón de
 * activar la cámara que salía la primera vez y desaparecía al
 * dar el permiso: no se ocupa. El permiso lo pide
 * la secuencia de arranque (diálogo del sistema, paso 1); aquí
 * solo se lee el estado REAL y se VUELVE A REVISAR cada vez que
 * cambia [permissionRefreshTick] (MainActivity lo sube en
 * onResume): si el usuario activó la cámara en Ajustes, al volver
 * se reconoce y la cámara arranca sola, sin estado viejo de
 * "bloqueado/sin pedir". Si el permiso quedó negado, se muestra
 * un texto claro de qué falta y dónde activarlo, sin botón.
 * onCameraOpened avisa a MainActivity para que onResume solo la
 * reanude si ya se abrió en esta sesión.
 */
@Composable
fun ScannerScreen(
    controller: QrScannerController,
    message: String?,
    linking: Boolean,
    onQrRead: (String) -> Unit,
    onCameraOpened: () -> Unit = {},
    permissionRefreshTick: Int = 0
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
    // v2.4.11: sin botón de activar cámara (Hugo lo eliminó): en
    // cuanto el permiso está concedido, la cámara se abre sola.
    var cameraOpened by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }
    // Re-chequeo al volver de Ajustes (v2.4.5) y apertura en
    // automático (v2.4.11, sin botón): cada vez que MainActivity
    // sube permissionRefreshTick en onResume se vuelve a leer el
    // permiso REAL; si está concedido, la cámara se abre sola.
    LaunchedEffect(permissionRefreshTick) {
        val grantedNow = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        hasCameraPermission = grantedNow
        if (grantedNow) {
            error = null
            if (!cameraOpened) {
                cameraOpened = true
                onCameraOpened()
            }
        }
    }
    // Arranca el controlador solo cuando la cámara ya se abrió en
    // automático tras el permiso: sin cameraOpened no hay start().
    LaunchedEffect(cameraOpened, hasCameraPermission) {
        if (cameraOpened && hasCameraPermission) {
            if (!controller.hasBackCamera()) {
                error = "Este teléfono no tiene cámara trasera."
            } else {
                controller.start()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (cameraOpened && hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { controller.attach(it) }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        // Marco del escáner (solo el marco: v2.4.11, sin botón ni
        // toque para abrir la cámara, se abre sola tras el permiso).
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
            // v2.6.1 (Hugo): sin indicacion previa de permisos.
            // Antes de conceder la camara no se pinta texto
            // alguno: sale directo el dialogo del sistema y de
            // ahi la camara del QR. La instruccion de apuntar
            // solo sale ya con la camara abierta.
            if (cameraOpened && hasCameraPermission) {
                Text(
                    text = "Apunta la cámara al QR de Configuración > Móvil del panel",
                    color = Color.White,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center
                )
            }
            if (message != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = message, color = Color(0xFFFFCDD2), fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            if (error != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = error!!, color = Color(0xFFFFCDD2), fontSize = 15.sp, textAlign = TextAlign.Center)
            }
        }
        // v2.6.1: fuera el texto de "falta el permiso" que
        // salia como indicacion antes del dialogo del sistema
        // (Hugo lo elimino). Sin permiso la pantalla queda
        // negra y el dialogo de la secuencia pide la camara;
        // si quedo negado permanente, se activa en Ajustes y
        // al volver la camara arranca sola (re-chequeo).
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

// ------------------------------------------- secuencia de permisos v2.4.5
/**
 * Anfitrión de la secuencia de permisos de arranque (v2.4.5): SIN
 * pantalla previa. No pinta nada propio; solo lanza los diálogos
 * del sistema en orden, uno esperando la respuesta del anterior:
 *
 *  1. CÁMARA (diálogo del sistema; si ya está concedida, se salta).
 *  2. Abrir la cámara del escáner QR ([onOpenScanner], solo sin
 *     vínculo) y DEJAR TOMAR EL QR: nada se pide encima del escáner.
 *  3. Cuando el escaneo se cierra y la interfaz principal ya abre
 *     ([interfaceOpen]), NOTIFICACIONES en automático y después
 *     MICRÓFONO, sin esperar un cliente nuevo.
 *
 * Un permiso ya concedido no se vuelve a pedir. Negar uno no
 * bloquea: se sigue con el siguiente y al terminar se llama
 * [onDone]. Sin resumen, sin texto rojo y sin encimar nada sobre
 * los diálogos del sistema. [permissionRefreshTick] (sube en
 * onResume) re-revisa el estado real al volver de Ajustes.
 */
@Composable
fun StartupPermissionSequenceHost(
    openScannerAfterCamera: Boolean,
    permissionRefreshTick: Int,
    onOpenScanner: () -> Unit,
    onDone: () -> Unit,
    // v2.4.6: true cuando la interfaz principal ya está visible
    // (vinculación hecha y escaneo cerrado, o ya había vínculo).
    // Notificaciones y micrófono se piden justo ahí, no encima del
    // escáner QR.
    interfaceOpen: Boolean = false
) {
    val context = LocalContext.current
    val machine = remember {
        StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(),
            openScannerAfterCamera
        )
    }
    var currentPermission by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }

    fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED

    lateinit var launcher: ManagedActivityResultLauncher<String, Boolean>

    fun applyAction(action: StartupAction) {
        when (action) {
            is StartupAction.Launch -> {
                currentPermission = action.permission
                launcher.launch(action.permission)
            }
            StartupAction.OpenScanner -> {
                onOpenScanner()
                val next = machine.onScannerOpened()
                if (next != null) applyAction(next)
            }
            StartupAction.WaitForInterface -> {
                // Dejar tomar el QR: si la interfaz ya abrió (p. ej.
                // vinculación rapidísima), seguir de inmediato; si
                // no, el LaunchedEffect(interfaceOpen) de abajo
                // reanuda la secuencia cuando abra.
                if (interfaceOpen) {
                    val next = machine.onInterfaceOpened()
                    if (next != null) applyAction(next)
                }
            }
            StartupAction.Done -> {
                if (!finished) {
                    finished = true
                    onDone()
                }
            }
        }
    }

    // Un solo lanzador secuencial: cada respuesta decide el paso
    // siguiente. Nada se pide en paralelo.
    launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val permission = currentPermission ?: return@rememberLauncherForActivityResult
        currentPermission = null
        val next = machine.onPermissionResult(permission, granted)
        if (next != null) applyAction(next)
    }

    // Arranque de la secuencia al montar el anfitrión: el primer
    // diálogo que sale es el de la cámara (o se abre el escáner si
    // ya estaba concedida y no hay vínculo).
    LaunchedEffect(Unit) {
        val first = machine.start { permission -> isGranted(permission) }
        if (first != null) applyAction(first)
    }

    // v2.4.6: el escaneo se cerró y la interfaz principal ya abrió:
    // justo ahí se piden notificaciones y luego micrófono.
    LaunchedEffect(interfaceOpen) {
        if (interfaceOpen) {
            val next = machine.onInterfaceOpened()
            if (next != null) applyAction(next)
        }
    }

    // Al volver de Ajustes se re-revisa el estado real: lo que se
    // activó a mano se reconoce, sin estado viejo.
    LaunchedEffect(permissionRefreshTick) {
        if (permissionRefreshTick > 0) {
            machine.refresh { permission -> isGranted(permission) }
        }
    }
}

// ------------------------------------------------------------ lista de chats
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    store: ChatStore,
    onOpenChat: (ChatUser) -> Unit,
    onNewChat: () -> Unit = {}
) {
    // v2.1.0: la cabecera es solo el título. Sin indicador de bot
    // conectado (punto verde + "Bot conectado") y sin botón
    // "Actualizar": la lista ya se actualiza sola por socket y al
    // volver a primer plano, así que el botón no hacía falta.
    val botConnected = store.botConnected
    var query by remember { mutableStateOf("") }
    // Buscador optimizado (v2.4.13, Hugo: "busca por letra escrita
    // y eso gasta recursos y se mira lento"): el campo pinta lo
    // escrito al instante, pero el filtrado espera una pausa corta
    // tras dejar de escribir (SEARCH_DEBOUNCE_MS) en vez de filtrar
    // en cada tecla; borrar la consulta filtra al instante. Y el
    // índice con los textos ya normalizados se construye una sola
    // vez por lista (remember(store.chats)), no en cada tecla ni en
    // cada recomposición como antes.
    var effectiveQuery by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            effectiveQuery = query
        } else {
            delay(Models.SEARCH_DEBOUNCE_MS)
            effectiveQuery = query
        }
    }
    val searchIndex = remember(store.chats) { Models.chatSearchIndex(store.chats) }
    val chats = remember(searchIndex, effectiveQuery) {
        Models.filterChatIndex(searchIndex, effectiveQuery)
    }
    // v2.6.2: atrás con búsqueda escrita la limpia; sin búsqueda
    // es la raíz y atrás sale de la app (sin manejador).
    BackHandler(enabled = query.isNotEmpty()) { query = "" }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val waQr = store.waQr
    LaunchedEffect(waQr) {
        qrBitmap = withContext(Dispatchers.Default) {
            waQr?.let { WaQr.bitmap(it, 512) }
        }
    }

    Scaffold(
        topBar = {
            // Cabecera compacta propia (v2.4.3, defecto 3): 40 dp
            // de alto en la v2.4.7 (48 dp en la v2.4.3, 64 dp el
            // TopAppBar): al bajar la cabecera, el buscador SUBE
            // 8 dp hacia ella, como pidió Hugo con su captura, y
            // el primer chat se ve completo debajo. Mismo
            // color (HeaderGreen) y mismo título "WhatsApp CRM" en
            // blanco, sin cortar el texto (una sola línea). Solo la
            // lista de chats: SectionTopBar y la cabecera del chat
            // siguen con su TopAppBar de siempre.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CHAT_LIST_HEADER_HEIGHT_DP.dp)
                    .background(CrmColors.HeaderGreen),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WhatsApp CRM",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    // Nuevo chat (v2.5.0, paridad v27): como el boton
                    // de la lista de escritorio; abre la pantalla de
                    // buscar contacto/numero sin enviar nada.
                    Text(
                        text = "Nuevo chat", color = Color.White, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(Color(0x33FFFFFF), RoundedCornerShape(999.dp))
                            .clickable { onNewChat() }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Buscador nativo (v2.1.0): filtra por nombre, teléfono o
            // último mensaje, en vivo al escribir, como en WhatsApp real.
            // Compacto (v2.4.3, defecto 3): cabecera + buscador
            // 88 dp en total en la v2.4.7 (96 dp antes, ~136 dp en
            // la v2.4.2). El buscador subió 8 dp; su alto (48 dp) y
            // su color no cambian.
            //
            // v2.4.4 (video de Hugo, 2026-12-06): el texto NO SE VEÍA
            // (ni el placeholder "Buscar chats" ni lo escrito; solo
            // la lupa y la X). Causa, en el código de Material3
            // 1.0.1 (la versión del proyecto): el TextField relleno
            // sin etiqueta usa textFieldWithoutLabelPadding() = 16 dp
            // arriba y abajo, y la caja de decoración mide el texto
            // con el alto menos esos 32 dp. Nuestro modificador era
            // .height(40.dp).padding(vertical = 4.dp): el padding
            // iba DESPUÉS del alto, así que el campo medía 40 - 8 =
            // 32 dp y al texto le quedaban 32 - 32 = 0 dp: medido
            // en 0 dp y centrado, quedaba recortado del todo. Los
            // iconos sí se veían porque se miden con restricciones
            // sueltas y se centran en todo el alto. Además el
            // TextField 1.0.1 NO tiene parámetro contentPadding, así
            // que no se puede arreglar pasándole padding: se cambia
            // a BasicTextField con decorationBox propio (fila con
            // lupa, campo y X, centrada verticalmente), donde el
            // texto tiene los 48 dp enteros. Altura 48 dp: la de
            // WhatsApp real, medida en la captura de Hugo (píldora
            // de y=223 a y=343, 121 px en 360 dp = ~46 dp).
            // Al tocar la X se borra y se quita el foco (antes el
            // teclado se quedaba abierto tapando la parte de abajo).
            val searchFocusRequester = remember { FocusRequester() }
            val searchFocusManager = LocalFocusManager.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // v2.4.12: aire vertical FUERA de la píldora
                    // (8 dp arriba y abajo). Con 0 dp la píldora iba
                    // pegada a la cabecera y al primer chat, y al
                    // hacer scroll el primer chat se veía recortado
                    // contra su borde inferior, como si lo tapara
                    // (bug visual de Hugo). El padding va ANTES del
                    // alto y del fondo, así que no recorta la
                    // píldora por dentro: sigue midiendo 48 dp.
                    .padding(
                        horizontal = 12.dp,
                        vertical = CHAT_LIST_SEARCH_VERTICAL_PADDING_DP.dp
                    )
                    .height(CHAT_LIST_SEARCH_HEIGHT_DP.dp)
                    .background(CrmColors.SearchBackground, RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { searchFocusRequester.requestFocus() }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WaSearchIcon(CrmColors.TextSecondary, iconSize = 20.dp)
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = CrmColors.TextPrimary, fontSize = 16.sp),
                    cursorBrush = SolidColor(CrmColors.TextPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(searchFocusRequester),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Buscar chats",
                                    color = CrmColors.TextSecondary,
                                    fontSize = 16.sp,
                                    maxLines = 1
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                if (query.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clickable {
                                query = ""
                                searchFocusManager.clearFocus()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        WaCloseIcon(CrmColors.TextSecondary, iconSize = 16.dp)
                    }
                }
            }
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
                    colors = CardDefaults.cardColors(
                        containerColor = if (CrmColors.IsDarkTheme) {
                            CrmColors.CardBackground
                        } else Color(0xFFFFF8E1)
                    )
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
                        text = if (effectiveQuery.isBlank()) "Sin chats todavía" else "Sin resultados para \"$effectiveQuery\"",
                        color = CrmColors.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    // Espacio al final (v2.4.3): 96 dp enteros, porque
                    // la píldora ya es un overlay y ningún Scaffold
                    // reserva hueco abajo. El último chat puede
                    // subirse 16 dp por encima de la píldora y no
                    // queda tapado por ella.
                    contentPadding = PaddingValues(bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp)
                ) {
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
        ContactAvatar(phone = chat.phone)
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
                // Vista previa de un sticker (v2.4.1): el último
                // mensaje de un sticker es solo la etiqueta
                // sintética del bot (U+1F47E + " Sticker" o
                // "Sticker", ver Models.isStickerPreview): NO se
                // pinta como texto. Se pinta el icono de sticker,
                // sin ninguna palabra, como en WhatsApp real.
                if (Models.isStickerPreview(chat.lastMessage)) {
                    if (prefix.isNotEmpty()) {
                        Text(
                            text = prefix,
                            fontSize = 15.sp,
                            color = CrmColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    WaStickerIcon(CrmColors.TextSecondary, iconSize = 20.dp)
                    Spacer(modifier = Modifier.weight(1f))
                } else {
                    Text(
                        text = prefix + chat.lastMessage,
                        fontSize = 15.sp,
                        color = CrmColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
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
// ExperimentalComposeUiApi (v2.4.1): LocalSoftwareKeyboardController
// para esconder el teclado al abrir el selector de emojis.
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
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
    onToggleBot: ((Boolean) -> Unit)? = null,
    // Poderes del panel de escritorio (v2.3.0): clip, micrófono, mover
    // al cliente y botones del filtro. Todos opcionales: MainActivity
    // los pasa; sin ellos el chat queda como en la v2.2.2.
    // flowSteps viene en orden LINEAL (BotSections.linearFlowOrder),
    // el mismo que usa el cajón de flujo del panel para "Mover".
    flowSteps: List<FlowStep> = emptyList(),
    // (stepId, reactivarBotSiEstabaPausado) -> POST /api/crm/execute.
    // Mover: true (como executeJump del panel); filtro: false (como
    // executeCrmAction, que no toca el switch).
    onExecuteStep: ((String, Boolean) -> Unit)? = null,
    // (archivo, pie) -> subir a /api/upload + /api/send-message.
    onSendMedia: ((PickedFile, String) -> Unit)? = null,
    // bytes webp del sticker (ya convertido, máx. 512 px).
    onSendSticker: ((ByteArray) -> Unit)? = null,
    // (archivo .m4a, segundos) -> audio normal (no PTT).
    onSendAudio: ((java.io.File, Int) -> Unit)? = null,
    onSendContact: ((SavedContact) -> Unit)? = null,
    onSendPoll: ((String, List<String>) -> Unit)? = null,
    savedContacts: List<SavedContact> = emptyList(),
    onRequestContacts: (() -> Unit)? = null,
    // Pantalla de contacto (v2.4.6): guardar nombre/teléfono/variables
    // por POST /api/contacts/update (+ link-lid si cambia el número),
    // como escritorio. El callback avisa si el servidor confirmó.
    onSaveContact: ((ContactSaveRequest, (Boolean) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val chat = store.chats.find { Models.roomKey(it.phone) == Models.roomKey(phone) }
    val name = chat?.displayName ?: phone
    val botEnabled = chat?.botEnabled ?: true
    val messages = store.openMessages
    // El borrador es TextFieldValue (v2.4.1) y no String: el selector
    // de emojis inserta el emoji donde esté el cursor, y para eso
    // hace falta la selección, no solo el texto.
    var draft by remember { mutableStateOf(TextFieldValue("")) }
    val keyboardController = LocalSoftwareKeyboardController.current
    // Selector de emojis (v2.4.1): panel propio dentro de la app;
    // la carita lo abre/cierra (ver la barra de texto).
    var showEmojiPicker by remember { mutableStateOf(false) }
    // Enfoque de la caja de texto: al cerrar el selector con la
    // carita se vuelve a enfocar la caja y sale el teclado.
    val inputFocus = remember { FocusRequester() }
    // Visor interno de imágenes (v2.1.0): la foto se abre dentro de
    // la app, nunca en el navegador externo.
    var viewerMsg by remember { mutableStateOf<ChatMessage?>(null) }

    // Botones del filtro (v2.3.0, chatWindow.js renderQuickReplies):
    // si el paso actual del cliente es un 'filtro' con opciones, se
    // pintan sus botones encima de la caja de texto. chat viene del
    // store, así que al cambiar el paso por socket (user_update con
    // current_step) los botones se actualizan solos al recomponer.
    val currentStep = chat?.currentStep?.let { id -> flowSteps.find { it.id == id } }
    val filterOpts = ChatMedia.filterOptions(currentStep)

    // --- clip y diálogos (v2.3.0) ---
    var showClipMenu by remember { mutableStateOf(false) }
    var mediaPreview by remember { mutableStateOf<PickedFile?>(null) }
    var mediaCaption by remember { mutableStateOf("") }
    var mediaPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showContactPicker by remember { mutableStateOf(false) }
    var contactQuery by remember { mutableStateOf("") }
    var showPollDialog by remember { mutableStateOf(false) }
    var showMovePanel by remember { mutableStateOf(false) }
    // Cámara dentro de la app (v2.4.9): pantalla completa como el
    // video de WhatsApp (ChatCamera.kt), ya no el selector.
    var showCamera by remember { mutableStateOf(false) }
    // Pantalla de contacto (v2.4.6): se abre tocando la cabecera.
    var showContactProfile by remember { mutableStateOf(false) }
    var confirmMoveStep by remember { mutableStateOf<String?>(null) }

    // Rayito y diagonal "/" (v2.4.12, como el panel de escritorio
    // chatInput.js): al presionar el rayito se escribe la "/" en
    // la caja y se despliega la lista; al volver a presionarlo
    // para ocultarlo, la diagonal desaparece. Escribir "/" a mano
    // también despliega, y lo que sigue filtra los pasos por
    // nombre (ver onValueChange del campo y Models.quickSlashQuery).
    // Al cerrar por cualquier vía se quita solo el token
    // "/consulta" y se conserva el mensaje que ya estuviera
    // escrito antes de la diagonal.
    fun closeMovePanel() {
        if (showMovePanel) {
            val (clean, cursor) = Models.removeQuickSlash(draft.text, draft.selection.start)
            if (clean != draft.text) {
                draft = TextFieldValue(clean, TextRange(cursor))
            }
        }
        showMovePanel = false
    }
    fun openMovePanel() {
        showEmojiPicker = false
        showClipMenu = false
        if (Models.quickSlashQuery(draft.text, draft.selection.start) == null) {
            val (withSlash, cursor) = Models.insertQuickSlash(
                draft.text, draft.selection.start, draft.selection.end
            )
            draft = TextFieldValue(withSlash, TextRange(cursor))
        }
        showMovePanel = true
        // La diagonal se escribe en la caja: el teclado debe estar
        // abierto para seguir escribiendo el nombre del paso y
        // filtrar la lista, como en escritorio.
        inputFocus.requestFocus()
        keyboardController?.show()
    }
    var confirmFilter by remember { mutableStateOf<FlowOption?>(null) }

    // --- grabación de audio (v2.3.0) ---
    val voiceRecorder = remember { VoiceRecorder(context.cacheDir) }
    var recording by remember { mutableStateOf(false) }
    var recSeconds by remember { mutableStateOf(0) }
    var audioPreview by remember { mutableStateOf<java.io.File?>(null) }
    var audioPreviewSeconds by remember { mutableStateOf(0) }
    var audioPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer?.release()
            } catch (e: Exception) {
            }
        }
    }
    // Temporizador de grabación (500 ms, como updateRecTimer del panel).
    LaunchedEffect(recording) {
        while (recording) {
            recSeconds = voiceRecorder.elapsedSeconds()
            delay(500)
        }
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (voiceRecorder.start()) {
                recording = true
                recSeconds = 0
            } else {
                Toast.makeText(context, "No se pudo acceder al micrófono", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Sin permiso de micrófono no se puede grabar audio", Toast.LENGTH_SHORT).show()
        }
    }
    // El permiso RECORD_AUDIO se pide en la secuencia de arranque
    // (v2.4.5, tercer paso) y se VUELVE a pedir aquí al tocar el
    // micrófono si quedó negado (re-chequeo en el momento).
    val startRecording: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, AppPermissions.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            if (voiceRecorder.start()) {
                recording = true
                recSeconds = 0
            } else {
                Toast.makeText(context, "No se pudo acceder al micrófono", Toast.LENGTH_SHORT).show()
            }
        } else {
            micLauncher.launch(AppPermissions.RECORD_AUDIO)
        }
    }
    val toggleAudioPreview: () -> Unit = {
        val f = audioPreview
        if (f != null) {
            val mp = mediaPlayer
            if (mp != null && audioPlaying) {
                try {
                    mp.pause()
                } catch (e: Exception) {
                }
                audioPlaying = false
            } else {
                try {
                    val player = mp ?: MediaPlayer().apply {
                        setDataSource(f.absolutePath)
                        prepare()
                        setOnCompletionListener { audioPlaying = false }
                    }
                    mediaPlayer = player
                    player.start()
                    audioPlaying = true
                } catch (e: Exception) {
                    Toast.makeText(context, "No se pudo reproducir el audio", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // --- selectores de archivo (v2.3.0, OpenDocument, sin librerías) ---
    // Foto/Video: image/* y video/* (panel: chatImgUpload, validateMediaFile).
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val picked = MediaPicker.readPickedFile(context, uri)
        if (picked == null) {
            Toast.makeText(context, "No se pudo leer ese archivo", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val err = ChatMedia.validateMediaFile(picked.mimeType, picked.sizeBytes)
        if (err != null) {
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        // El pie inicial es lo escrito en la caja (panel: captionEl
        // = inputEl.value en showMediaPreviewModal).
        mediaCaption = draft.text
        mediaPreviewBitmap = if (ChatMedia.mediaTypeFor(picked.mimeType) == "image") {
            MediaPicker.decodeBitmap(picked.bytes)
        } else {
            null
        }
        mediaPreview = picked
    }
    // Documento: cualquier tipo ≤ 50 MB (panel: chatDocUpload). Se
    // envía directo, sin vista previa ni pie (el panel manda text '').
    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val picked = MediaPicker.readPickedFile(context, uri)
        if (picked == null) {
            Toast.makeText(context, "No se pudo leer ese archivo", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val err = ChatMedia.validateDocumentFile(picked.sizeBytes)
        if (err != null) {
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        onSendMedia?.invoke(picked, "")
    }
    // Sticker: foto -> webp máx. 512 px (panel: chatStickerUpload).
    val stickerPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val picked = MediaPicker.readPickedFile(context, uri)
        if (picked == null) {
            Toast.makeText(context, "No se pudo leer esa imagen", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val err = ChatMedia.validateImageFile(picked.mimeType, picked.sizeBytes)
        if (err != null) {
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val webp = MediaPicker.stickerBytes(picked.bytes)
        if (webp == null) {
            Toast.makeText(context, "No se pudo crear el sticker de esa imagen", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        onSendSticker?.invoke(webp)
    }

    // v2.6.2: atrás cierra primero lo abierto encima, un nivel
    // cada vez; solo sin nada encima vuelve a la lista. Diálogos,
    // cámara y visor traen su propio BackHandler compuesto encima
    // y ganan a este.
    BackHandler {
        when {
            viewerMsg != null -> viewerMsg = null
            showCamera -> showCamera = false
            showContactProfile -> showContactProfile = false
            mediaPreview != null -> {
                mediaPreview = null
                mediaPreviewBitmap = null
            }
            showContactPicker -> showContactPicker = false
            showPollDialog -> showPollDialog = false
            showClipMenu -> showClipMenu = false
            showEmojiPicker -> showEmojiPicker = false
            showMovePanel -> closeMovePanel()
            recording -> {
                voiceRecorder.cancel()
                recording = false
            }
            audioPreview != null -> {
                audioPreview?.delete()
                audioPreview = null
            }
            else -> onBack()
        }
    }

    if (showContactProfile) {
        ContactProfileScreen(
            chat = chat,
            phone = phone,
            flowSaveVars = flowSteps.map { it.saveVar },
            onBack = { showContactProfile = false },
            onSaveContact = onSaveContact
        )
        return
    }

    if (showCamera) {
        ChatCameraScreen(
            onClose = { showCamera = false },
            onMediaPicked = { picked ->
                val err = ChatMedia.validateMediaFile(picked.mimeType, picked.sizeBytes)
                if (err != null) {
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                } else {
                    // Misma vista previa con pie de siempre.
                    mediaCaption = draft.text
                    mediaPreviewBitmap = if (ChatMedia.mediaTypeFor(picked.mimeType) == "image") {
                        MediaPicker.decodeBitmap(picked.bytes)
                    } else {
                        null
                    }
                    showCamera = false
                    mediaPreview = picked
                }
            },
            onOpenGallery = {
                showCamera = false
                mediaPickerLauncher.launch(arrayOf("image/*", "video/*"))
            }
        )
        return
    }


    // Barra de estado del chat (v2.5.8): del color de la cabecera
    // del chat, como WhatsApp real (blanca con iconos oscuros en
    // claro, #111111 con iconos claros en oscuro v35). Al salir se
    // restaura la de la app (verde en claro) para la lista.
    val chatDarkTheme = CrmColors.IsDarkTheme
    val chatView = LocalView.current
    DisposableEffect(chatDarkTheme) {
        val window = (chatView.context as? Activity)?.window
        if (window != null) {
            window.statusBarColor = if (chatDarkTheme) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
            @Suppress("DEPRECATION")
            var flags = window.decorView.systemUiVisibility
            flags = if (chatDarkTheme) {
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            } else {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = flags
        }
        onDispose {
            val w = (chatView.context as? Activity)?.window
            if (w != null) {
                w.statusBarColor = statusBarColorArgb(chatDarkTheme)
                @Suppress("DEPRECATION")
                w.decorView.systemUiVisibility =
                    w.decorView.systemUiVisibility and
                        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            }
        }
    }

    // Alto de la pildora de escribir (v2.5.9, pedido de Hugo): el
    // mismo alto que la pildora principal, proporcional al ancho
    // de pantalla (55,6 dp a 360 dp, 63,5 dp a 411 dp).
    val chatScreenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val chatPillBaseHeightDp = chatInputPillBaseHeightDp(chatScreenWidthDp)

    Scaffold(
        // v2.6.1 (captura de Hugo): sin insets de ventana. El
        // Scaffold de Material3 por defecto suma el inset de
        // navegacion abajo a su padding, y ese padding se
        // aplicaba a la caja entera: la pildora de escribir
        // quedaba el inset MAS ARRIBA que la principal (que es
        // overlay sin ese inset), aunque su margen ya era el
        // mismo. Por eso el ajuste anterior no se veia en su
        // telefono. La cabecera ya va bajo statusBarsPadding
        // de MainActivity; abajo manda el hueco de la
        // principal, igual que en la lista.
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = {
                    // Tocar la cabecera (foto/nombre) abre la pantalla
                    // de contacto (v2.4.6); el switch de la derecha
                    // sigue pausando/reanudando sin abrirla.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { showContactProfile = true }
                    ) {
                        ContactAvatar(phone = phone, sizeDp = 40)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(text = name, color = CrmColors.ChatHeaderContent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (chat != null) {
                                Text(
                                    text = if (botEnabled) "Bot activado" else "Bot pausado",
                                    color = CrmColors.ChatHeaderSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    WaBackIcon(
                        color = CrmColors.ChatHeaderContent,
                        iconSize = 28.dp,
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
                // "Mover" (v2.3.0) ya NO va aquí: en la v2.4.1 es el
                // rayo DENTRO de la píldora de texto (ver la barra),
                // que abre el mismo diálogo de siempre. En la
                // captura de Hugo el "Mover" de la cabecera ocupaba
                // mucho junto al switch.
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
                                uncheckedTrackColor = if (CrmColors.IsDarkTheme) Color(0xFF999999) else Color(0xFF8696A0),
                                disabledCheckedTrackColor = CrmColors.BrandGreen.copy(alpha = 0.5f),
                                disabledUncheckedTrackColor = (if (CrmColors.IsDarkTheme) Color(0xFF999999) else Color(0xFF8696A0)).copy(alpha = 0.5f)
                            )
                        )
                    }
                },
                colors = TopAppBarDefaults.smallTopAppBarColors(containerColor = CrmColors.ChatHeaderBackground)
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(CrmColors.ChatBackground)
        ) {
            // Fondo con el patrón tenue de garabatos de WhatsApp
            // (v2.4.0, vectores, sin imagen externa).
            WaDoodleBackground(Modifier.fillMaxSize())
            if (messages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "Sin historial reciente", color = CrmColors.TextSecondary, fontSize = 15.sp)
                }
            } else {
                // reverseLayout: la lista nace al final (último mensaje)
                // sin repasar de arriba a abajo, como se arregló en el panel.
                val displayItems = remember(messages) { buildDisplayItems(messages) }
                // Despeje para la caja flotante (v2.4.7): la caja es
                // un overlay y el Scaffold ya no reserva hueco, así
                // que la lista reserva el espacio ella misma con un
                // espaciador como primer ítem (en reverseLayout el
                // primer ítem queda ABAJO, debajo del último
                // mensaje): 88 dp, para que el último mensaje se
                // lea completo 16 dp por encima de la caja. Con el
                // selector de emojis o la hoja del clip abiertos,
                // el despeje crece lo que ocupan debajo de la
                // píldora. Con el rayito NO crece (v2.4.10, bug del
                // video de Hugo): la píldora crecida flota por
                // encima de los mensajes como en WhatsApp real, sin
                // empujar la conversación hacia arriba; por eso
                // chatFloatingInputClearanceDp ni recibe ese estado.
                val floatingInputClearanceDp = chatFloatingInputClearanceDp(
                    showEmojiPicker = showEmojiPicker,
                    showClipMenu = showClipMenu,
                    hasFilterOpts = filterOpts.isNotEmpty(),
                    screenWidthDp = chatScreenWidthDp
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    reverseLayout = true,
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    item(key = "floating-input-clearance") {
                        Spacer(modifier = Modifier.height(floatingInputClearanceDp.dp))
                    }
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
                                        color = CrmColors.TextSecondary,
                                        modifier = Modifier
                                            .shadow(1.dp, RoundedCornerShape(10.dp))
                                            .background(CrmColors.DayChipBackground, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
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
            // Caja de texto FLOTANTE (v2.4.7, captura de Hugo): la
            // píldora de escribir y el botón redondo de
            // micrófono/enviar flotan por encima de los mensajes,
            // como la píldora de la pantalla principal: overlay
            // alineado abajo, márgenes de 16 dp a los lados y
            // abajo y sombra de 8 dp, separados del borde
            // inferior. Ya NO es el bottomBar del Scaffold (que
            // reservaba un hueco y pegaba la caja al borde, con
            // fondo de barra de lado a lado): el Scaffold del chat
            // ya no reserva nada abajo y los mensajes reservan el
            // despeje al final de la lista (ver el espaciador
            // "floating-input-clearance") para que el último se
            // lea completo por encima de la caja. Dentro del chat
            // sigue sin aparecer la píldora de navegación.
            // Encima de la píldora van los botones del filtro (si
            // el paso actual es filtro); la fila es [texto]
            // [micrófono/enviar]. Con texto el botón es Enviar
            // (como en WhatsApp y como en el panel, donde el
            // micrófono se convierte en enviar); sin texto es el
            // micrófono. Grabando o previsualizando, la caja
            // entera se sustituye por la de grabación flotante
            // (como el panel, que esconde la píldora y el botón).
            // Tocar fuera cierra la lista del rayito (dentro de la
            // píldora crecida) o la hoja del clip (v2.4.9, como
            // WhatsApp): capa transparente sobre los mensajes,
            // debajo de la columna de la caja de texto.
            if (showMovePanel || showClipMenu) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            closeMovePanel()
                            showClipMenu = false
                        }
                )
            }
            // v2.4.11 (video de Hugo): esta columna ya NO lleva
            // animateContentSize. Esa animación ancla el contenido
            // ARRIBA del hueco animado (en Compose 1.3 ni siquiera
            // tiene parámetro de anclaje), así que al encoger la
            // píldora se reducía arriba y luego bajaba a su lugar,
            // como un bug. Ahora la altura de la píldora se anima
            // abajo con animateDpAsState y el contenido va pegado
            // al borde inferior: solo se mueve la parte de arriba.
            // v2.4.13 (bug de Hugo): imePadding + adjustResize en
            // el manifiesto. Sin windowSoftInputMode el sistema
            // desplazaba la ventana al abrir el teclado y la
            // píldora y el botón se ocultaban un momento detrás
            // de él. Ahora la ventana se encoge al ritmo del
            // teclado y esta columna sube pegada a él, al instante,
            // también con el rayito desplegado; la hoja del clip y
            // los emojis ocupan el lugar del teclado (se esconde al
            // abrirlos), así que no se duplica el espacio.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    // v2.5.7 (captura de Hugo): sin
                    // navigationBarsPadding. Sumado al margen
                    // inferior de 16 dp dejaba la caja flotando
                    // muy arriba; el margen solo la deja pegada
                    // abajo como WhatsApp real, sobre el
                    // indicador. Con teclado, imePadding la sube
                    // pegada a el, sin hueco ni salto.
                    .imePadding()
            ) {
                // La lista del rayito ya NO va aquí como segundo
                // módulo encima de la píldora (v2.4.8): desde la
                // v2.4.9 vive DENTRO de la píldora de escribir,
                // que crece hacia arriba para mostrarla y se
                // encoge al cerrarla, como en el video de Hugo.
                if (filterOpts.isNotEmpty() && !showMovePanel) {
                    // v2.4.14 (captura de Hugo): los botones del
                    // filtro van CENTRADOS sobre la caja de texto,
                    // no cargados a la izquierda. Sin scroll
                    // horizontal: con scroll el centrado se pierde
                    // (el contenido arranca en el borde izquierdo).
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        filterOpts.forEach { opt ->
                            Button(
                                onClick = { confirmFilter = opt },
                                colors = ButtonDefaults.buttonColors(containerColor = CrmColors.SearchBackground),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.border(1.dp, CrmColors.BrandGreen, RoundedCornerShape(16.dp))
                            ) {
                                Text(text = opt.label, color = CrmColors.BrandGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (recording) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp,
                                end = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp,
                                top = 8.dp,
                                bottom = chatFloatingInputBottomMarginDp(chatScreenWidthDp).dp
                            )
                            .shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, RoundedCornerShape(CHAT_FLOATING_INPUT_CORNER_DP.dp))
                            .background(CrmColors.ChatInputPillBackground, RoundedCornerShape(CHAT_FLOATING_INPUT_CORNER_DP.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(Color(0xFFE53935), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Grabando ${ChatMedia.formatRecDuration(recSeconds)}",
                            fontSize = 16.sp,
                            color = CrmColors.ChatInputPillContent,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            val f = voiceRecorder.stop()
                            recording = false
                            if (f != null) {
                                audioPreview = f
                                audioPreviewSeconds = recSeconds
                            } else {
                                Toast.makeText(context, "La grabación quedó vacía", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text(text = "Parar", color = CrmColors.BrandGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            voiceRecorder.cancel()
                            recording = false
                        }) {
                            Text(text = "Cancelar", color = CrmColors.ErrorRed, fontSize = 15.sp)
                        }
                    }
                } else if (audioPreview != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp,
                                end = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp,
                                top = 8.dp,
                                bottom = chatFloatingInputBottomMarginDp(chatScreenWidthDp).dp
                            )
                            .shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, RoundedCornerShape(CHAT_FLOATING_INPUT_CORNER_DP.dp))
                            .background(CrmColors.ChatInputPillBackground, RoundedCornerShape(CHAT_FLOATING_INPUT_CORNER_DP.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            WaAudioIcon(CrmColors.ChatInputPillContent, iconSize = 20.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Audio · ${ChatMedia.formatRecDuration(audioPreviewSeconds)}",
                                fontSize = 16.sp,
                                color = CrmColors.ChatInputPillContent
                            )
                        }
                        TextButton(onClick = toggleAudioPreview) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (audioPlaying) {
                                    WaPauseIcon(CrmColors.BrandGreen, iconSize = 18.dp)
                                } else {
                                    WaPlayIcon(CrmColors.BrandGreen, iconSize = 18.dp)
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = if (audioPlaying) "Pausar" else "Reproducir", color = CrmColors.BrandGreen, fontSize = 15.sp)
                            }
                        }
                        TextButton(onClick = {
                            val f = audioPreview
                            audioPreview = null
                            audioPlaying = false
                            if (f != null) onSendAudio?.invoke(f, audioPreviewSeconds)
                        }) {
                            Text(text = "Enviar", color = CrmColors.BrandGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            try {
                                audioPreview?.delete()
                            } catch (e: Exception) {
                            }
                            audioPreview = null
                            audioPlaying = false
                        }) {
                            Text(text = "Descartar", color = CrmColors.ErrorRed, fontSize = 15.sp)
                        }
                    }
                } else {
                    // Barra de texto estilo WhatsApp real (v2.4.1):
                    // la píldora lleva DENTRO los iconos (cara, clip,
                    // cámara y rayo) y el botón redondo de
                    // micrófono/enviar va FUERA, como en la captura
                    // de referencia que mandó Hugo.
                    // La cara abre/cierra el selector de emojis de
                    // la app. La cámara abre la cámara DENTRO de la
                    // app (v2.4.9, ChatCameraScreen, como el video).
                    // El clip abre la hoja inferior en rejilla
                    // (v2.4.9). El rayo ES "Mover": la píldora CRECE
                    // hacia arriba y dentro de ella, arriba de la
                    // fila de escribir, aparece la lista de pasos
                    // (v2.4.9, como WhatsApp real: nada de segundo
                    // módulo separado); al cerrarla se encoge. La
                    // confirmación y el POST /api/crm/execute son
                    // los de siempre.
                    // El placeholder es "Mensaje", como en WhatsApp
                    // real: el anterior no cabía en la píldora a
                    // 360 dp y se partía en dos líneas (ver
                    // Models.messagePlaceholderFits).
                    // Altura de la píldora (v2.5.8, bug del video
                    // de Hugo): la píldora nace YA en su alto final
                    // de una línea (60 dp, el medido) y la PRIMERA
                    // medición se aplica de golpe (snapTo), sin
                    // animación. Antes nacía en 56 y animateDpAsState
                    // la llevaba a 60 en 250 ms al entrar a cada
                    // chat, y otra vez en cada refresco de datos
                    // (key(uiTick) recrea la pantalla): se veía
                    // crecer sola. La animación queda solo para los
                    // cambios ya dentro del chat: abrir/cerrar la
                    // lista del rayito y escribir varias líneas.
                    var pillContentHeightDp by remember(chatPillBaseHeightDp) {
                        mutableStateOf(chatPillBaseHeightDp)
                    }
                    var pillMeasuredOnce by remember(chatPillBaseHeightDp) {
                        mutableStateOf(false)
                    }
                    val pillHeightAnim = remember(chatPillBaseHeightDp) {
                        Animatable(chatPillBaseHeightDp)
                    }
                    LaunchedEffect(pillContentHeightDp) {
                        if (!pillMeasuredOnce) {
                            pillMeasuredOnce = true
                            pillHeightAnim.snapTo(pillContentHeightDp)
                        } else if (kotlin.math.abs(
                                pillHeightAnim.value - pillContentHeightDp
                            ) > 0.5f
                        ) {
                            pillHeightAnim.animateTo(
                                pillContentHeightDp,
                                animationSpec = tween(MOVE_PANEL_ANIM_MS)
                            )
                        }
                    }
                    val pillAnimatedHeightDp = pillHeightAnim.value.dp
                    val pillDensity = LocalDensity.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp,
                                end = CHAT_FLOATING_INPUT_SIDE_MARGIN_DP.dp,
                                top = 8.dp,
                                // Con el selector de emojis abierto la
                                // caja flota sobre el panel, con 8 dp
                                // de aire; sin el, el mismo hueco al
                                // borde inferior que la principal.
                                bottom = if (showEmojiPicker || showClipMenu) 8.dp else chatFloatingInputBottomMarginDp(chatScreenWidthDp).dp
                            ),
                        // El botón redondo se queda abajo cuando la
                        // píldora crece, como en el video.
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(pillAnimatedHeightDp)
                                .shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, RoundedCornerShape(chatPillCornerDp(showMovePanel, chatScreenWidthDp).dp))
                                .background(CrmColors.ChatInputPillBackground, RoundedCornerShape(chatPillCornerDp(showMovePanel, chatScreenWidthDp).dp))
                                .clip(RoundedCornerShape(chatPillCornerDp(showMovePanel, chatScreenWidthDp).dp))
                        ) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                // Sin tope de alto al medir: si no,
                                // la lista crecida quedaría capada
                                // por la altura animada y la píldora
                                // nunca crecería. Pegada abajo, lo
                                // que sobra se recorta por arriba
                                // mientras la caja crece.
                                .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
                                .onSizeChanged { size ->
                                    val h = with(pillDensity) { size.height.toDp().value }
                                    if (kotlin.math.abs(h - pillContentHeightDp) > 0.5f) {
                                        pillContentHeightDp = h
                                    }
                                }
                        ) {
                            if (showMovePanel) {
                                // Filtro en vivo por lo escrito tras
                                // la "/" (v2.4.12): solo aparecen los
                                // pasos cuyo nombre coincide, como
                                // updateQuickList() del panel.
                                val quickQuery = Models.quickSlashQuery(
                                    draft.text, draft.selection.start
                                )?.query ?: ""
                                val visibleStepIds = Models.filterStepIds(
                                    flowSteps.map { it.id }, quickQuery
                                )
                                MoveStepPanel(
                                    steps = flowSteps.filter { it.id in visibleStepIds },
                                    currentStepId = chat?.currentStep,
                                    emptyText = if (flowSteps.isEmpty()) {
                                        "El flujo aún no cargó. Entra a Flujo y vuelve al chat."
                                    } else {
                                        "Sin respuestas que coincidan"
                                    },
                                    onClose = { closeMovePanel() },
                                    onPick = { step ->
                                        closeMovePanel()
                                        confirmMoveStep = step.id
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = chatPillBaseHeightDp.dp)
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                            WaSmileIcon(
                                color = CrmColors.ChatInputPillIcon,
                                modifier = Modifier.padding(8.dp).clickable {
                                    closeMovePanel()
                                    showClipMenu = false
                                    if (showEmojiPicker) {
                                        showEmojiPicker = false
                                        inputFocus.requestFocus()
                                        keyboardController?.show()
                                    } else {
                                        showEmojiPicker = true
                                        keyboardController?.hide()
                                    }
                                }
                            )
                            // Campo basico (v2.5.9): el TextField de
                            // Material3 trae alto minimo propio de
                            // 56 dp y peleaba con el alto
                            // proporcional de la pildora (55,6 dp a
                            // 360). Este no impone alto: la fila
                            // mide el alto de la pildora principal
                            // con una linea y crece con varias.
                            BasicTextField(
                                value = draft,
                                onValueChange = { newDraft ->
                                    draft = newDraft
                                    // "/" escrita a mano (al inicio o
                                    // tras un espacio) despliega la
                                    // lista; si la diagonal se borra
                                    // o se escribe un espacio tras la
                                    // consulta, la lista se cierra,
                                    // como updateQuickList() del panel.
                                    if (onExecuteStep != null) {
                                        val slash = Models.quickSlashQuery(
                                            newDraft.text, newDraft.selection.start
                                        )
                                        if (slash != null) {
                                            showEmojiPicker = false
                                            showClipMenu = false
                                            showMovePanel = true
                                        } else if (showMovePanel) {
                                            showMovePanel = false
                                        }
                                    }
                                },
                                textStyle = TextStyle(
                                    color = CrmColors.ChatInputPillContent,
                                    fontSize = 16.sp
                                ),
                                cursorBrush = SolidColor(CrmColors.ChatInputPillContent),
                                maxLines = 4,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 8.dp)
                                    .focusRequester(inputFocus)
                                    .onFocusChanged { if (it.isFocused) showEmojiPicker = false },
                                decorationBox = { innerTextField ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (draft.text.isEmpty()) {
                                            Text("Mensaje", color = CrmColors.ChatInputPillPlaceholder, maxLines = 1)
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                            WaClipIcon(
                                color = CrmColors.ChatInputPillIcon,
                                modifier = Modifier.padding(8.dp).clickable {
                                    closeMovePanel()
                                    showEmojiPicker = false
                                    keyboardController?.hide()
                                    showClipMenu = !showClipMenu
                                }
                            )
                            // v2.5.7/v2.5.8: al escribir, camara y
                            // rayito se esconden DESLIZANDOSE hacia
                            // la derecha como WhatsApp real, y al
                            // borrar regresan desde la derecha. El
                            // ancho animado (expand/shrink) hace que
                            // el texto gane/pierda el espacio al
                            // mismo ritmo, sin saltos de la caja.
                            AnimatedVisibility(
                                visible = chatCameraIconVisible(draft.text),
                                enter = slideInHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS)
                                ) { it } + expandHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS),
                                    expandFrom = Alignment.End
                                ) + fadeIn(tween(CHAT_ICON_SLIDE_ANIM_MS)),
                                exit = slideOutHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS)
                                ) { it } + shrinkHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS),
                                    shrinkTowards = Alignment.End
                                ) + fadeOut(tween(CHAT_ICON_SLIDE_ANIM_MS))
                            ) {
                            WaCameraIcon(
                                color = CrmColors.ChatInputPillIcon,
                                modifier = Modifier.padding(8.dp).clickable {
                                    closeMovePanel()
                                    showClipMenu = false
                                    showEmojiPicker = false
                                    showCamera = true
                                }
                            )
                            }
                            AnimatedVisibility(
                                visible = onExecuteStep != null &&
                                    chatBoltIconVisible(draft.text, showMovePanel),
                                enter = slideInHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS)
                                ) { it } + expandHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS),
                                    expandFrom = Alignment.End
                                ) + fadeIn(tween(CHAT_ICON_SLIDE_ANIM_MS)),
                                exit = slideOutHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS)
                                ) { it } + shrinkHorizontally(
                                    animationSpec = tween(CHAT_ICON_SLIDE_ANIM_MS),
                                    shrinkTowards = Alignment.End
                                ) + fadeOut(tween(CHAT_ICON_SLIDE_ANIM_MS))
                            ) {
                                WaBoltIcon(
                                    color = CrmColors.ChatInputPillIcon,
                                    modifier = Modifier.padding(8.dp).clickable {
                                        // El rayito hace crecer/encoger
                                        // la píldora con la lista dentro
                                        // (v2.4.9) y sigue moviendo al
                                        // cliente. v2.4.12: al abrir
                                        // escribe la "/" en la caja y al
                                        // cerrar la diagonal desaparece.
                                        if (showMovePanel) {
                                            closeMovePanel()
                                        } else {
                                            openMovePanel()
                                        }
                                    }
                                )
                            }
                            }
                        }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        // Botón redondo como WhatsApp real (v2.5.8):
                        // círculo NEGRO con el icono blanco en claro
                        // (inverso en oscuro), flotante al lado de
                        // la píldora, con sombra.
                        Button(
                            onClick = {
                                if (draft.text.isBlank()) {
                                    closeMovePanel()
                                    startRecording()
                                } else {
                                    // Un "/paso" nunca se manda como
                                    // texto al cliente (v2.4.12, como
                                    // handleQuickSend del panel): se
                                    // confirma mover a ese paso, o se
                                    // avisa si no existe o trae texto
                                    // extra. Solo "/" no envía nada.
                                    val quick = if (onExecuteStep != null) {
                                        Models.resolveQuickSlashSend(
                                            draft.text, flowSteps.map { it.id }
                                        )
                                    } else {
                                        Models.QuickSend(false, null, null)
                                    }
                                    if (quick.handled) {
                                        if (quick.error != null) {
                                            Toast.makeText(
                                                context, quick.error, Toast.LENGTH_LONG
                                            ).show()
                                        } else if (quick.stepId != null) {
                                            closeMovePanel()
                                            confirmMoveStep = quick.stepId
                                        }
                                    } else {
                                        closeMovePanel()
                                        val text = draft.text.trim()
                                        draft = TextFieldValue("")
                                        onSend(text)
                                    }
                                }
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CrmColors.SendButtonBackground),
                            modifier = Modifier.size(chatInputButtonSizeDp(chatScreenWidthDp).dp).shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, CircleShape)
                        ) {
                            if (chatSendButtonShowsPlane(draft.text)) {
                                WaSendIcon(CrmColors.SendButtonContent)
                            } else {
                                WaMicIcon(CrmColors.SendButtonContent)
                            }
                        }
                    }
                    // Selector de emojis (v2.4.1): cuadrícula dentro
                    // de la app, debajo de la píldora, en el lugar
                    // del teclado. Al tocar un emoji se inserta en
                    // el campo donde esté el cursor; no toca el
                    // teclado normal ni el envío.
                    if (showEmojiPicker) {
                        EmojiPickerPanel(onEmoji = { emoji ->
                            val ins = EmojiData.insert(
                                draft.text,
                                draft.selection.start,
                                draft.selection.end,
                                emoji
                            )
                            draft = TextFieldValue(ins.text, TextRange(ins.cursor))
                        })
                    }
                    // Hoja del clip (v2.4.9, video de Hugo): sube
                    // desde abajo, debajo de la píldora, en el lugar
                    // del teclado, con rejilla de 4 columnas. Se
                    // cierra tocando fuera (capa sobre los mensajes),
                    // deslizando el asa, con Atrás o tocando el clip
                    // otra vez. Cada opción hace lo que hacía en el
                    // menú de antes, con sus avisos honestos.
                    if (showClipMenu) {
                        ClipSheet(
                            onClose = { showClipMenu = false },
                            onPick = { label ->
                                showClipMenu = false
                                when (label) {
                                    "Documento" -> docPickerLauncher.launch(arrayOf("*/*"))
                                    "Catálogo" -> Toast.makeText(context, "El catálogo necesita la API oficial de WhatsApp Business; este bot se conecta por WhatsApp Web y no lo puede mostrar", Toast.LENGTH_LONG).show()
                                    "Respuesta rápida" -> {
                                        // Como insertQuickSlash() del
                                        // panel: pinta la "/" en la
                                        // caja y despliega la lista.
                                        openMovePanel()
                                    }
                                    "Contacto" -> {
                                        contactQuery = ""
                                        onRequestContacts?.invoke()
                                        showContactPicker = true
                                    }
                                    "Encuesta" -> showPollDialog = true
                                    "Evento" -> Toast.makeText(context, "Los eventos necesitan la API oficial de WhatsApp Business; este bot se conecta por WhatsApp Web y no los puede crear", Toast.LENGTH_LONG).show()
                                    "Foto o video" -> mediaPickerLauncher.launch(arrayOf("image/*", "video/*"))
                                    "Sticker" -> stickerPickerLauncher.launch(arrayOf("image/*"))
                                    "Audio" -> startRecording()
                                    "Pedido" -> Toast.makeText(context, "Los pedidos necesitan la API oficial de WhatsApp Business; este bot se conecta por WhatsApp Web y no los puede crear", Toast.LENGTH_LONG).show()
                                    "Cámara" -> showCamera = true
                                }
                            }
                        )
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

    // ------------------------------------------------- diálogos v2.3.0
    // El menú del clip ya no es un diálogo (v2.4.9): es la hoja
    // inferior en rejilla debajo de la píldora (ClipSheet, arriba),
    // como en el video de Hugo. Evento / Catálogo / Pedido solo
    // muestran el aviso de siempre (necesitan la API oficial de
    // WhatsApp Business; este bot se conecta por WhatsApp Web y no
    // los puede crear), sin fingir que funcionan.

    // Vista previa de foto/video con pie (mediaUi.js
    // showMediaPreviewModal/sendPendingMedia). El vídeo se
    // previsualiza con VideoView; la foto con su bitmap.
    val preview = mediaPreview
    if (preview != null) {
        val isVideo = ChatMedia.mediaTypeFor(preview.mimeType) == "video"
        AlertDialog(
            onDismissRequest = {
                mediaPreview = null
                mediaPreviewBitmap = null
            },
            title = { Text(text = if (isVideo) "Enviar video" else "Enviar foto", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
            text = {
                Column {
                    if (isVideo) {
                        val uri = preview.uri
                        if (uri != null) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setVideoURI(uri)
                                        start()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(220.dp)
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WaVideoIcon(CrmColors.TextPrimary, iconSize = 20.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "Vídeo · ${preview.fileName}", fontSize = 15.sp, color = CrmColors.TextPrimary)
                            }
                        }
                    } else {
                        val bmp = mediaPreviewBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Foto a enviar",
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.FillWidth
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WaImageIcon(CrmColors.TextPrimary, iconSize = 20.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = preview.fileName, fontSize = 15.sp, color = CrmColors.TextPrimary)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextField(
                        value = mediaCaption,
                        onValueChange = { mediaCaption = it },
                        placeholder = { Text("Añade un pie de foto…", color = CrmColors.TextSecondary) },
                        shape = RoundedCornerShape(8.dp),
                        colors = TextFieldDefaults.textFieldColors(
                            containerColor = CrmColors.SearchBackground,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendMedia?.invoke(preview, mediaCaption.trim())
                        draft = TextFieldValue("")
                        mediaPreview = null
                        mediaPreviewBitmap = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                ) {
                    Text(text = "Enviar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    mediaPreview = null
                    mediaPreviewBitmap = null
                }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }

    // Selector de contacto (mediaUi.js openContactPicker): contactos
    // guardados del bot, con buscador, como mucho 50.
    if (showContactPicker) {
        AlertDialog(
            onDismissRequest = { showContactPicker = false },
            title = { Text(text = "Enviar contacto", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
            text = {
                Column {
                    TextField(
                        value = contactQuery,
                        onValueChange = { contactQuery = it },
                        placeholder = { Text("Buscar contacto", color = CrmColors.TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = TextFieldDefaults.textFieldColors(
                            containerColor = CrmColors.SearchBackground,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val filtered = ChatMedia.filterContacts(savedContacts, contactQuery)
                    if (filtered.isEmpty()) {
                        Text(text = "Sin contactos guardados.", fontSize = 15.sp, color = CrmColors.TextSecondary)
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().height(320.dp).verticalScroll(rememberScrollState())
                        ) {
                            filtered.forEach { c ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        showContactPicker = false
                                        onSendContact?.invoke(c)
                                    }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ContactAvatar(phone = c.phone, sizeDp = 36)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(text = c.name.ifBlank { c.phone }, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(text = c.phone, fontSize = 13.sp, color = CrmColors.TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showContactPicker = false }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }

    // Encuesta (mediaUi.js openPollModal/sendPoll): pregunta + 2 a 12
    // opciones (el botón de añadir corta en 12).
    if (showPollDialog) {
        var pollQuestion by remember { mutableStateOf("") }
        var pollOptions by remember { mutableStateOf(listOf("", "")) }
        AlertDialog(
            onDismissRequest = { showPollDialog = false },
            title = { Text(text = "Nueva encuesta", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SectionTextField(value = pollQuestion, onValueChange = { pollQuestion = it }, label = "Pregunta")
                    Spacer(modifier = Modifier.height(8.dp))
                    pollOptions.forEachIndexed { index, value ->
                        SectionTextField(
                            value = value,
                            onValueChange = { v ->
                                pollOptions = pollOptions.toMutableList().also { it[index] = v }
                            },
                            label = "Opción ${index + 1}"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (pollOptions.size < ChatMedia.MAX_POLL_OPTIONS) {
                        TextButton(onClick = { pollOptions = pollOptions + "" }) {
                            Text(text = "+ Opción", color = CrmColors.BrandGreen)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val q = pollQuestion.trim()
                        val values = pollOptions.map { it.trim() }.filter { it.isNotEmpty() }
                        showPollDialog = false
                        onSendPoll?.invoke(q, values)
                    },
                    enabled = ChatMedia.validatePoll(pollQuestion, pollOptions) == null,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                ) {
                    Text(text = "Enviar encuesta", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPollDialog = false }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }

    // Mover al cliente: ya NO es un AlertDialog ni un panel
    // separado (v2.4.9). La lista vive dentro de la píldora de
    // escribir crecida (MoveStepPanel, ver la caja de texto), con
    // la misma lista de pasos en orden LINEAL y el
    // paso actual marcado. Al tocar un paso sale la misma
    // confirmación de siempre y el mismo POST /api/crm/execute.
    // Confirmación de mover (chatWindow.js executeJump): al confirmar,
    // si el bot estaba pausado se vuelve a encender primero (lo hace
    // MainActivity con onExecuteStep(..., reactivar=true)).
    val moveStep = confirmMoveStep
    if (moveStep != null) {
        // v2.4.14 (pedido de Hugo): SOLO la pregunta, con sus dos
        // signos, y los botones Cancelar y Mover. Nada más.
        AlertDialog(
            onDismissRequest = { confirmMoveStep = null },
            title = { Text(text = moveConfirmQuestion(name, moveStep), fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmMoveStep = null
                        onExecuteStep?.invoke(moveStep, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                ) {
                    Text(text = "Mover", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmMoveStep = null }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }
    // Confirmación del botón del filtro (chatWindow.js askCrmAction):
    // muestra la etiqueta y el nombre del cliente. NO reactiva el
    // bot (como executeCrmAction del panel).
    val filterOpt = confirmFilter
    if (filterOpt != null) {
        AlertDialog(
            onDismissRequest = { confirmFilter = null },
            title = { Text(text = moveConfirmQuestion(name, filterOpt.label), fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmFilter = null
                        onExecuteStep?.invoke(filterOpt.nextStep, false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                ) {
                    Text(text = "Mover", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFilter = null }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }
}

/**
 * Lista del rayito DENTRO de la píldora (v2.4.9): ya no es un
 * segundo módulo separado encima de la píldora (así quedó en la
 * v2.4.8 y Hugo corrigió que en WhatsApp real la píldora aumenta
 * su altura). Esto es solo el CONTENIDO que la píldora muestra al
 * crecer, arriba de la fila de escribir: título con su X,
 * separador fino y la lista de opciones en filas, cada fila con
 * su texto (paso + resumen en gris) y su icono a la derecha. El
 * contenido sigue siendo mover al cliente (Hugo lo confirmó: el
 * rayito sigue moviendo, solo cambia el diseño): pasos del flujo
 * en orden lineal, el actual marcado con su punto verde y
 * "actual", y al tocar un paso sale la misma confirmación "Mover
 * a <paso>" y el mismo POST /api/crm/execute reactivando el bot
 * si estaba pausado. Se cierra tocando fuera (capa transparente
 * en ChatScreen), con la X, con Atrás o tocando el rayito otra
 * vez, y la píldora se encoge a su altura normal. Sin fondo ni
 * sombra propios: el fondo negro y la sombra son de la píldora.
 */
@Composable
private fun MoveStepPanel(
    steps: List<FlowStep>,
    currentStepId: String?,
    emptyText: String = "El flujo aún no cargó. Entra a Flujo y vuelve al chat.",
    onClose: () -> Unit,
    onPick: (FlowStep) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Mover al cliente",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = CrmColors.ChatInputPillContent,
                modifier = Modifier.weight(1f)
            )
            WaCloseIcon(
                color = CrmColors.ChatInputPillContent,
                iconSize = 20.dp,
                modifier = Modifier.padding(6.dp).clickable { onClose() }
            )
        }
        Divider(color = CrmColors.ChatInputPillContent.copy(alpha = 0.12f))
        if (steps.isEmpty()) {
            Text(
                text = emptyText,
                fontSize = 15.sp,
                color = CrmColors.ChatInputPillPlaceholder,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = MOVE_PANEL_MAX_HEIGHT_DP.dp)) {
                items(steps) { step ->
                    val isCurrent = step.id == currentStepId
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isCurrent) CrmColors.ChatInputPillContent.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable { onPick(step) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.id,
                                    fontSize = 16.sp,
                                    color = CrmColors.ChatInputPillContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = step.summary,
                                    fontSize = 13.sp,
                                    color = CrmColors.ChatInputPillPlaceholder,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            if (isCurrent) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(CrmColors.BrandGreen, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "actual",
                                        fontSize = 13.sp,
                                        color = CrmColors.BrandGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                WaBoltIcon(color = CrmColors.ChatInputPillIcon, iconSize = 20.dp)
                            }
                        }
                        Divider(
                            color = CrmColors.ChatInputPillContent.copy(alpha = 0.08f),
                            modifier = Modifier.padding(start = 16.dp)
                        )
                    }
                }
            }
        }
        Divider(color = CrmColors.ChatInputPillContent.copy(alpha = 0.12f))
    }
}

/**
 * Hoja del clip (v2.4.9, video de Hugo): sube desde abajo, debajo
 * de la píldora, en el lugar del teclado, como en WhatsApp real.
 * Rejilla de 4 columnas (CLIP_OPTIONS): cada opción con su icono
 * de color dentro de un óvalo con borde — así se ve en el video,
 * no círculos rellenos — y su etiqueta debajo, sin emojis de
 * interfaz. Asa arriba: deslizarla hacia abajo cierra la hoja;
 * también se cierra tocando fuera, con Atrás o con el clip otra
 * vez (lo maneja ChatScreen).
 * vectorial blanco + etiqueta, toda la fila es el botón, como la
 * hoja de adjuntos de WhatsApp. En la v2.3.0 el icono era un emoji
 * (clip, cámara, documento, micrófono, contacto, encuesta,
 * sticker, rayo, calendario, tienda, recibo). Los colores de los
 * círculos son los de la hoja de adjuntos de WhatsApp
 * (aproximación, no medidos píxel a píxel).
 */
@Composable
private fun ClipSheet(
    onClose: () -> Unit,
    onPick: (String) -> Unit
) {
    var dragOffsetPx by remember { mutableStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dismissPx = with(density) { CLIP_SHEET_DISMISS_DRAG_DP.dp.toPx() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = with(density) { dragOffsetPx.toDp() })
            .background(
                CrmColors.EditorSheetBackground,
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Asa: deslizar hacia abajo cierra la hoja, como WhatsApp.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetPx > dismissPx) onClose()
                            dragOffsetPx = 0f
                        },
                        onDragCancel = { dragOffsetPx = 0f }
                    ) { _, dragAmount ->
                        dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .background(CrmColors.TextSecondary.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
            )
        }
        CLIP_OPTIONS.chunked(CLIP_SHEET_COLUMNS).forEach { rowLabels ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowLabels.forEach { label ->
                    ClipSheetTile(
                        label = label,
                        modifier = Modifier.weight(1f),
                        onClick = { onPick(label) }
                    )
                }
                repeat(CLIP_SHEET_COLUMNS - rowLabels.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** Una opción de la hoja del clip: óvalo con borde e icono de
 * color dentro, etiqueta debajo, como en el video. */
@Composable
private fun ClipSheetTile(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val iconColor = when (label) {
        "Documento" -> Color(0xFF7C5CFF)
        "Catálogo" -> Color(0xFF5B8A9E)
        "Respuesta rápida" -> Color(0xFFFFC107)
        "Contacto" -> Color(0xFF2196F3)
        "Encuesta" -> Color(0xFFFFB300)
        "Evento" -> Color(0xFFE91E63)
        "Foto o video" -> Color(0xFFBF59CF)
        "Sticker" -> Color(0xFFF15C6D)
        "Audio" -> Color(0xFFF29900)
        "Pedido" -> Color(0xFF6B7C93)
        else -> CrmColors.TextPrimary
    }
    Column(
        modifier = modifier.clickable { onClick() }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .height(CLIP_TILE_OVAL_HEIGHT_DP.dp)
                .border(1.dp, CrmColors.Divider, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center
        ) {
            when (label) {
                "Documento" -> WaDocIcon(iconColor)
                "Catálogo" -> WaShopIcon(iconColor)
                "Respuesta rápida" -> WaBoltIcon(iconColor)
                "Contacto" -> WaContactIcon(iconColor)
                "Encuesta" -> WaPollIcon(iconColor)
                "Evento" -> WaCalendarIcon(iconColor)
                "Foto o video" -> WaImageIcon(iconColor)
                "Sticker" -> WaStickerIcon(iconColor)
                "Audio" -> WaMicIcon(iconColor)
                "Pedido" -> WaReceiptIcon(iconColor)
                else -> WaCameraIcon(iconColor)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            color = CrmColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Selector de emojis (v2.4.1): cuadrícula de 8 columnas con los
 * emojis de EmojiData, debajo de la píldora, en el lugar del
 * teclado. Al tocar un emoji se inserta en el campo donde esté el
 * cursor (lo hace ChatScreen con EmojiData.insert); el panel NO se
 * cierra al insertar, para meter varios seguidos, y se cierra con
 * la carita, con Atrás o al tocar el campo de texto. No usa el
 * teclado de emojis del sistema: ese depende del teclado instalado
 * y en la v2.4.0 la carita no abría nada útil. Sin librería nueva.
 */
@Composable
fun EmojiPickerPanel(onEmoji: (String) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(EmojiData.PANEL_HEIGHT_DP.dp)
            .background(CrmColors.SearchBackground)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(EmojiData.COLUMNS),
            contentPadding = PaddingValues(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Por índice y no items(lista): el import de
            // androidx.compose.foundation.lazy.items de este archivo
            // hace que items(lista) resuelva a items(count: Int).
            items(EmojiData.EMOJIS.size) { index ->
                val emoji = EmojiData.EMOJIS[index]
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { onEmoji(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 24.sp)
                }
            }
        }
    }
}

/**
 * Visor de imagen dentro de la app (v2.1.0): pantalla completa
 * negra, zoom con dos dedos (pellizco) y arrastre, botón de cierre
 * para cerrar y botón Atrás. Nunca abre el navegador externo.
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
        WaCloseIcon(
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 20.dp)
                .clickable { onClose() }
        )
        // Un sticker no lleva pie en el visor: su texto es solo la
        // etiqueta sintética del bot, no un pie del cliente (v2.4.1).
        if (msg.caption.isNotEmpty() && !msg.isSticker) {
            Text(
                text = msg.caption,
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

/**
 * Texto con formato de WhatsApp (*negrita*, _cursiva_, ~tachado~)
 * como se ve en el chat real: el formato se aplica y los simbolos
 * no se pintan (v2.5.9, el menu del bot traia los asteriscos a la
 * vista en la app de Hugo).
 */
@Composable
private fun WaFormattedText(text: String, color: Color, fontSize: androidx.compose.ui.unit.TextUnit) {
    val annotated = remember(text) {
        buildAnnotatedString {
            val re = Regex("(\\*[^*\\n]+\\*|_[^_\\n]+_|~[^~\\n]+~)")
            var last = 0
            for (m in re.findAll(text)) {
                if (m.range.first > last) append(text.substring(last, m.range.first))
                val token = m.value
                val inner = token.substring(1, token.length - 1)
                val style = when (token.first()) {
                    '*' -> SpanStyle(fontWeight = FontWeight.Bold)
                    '_' -> SpanStyle(fontStyle = FontStyle.Italic)
                    else -> SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                }
                withStyle(style) { append(inner) }
                last = m.range.last + 1
            }
            if (last < text.length) append(text.substring(last))
        }
    }
    Text(text = annotated, color = color, fontSize = fontSize)
}

/**
 * Menu del bot dentro de la burbuja, como WhatsApp real (v2.5.9):
 * cuerpo del paso, pie gris "Selecciona una opcion" con la hora y
 * las palomitas en la misma linea, y cada opcion como fila de
 * borde a borde con flecha curva y etiqueta verde, separadas por
 * lineas. Lista (4-10): una fila "Ver opciones" que despliega las
 * opciones, como el real y como el panel. La opcion que el
 * cliente ya toco se atenua a gris. Solo reflejo visual: tocar
 * una fila no manda nada, igual que en el panel de escritorio.
 */
@Composable
private fun InteractiveMenuContent(msg: ChatMessage, menu: InteractiveMenu) {
    Column {
        Column(
            modifier = Modifier.padding(
                start = BUBBLE_TEXT_PADDING_H_DP.dp,
                end = BUBBLE_TEXT_PADDING_H_DP.dp,
                top = BUBBLE_TEXT_PADDING_V_DP.dp,
                bottom = 6.dp
            )
        ) {
            if (menu.body.isNotEmpty()) {
                WaFormattedText(
                    text = menu.body,
                    color = CrmColors.TextPrimary,
                    fontSize = 16.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = menu.footer,
                    color = CrmColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                BubbleMeta(msg)
            }
        }
        if (menu.kind == "list") {
            var expanded by remember(msg.id) { mutableStateOf(false) }
            Divider(color = CrmColors.Divider, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WaMenuListIcon(CrmColors.PrimaryDark, iconSize = 18.dp)
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = menu.buttonText ?: "Ver opciones",
                    color = CrmColors.PrimaryDark,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (expanded) {
                menu.options.forEach { opt ->
                    val tapped = Models.interactiveOptionTapped(menu, opt)
                    Divider(color = CrmColors.Divider, thickness = 1.dp)
                    Text(
                        text = Models.plainWaText(opt.label),
                        color = if (tapped) CrmColors.TextSecondary else CrmColors.TextPrimary,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            menu.options.forEach { opt ->
                val tapped = Models.interactiveOptionTapped(menu, opt)
                val rowColor = if (tapped) CrmColors.TextSecondary else CrmColors.PrimaryDark
                Divider(color = CrmColors.Divider, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WaReplyIcon(rowColor, iconSize = 18.dp)
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = Models.plainWaText(opt.label),
                        color = rowColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun MessageBubble(
    msg: ChatMessage,
    serverUrl: String,
    deviceToken: String,
    onViewImage: (ChatMessage) -> Unit
) {
    val fromMe = msg.fromMe
    // Sticker (v2.4.1): NO va en burbuja (ver StickerBubble): la
    // imagen sola, sin recorte, sin etiqueta y con la hora en una
    // píldora oscura debajo.
    if (msg.isSticker) {
        StickerBubble(
            msg = msg,
            serverUrl = serverUrl,
            deviceToken = deviceToken,
            onViewImage = onViewImage
        )
        return
    }
    // El color se lee aquí (contexto @Composable) porque dentro del
    // onDraw del Canvas de la cola ya no se puede leer CrmColors.
    val bubbleColor = if (fromMe) CrmColors.OutgoingBubble else CrmColors.IncomingBubble
    // Reacción: solo si hay una de verdad y el mensaje no está
    // borrado. Un campo nulo NO se pinta (el "null" de la captura
    // era la reacción nula pintada como texto; ver Models.optStr).
    val reaction = if (msg.deleted) null else msg.safeReaction
    // v2.5.8: el pie es SOLO el texto real. La etiqueta sintetica
    // del bot (imagen/audio/video sin pie) ya no se pinta: la foto
    // va sola en su burbuja, como WhatsApp real.
    val caption = if (msg.deleted) "" else msg.caption
    val kind = if (msg.deleted) "text" else msg.mediaKind
    // Menu interactivo del bot (v2.5.9, capturas de Hugo): en su
    // app se veia el texto numerado de respaldo y en WhatsApp real
    // el cuerpo con "Selecciona una opcion" y cada opcion como
    // fila seleccionable. Los metadatos ya venian en el mensaje
    // (extra.interactive); ahora se pintan como filas, igual que
    // el panel de escritorio. Solo reflejo: tocar no manda nada.
    val menu = if (kind == "text") Models.resolveInteractiveMenu(msg) else null
    val mediaOnly = (kind == "image" || kind == "video") && caption.isEmpty()
    val bubbleShape = RoundedCornerShape(
        topStart = if (fromMe) BUBBLE_CORNER_DP.dp else BUBBLE_TAIL_CORNER_DP.dp,
        topEnd = if (fromMe) BUBBLE_TAIL_CORNER_DP.dp else BUBBLE_CORNER_DP.dp,
        bottomStart = BUBBLE_CORNER_DP.dp,
        bottomEnd = BUBBLE_CORNER_DP.dp
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = if (reaction != null) 12.dp else 2.dp),
        horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start
    ) {
        Box {
            Column(
                modifier = Modifier
                    .widthIn(
                        min = if (menu != null) MENU_BUBBLE_MIN_WIDTH_DP.dp else 0.dp,
                        max = BUBBLE_MAX_WIDTH_DP.dp
                    )
                    .shadow(1.dp, bubbleShape)
                    .clip(bubbleShape)
                    .background(bubbleColor)
                    .padding(
                        // Con menu el padding va dentro del bloque
                        // del menu, para que las lineas de las filas
                        // crucen de borde a borde como el real.
                        horizontal = when {
                            menu != null -> 0.dp
                            kind == "image" || kind == "video" ->
                                BUBBLE_MEDIA_PADDING_DP.dp
                            else -> BUBBLE_TEXT_PADDING_H_DP.dp
                        },
                        vertical = when {
                            menu != null -> 0.dp
                            kind == "image" || kind == "video" ->
                                BUBBLE_MEDIA_PADDING_DP.dp
                            else -> BUBBLE_TEXT_PADDING_V_DP.dp
                        }
                    )
            ) {
                if (msg.deleted) {
                    Text(
                        text = "Este mensaje fue eliminado",
                        fontStyle = FontStyle.Italic,
                        color = CrmColors.TextSecondary,
                        fontSize = 15.sp
                    )
                    BubbleMeta(msg, Modifier.align(Alignment.End))
                } else when (kind) {
                    "image" -> {
                        Box {
                            if (msg.safeMediaUrl != null) {
                                MediaImage(
                                    msg = msg,
                                    serverUrl = serverUrl,
                                    deviceToken = deviceToken,
                                    onViewImage = onViewImage
                                )
                            } else {
                                // Optimista aun sin URL: hueco de foto,
                                // sin la palabra inventada de antes.
                                Box(
                                    modifier = Modifier
                                        .width(264.dp)
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(BUBBLE_MEDIA_CORNER_DP.dp))
                                        .background(CrmColors.Divider),
                                    contentAlignment = Alignment.Center
                                ) {
                                    WaImageIcon(CrmColors.TextSecondary, iconSize = 32.dp)
                                }
                            }
                            if (mediaOnly) {
                                BubbleMeta(
                                    msg,
                                    Modifier.align(Alignment.BottomEnd)
                                        .padding(end = 8.dp, bottom = 6.dp),
                                    onMedia = true
                                )
                            }
                        }
                        if (caption.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = caption,
                                color = CrmColors.TextPrimary,
                                fontSize = 16.sp,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            BubbleMeta(msg, Modifier.align(Alignment.End))
                        }
                    }
                    "video" -> {
                        Box {
                            VideoBubble(msg = msg, serverUrl = serverUrl, deviceToken = deviceToken)
                            if (mediaOnly) {
                                BubbleMeta(
                                    msg,
                                    Modifier.align(Alignment.BottomEnd)
                                        .padding(end = 8.dp, bottom = 6.dp),
                                    onMedia = true
                                )
                            }
                        }
                        if (caption.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = caption,
                                color = CrmColors.TextPrimary,
                                fontSize = 16.sp,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            BubbleMeta(msg, Modifier.align(Alignment.End))
                        }
                    }
                    "audio" -> {
                        AudioBubble(msg = msg, serverUrl = serverUrl, deviceToken = deviceToken)
                        if (caption.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = caption, color = CrmColors.TextPrimary, fontSize = 16.sp)
                        }
                    }
                    "document" -> {
                        DocumentBubble(msg = msg, serverUrl = serverUrl, deviceToken = deviceToken)
                        BubbleMeta(msg, Modifier.align(Alignment.End))
                    }
                    "contact" -> {
                        val cName = msg.contactName
                            ?: msg.safeText.removePrefix("\uD83D\uDC64 ").trim()
                                .ifEmpty { "Contacto" }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ContactAvatar(phone = msg.contactPhone ?: cName, sizeDp = 44)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = cName,
                                    color = CrmColors.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!msg.contactPhone.isNullOrBlank()) {
                                    Text(
                                        text = msg.contactPhone,
                                        color = CrmColors.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                        BubbleMeta(msg, Modifier.align(Alignment.End))
                    }
                    "poll" -> {
                        val question = msg.pollQuestion ?: msg.safeText
                        Text(
                            text = question,
                            color = CrmColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        msg.pollOptions.forEach { option ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .border(2.dp, CrmColors.TextSecondary, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(text = option, color = CrmColors.TextPrimary, fontSize = 15.sp)
                            }
                        }
                        BubbleMeta(msg, Modifier.align(Alignment.End))
                    }
                    else -> {
                        if (menu != null) {
                            InteractiveMenuContent(msg = msg, menu = menu)
                        } else if (bubbleMetaInline(caption)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = caption,
                                    color = CrmColors.TextPrimary,
                                    fontSize = 16.sp,
                                    modifier = Modifier.widthIn(max = 220.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                BubbleMeta(msg)
                            }
                        } else {
                            if (caption.isNotEmpty()) {
                                Text(text = caption, color = CrmColors.TextPrimary, fontSize = 16.sp)
                            }
                            BubbleMeta(msg, Modifier.align(Alignment.End))
                        }
                    }
                }
            }
            // Cola de la burbuja: triangulito en la esquina superior
            // del lado del remitente, del mismo color que la burbuja,
            // como en WhatsApp real.
            Canvas(
                modifier = Modifier
                    .size(BUBBLE_TAIL_SIZE_DP.dp)
                    .align(if (fromMe) Alignment.TopEnd else Alignment.TopStart)
                    .offset(x = if (fromMe) BUBBLE_TAIL_SIZE_DP.dp else (-BUBBLE_TAIL_SIZE_DP).dp)
            ) {
                val w = size.width
                val h = size.height
                drawPath(
                    androidx.compose.ui.graphics.Path().apply {
                        if (fromMe) {
                            moveTo(0f, 0f)
                            lineTo(w, 0f)
                            lineTo(0f, h)
                        } else {
                            moveTo(w, 0f)
                            lineTo(0f, 0f)
                            lineTo(w, h)
                        }
                        close()
                    },
                    bubbleColor
                )
            }
            // Reacción: píldora pequeña con el emoji, solapada al pie
            // de la burbuja, como en WhatsApp real.
            if (reaction != null) {
                Box(
                    modifier = Modifier
                        .align(if (fromMe) Alignment.BottomEnd else Alignment.BottomStart)
                        .offset(y = 10.dp)
                        .background(CrmColors.SearchBackground, RoundedCornerShape(12.dp))
                        .border(1.dp, CrmColors.Divider, RoundedCornerShape(12.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = reaction, fontSize = 14.sp)
                }
            }
        }
    }
}

/**
 * Hora y palomitas de la burbuja, abajo a la derecha como WhatsApp
 * real. Sobre foto/video sin pie van en blanco encima de la media
 * (con sombra suave para leerse); en el resto, en gris.
 */
@Composable
private fun BubbleMeta(msg: ChatMessage, modifier: Modifier = Modifier, onMedia: Boolean = false) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = Models.formatBubbleTime(msg.timestamp),
            fontSize = 12.sp,
            color = if (onMedia) Color.White else CrmColors.TextSecondary,
            style = if (onMedia) {
                androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 1f),
                        blurRadius = 3f
                    )
                )
            } else {
                androidx.compose.ui.text.TextStyle.Default
            }
        )
        if (msg.fromMe && !msg.deleted) {
            val ticks = Models.ticksFor(msg.status)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = ticks.icon,
                fontSize = 13.sp,
                color = when {
                    ticks.blue -> CrmColors.TicksBlue
                    onMedia -> Color.White
                    else -> CrmColors.TicksGrey
                }
            )
        }
    }
}

/**
 * Audio como WhatsApp real (v2.5.8): boton de reproducir/pausar,
 * onda con el avance en verde, duracion real (MediaPlayer sobre la
 * URL que entrega el bot, con el token) y hora con palomitas. Antes
 * era solo la etiqueta "Audio" dos veces. Tocar la onda busca ese
 * punto. Sin URL (optimista subiendo) el boton no hace nada falso:
 * se ve apagado hasta que el historial trae la URL.
 */
@Composable
private fun AudioBubble(msg: ChatMessage, serverUrl: String, deviceToken: String) {
    val context = LocalContext.current
    val absoluteUrl = remember(msg.safeMediaUrl, serverUrl) {
        MediaLoader.resolveMediaUrl(serverUrl, msg.safeMediaUrl)
    }
    var player by remember(absoluteUrl) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(absoluteUrl) { mutableStateOf(false) }
    var positionMs by remember(absoluteUrl) { mutableStateOf(0) }
    var durationMs by remember(absoluteUrl) {
        mutableStateOf((msg.durationSeconds ?: 0) * 1000)
    }
    DisposableEffect(absoluteUrl) {
        onDispose {
            try {
                player?.release()
            } catch (e: Exception) {
            }
            player = null
        }
    }
    LaunchedEffect(playing) {
        while (playing) {
            try {
                positionMs = player?.currentPosition ?: positionMs
            } catch (e: Exception) {
            }
            delay(200)
        }
    }
    val toggle: () -> Unit = {
        val url = absoluteUrl
        if (url != null) {
            val existing = player
            if (existing == null) {
                try {
                    val created = MediaPlayer()
                    val headers = if (deviceToken.isNotBlank()) {
                        mapOf("x-api-token" to deviceToken)
                    } else {
                        emptyMap()
                    }
                    created.setDataSource(context, Uri.parse(url), headers)
                    created.setOnPreparedListener { mp ->
                        durationMs = mp.duration.coerceAtLeast(0)
                        mp.start()
                        playing = true
                    }
                    created.setOnCompletionListener {
                        playing = false
                        positionMs = 0
                    }
                    created.setOnErrorListener { _, _, _ ->
                        playing = false
                        Toast.makeText(
                            context,
                            "No se pudo reproducir el audio",
                            Toast.LENGTH_SHORT
                        ).show()
                        true
                    }
                    player = created
                    created.prepareAsync()
                } catch (e: Exception) {
                    playing = false
                }
            } else if (playing) {
                try {
                    existing.pause()
                } catch (e: Exception) {
                }
                playing = false
            } else {
                try {
                    existing.start()
                    playing = true
                } catch (e: Exception) {
                }
            }
        }
    }
    val progress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bars = remember(msg.id, msg.timestamp) {
        Models.audioWaveform(msg.id.ifEmpty { msg.timestamp })
    }
    val playedColor = CrmColors.BrandGreen
    val restColor = CrmColors.TextSecondary.copy(alpha = 0.45f)
    Column(modifier = Modifier.width(248.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (absoluteUrl != null) {
                            CrmColors.BrandGreen.copy(alpha = 0.16f)
                        } else {
                            CrmColors.Divider
                        },
                        CircleShape
                    )
                    .clickable(enabled = absoluteUrl != null) { toggle() },
                contentAlignment = Alignment.Center
            ) {
                if (playing) {
                    WaPauseIcon(CrmColors.BrandGreen, iconSize = 22.dp)
                } else {
                    WaPlayIcon(
                        if (absoluteUrl != null) CrmColors.BrandGreen else CrmColors.TextSecondary,
                        iconSize = 22.dp
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .pointerInput(durationMs, absoluteUrl) {
                        detectTapGestures { offset ->
                            val mp = player
                            if (mp != null && durationMs > 0 && size.width > 0) {
                                val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                val target = (frac * durationMs).toInt()
                                try {
                                    mp.seekTo(target)
                                    positionMs = target
                                } catch (e: Exception) {
                                }
                            }
                        }
                    }
            ) {
                val step = size.width / bars.size
                val barWidth = step * 0.55f
                bars.forEachIndexed { index, level ->
                    val x = index * step + step / 2f
                    val half = (size.height / 2f) * level
                    val played = (index + 0.5f) / bars.size <= progress
                    drawLine(
                        color = if (played) playedColor else restColor,
                        start = Offset(x, size.height / 2f - half),
                        end = Offset(x, size.height / 2f + half),
                        strokeWidth = barWidth,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
                if (durationMs > 0) {
                    drawCircle(
                        color = playedColor,
                        radius = 5.dp.toPx(),
                        center = Offset(size.width * progress, size.height / 2f)
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val shownMs = if (playing || positionMs > 0) positionMs else durationMs
            Text(
                text = if (durationMs > 0) {
                    ChatMedia.formatRecDuration(shownMs / 1000)
                } else {
                    "--:--"
                },
                fontSize = 12.sp,
                color = CrmColors.TextSecondary
            )
            Spacer(modifier = Modifier.weight(1f))
            BubbleMeta(msg)
        }
    }
}

/**
 * Video como WhatsApp real (v2.5.8): cuadro con boton de reproducir
 * y, al tocarlo, el video se reproduce DENTRO de la burbuja con
 * controles. Antes era solo la etiqueta "Video". La URL lleva el
 * token en cabecera cuando Android lo permite (API 26+).
 */
@Composable
private fun VideoBubble(msg: ChatMessage, serverUrl: String, deviceToken: String) {
    val absoluteUrl = remember(msg.safeMediaUrl, serverUrl) {
        MediaLoader.resolveMediaUrl(serverUrl, msg.safeMediaUrl)
    }
    var playing by remember(absoluteUrl) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(264.dp)
            .height(180.dp)
            .clip(RoundedCornerShape(BUBBLE_MEDIA_CORNER_DP.dp))
            .background(Color.Black)
            .clickable(enabled = absoluteUrl != null && !playing) { playing = true },
        contentAlignment = Alignment.Center
    ) {
        if (playing && absoluteUrl != null) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = android.widget.MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        if (android.os.Build.VERSION.SDK_INT >= 26 && deviceToken.isNotBlank()) {
                            setVideoURI(
                                Uri.parse(absoluteUrl),
                                mapOf("x-api-token" to deviceToken)
                            )
                        } else {
                            setVideoURI(Uri.parse(absoluteUrl))
                        }
                        setOnPreparedListener { it.start() }
                        setOnCompletionListener { playing = false }
                        setOnErrorListener { _, _, _ -> playing = false; true }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.88f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                WaPlayIcon(Color.Black, iconSize = 28.dp)
            }
        }
    }
}

/**
 * Documento como WhatsApp real (v2.5.8): tarjeta con icono, nombre
 * REAL del archivo (fileName del bot) y su extension; al tocarla se
 * descarga con el token y se abre con la app del telefono que sepa
 * abrirla. Antes era la etiqueta "Documento" y el nombre suelto.
 */
@Composable
private fun DocumentBubble(msg: ChatMessage, serverUrl: String, deviceToken: String) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val absoluteUrl = remember(msg.safeMediaUrl, serverUrl) {
        MediaLoader.resolveMediaUrl(serverUrl, msg.safeMediaUrl)
    }
    val name = msg.fileName
        ?: msg.safeText.takeIf { it.isNotEmpty() && !Models.isBotMediaPlaceholder(it) }
        ?: "Documento"
    val ext = name.substringAfterLast('.', "")
        .ifEmpty { msg.safeMediaUrl?.substringAfterLast('.', "") ?: "" }
        .uppercase().take(5)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .widthIn(min = 220.dp, max = 264.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CrmColors.SearchBackground, RoundedCornerShape(8.dp))
            .clickable(enabled = absoluteUrl != null) {
                val url = absoluteUrl ?: return@clickable
                scope.launch {
                    val opened = withContext(Dispatchers.IO) {
                        try {
                            val bytes = MediaLoader.download(url, deviceToken)
                                ?: return@withContext false
                            val dir = java.io.File(context.cacheDir, "documentos")
                            dir.mkdirs()
                            val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                .ifEmpty { "documento" }
                            val file = java.io.File(dir, safeName)
                            file.writeBytes(bytes)
                            val uri = FileProvider.getUriForFile(
                                context,
                                context.packageName + ".fileprovider",
                                file
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, MediaPicker.guessMime(safeName))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                            true
                        } catch (e: Exception) {
                            false
                        }
                    }
                    if (!opened) {
                        Toast.makeText(
                            context,
                            "No se pudo abrir el documento",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CrmColors.Surface, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            WaDocIcon(
                if (ext == "PDF") CrmColors.ErrorRed else CrmColors.BrandGreen,
                iconSize = 24.dp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = name,
                color = CrmColors.TextPrimary,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (ext.isNotEmpty()) {
                Text(text = ext, color = CrmColors.TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

/**
 * Sticker (v2.4.1): como en WhatsApp real y en la captura de
 * referencia que mandó Hugo — la imagen webp sola, SIN burbuja
 * detrás (el fondo transparente del webp deja ver el fondo de
 * garabatos del chat, no el color de una burbuja), SIN recorte
 * (ContentScale.Fit, lado mayor 192 dp como en WhatsApp), SIN
 * ninguna etiqueta de texto (el texto que guarda el bot, "Sticker",
 * es solo su marca, no contenido) y con la hora en una píldora
 * oscura pequeña DEBAJO de la imagen, con palomitas si es mío.
 * Las fotos normales SÍ van dentro de burbuja (MessageBubble):
 * solo el sticker va suelto. Si el sticker trae reacción, su
 * píldora se solapa al pie de la imagen, como en la burbuja.
 */
@Composable
fun StickerBubble(
    msg: ChatMessage,
    serverUrl: String,
    deviceToken: String,
    onViewImage: (ChatMessage) -> Unit
) {
    val fromMe = msg.fromMe
    val reaction = if (msg.deleted) null else msg.safeReaction
    Row(
        modifier = Modifier.fillMaxWidth().padding(
            top = 2.dp,
            bottom = if (reaction != null) 12.dp else 2.dp
        ),
        horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start
    ) {
        Column(
            horizontalAlignment = if (fromMe) Alignment.End else Alignment.Start
        ) {
            Box {
                StickerImage(
                    msg = msg,
                    serverUrl = serverUrl,
                    deviceToken = deviceToken,
                    onViewImage = onViewImage
                )
                if (reaction != null) {
                    Box(
                        modifier = Modifier
                            .align(if (fromMe) Alignment.BottomEnd else Alignment.BottomStart)
                            .offset(y = 10.dp)
                            .background(CrmColors.SearchBackground, RoundedCornerShape(12.dp))
                            .border(1.dp, CrmColors.Divider, RoundedCornerShape(12.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = reaction, fontSize = 14.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(if (reaction != null) 14.dp else 4.dp))
            // Hora en píldora oscura debajo del sticker (como en
            // la captura de referencia: "12:08 p. m." debajo del
            // gato, Bob Esponja y el perrito). El formato es el de
            // la app (24 h, como la hora de las burbujas), no el de
            // 12 h de la captura: toda la app usa 24 h.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = Models.formatBubbleTime(msg.timestamp),
                    fontSize = 11.sp,
                    color = Color.White
                )
                if (fromMe && !msg.deleted) {
                    val ticks = Models.ticksFor(msg.status)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = ticks.icon,
                        fontSize = 11.sp,
                        color = if (ticks.blue) CrmColors.TicksBlue else Color.White
                    )
                }
            }
        }
    }
}

/**
 * Imagen de un sticker: se carga como MediaImage (mismo
 * MediaLoader, misma caché) pero SIN burbuja ni recorte: como
 * mucho 192 dp por lado (el tamaño del sticker en WhatsApp) y
 * ContentScale.Fit, así el webp se ve entero, con su
 * transparencia y su proporción. Al tocarla se abre el visor
 * interno, como la foto. Mientras carga, un indicador sin fondo
 * (un cuadro gris sería una burbuja); si falla, un texto gris
 * con reintento al tocar.
 */
@Composable
fun StickerImage(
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
            contentDescription = "Sticker",
            modifier = Modifier
                .sizeIn(maxWidth = 192.dp, maxHeight = 192.dp)
                .clickable { onViewImage(msg) },
            contentScale = ContentScale.Fit
        )
    } else if (failed) {
        Text(
            text = "Sticker — no se pudo cargar, toca para reintentar",
            color = CrmColors.TextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.clickable { failed = false; reloadTick++ }
        )
    } else {
        Box(
            modifier = Modifier.size(120.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = CrmColors.TextSecondary)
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
        // Tamano como WhatsApp real (v2.5.8): la foto manda en la
        // burbuja (264 dp de ancho), con su proporcion y un tope de
        // alto; si es muy alta se recorta como el real y al tocarla
        // se ve entera en el visor.
        val ratio = if (loaded.width > 0) {
            loaded.height.toFloat() / loaded.width.toFloat()
        } else {
            0.75f
        }
        val imageHeightDp = (264f * ratio).coerceIn(120f, 360f)
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = "Imagen del mensaje",
            modifier = Modifier
                .width(264.dp)
                .height(imageHeightDp.dp)
                .clip(RoundedCornerShape(BUBBLE_MEDIA_CORNER_DP.dp))
                .clickable { onViewImage(msg) },
            contentScale = ContentScale.Crop
        )
    } else if (failed) {
        Box(
            modifier = Modifier
                .width(264.dp)
                .height(180.dp)
                .clip(RoundedCornerShape(BUBBLE_MEDIA_CORNER_DP.dp))
                .background(CrmColors.Divider)
                .clickable { failed = false; reloadTick++ },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WaImageIcon(CrmColors.TextSecondary, iconSize = 32.dp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "No se pudo cargar, toca para reintentar",
                    color = CrmColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .width(264.dp)
                .height(180.dp)
                .clip(RoundedCornerShape(BUBBLE_MEDIA_CORNER_DP.dp))
                .background(CrmColors.Divider),
            contentAlignment = Alignment.Center
        ) {
            WaImageIcon(CrmColors.TextSecondary, iconSize = 28.dp)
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
        shape = RoundedCornerShape(BotSections.V27_CARD_RADIUS_DP.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, CrmColors.CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        content()
    }
}

/**
 * Botón flotante "+" (v2.2.2): el mismo en Flujo, Preguntas y Agenda.
 * FAB clásico estilo WhatsApp: círculo verde (#00A884, BrandGreen),
 * "+" vectorial blanco (WaPlusIcon, v2.4.0), fijo en la esquina
 * inferior derecha del Scaffold de la sección. El Scaffold de cada
 * sección vive a pantalla completa (la píldora ya es un overlay en
 * v2.4.3 y el Scaffold principal ya no reserva hueco abajo), así
 * que el FAB se ELEVA 80 dp (FLOATING_BAR_FAB_LIFT_DP, la huella de
 * la píldora) sobre el inset de 16 dp del Scaffold: su base queda a
 * 96 dp del borde inferior, 16 dp POR ENCIMA de la parte superior
 * de la píldora, sin chocar con ella. Las listas llevan
 * BotSections.FAB_BOTTOM_PADDING_DP (96 dp) de espacio al final
 * para que el último ítem pueda subirse por encima del FAB y no
 * quede detrás. Chats y Configuración NO lo tienen: ahí no se crea nada.
 */
@Composable
private fun SectionFab(onClick: () -> Unit) {
    Box(modifier = Modifier.padding(bottom = FLOATING_BAR_FAB_LIFT_DP.dp)) {
        FloatingActionButton(
            onClick = onClick,
            shape = CircleShape,
            containerColor = CrmColors.BrandGreen,
            contentColor = Color.White
        ) {
            WaPlusIcon(Color.White, iconSize = 28.dp)
        }
    }
}

/**
 * Botón del selector Por niveles / Todas (v2.3.0): dos píldoras, la
 * activa en verde con texto blanco (como el estado activo de la
 * barra inferior). El panel lo hace con UN botón que alterna el
 * texto ("Ver Todos" / "Por Niveles"); aquí son dos pestañas, que
 * es lo mismo pero se ve en qué vista se está sin tocar nada.
 */
@Composable
private fun FlowViewToggleButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) Color.White else CrmColors.TextPrimary,
        modifier = Modifier
            .background(
                if (selected) CrmColors.BrandGreen else CrmColors.SearchBackground,
                RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

/**
 * Encabezado de seccion v27 (view-header): alto minimo 64 dp, fondo
 * #f0f2f5 claro / #202c33 oscuro, titulo 19 sp negrita, sin
 * boton Actualizar desde la v2.5.5 (refresca al entrar). La cabecera del chat y la
 * lista conservan el verde que Hugo pulio (decision en NOTAS.md).
 */
@Composable
private fun SectionTopBar(
    title: String,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)? = null,
    bigBack: Boolean = false
) {
    // Altura y alineación de cabecera SIN cambios (Hugo: en móvil
    // funciona perfecto); v2.6.3 solo cambia el botón dentro de
    // una sección de Configuración: Atrás grande en píldora, como
    // escritorio v33 (.settings-back-btn), cabiendo en la misma
    // cabecera de siempre.
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = BotSections.V27_HEADER_MIN_HEIGHT_DP.dp)
            .background(CrmColors.SectionHeaderBackground)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null && bigBack) {
            Row(
                modifier = Modifier.height(40.dp)
                    .background(CrmColors.PrimarySoft, RoundedCornerShape(999.dp))
                    .border(1.dp, CrmColors.BrandGreen, RoundedCornerShape(999.dp))
                    .clickable { onBack() }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WaBackIcon(color = CrmColors.PrimaryDark, iconSize = 18.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Atrás", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    color = CrmColors.PrimaryDark
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else if (onBack != null) {
            WaBackIcon(color = CrmColors.PrimaryDark, iconSize = 22.dp,
                modifier = Modifier.padding(end = 10.dp).clickable { onBack() })
        }
        Text(text = title, color = CrmColors.TextPrimary, fontSize = 19.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        // v2.5.5: sin boton Actualizar (pedido de Hugo); cada
        // seccion refresca al entrar (loadSection en MainActivity).
    }
}

/** Caja de icono de paso v25/v27: 34 dp, radio 10, verde suave. */
@Composable
private fun StepIconBox(type: String, boxDp: Int = BotSections.V27_STEP_ICON_BOX_DP) {
    Box(
        modifier = Modifier.size(boxDp.dp)
            .background(CrmColors.PrimarySoft, RoundedCornerShape(BotSections.V27_STEP_ICON_RADIUS_DP.dp)),
        contentAlignment = Alignment.Center
    ) {
        StepTypeIcon(type = type, color = CrmColors.PrimaryDark, iconSize = (boxDp * 0.58f).dp)
    }
}

/** Selector de tipo v26: boton 46 dp con icono+etiqueta y lista con icono por tipo. */
@Composable
private fun StepTypeSelector(selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    BackHandler(enabled = open) { open = false }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth()
                .height(BotSections.V27_TYPE_SELECTOR_HEIGHT_DP.dp)
                .background(CrmColors.InputBackground, RoundedCornerShape(12.dp))
                .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(12.dp))
                .clickable { open = !open }.padding(start = 6.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepIconBox(type = selected)
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = BotSections.stepTypeLabel(selected), fontSize = 15.sp,
                color = CrmColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(text = if (open) "▴" else "▾", color = CrmColors.TextSecondary, fontSize = 14.sp)
        }
        if (open) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    .background(CrmColors.CardBackground, RoundedCornerShape(14.dp))
                    .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(14.dp))
                    .padding(6.dp)
            ) {
                BotSections.STEP_TYPES.forEach { (value, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(
                                if (value == selected) CrmColors.PrimarySoft else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelect(value); open = false }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepIconBox(type = value, boxDp = 32)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = label, fontSize = 15.sp, color = CrmColors.TextPrimary,
                            fontWeight = if (value == selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f))
                        if (value == selected) Text(text = "✓", color = CrmColors.PrimaryDark, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Destino v27 (.dest-pick): un solo campo de 42 dp con el icono del
 * tipo dentro a la izquierda (caja de 30), el nombre en verde y la
 * flecha a la derecha; la lista muestra icono + nombre + tipo.
 * Nombre nuevo = paso nuevo al guardar, igual que escritorio.
 * [label] es el placeholder del campo («Paso destino»).
 */
@Composable
private fun DestinationPicker(
    value: String,
    onValueChange: (String) -> Unit,
    steps: List<FlowStep>,
    label: String
) {
    var open by remember { mutableStateOf(false) }
    BackHandler(enabled = open) { open = false }
    var filtering by remember { mutableStateOf(false) }
    val matches = remember(steps, value, filtering) {
        BotSections.filterStepDestinations(steps, if (filtering) value else "")
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth()
                .height(BotSections.V27_EDITOR_FIELD_HEIGHT_DP.dp)
                .background(CrmColors.CardBackground, RoundedCornerShape(BotSections.V27_EDITOR_FIELD_RADIUS_DP.dp))
                .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(BotSections.V27_EDITOR_FIELD_RADIUS_DP.dp))
                .padding(start = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(BotSections.V27_DEST_ICON_BOX_DP.dp)
                    .background(CrmColors.PrimarySoft, RoundedCornerShape(BotSections.V27_DEST_ICON_RADIUS_DP.dp)),
                contentAlignment = Alignment.Center
            ) {
                StepTypeIcon(
                    type = BotSections.destinationIconKind(steps, value),
                    color = CrmColors.PrimaryDark, iconSize = 17.dp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(text = label, fontSize = 15.sp, color = CrmColors.TextSecondary)
                }
                BasicTextField(
                    value = value,
                    onValueChange = { onValueChange(it); filtering = true; open = true },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = CrmColors.PrimaryDark
                    ),
                    cursorBrush = SolidColor(CrmColors.BrandGreen),
                    visualTransformation = UppercaseTransformation,
                    modifier = Modifier.fillMaxWidth()
                        .onFocusChanged { if (it.isFocused) { filtering = false; open = true } }
                )
            }
            Box(
                modifier = Modifier.width(28.dp).height(32.dp)
                    .clickable { filtering = false; open = !open },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (open) "▴" else "▾",
                    color = CrmColors.TextSecondary, fontSize = 13.sp
                )
            }
        }
        if (open) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    .heightIn(max = 300.dp).verticalScroll(rememberScrollState())
                    .background(CrmColors.EditorSheetBackground, RoundedCornerShape(14.dp))
                    .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(14.dp))
                    .padding(6.dp)
            ) {
                if (matches.isEmpty()) {
                    Text(
                        text = "Nombre nuevo = paso nuevo", fontSize = 14.sp,
                        color = CrmColors.TextSecondary, modifier = Modifier.padding(10.dp)
                    )
                }
                matches.forEach { step ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onValueChange(step.id); open = false }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepIconBox(type = step.type, boxDp = BotSections.V27_DEST_ICON_BOX_DP)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = step.id, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            color = CrmColors.TextPrimary, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = BotSections.stepTypeLabel(step.type), fontSize = 13.sp,
                            color = CrmColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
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
        shape = RoundedCornerShape(BotSections.V27_INPUT_RADIUS_DP.dp),
        colors = TextFieldDefaults.textFieldColors(
            containerColor = CrmColors.InputBackground,
            focusedIndicatorColor = CrmColors.BrandGreen,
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
    onSaveStep: (FlowStep, BotSections.FlowStepEdit) -> Unit,
    onDeleteStep: (FlowStep) -> Unit,
    onCreateStep: (String, String, String) -> Unit,
    // v2.5.3: imagen del paso (POST /api/upload, el mismo del chat)
    // y datos para pintar la media de la burbuja.
    onUploadStepImage: (PickedFile, (String?) -> Unit) -> Unit = { _, cb -> cb(null) },
    serverUrl: String = "",
    deviceToken: String = "",
    // Vista Por niveles / Todas (v2.3.0, flow.js btnToggleFlowView):
    // "niveles" es la vista por defecto del panel. El modo lo guarda
    // MainActivity en SecureStore; al cambiarlo el camino se vacía
    // (el panel hace flowPath = [] en toggleFlowView).
    flowViewMode: String = BotSections.FLOW_VIEW_NIVELES,
    onFlowViewModeChange: ((String) -> Unit)? = null,
    // v2.5.2: clientes por paso, conteo real de current_step en los
    // chats que la app ya trae (BotSections.stepClientCounts), el
    // mismo numero de la insignia de escritorio. Sin clientes en el
    // paso no hay insignia, como en flow.js (userCount > 0).
    clientCounts: Map<String, Int> = emptyMap()
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    // Crear paso (v2.2.2): el formulario en línea de la v2.2.0 estaba
    // al final de la lista y había que bajar hasta abajo para crear
    // un paso. Ahora se abre con el FAB "+" y sale en un diálogo con
    // los mismos campos (ID, tipo, mensaje) y la misma validación.
    var showCreate by remember { mutableStateOf(false) }
    // Camino de migas de pan en "Por niveles" (flow.js flowPath):
    // vacío = raíces; si no, solo el último paso del camino.
    var flowPath by remember { mutableStateOf<List<String>>(emptyList()) }
    val steps = sections.flowSteps
    val selected = steps.find { it.id == selectedId }
    val flatView = flowViewMode == BotSections.FLOW_VIEW_TODAS
    val displaySteps = remember(steps, flowPath, flatView) {
        BotSections.visibleFlowSteps(steps, flowPath, flatView)
    }
    // v2.6.2: atrás cierra el editor abierto, luego baja un nivel
    // del camino; en raíces manda el manejador de sección.
    BackHandler(enabled = selectedId != null || flowPath.isNotEmpty()) {
        if (selectedId != null) selectedId = null
        else flowPath = BotSections.jumpFlowTo(flowPath, flowPath.size - 2)
    }

    Scaffold(
        containerColor = CrmColors.GlobalBackground,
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
                // Selector Por niveles / Todas (v2.3.0): cambia la
                // lista al instante, igual que el botón del panel
                // ("Ver Todos" en niveles, "Por Niveles" en todos).
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowViewToggleButton(
                        label = "Por niveles",
                        selected = !flatView,
                        onClick = {
                            flowPath = emptyList()
                            onFlowViewModeChange?.invoke(BotSections.FLOW_VIEW_NIVELES)
                        }
                    )
                    FlowViewToggleButton(
                        label = "Todas",
                        selected = flatView,
                        onClick = {
                            flowPath = emptyList()
                            onFlowViewModeChange?.invoke(BotSections.FLOW_VIEW_TODAS)
                        }
                    )
                }
                // Migas de pan en "Por niveles" (flow.js renderFlowList):
                // botón atrás + "Inicio" + pasos del camino (el último
                // en negrita, los demás tocan para volver). Sin camino
                // se lee "Menú Principal", como en el panel.
                if (!flatView) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (flowPath.isEmpty()) {
                            Text(text = "Menú Principal", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CrmColors.TextPrimary)
                        } else {
                            WaBackIcon(
                                color = CrmColors.BrandGreen,
                                iconSize = 20.dp,
                                modifier = Modifier.padding(end = 8.dp).clickable {
                                    flowPath = BotSections.jumpFlowTo(flowPath, flowPath.size - 2)
                                }
                            )
                            Text(
                                text = "Inicio",
                                fontSize = 15.sp,
                                color = CrmColors.TextSecondary,
                                modifier = Modifier.clickable { flowPath = emptyList() }
                            )
                            flowPath.forEachIndexed { index, id ->
                                Text(text = "  ›  ", fontSize = 14.sp, color = CrmColors.TextSecondary)
                                val isLast = index == flowPath.lastIndex
                                Text(
                                    text = id,
                                    fontSize = 15.sp,
                                    fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isLast) CrmColors.TextPrimary else CrmColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = if (isLast) Modifier else Modifier.clickable {
                                        flowPath = BotSections.jumpFlowTo(flowPath, index)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            items(displaySteps, key = { it.id }) { step ->
                // v2.5.2 (Hugo): la tarjeta tocada se abre para
                // editar EN SU SITIO; no existe una segunda tarjeta
                // de edicion debajo. Guardar, borrar o cerrar la
                // vuelve a su forma de tarjeta en la lista.
                val expanded = selectedId == step.id
                FlowStepCard(
                    step = step,
                    clientCount = clientCounts[step.id] ?: 0,
                    expanded = expanded,
                    onToggleEdit = {
                        selectedId = if (expanded) null else step.id
                    },
                    onEnterChild = { next ->
                        flowPath = BotSections.enterFlowStep(flowPath, next)
                    }
                ) {
                    FlowStepEditor(
                        step = step,
                        steps = steps,
                        saving = sections.saving,
                        clientCount = clientCounts[step.id] ?: 0,
                        serverUrl = serverUrl,
                        deviceToken = deviceToken,
                        onUploadImage = onUploadStepImage,
                        onSave = { edit ->
                            onSaveStep(step, edit)
                            selectedId = null
                        },
                        onDelete = {
                            onDeleteStep(step)
                            selectedId = null
                        },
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

/**
 * Tarjeta de paso como la de escritorio v27 (v2.5.2, captura de
 * Hugo): acento izquierdo verde de 5 dp (.type-* en styles.css),
 * cabecera con fondo propio (13x16) e icono del tipo en su caja de
 * 34 dp, nombre en negrita, insignia verde con persona y numero de
 * clientes en el paso (solo si hay, como flow.js) y lapiz a la
 * derecha; cuerpo 14x16 con el texto recortado a 3 lineas; pie
 * 12x16 con las opciones como filas completas con borde, etiqueta
 * a la izquierda y flecha a la derecha, sin destino (v2.5.1).
 * Al tocarla se abre para editar en su sitio: el contenido de
 * [editor] sustituye cuerpo y pie dentro de ESTA tarjeta.
 */
@Composable
private fun FlowStepCard(
    step: FlowStep,
    clientCount: Int,
    expanded: Boolean,
    onToggleEdit: () -> Unit,
    onEnterChild: (String) -> Unit,
    editor: @Composable () -> Unit
) {
    SectionCard {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Cabecera (.card-header): tocarla abre/cierra el editor.
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(CrmColors.FlowCardHeaderBackground)
                        .clickable { onToggleEdit() }
                        .padding(
                            start = (BotSections.V27_FLOW_ACCENT_DP + BotSections.V27_FLOW_HEADER_PAD_H_DP).dp,
                            end = BotSections.V27_FLOW_HEADER_PAD_H_DP.dp,
                            top = BotSections.V27_FLOW_HEADER_PAD_V_DP.dp,
                            bottom = BotSections.V27_FLOW_HEADER_PAD_V_DP.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepIconBox(type = step.type)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = step.id,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = CrmColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (clientCount > 0) {
                        Row(
                            modifier = Modifier
                                .background(CrmColors.BrandGreen, RoundedCornerShape(BotSections.V27_FLOW_BADGE_RADIUS_DP.dp))
                                .padding(
                                    horizontal = BotSections.V27_FLOW_BADGE_PAD_H_DP.dp,
                                    vertical = BotSections.V27_FLOW_BADGE_PAD_V_DP.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WaContactIcon(color = Color.White, iconSize = 12.dp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = clientCount.toString(),
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                color = Color.White, maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    // v2.5.4 (Hugo): un solo control. En reposo es
                    // lapiz (abre el editor); en modo edicion el
                    // mismo sitio es una X que lo cierra. Ya no hay
                    // una segunda X dentro del editor.
                    if (expanded) {
                        WaCloseIcon(
                            color = CrmColors.TextSecondary, iconSize = 16.dp,
                            modifier = Modifier.clickable { onToggleEdit() }
                        )
                    } else {
                        WaPencilIcon(
                            color = CrmColors.TextSecondary, iconSize = 16.dp,
                            modifier = Modifier.clickable { onToggleEdit() }
                        )
                    }
                }
                Divider(color = CrmColors.CardBorder, thickness = 1.dp)
                if (expanded) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(
                            start = (BotSections.V27_FLOW_ACCENT_DP + BotSections.V27_FLOW_BODY_PAD_H_DP).dp,
                            end = BotSections.V27_FLOW_BODY_PAD_H_DP.dp,
                            top = BotSections.V27_FLOW_BODY_PAD_V_DP.dp,
                            bottom = BotSections.V27_FLOW_BODY_PAD_V_DP.dp
                        )
                    ) {
                        editor()
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onToggleEdit() }
                            .padding(
                                start = (BotSections.V27_FLOW_ACCENT_DP + BotSections.V27_FLOW_BODY_PAD_H_DP).dp,
                                end = BotSections.V27_FLOW_BODY_PAD_H_DP.dp,
                                top = BotSections.V27_FLOW_BODY_PAD_V_DP.dp,
                                bottom = BotSections.V27_FLOW_BODY_PAD_V_DP.dp
                            )
                    ) {
                        Text(
                            text = step.summary,
                            fontSize = 15.sp, color = CrmColors.TextPrimary,
                            maxLines = 3, overflow = TextOverflow.Ellipsis
                        )
                    }
                    val children = BotSections.flowChildren(step)
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(
                            start = (BotSections.V27_FLOW_ACCENT_DP + BotSections.V27_FLOW_FOOTER_PAD_H_DP).dp,
                            end = BotSections.V27_FLOW_FOOTER_PAD_H_DP.dp,
                            top = 0.dp,
                            bottom = BotSections.V27_FLOW_FOOTER_PAD_V_DP.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (children.isNotEmpty()) {
                            children.forEach { child ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                        .background(
                                            CrmColors.FlowChipBackground,
                                            RoundedCornerShape(BotSections.V27_FLOW_CHIP_RADIUS_DP.dp)
                                        )
                                        .border(
                                            1.dp, CrmColors.CardBorder,
                                            RoundedCornerShape(BotSections.V27_FLOW_CHIP_RADIUS_DP.dp)
                                        )
                                        .clickable { onEnterChild(child.nextStep) }
                                        .padding(
                                            horizontal = BotSections.V27_FLOW_CHIP_PAD_H_DP.dp,
                                            vertical = BotSections.V27_FLOW_CHIP_PAD_V_DP.dp
                                        )
                                ) {
                                    Text(
                                        text = child.label,
                                        fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                        color = CrmColors.TextPrimary, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    WaArrowRightIcon(
                                        color = CrmColors.TextSecondary, iconSize = 14.dp
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "FIN DEL FLUJO",
                                fontSize = 13.sp,
                                color = CrmColors.TextSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
            // Acento izquierdo verde de 5 dp, de arriba a abajo.
            Box(
                modifier = Modifier.align(Alignment.CenterStart)
                    .width(BotSections.V27_FLOW_ACCENT_DP.dp)
                    .fillMaxHeight()
                    .background(CrmColors.BrandGreen)
            )
        }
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
                StepTypeSelector(selected = newType, onSelect = { newType = it })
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

/**
 * Resaltado de la burbuja editable (v2.5.3, flow.js
 * highlightEditable): las variables {{...}} con fondo verde suave y
 * los simbolos de formato (* _ ~ ```) discretos pero VISIBLES. El
 * texto no cambia ni un caracter (misma longitud, mapeo identidad):
 * lo tecleado es lo guardado, byte a byte, como en escritorio.
 */
private class BubbleHighlightTransformation(
    private val varBackground: Color,
    private val symbolColor: Color
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val annotated = buildAnnotatedString {
            for ((chunk, kind) in BotSections.bubbleSegments(text.text)) {
                when (kind) {
                    BotSections.BubbleSegmentKind.VARIABLE ->
                        withStyle(SpanStyle(background = varBackground)) { append(chunk) }
                    BotSections.BubbleSegmentKind.SYMBOL ->
                        withStyle(SpanStyle(color = symbolColor)) { append(chunk) }
                    BotSections.BubbleSegmentKind.PLAIN -> append(chunk)
                }
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

/** Nombre del paso en mayusculas visuales (.uppercase-input). */
private object UppercaseTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val upper = text.text.uppercase()
        return if (upper.length == text.text.length) {
            TransformedText(AnnotatedString(upper), OffsetMapping.Identity)
        } else {
            TransformedText(text, OffsetMapping.Identity)
        }
    }
}

/** Etiqueta de campo del editor (.input-label / label de seccion). */
@Composable
private fun EditorLabel(text: String, semibold: Boolean = true) {
    Text(
        text = text,
        fontSize = if (semibold) 14.sp else 15.sp,
        fontWeight = if (semibold) FontWeight.SemiBold else FontWeight.Normal,
        color = CrmColors.TextPrimary,
        modifier = Modifier.padding(bottom = 5.dp)
    )
}

/** Ayuda corta gris (.field-help: 13 sp, --text-muted). */
@Composable
private fun EditorHelp(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = CrmColors.TextSecondary,
        modifier = modifier
    )
}

/**
 * Campo de texto del editor (v27): alto 42, radio 12, borde y fondo
 * de tarjeta dentro de una seccion; el de nombre usa fondo de input
 * y radio 9, como en escritorio.
 */
@Composable
private fun EditorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    textColor: Color = CrmColors.TextPrimary,
    fontWeight: FontWeight = FontWeight.Normal,
    containerColor: Color = CrmColors.CardBackground,
    cornerDp: Int = BotSections.V27_EDITOR_FIELD_RADIUS_DP,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    focusRequester: FocusRequester? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (singleLine) Modifier.height(BotSections.V27_EDITOR_FIELD_HEIGHT_DP.dp) else Modifier.heightIn(min = BotSections.V27_EDITOR_FIELD_HEIGHT_DP.dp))
            .background(containerColor, RoundedCornerShape(cornerDp.dp))
            .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(cornerDp.dp))
            .padding(horizontal = 12.dp, vertical = if (singleLine) 0.dp else 10.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
    ) {
        if (value.isEmpty() && placeholder.isNotEmpty()) {
            Text(text = placeholder, fontSize = 15.sp, color = CrmColors.TextSecondary)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(fontSize = 15.sp, color = textColor, fontWeight = fontWeight),
            cursorBrush = SolidColor(CrmColors.BrandGreen),
            visualTransformation = visualTransformation,
            modifier = Modifier.fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        )
    }
}

/** Tarjeta de seccion del editor (.editor-section v25/v27). */
@Composable
private fun EditorSection(
    iconType: String?,
    title: String,
    help: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(CrmColors.CardBackground, RoundedCornerShape(BotSections.V27_EDITOR_SECTION_RADIUS_DP.dp))
            .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(BotSections.V27_EDITOR_SECTION_RADIUS_DP.dp))
            .padding(BotSections.V27_EDITOR_SECTION_PAD_DP.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (iconType != null) {
                StepTypeIcon(type = iconType, color = CrmColors.BrandGreen, iconSize = 17.dp)
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                WaArrowRightIcon(color = CrmColors.BrandGreen, iconSize = 16.dp)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary)
        }
        if (help != null) {
            Spacer(modifier = Modifier.height(6.dp))
            EditorHelp(help)
        }
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

/** Imagen de un paso (miniatura o dentro de la burbuja), con MediaLoader. */
@Composable
private fun StepMediaImage(
    url: String,
    serverUrl: String,
    deviceToken: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val absoluteUrl = remember(url, serverUrl) { MediaLoader.resolveMediaUrl(serverUrl, url) }
    var bitmap by remember(absoluteUrl) { mutableStateOf(MediaLoader.cached(absoluteUrl ?: "")) }
    LaunchedEffect(absoluteUrl) {
        if (absoluteUrl == null || bitmap != null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) { MediaLoader.load(absoluteUrl, deviceToken) }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = "Imagen del paso",
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        Box(modifier = modifier.background(CrmColors.Divider), contentAlignment = Alignment.Center) {
            WaImageIcon(CrmColors.TextSecondary, iconSize = 22.dp)
        }
    }
}

/**
 * Burbuja editable «Así lo verá el cliente» (v2.5.3): burbuja verde
 * saliente sobre el fondo de chat con garabatos, texto editable con
 * variables visibles y, en menu, pie + opciones dentro de la misma
 * burbuja como las recibe el cliente (flow.js renderClientView).
 */
@Composable
private fun EditableBubble(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    ghostWhenEmpty: Boolean = false,
    mediaUrl: String? = null,
    serverUrl: String = "",
    deviceToken: String = "",
    optionsContent: (@Composable () -> Unit)? = null
) {
    val ghost = ghostWhenEmpty && value.text.isBlank()
    val bubbleShape = RoundedCornerShape(
        topStart = 8.dp, topEnd = 0.dp, bottomEnd = 8.dp, bottomStart = 8.dp
    )
    val bubbleColor = CrmColors.OutgoingBubble
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.88f)
                .clip(bubbleShape)
                .then(
                    if (ghost) {
                        Modifier
                            .border(1.dp, CrmColors.CardBorder, bubbleShape)
                    } else {
                        Modifier.background(bubbleColor, bubbleShape)
                    }
                )
                .clickable { focusRequester.requestFocus() }
        ) {
          Column(modifier = Modifier.padding(start = 9.dp, end = 7.dp, top = 6.dp)) {
            if (mediaUrl != null) {
                StepMediaImage(
                    url = mediaUrl, serverUrl = serverUrl, deviceToken = deviceToken,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    contentScale = ContentScale.FillWidth
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                if (value.text.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 15.sp, lineHeight = 21.sp,
                        fontStyle = FontStyle.Italic,
                        color = CrmColors.TextSecondary
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(
                        fontSize = 15.sp, lineHeight = 21.sp,
                        color = CrmColors.TextPrimary
                    ),
                    cursorBrush = SolidColor(CrmColors.TextPrimary),
                    visualTransformation = BubbleHighlightTransformation(
                        varBackground = Color(0x2E00A884),
                        symbolColor = CrmColors.TextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { if (it.isFocused) onFocused() }
                )
            }
          }
            // Las opciones van de borde a borde de la burbuja, como
            // en el telefono (wa-menu-btns compensa el padding).
            if (optionsContent != null) optionsContent() else Spacer(modifier = Modifier.height(8.dp))
        }
        if (!ghost) {
            // Cola de la burbuja saliente (triangulito superior derecho).
            Canvas(
                modifier = Modifier.align(Alignment.TopEnd)
                    .offset(x = 7.dp, y = 0.dp).size(8.dp)
            ) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, color = bubbleColor)
            }
        }
    }
}

/** Pie «Selecciona una opción» + filas de boton dentro de la burbuja. */
@Composable
private fun BubbleMenuOptions(
    labels: List<String>,
    onPickLabel: (Int) -> Unit
) {
    val mode = BotSections.menuPreviewMode(labels.size)
    if (mode == BotSections.MenuPreview.NONE) return
    var expanded by remember(labels.size) { mutableStateOf(false) }
    BackHandler(enabled = expanded) { expanded = false }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Selecciona una opción",
        fontSize = 13.sp, color = CrmColors.TextSecondary,
        modifier = Modifier.padding(start = 11.dp)
    )
    Spacer(modifier = Modifier.height(6.dp))
    Column(modifier = Modifier.fillMaxWidth()) {
        when (mode) {
            BotSections.MenuPreview.BUTTONS -> labels.forEachIndexed { index, label ->
                BubbleOptionRow(label = label.ifBlank { "(sin texto)" }) { onPickLabel(index) }
            }
            BotSections.MenuPreview.LIST -> {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .border(0.dp, Color.Transparent)
                        .clickable { expanded = !expanded }
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepTypeIcon(type = "menu", color = CrmColors.PrimaryDark, iconSize = 15.dp)
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Ver opciones", fontSize = 15.sp,
                        fontWeight = FontWeight.Medium, color = CrmColors.PrimaryDark
                    )
                }
                if (expanded) {
                    labels.forEachIndexed { index, label ->
                        Divider(color = CrmColors.CardBorder, thickness = 1.dp)
                        Text(
                            text = label.ifBlank { "(sin texto)" },
                            fontSize = 15.sp, color = CrmColors.TextPrimary,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onPickLabel(index) }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
            BotSections.MenuPreview.NUMBERED -> labels.forEachIndexed { index, label ->
                Text(
                    text = "${index + 1}. ${label.ifBlank { "(sin texto)" }}",
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = CrmColors.TextPrimary,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
            BotSections.MenuPreview.NONE -> Unit
        }
    }
}

@Composable
private fun BubbleOptionRow(label: String, onClick: () -> Unit) {
    Divider(color = CrmColors.CardBorder, thickness = 1.dp)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        WaReplyIcon(color = CrmColors.PrimaryDark, iconSize = 14.dp)
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            color = CrmColors.PrimaryDark, textAlign = TextAlign.Center
        )
    }
}

/** Vista previa de lista de cita (Ver dias / Ver horas, ejemplos). */
@Composable
private fun BubbleCitaList(buttonText: String, examples: List<String>) {
    var expanded by remember(buttonText) { mutableStateOf(false) }
    BackHandler(enabled = expanded) { expanded = false }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Selecciona una opción",
        fontSize = 13.sp, color = CrmColors.TextSecondary,
        modifier = Modifier.padding(start = 2.dp)
    )
    Spacer(modifier = Modifier.height(6.dp))
    Divider(color = CrmColors.CardBorder, thickness = 1.dp)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 10.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepTypeIcon(type = "menu", color = CrmColors.PrimaryDark, iconSize = 15.dp)
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = buttonText, fontSize = 15.sp,
            fontWeight = FontWeight.Medium, color = CrmColors.PrimaryDark
        )
    }
    if (expanded) {
        examples.forEach { example ->
            Divider(color = CrmColors.CardBorder, thickness = 1.dp)
            Text(
                text = example, fontSize = 15.sp, color = CrmColors.TextPrimary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
    }
}

/** Selector simple del editor (duracion de turno de cita). */
@Composable
private fun EditorSelect(
    selectedLabel: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    BackHandler(enabled = open) { open = false }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth()
                .height(BotSections.V27_EDITOR_FIELD_HEIGHT_DP.dp)
                .background(CrmColors.CardBackground, RoundedCornerShape(BotSections.V27_EDITOR_FIELD_RADIUS_DP.dp))
                .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(BotSections.V27_EDITOR_FIELD_RADIUS_DP.dp))
                .clickable { open = !open }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedLabel, fontSize = 15.sp,
                color = CrmColors.TextPrimary, modifier = Modifier.weight(1f)
            )
            Text(text = if (open) "▴" else "▾", color = CrmColors.TextSecondary, fontSize = 14.sp)
        }
        if (open) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    .background(CrmColors.EditorSheetBackground, RoundedCornerShape(14.dp))
                    .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(14.dp))
                    .padding(6.dp)
            ) {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(
                                if (value == selectedValue) CrmColors.PrimarySoft else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelect(value); open = false }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label, fontSize = 15.sp, color = CrmColors.TextPrimary,
                            fontWeight = if (value == selectedValue) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (value == selectedValue) {
                            Text(text = "✓", color = CrmColors.PrimaryDark, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Editor de paso (v2.5.3): el interior de la tarjeta es el modal
 * «Editar Paso» de escritorio v27, bloque por bloque y en su orden:
 * cabecera con X circular, nombre, tipo con su ayuda, burbuja
 * editable «Así lo verá el cliente», adjuntar imagen, chips
 * «Insertar dato», seccion segun el tipo (opciones del menu con
 * keywords, dato que se guarda, espera, cita o siguiente paso) y
 * Guardar Paso con la basura a la derecha. La tarjeta se sigue
 * abriendo en su sitio (v2.5.2): una sola tarjeta, sin duplicado.
 */
@Composable
private fun FlowStepEditor(
    step: FlowStep,
    steps: List<FlowStep>,
    saving: Boolean,
    clientCount: Int = 0,
    serverUrl: String = "",
    deviceToken: String = "",
    onUploadImage: (PickedFile, (String?) -> Unit) -> Unit = { _, cb -> cb(null) },
    onSave: (BotSections.FlowStepEdit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var nameId by remember(step) { mutableStateOf(step.id) }
    var type by remember(step) { mutableStateOf(BotSections.stepIconKind(step.type)) }
    var messageField by remember(step) {
        mutableStateOf(TextFieldValue(step.message, TextRange(step.message.length)))
    }
    var media by remember(step) { mutableStateOf(step.media) }
    var uploading by remember(step) { mutableStateOf(false) }
    var nextStep by remember(step) { mutableStateOf(step.nextStep) }
    var options by remember(step) { mutableStateOf(step.options) }
    var keywords by remember(step) { mutableStateOf(step.keywords.joinToString(", ")) }
    var saveVar by remember(step) { mutableStateOf(step.saveVar) }
    var adminNumber by remember(step) { mutableStateOf(step.adminNumber) }
    var exactPhrase by remember(step) { mutableStateOf(step.exactPhrase) }
    var errorMessage by remember(step) { mutableStateOf(step.errorMessage) }
    var cancelCita by remember(step) { mutableStateOf(step.action == "cancelar_cita") }
    var msgDateField by remember(step) {
        val v = BotSections.citaField(step.msgDate, "msg_date")
        mutableStateOf(TextFieldValue(v, TextRange(v.length)))
    }
    var msgTimeField by remember(step) {
        val v = BotSections.citaField(step.msgTime, "msg_time")
        mutableStateOf(TextFieldValue(v, TextRange(v.length)))
    }
    var citaConfirmField by remember(step) {
        val v = BotSections.citaField(step.citaConfirmText, "cita_confirm_text")
        mutableStateOf(TextFieldValue(v, TextRange(v.length)))
    }
    var citaConfirmLabel by remember(step) {
        mutableStateOf(BotSections.citaField(step.citaConfirmLabel, "cita_confirm_label"))
    }
    var citaChangeLabel by remember(step) {
        mutableStateOf(BotSections.citaField(step.citaChangeLabel, "cita_change_label"))
    }
    var citaDayButton by remember(step) {
        mutableStateOf(BotSections.citaField(step.citaDayButton, "cita_day_button"))
    }
    var citaHourButton by remember(step) {
        mutableStateOf(BotSections.citaField(step.citaHourButton, "cita_hour_button"))
    }
    var interval by remember(step) { mutableStateOf(step.interval.ifBlank { "30" }) }
    var error by remember(step) { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember(step) { mutableStateOf(false) }

    // Ultima burbuja con cursor: ahi insertan los chips (en cita hay
    // cuatro burbujas), como lastEditable de escritorio.
    var focusedBubble by remember(step) { mutableStateOf("message") }
    val messageFocus = remember(step) { FocusRequester() }
    val dateFocus = remember(step) { FocusRequester() }
    val timeFocus = remember(step) { FocusRequester() }
    val confirmFocus = remember(step) { FocusRequester() }
    val optionLabelFocus = remember(step) { mutableStateListOf<FocusRequester>() }
    while (optionLabelFocus.size < options.size) optionLabelFocus.add(FocusRequester())

    fun insertVariable(name: String) {
        fun apply(field: TextFieldValue, set: (TextFieldValue) -> Unit, focus: FocusRequester) {
            val (text, cursor) = BotSections.insertVariableAt(
                field.text, field.selection.start, field.selection.end, name
            )
            set(TextFieldValue(text, TextRange(cursor)))
            focus.requestFocus()
        }
        when (focusedBubble) {
            "date" -> apply(msgDateField, { msgDateField = it }, dateFocus)
            "time" -> apply(msgTimeField, { msgTimeField = it }, timeFocus)
            "confirm" -> apply(citaConfirmField, { citaConfirmField = it }, confirmFocus)
            else -> apply(messageField, { messageField = it }, messageFocus)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val picked = MediaPicker.readPickedFile(context, uri)
        if (picked == null) {
            Toast.makeText(context, "No se pudo leer esa imagen", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val err = ChatMedia.validateImageFile(picked.mimeType, picked.sizeBytes)
        if (err != null) {
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        uploading = true
        onUploadImage(picked) { url ->
            uploading = false
            if (url != null) media = media + url
        }
    }

    // v2.5.4 (Hugo): una sola tarjeta. El editor vive directo en el
    // cuerpo de la tarjeta, sin hoja interior con fondo, borde ni
    // padding propios (parecia una tarjeta dentro de otra) y sin X
    // interior: cierra la X de la cabecera de la tarjeta, que en
    // modo edicion ocupa el sitio del lapiz. «Editar Paso» queda
    // como titulo de seccion dentro del cuerpo.
    Column(modifier = Modifier.fillMaxWidth()) {
        // 1. Titulo de seccion «Editar Paso», sin X propia.
        Row(verticalAlignment = Alignment.CenterVertically) {
            WaEditSquareIcon(color = CrmColors.BrandGreen, iconSize = 20.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Editar Paso", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                color = CrmColors.TextPrimary, modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(15.dp))

        // 2. Nombre / ID del Paso (Tarjeta), en verde.
        EditorLabel("Nombre / ID del Paso (Tarjeta)")
        EditorTextField(
            value = nameId,
            onValueChange = { nameId = it },
            placeholder = "Ej: OPCION_NO",
            textColor = CrmColors.PrimaryDark,
            fontWeight = FontWeight.Bold,
            containerColor = CrmColors.InputBackground,
            cornerDp = BotSections.V27_EDITOR_INPUT_RADIUS_DP,
            visualTransformation = UppercaseTransformation
        )
        Spacer(modifier = Modifier.height(15.dp))

        // 3. Tipo de paso con icono y su descripcion corta.
        EditorLabel("Tipo de paso", semibold = false)
        StepTypeSelector(selected = type, onSelect = { type = it })
        Spacer(modifier = Modifier.height(6.dp))
        EditorHelp(BotSections.stepTypeHelp(type))
        Spacer(modifier = Modifier.height(12.dp))

        // 4. Así lo verá el cliente: burbuja editable.
        Row(verticalAlignment = Alignment.CenterVertically) {
            WaWhatsAppIcon(color = CrmColors.BrandGreen, iconSize = 15.dp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Así lo verá el cliente", fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, color = CrmColors.TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        EditorHelp(BotSections.clientViewHelp(type))
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier.fillMaxWidth()
                .background(
                    CrmColors.ChatBackground,
                    RoundedCornerShape(BotSections.V27_EDITOR_CHAT_RADIUS_DP.dp)
                )
                .border(
                    1.dp, CrmColors.CardBorder,
                    RoundedCornerShape(BotSections.V27_EDITOR_CHAT_RADIUS_DP.dp)
                )
                .clip(RoundedCornerShape(BotSections.V27_EDITOR_CHAT_RADIUS_DP.dp))
        ) {
            WaDoodleBackground(
                modifier = Modifier.matchParentSize(),
                darkOverride = CrmColors.IsDarkTheme
            )
            Column(
                modifier = Modifier.fillMaxWidth()
                    .padding(BotSections.V27_EDITOR_CHAT_PAD_DP.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (type == "cita") {
                    Text(
                        text = "Introducción (opcional)", fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = CrmColors.TextSecondary,
                        modifier = Modifier.align(Alignment.End)
                    )
                    EditableBubble(
                        value = messageField,
                        onValueChange = { messageField = it },
                        placeholder = BotSections.messagePlaceholder("cita"),
                        focusRequester = messageFocus,
                        onFocused = { focusedBubble = "message" },
                        ghostWhenEmpty = true
                    )
                    Text(
                        text = "Pregunta del día", fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = CrmColors.TextSecondary,
                        modifier = Modifier.align(Alignment.End)
                    )
                    EditableBubble(
                        value = msgDateField,
                        onValueChange = { msgDateField = it },
                        placeholder = "Pregunta para el día",
                        focusRequester = dateFocus,
                        onFocused = { focusedBubble = "date" },
                        mediaUrl = media.firstOrNull(),
                        serverUrl = serverUrl, deviceToken = deviceToken
                    ) {
                        BubbleCitaList(
                            buttonText = citaDayButton.ifBlank {
                                BotSections.CITA_DEFAULTS["cita_day_button"] ?: "Ver días"
                            },
                            examples = listOf("Hoy martes 16", "Mañana miércoles 17", "Jueves 18", "Viernes 19")
                        )
                    }
                    Text(
                        text = "Pregunta de la hora", fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = CrmColors.TextSecondary,
                        modifier = Modifier.align(Alignment.End)
                    )
                    EditableBubble(
                        value = msgTimeField,
                        onValueChange = { msgTimeField = it },
                        placeholder = "Pregunta para la hora",
                        focusRequester = timeFocus,
                        onFocused = { focusedBubble = "time" }
                    ) {
                        BubbleCitaList(
                            buttonText = citaHourButton.ifBlank {
                                BotSections.CITA_DEFAULTS["cita_hour_button"] ?: "Ver horas"
                            },
                            examples = listOf("9:00 a. m.", "10:30 a. m.", "12:00 p. m.", "4:00 p. m.")
                        )
                    }
                    Text(
                        text = "Confirmación", fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = CrmColors.TextSecondary,
                        modifier = Modifier.align(Alignment.End)
                    )
                    EditableBubble(
                        value = citaConfirmField,
                        onValueChange = { citaConfirmField = it },
                        placeholder = "Texto de confirmación. {{fecha}} y {{hora}} se reemplazan.",
                        focusRequester = confirmFocus,
                        onFocused = { focusedBubble = "confirm" }
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Selecciona una opción", fontSize = 13.sp,
                            color = CrmColors.TextSecondary,
                            modifier = Modifier.padding(start = 11.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        BubbleOptionRow(
                            label = citaConfirmLabel.ifBlank {
                                BotSections.CITA_DEFAULTS["cita_confirm_label"] ?: "✅ Confirmar"
                            }
                        ) { }
                        BubbleOptionRow(
                            label = citaChangeLabel.ifBlank {
                                BotSections.CITA_DEFAULTS["cita_change_label"] ?: "\uD83D\uDDD3\uFE0F Cambiar"
                            }
                        ) { }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    EditorLabel("Botón confirmar")
                    EditorTextField(
                        value = citaConfirmLabel,
                        onValueChange = { citaConfirmLabel = it },
                        containerColor = CrmColors.InputBackground
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EditorLabel("Botón cambiar")
                    EditorTextField(
                        value = citaChangeLabel,
                        onValueChange = { citaChangeLabel = it },
                        containerColor = CrmColors.InputBackground
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EditorLabel("Botón de días")
                    EditorTextField(
                        value = citaDayButton,
                        onValueChange = { citaDayButton = it },
                        containerColor = CrmColors.InputBackground
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EditorLabel("Botón de horas")
                    EditorTextField(
                        value = citaHourButton,
                        onValueChange = { citaHourButton = it },
                        containerColor = CrmColors.InputBackground
                    )
                } else {
                    EditableBubble(
                        value = messageField,
                        onValueChange = { messageField = it },
                        placeholder = BotSections.messagePlaceholder(type),
                        focusRequester = messageFocus,
                        onFocused = { focusedBubble = "message" },
                        mediaUrl = media.firstOrNull(),
                        serverUrl = serverUrl, deviceToken = deviceToken
                    ) {
                        if (type == "menu") {
                            BubbleMenuOptions(
                                labels = options.map { it.label },
                                onPickLabel = { index ->
                                    optionLabelFocus.getOrNull(index)?.requestFocus()
                                }
                            )
                        }
                    }
                }
            }
        }

        // 5. Adjuntar imagen + miniaturas con su X.
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .background(CrmColors.PrimarySoft, RoundedCornerShape(999.dp))
                    .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(999.dp))
                    .clickable(enabled = !uploading) {
                        imagePickerLauncher.launch(arrayOf("image/*"))
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WaClipIcon(color = CrmColors.PrimaryDark, iconSize = 16.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uploading) "Subiendo imagen…" else "Adjuntar imagen",
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = CrmColors.PrimaryDark
                )
            }
        }
        if (media.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                media.forEachIndexed { index, url ->
                    Box(modifier = Modifier.size(60.dp)) {
                        StepMediaImage(
                            url = url, serverUrl = serverUrl, deviceToken = deviceToken,
                            modifier = Modifier.fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                                .border(2.dp, CrmColors.BrandGreen, RoundedCornerShape(8.dp))
                        )
                        Box(
                            modifier = Modifier.align(Alignment.TopEnd)
                                .padding(2.dp).size(18.dp)
                                .background(Color(0xE6EF4444), CircleShape)
                                .clickable {
                                    media = media.toMutableList().also { it.removeAt(index) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            WaCloseIcon(color = Color.White, iconSize = 10.dp)
                        }
                    }
                }
            }
        }

        // 6. Insertar dato: chips de variables reales del bot.
        Spacer(modifier = Modifier.height(10.dp))
        VariableChips(
            variables = BotSections.editorVariables(steps),
            onInsert = { insertVariable(it) }
        )
        Spacer(modifier = Modifier.height(4.dp))
        EditorHelp("{{nombre_primer}} se reemplaza al enviar.")

        // 7. Seccion segun el tipo (renderFields de escritorio).
        Spacer(modifier = Modifier.height(14.dp))
        when (type) {
            "menu", "filtro" -> {
                val isMenu = type == "menu"
                EditorSection(
                    iconType = type,
                    title = if (isMenu) "Opciones del Menú" else "Opciones para Ti (Asesor)",
                    help = if (isMenu) {
                        "Botón → paso destino. Nombre nuevo = paso nuevo."
                    } else {
                        "Botones de tu notificación → paso destino."
                    }
                ) {
                    options.forEachIndexed { index, opt ->
                        // Fila movil de escritorio (<=768px): numero,
                        // etiqueta y X; el destino baja a la segunda
                        // linea, alineado con la etiqueta.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(BotSections.V27_EDITOR_OPT_NUM_DP.dp)
                                    .background(CrmColors.PrimarySoft, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (index + 1).toString(), fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold, color = CrmColors.PrimaryDark
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                EditorTextField(
                                    value = opt.label,
                                    onValueChange = { v ->
                                        options = options.toMutableList()
                                            .also { it[index] = it[index].copy(label = v) }
                                    },
                                    placeholder = "Texto del botón",
                                    focusRequester = optionLabelFocus.getOrNull(index)
                                )
                            }
                            Box(
                                modifier = Modifier.width(32.dp)
                                    .height(BotSections.V27_EDITOR_FIELD_HEIGHT_DP.dp)
                                    .clickable {
                                        options = options.toMutableList().also { it.removeAt(index) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                WaCloseIcon(color = CrmColors.TextSecondary, iconSize = 14.dp)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.width(32.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                DestinationPicker(
                                    value = opt.nextStep,
                                    onValueChange = { v ->
                                        options = options.toMutableList()
                                            .also { it[index] = it[index].copy(nextStep = v) }
                                    },
                                    steps = steps,
                                    label = "Paso destino"
                                )
                            }
                            Spacer(modifier = Modifier.width(32.dp))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(
                        modifier = Modifier
                            .background(CrmColors.PrimarySoft, RoundedCornerShape(999.dp))
                            .border(
                                1.dp, CrmColors.BrandGreen.copy(alpha = 0.35f),
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { options = options + FlowOption("", "") }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "+ Opción", fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, color = CrmColors.PrimaryDark
                        )
                    }
                    if (isMenu) {
                        Spacer(modifier = Modifier.height(14.dp))
                        EditorLabel("Keywords")
                        EditorTextField(value = keywords, onValueChange = { keywords = it })
                        Spacer(modifier = Modifier.height(4.dp))
                        EditorHelp("Si el cliente las escribe, llega a este paso.")
                    } else {
                        Spacer(modifier = Modifier.height(14.dp))
                        EditorLabel("Tu WhatsApp (Admin Tel)")
                        EditorTextField(value = adminNumber, onValueChange = { adminNumber = it })
                        Spacer(modifier = Modifier.height(4.dp))
                        EditorHelp("Los avisos llegan por la app y el panel.")
                    }
                }
            }
            "input" -> EditorSection(iconType = "input", title = "Dato que se Guarda") {
                EditorLabel("Variable a Guardar")
                EditorTextField(value = saveVar, onValueChange = { saveVar = it })
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp("Úsala luego como {{nombre}}.")
                Spacer(modifier = Modifier.height(14.dp))
                EditorLabel("Siguiente Paso Automático")
                DestinationPicker(
                    value = nextStep, onValueChange = { nextStep = it },
                    steps = steps, label = "Escribe para crear nuevo..."
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp("Nombre nuevo = paso nuevo.")
            }
            "espera_catalogo" -> EditorSection(
                iconType = "espera_catalogo", title = "Configuración de Espera"
            ) {
                EditorLabel("Frase EXACTA que debe enviar el cliente para avanzar")
                EditorTextField(
                    value = exactPhrase, onValueChange = { exactPhrase = it },
                    placeholder = "Ej: Sí, quiero confirmar mi pedido.",
                    singleLine = false
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp("Frase exacta. * guarda el dato. Ej: Quiero el *")
                Spacer(modifier = Modifier.height(14.dp))
                EditorLabel("Mensaje de error (Si el cliente escribe otra cosa)")
                EditorTextField(
                    value = errorMessage, onValueChange = { errorMessage = it },
                    placeholder = "\u26A0\uFE0F Por favor, responde con la frase exacta para continuar.",
                    singleLine = false
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp("Si escribe otra cosa.")
                Spacer(modifier = Modifier.height(14.dp))
                EditorLabel("Siguiente Paso (Al recibir la frase correcta)")
                DestinationPicker(
                    value = nextStep, onValueChange = { nextStep = it },
                    steps = steps, label = "Paso destino"
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp("Al escribir la frase correcta.")
            }
            "cita" -> EditorSection(iconType = "cita", title = "Configuración del Agendador") {
                EditorLabel("Duración de cada turno")
                val intervalOptions = listOf(
                    "15" to "Cada 15 minutos",
                    "30" to "Cada 30 minutos",
                    "60" to "Cada 1 hora",
                    "1440" to "Todo el día"
                )
                EditorSelect(
                    selectedLabel = intervalOptions.firstOrNull { it.first == interval }?.second
                        ?: "Cada 30 minutos",
                    options = intervalOptions,
                    selectedValue = interval,
                    onSelect = { interval = it }
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp("Ej: 30 min → 9:00, 9:30, 10:00…")
                Spacer(modifier = Modifier.height(14.dp))
                EditorLabel("Siguiente Paso (Al terminar de agendar)")
                DestinationPicker(
                    value = nextStep, onValueChange = { nextStep = it },
                    steps = steps, label = "Paso destino"
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp("Al quedar agendada.")
            }
            else -> EditorSection(iconType = null, title = "Siguiente Paso") {
                EditorLabel("Siguiente Paso Automático")
                DestinationPicker(
                    value = nextStep, onValueChange = { nextStep = it },
                    steps = steps, label = "Paso destino"
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditorHelp(
                    when (type) {
                        "fin_bot" -> "En este tipo de paso el bot se apaga para el cliente, así que el siguiente paso no se usa."
                        else -> "Al mandar el mensaje, el bot sigue solo a este paso. Si lo dejas vacío, el cliente se queda aquí. Si escribes un nombre nuevo, el paso se crea solo."
                    }
                )
                if (type == "cancelar_cita") {
                    Spacer(modifier = Modifier.height(4.dp))
                    EditorHelp("Cancela su cita y libera el lugar.")
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = cancelCita,
                            onCheckedChange = { cancelCita = it },
                            colors = CheckboxDefaults.colors(checkedColor = CrmColors.BrandGreen)
                        )
                        Text(
                            text = "Al llegar a este paso, cancelar la cita del cliente",
                            fontSize = 14.sp, color = CrmColors.TextPrimary,
                            modifier = Modifier.clickable { cancelCita = !cancelCita }
                        )
                    }
                    EditorHelp("Cancela su cita y libera el lugar.")
                }
            }
        }

        if (error != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = error ?: "", fontSize = 14.sp, color = CrmColors.Danger)
        }

        // 8. Guardar Paso ancho + basura en su caja.
        Spacer(modifier = Modifier.height(25.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).height(46.dp)
                    .background(
                        if (saving) CrmColors.BrandGreen.copy(alpha = 0.55f) else CrmColors.BrandGreen,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable(enabled = !saving) {
                        val validation = BotSections.validateStepEdit(steps, step.id, nameId)
                        if (validation != null) {
                            error = validation
                        } else {
                            error = null
                            onSave(
                                BotSections.FlowStepEdit(
                                    newId = nameId,
                                    type = type,
                                    message = messageField.text,
                                    media = media,
                                    nextStep = nextStep,
                                    options = options,
                                    keywords = keywords,
                                    saveVar = saveVar,
                                    adminNumber = adminNumber,
                                    exactPhrase = exactPhrase,
                                    errorMessage = errorMessage,
                                    cancelCita = cancelCita,
                                    msgDate = msgDateField.text,
                                    msgTime = msgTimeField.text,
                                    citaConfirmText = citaConfirmField.text,
                                    citaConfirmLabel = citaConfirmLabel,
                                    citaChangeLabel = citaChangeLabel,
                                    citaDayButton = citaDayButton,
                                    citaHourButton = citaHourButton,
                                    interval = interval
                                )
                            )
                        }
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WaSaveIcon(color = Color.White, iconSize = 16.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Guardar Paso", fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold, color = Color.White
                )
            }
            Box(
                modifier = Modifier.width(BotSections.V27_EDITOR_DELETE_BOX_DP.dp).height(46.dp)
                    .background(CrmColors.DangerSoft, RoundedCornerShape(10.dp))
                    .border(
                        1.dp, CrmColors.Danger.copy(alpha = 0.35f),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable(enabled = !saving) {
                        val warning = BotSections.deleteStepWarning(step.id)
                        if (warning != null) error = warning else showDeleteConfirm = true
                    },
                contentAlignment = Alignment.Center
            ) {
                WaTrashIcon(color = CrmColors.Danger, iconSize = 18.dp)
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CrmColors.EditorSheetBackground,
            title = {
                Text(
                    text = "¿Eliminar Paso?", fontWeight = FontWeight.Bold,
                    color = CrmColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = "Se eliminará la tarjeta ${step.id}. " +
                        BotSections.deleteStepDetail(steps, step.id, clientCount),
                    fontSize = 14.sp, color = CrmColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.Danger)
                ) {
                    Text(text = "Eliminar de todos modos", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }
}

/** Chips «Insertar dato» con salto de linea como flex-wrap. */
@Composable
private fun VariableChips(variables: List<String>, onInsert: (String) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthDp = maxWidth.value
        // Ancho estimado de cada chip: monoespaciada 12.5 sp
        // (~7.5 dp por caracter) + padding 20 + borde.
        fun chipWidth(name: String): Float = (name.length + 4) * 7.5f + 22f
        val rows = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        var used = 0f
        // La etiqueta «Insertar dato:» va en la primera fila.
        var firstRowExtra = 92f
        for (name in variables) {
            val w = chipWidth(name)
            val limit = maxWidthDp - firstRowExtra
            if (current.isNotEmpty() && used + 6f + w > limit) {
                rows += current
                current = mutableListOf()
                used = 0f
                firstRowExtra = 0f
            }
            if (current.isNotEmpty()) used += 6f
            used += w
            current += name
        }
        if (current.isNotEmpty()) rows += current
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { rowIndex, row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (rowIndex == 0) {
                        Text(
                            text = "Insertar dato:", fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CrmColors.TextSecondary
                        )
                    }
                    row.forEach { name ->
                        Text(
                            text = "{{" + name + "}}",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = CrmColors.PrimaryDark,
                            maxLines = 1,
                            modifier = Modifier
                                .background(CrmColors.PrimarySoft, RoundedCornerShape(999.dp))
                                .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(999.dp))
                                .clickable { onInsert(name) }
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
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
    BackHandler(enabled = selectedId != null) { selectedId = null }

    Scaffold(
        containerColor = CrmColors.GlobalBackground,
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
                    text = "La respuesta más parecida a lo que escriba el cliente es la que contesta.",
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
    // v2.6.0 (Hugo): tarjeta de cita abierta en su sitio, como
    // en Flujo. Cerrada: fecha/hora, nombre, numero y lapicito.
    // Abierta: el lapicito es X y dentro van el estado y los
    // botones. Una sola tarjeta, sin duplicado.
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var newDate by remember { mutableStateOf("") }
    var newTime by remember { mutableStateOf("") }
    // Agendar cita (v2.2.2): el formulario en línea de la v2.2.0
    // estaba al final de la lista. Ahora se abre con el FAB "+" y
    // sale en un diálogo con los mismos campos (fecha, hora,
    // teléfono, nombre, nota) y la misma validación; la tarjeta
    // final de agregar ya no existe: el FAB es la única vía.
    var showCreate by remember { mutableStateOf(false) }
    // v2.6.2: atrás cancela el reagendar abierto, luego cierra la
    // tarjeta; sin tarjeta manda el manejador de sección.
    BackHandler(enabled = rescheduling != null || expandedKey != null) {
        if (rescheduling != null) rescheduling = null
        else expandedKey = null
    }

    Scaffold(
        containerColor = CrmColors.GlobalBackground,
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
            items(upcoming, key = { BotSections.appointmentKey(it) }) { appt ->
                val apptKey = BotSections.appointmentKey(appt)
                val expanded = expandedKey == apptKey
                val toggleExpanded = {
                    expandedKey = if (expanded) null else apptKey
                    if (expanded) rescheduling = null
                }
                SectionCard() {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        // Cabecera: tocarla abre/cierra, como en Flujo.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { toggleExpanded() }
                        ) {
                            Text(
                                text = "${appt.date} · ${appt.time}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = CrmColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            // Un solo control, como en Flujo: lapiz
                            // en reposo, X mientras esta abierta.
                            if (expanded) {
                                WaCloseIcon(
                                    color = CrmColors.TextSecondary, iconSize = 16.dp,
                                    modifier = Modifier.clickable { toggleExpanded() }
                                )
                            } else {
                                WaPencilIcon(
                                    color = CrmColors.TextSecondary, iconSize = 16.dp,
                                    modifier = Modifier.clickable { toggleExpanded() }
                                )
                            }
                        }
                        // Nombre y numero: tocarlos tambien abre.
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .then(if (!expanded) Modifier.clickable { toggleExpanded() } else Modifier)
                        ) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = appt.displayName, fontSize = 15.sp, color = CrmColors.TextPrimary)
                            if (appt.phone.isNotBlank()) {
                                Text(text = appt.phone, fontSize = 13.sp, color = CrmColors.TextSecondary)
                            }
                        }
                        if (expanded) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = BotSections.appointmentStatusText(appt.reminded),
                                fontSize = 13.sp,
                                color = if (appt.reminded) CrmColors.BrandGreen else CrmColors.TextSecondary
                            )
                            if (appt.note.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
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
                                                // La tarjeta sigue abierta
                                                // ya con su fecha nueva.
                                                expandedKey = newDate.trim() + "|" + newTime.trim() + "|" + appt.phone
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
                                // v2.6.0 (Hugo): uno arriba de otro,
                                // a todo el ancho, no lado a lado.
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            rescheduling = appt
                                            newDate = appt.date
                                            newTime = appt.time
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(text = "Cambiar fecha/hora", color = Color.White)
                                    }
                                    Button(
                                        onClick = { onDelete(appt) },
                                        enabled = !sections.saving,
                                        colors = ButtonDefaults.buttonColors(containerColor = CrmColors.ErrorRed),
                                        modifier = Modifier.fillMaxWidth()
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

// ------------------------------------------------ configuración
/**
 * Configuración como escritorio tras v28-v33 y v35 (v2.6.3):
 * Mensajes del sistema agrupado con buscador y conteos, retroceso
 * protagonista dentro de cada sección (píldora oculta, Atrás
 * grande única salida, aterrizaje en el menú al entrar) y oscuro
 * negro. La cabecera móvil NO se modifica en altura ni alineación
 * (Hugo: funciona perfecto; el punto v34 de escritorio no va en
 * la app). Preferencias
 * (Modo Oscuro directo en el menú, Negocio, Horarios con zona
 * horaria arriba y recordatorio al final), Personalización del Bot
 * (Variables solo personalizadas + referencia «Del sistema»,
 * Mensajes del sistema completo), Datos (Respaldo en una tarjeta
 * con contactos adentro), Móvil sin título de grupo (Tu teléfono y
 * Cloudflare) y Contactos donde ya estaba en la app. Sin Descargar
 * APK ni QR de vinculación en la app (no se exponen por diseño) y
 * sin cerrar la sesión de WhatsApp.
 */
@Composable
private fun ConfigGroupTitle(text: String) {
    Text(
        text = text, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        color = CrmColors.TextSecondary,
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun ConfigCard(
    title: String,
    subtitle: String = "",
    content: @Composable () -> Unit
) {
    SectionCard {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            // v2.6.2: sin título repetido cabecera+tarjeta.
            if (title.isNotBlank()) {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
                if (subtitle.isNotBlank()) {
                    Text(text = subtitle, fontSize = 13.sp, color = CrmColors.TextSecondary)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            content()
        }
    }
}

/** Fila etiqueta/valor: nada de textos sueltos sin tarjeta. */
@Composable
private fun ConfigRow(label: String, value: String, valueColor: Color = CrmColors.TextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 14.sp, color = CrmColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(
            text = value, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** URL en su fila: etiqueta arriba, URL completa debajo, una línea. */
@Composable
private fun ConfigUrlRow(label: String, url: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(text = label, fontSize = 14.sp, color = CrmColors.TextSecondary)
        Text(
            text = url, fontSize = 13.sp, color = CrmColors.PrimaryDark,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ConfigSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(text = label, fontSize = 15.sp, color = CrmColors.TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ConfigSaveButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(text = label, color = Color.White)
    }
}

/** Chips de elección única (tema, zona horaria, intentos). */
@Composable
private fun ConfigChoiceChips(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .background(
                        if (isSelected) CrmColors.PrimarySoft else CrmColors.InputBackground,
                        RoundedCornerShape(12.dp)
                    )
                    .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(12.dp))
                    .clickable { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = label, fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) CrmColors.PrimaryDark else CrmColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Text(text = "✓", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CrmColors.PrimaryDark)
                }
            }
        }
    }
}


/** Fila del menu de Configuracion v2.5.5, como escritorio:
 * icono en caja verde suave, titulo, descripcion corta y flecha. */
@Composable
private fun ConfigMenuRow(icon: @Composable () -> Unit, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp)
                .background(CrmColors.PrimarySoft, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) { icon() }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, fontSize = 13.sp, color = CrmColors.TextSecondary)
            }
        }
        Text(text = "›", fontSize = 22.sp, color = CrmColors.TextSecondary)
    }
}

@Composable
private fun ConfigMenuGroup(rows: List<@Composable () -> Unit>) {
    SectionCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
                if (index > 0) Divider(color = CrmColors.Divider, modifier = Modifier.padding(start = 64.dp))
                row()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigScreen(
    sections: SectionsStore,
    botConnected: Boolean?,
    lastConnError: String?,
    themeMode: String = BotSections.THEME_SISTEMA,
    onThemeModeChange: (String) -> Unit = {},
    onRefresh: () -> Unit,
    onSavePatch: (String, String) -> Unit,
    onSaveSystemMessage: (String, String, (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onSaveGlobalErrors: (GlobalErrors, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onRestartTunnel: () -> Unit,
    onSaveCloudflare: (Boolean, String, String, Boolean, Boolean) -> Unit = { _, _, _, _, _ -> },
    onDownloadBackup: (Uri) -> Unit = {},
    onDownloadBackupFile: (String, Uri) -> Unit = { _, _ -> },
    onRestoreBackup: (Uri) -> Unit = {},
    onRestoreLocalBackup: (String) -> Unit = {},
    onExportContacts: (Uri) -> Unit = {},
    onRefreshBackups: () -> Unit = {},
    onUnlink: () -> Unit,
    onOpenContacts: () -> Unit = {},
    onSubsectionOpenChange: (Boolean) -> Unit = {}
) {
    val settings = sections.settings
    val mobile = sections.mobileStatus
    val steps = sections.flowSteps
    var confirmUnlink by remember { mutableStateOf(false) }
    var confirmRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var confirmRestoreLocal by remember { mutableStateOf<String?>(null) }
    var pendingBackupName by remember { mutableStateOf<String?>(null) }
    // v2.6.3 (paridad escritorio v33): pila de Configuración.
    // page null = menú principal; mensajesGroup dentro de Mensajes
    // del sistema (grupo o «errores»). Páginas: negocio, horarios,
    // variables, mensajes, respaldo, movil.
    var nav by remember { mutableStateOf(ConfigNavState()) }
    val configPage = nav.page
    // Campo al que lleva un resultado del buscador de mensajes.
    var mensajesFocusKey by remember { mutableStateOf<String?>(null) }

    // Retroceso protagonista (v33): dentro de una sección la
    // píldora principal se oculta (aviso a MainActivity) y el
    // Atrás grande es la única salida. Al salir de Configuración
    // la píldora vuelve siempre.
    LaunchedEffect(nav) {
        onSubsectionOpenChange(BotSections.configSubsectionOpen(nav))
    }
    DisposableEffect(Unit) {
        onDispose { onSubsectionOpenChange(false) }
    }

    // Atrás baja un nivel cada vez (v2.6.2 + v33): Errores
    // globales -> Validación -> Mensajes -> menú; en el menú
    // manda el regreso de sección de MainActivity (a Chats).
    // Los diálogos de confirmación traen su propio regreso encima.
    BackHandler(enabled = nav.page != null) {
        nav = BotSections.configBack(nav) ?: ConfigNavState()
    }

    // La lista de copias se carga sola al abrir Respaldo (v32),
    // sin botón de actualizar.
    LaunchedEffect(configPage) {
        if (configPage == "respaldo") onRefreshBackups()
    }

    val backupCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument()
    ) { uri -> if (uri != null) onDownloadBackup(uri) }
    val backupFileCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument()
    ) { uri ->
        val name = pendingBackupName
        if (uri != null && name != null) onDownloadBackupFile(name, uri)
        pendingBackupName = null
    }
    val exportCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument()
    ) { uri -> if (uri != null) onExportContacts(uri) }
    val restoreOpenLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) confirmRestoreUri = uri }

    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text("Desvincular este teléfono") },
            text = {
                Text("El bot dejará de hablar con esta app y tendrás que escanear un QR nuevo en Configuración > Móvil del panel de escritorio para volver a vincularla. ¿Seguro?")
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
    val restoreConfirmText = "Esto reemplaza tus datos actuales por los del respaldo. " +
        "Se guardará una copia de seguridad de hoy para poder volver atrás. ¿Continuar?"
    if (confirmRestoreUri != null) {
        AlertDialog(
            onDismissRequest = { confirmRestoreUri = null },
            title = { Text("Cargar respaldo") },
            text = { Text(restoreConfirmText) },
            confirmButton = {
                TextButton(onClick = {
                    val uri = confirmRestoreUri
                    confirmRestoreUri = null
                    if (uri != null) onRestoreBackup(uri)
                }) { Text("Restaurar", color = CrmColors.ErrorRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreUri = null }) {
                    Text("Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }
    if (confirmRestoreLocal != null) {
        AlertDialog(
            onDismissRequest = { confirmRestoreLocal = null },
            title = { Text("Restaurar copia") },
            text = { Text(restoreConfirmText) },
            confirmButton = {
                TextButton(onClick = {
                    val name = confirmRestoreLocal
                    confirmRestoreLocal = null
                    if (name != null) onRestoreLocalBackup(name)
                }) { Text("Restaurar", color = CrmColors.ErrorRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreLocal = null }) {
                    Text("Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }

    Scaffold(containerColor = CrmColors.GlobalBackground, topBar = {
        SectionTopBar(
            title = when {
                nav.mensajesGroup == "errores" -> "Errores globales"
                nav.mensajesGroup != null ->
                    sections.systemMessages?.groups
                        ?.firstOrNull { it.id == nav.mensajesGroup }?.title
                        ?: "Mensajes del sistema"
                configPage == "negocio" -> "Información del Negocio"
                configPage == "horarios" -> "Horarios de Atención"
                configPage == "variables" -> "Variables Dinámicas"
                configPage == "mensajes" -> "Mensajes del sistema"
                configPage == "respaldo" -> "Respaldo y Restauración"
                configPage == "movil" -> "Móvil"
                else -> "Configuración"
            },
            onRefresh = onRefresh,
            onBack = if (nav.page != null) {
                { nav = BotSections.configBack(nav) ?: ConfigNavState() }
            } else null,
            bigBack = nav.page != null
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp)
        ) {
            item {
                SectionStateLine(
                    loading = sections.settingsLoading,
                    error = sections.settingsError,
                    emptyText = "",
                    isEmpty = settings == null
                )

                // Menú como escritorio v32: Preferencias,
                // Personalización del Bot y Datos; Móvil sin título
                // de grupo y Contactos donde ya estaba en la app.
                if (configPage == null) {
                    ConfigGroupTitle("PREFERENCIAS")
                    ConfigMenuGroup(listOf(
                        {
                            // Modo Oscuro directo en el menú, sin
                            // pantalla Sistema y Apariencia y sin
                            // prometer notificaciones.
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(38.dp)
                                        .background(CrmColors.PrimarySoft, RoundedCornerShape(11.dp)),
                                    contentAlignment = Alignment.Center
                                ) { WaPhoneIcon(CrmColors.PrimaryDark, 20.dp) }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Modo Oscuro", fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp, color = CrmColors.TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = BotSections.darkModeSwitchChecked(
                                        themeMode, isSystemInDarkTheme()
                                    ),
                                    onCheckedChange = { checked ->
                                        onThemeModeChange(
                                            BotSections.themeModeForDarkSwitch(checked)
                                        )
                                    }
                                )
                            }
                        },
                        { ConfigMenuRow({ WaShopIcon(CrmColors.PrimaryDark, 20.dp) }, "Información del Negocio", "Nombre, asesor y ubicación") { nav = ConfigNavState(page = "negocio") } },
                        { ConfigMenuRow({ WaCalendarIcon(CrmColors.PrimaryDark, 20.dp) }, "Horarios de Atención", "Días, horas, zona horaria y recordatorio") { nav = ConfigNavState(page = "horarios") } }
                    ))
                    ConfigGroupTitle("PERSONALIZACIÓN DEL BOT")
                    ConfigMenuGroup(listOf(
                        { ConfigMenuRow({ WaEditSquareIcon(CrmColors.PrimaryDark, 20.dp) }, "Variables Dinámicas", "Datos que el bot usa en sus mensajes") { nav = ConfigNavState(page = "variables") } },
                        { ConfigMenuRow({ WaBoltIcon(CrmColors.PrimaryDark, 20.dp) }, "Mensajes del sistema", "Textos automáticos que recibe el cliente") { nav = ConfigNavState(page = "mensajes") } }
                    ))
                    ConfigGroupTitle("DATOS")
                    ConfigMenuGroup(listOf(
                        { ConfigMenuRow({ WaDocIcon(CrmColors.PrimaryDark, 20.dp) }, "Respaldo y Restauración", "Respaldo, restauración y contactos") { nav = ConfigNavState(page = "respaldo") } }
                    ))
                    ConfigMenuGroup(listOf(
                        { ConfigMenuRow({ WaPhoneIcon(CrmColors.PrimaryDark, 20.dp) }, "Móvil", "Cloudflare y este teléfono") { nav = ConfigNavState(page = "movil") } }
                    ))
                    // Contactos se queda aquí, como ya estaba en la app.
                    SectionCard(onClick = onOpenContacts) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(38.dp)
                                    .background(CrmColors.PrimarySoft, RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) { StepTypeIcon(type = "filtro", color = CrmColors.PrimaryDark, iconSize = 20.dp) }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Contactos", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CrmColors.TextPrimary)
                                Text(text = "Contactos guardados del bot", fontSize = 13.sp, color = CrmColors.TextSecondary)
                            }
                            Text(text = "›", fontSize = 20.sp, color = CrmColors.TextSecondary)
                        }
                    }
                }

                if (settings != null) {
                    if (configPage == "negocio") {
                        ConfigCard("") {
                            var businessName by remember(settings) { mutableStateOf(settings.businessName) }
                            var advisorName by remember(settings) { mutableStateOf(settings.advisorName) }
                            var address by remember(settings) { mutableStateOf(settings.address) }
                            SectionTextField(value = businessName, onValueChange = { businessName = it }, label = "Nombre del Negocio {{negocio}}")
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(value = advisorName, onValueChange = { advisorName = it }, label = "Asesor / Vendedor {{asesor}}")
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(value = address, onValueChange = { address = it }, label = "Ubicación / Sucursal {{ubicacion}}", singleLine = false)
                            Spacer(modifier = Modifier.height(10.dp))
                            ConfigSaveButton("Guardar negocio", !sections.saving) {
                                onSavePatch(
                                    BotSections.buildSettingsPatchBody(
                                        settings.timezone, settings.scheduleActive,
                                        businessName, advisorName, address
                                    ),
                                    "Negocio guardado"
                                )
                            }
                        }
                    }

                    if (configPage == "horarios") {
                        // Zona horaria arriba, donde importa la hora.
                        ConfigCard("") {
                            Text(text = "Zona Horaria", fontSize = 15.sp, color = CrmColors.TextPrimary)
                            Spacer(modifier = Modifier.height(6.dp))
                            var timezone by remember(settings) { mutableStateOf(settings.timezone) }
                            ConfigChoiceChips(
                                options = BotSections.TIMEZONES,
                                selected = timezone,
                                onSelect = { timezone = it }
                            )
                            if (BotSections.TIMEZONES.none { it.first == settings.timezone }) {
                                Spacer(modifier = Modifier.height(6.dp))
                                ConfigRow("Guardada", settings.timezone)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            ConfigSaveButton("Guardar zona horaria", timezone != settings.timezone && !sections.saving) {
                                onSavePatch(
                                    BotSections.buildSettingsPatchBody(
                                        timezone, settings.scheduleActive,
                                        settings.businessName, settings.advisorName, settings.address
                                    ),
                                    "Zona horaria guardada"
                                )
                            }
                        }
                        ConfigCard("") {
                            var days by remember(settings) { mutableStateOf(settings.scheduleDays) }
                            val dayNames = BotSections.SCHEDULE_DAYS.toMap()
                            days.forEachIndexed { index, day ->
                                if (index > 0) {
                                    Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 8.dp))
                                }
                                ConfigSwitchRow(dayNames[day.day] ?: "Día ${day.day}", day.active) { active ->
                                    days = days.map { if (it.day == day.day) it.copy(active = active) else it }
                                }
                                if (day.active) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            SectionTextField(
                                                value = day.start,
                                                onValueChange = { v ->
                                                    days = days.map { if (it.day == day.day) it.copy(start = v) else it }
                                                },
                                                label = "Apertura"
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            SectionTextField(
                                                value = day.end,
                                                onValueChange = { v ->
                                                    days = days.map { if (it.day == day.day) it.copy(end = v) else it }
                                                },
                                                label = "Cierre"
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    SectionTextField(
                                        value = day.offlineMessage,
                                        onValueChange = { v ->
                                            days = days.map { if (it.day == day.day) it.copy(offlineMessage = v) else it }
                                        },
                                        label = "Mensaje de ausencia (solo este día)",
                                        singleLine = false
                                    )
                                    Text(
                                        text = "Si lo dejas en blanco, se usa el general de Mensajes del sistema → Fuera de horario.",
                                        fontSize = 13.sp, color = CrmColors.TextSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            val hoursOk = days.filter { it.active }
                                .all { BotSections.isValidTime(it.start) && BotSections.isValidTime(it.end) }
                            if (!hoursOk) {
                                Text(
                                    text = "Horas en formato HH:MM, p. ej. 09:00.",
                                    fontSize = 13.sp, color = CrmColors.ErrorRed
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            ConfigSaveButton("Guardar horarios", hoursOk && !sections.saving) {
                                onSavePatch(BotSections.buildSchedulePatchBody(days), "Horarios guardados")
                            }
                        }
                        // Recordatorio automático al final de Horarios,
                        // ya no sección aparte.
                        ConfigCard("Recordatorio automático") {
                            var schActive by remember(settings) { mutableStateOf(settings.schedulerActive) }
                            var schTime by remember(settings) {
                                mutableStateOf(settings.schedulerTime.ifEmpty { "09:00" })
                            }
                            var schStep by remember(settings) { mutableStateOf(settings.schedulerTargetStep) }
                            var schReactivate by remember(settings) {
                                mutableStateOf(settings.schedulerReactivateBot)
                            }
                            ConfigSwitchRow("Recordatorio activo", schActive) { schActive = it }
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(
                                value = schTime,
                                onValueChange = { schTime = it },
                                label = "Hora de envío (HH:MM)"
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            DestinationPicker(
                                value = schStep,
                                onValueChange = { schStep = it },
                                steps = steps,
                                label = "Mover a"
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            ConfigSwitchRow("Reactivar bot con el recordatorio", schReactivate) {
                                schReactivate = it
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            val schOk = !schActive ||
                                (BotSections.isValidTime(schTime) && schStep.isNotBlank())
                            ConfigSaveButton("Guardar recordatorio", schOk && !sections.saving) {
                                onSavePatch(
                                    BotSections.buildSchedulerPatchBody(
                                        schActive, schTime, schStep, schReactivate
                                    ),
                                    "Recordatorio guardado"
                                )
                            }
                        }
                    }

                    if (configPage == "variables") {
                        Text(
                            text = "Textos reutilizables en tu flujo.",
                            fontSize = 13.sp, color = CrmColors.TextSecondary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        // Solo personalizadas con tarjeta; las de
                        // negocio se editan en su pantalla y ya no se
                        // repiten aquí.
                        val editable = settings.customVars.filter {
                            !it.system && it.key !in BotSections.BUSINESS_VAR_KEYS
                        }
                        var vars by remember(settings) { mutableStateOf(editable) }
                        var newKey by remember { mutableStateOf("") }
                        var newValue by remember { mutableStateOf("") }
                        if (vars.isEmpty()) {
                            Text(
                                text = "Sin variables personalizadas. Crea una abajo.",
                                fontSize = 14.sp, color = CrmColors.TextSecondary
                            )
                        }
                        vars.forEach { v ->
                            ConfigCard("") {
                                Text(
                                    text = "{{${v.key}}}", fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold, color = CrmColors.PrimaryDark
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                SectionTextField(
                                    value = v.desc,
                                    onValueChange = { desc ->
                                        vars = vars.map { if (it.key == v.key) it.copy(desc = desc) else it }
                                    },
                                    label = "¿Para qué sirve?"
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                SectionTextField(
                                    value = v.value,
                                    onValueChange = { value ->
                                        vars = vars.map { if (it.key == v.key) it.copy(value = value) else it }
                                    },
                                    label = "Valor de la variable",
                                    singleLine = false
                                )
                            }
                        }
                        ConfigCard("Nueva variable") {
                            SectionTextField(value = newKey, onValueChange = { newKey = it }, label = "Nombre (p. ej. catalogo)")
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(value = newValue, onValueChange = { newValue = it }, label = "Valor", singleLine = false)
                            Spacer(modifier = Modifier.height(10.dp))
                            val newKeyNorm = BotSections.normalizeVarKey(newKey)
                            ConfigSaveButton("Guardar variables", !sections.saving) {
                                val all = if (newKeyNorm.isNotEmpty()) {
                                    vars.filter { it.key != newKeyNorm } +
                                        CustomVar(newKeyNorm, newValue, "", false)
                                } else vars
                                onSavePatch(BotSections.buildCustomVarsPatchBody(all), "Variables guardadas")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Borrar una variable no se puede desde la app: el bot fusiona los ajustes y no quita claves.",
                                fontSize = 13.sp, color = CrmColors.TextSecondary
                            )
                        }
                        ConfigGroupTitle("DEL SISTEMA")
                        ConfigCard("") {
                            BotSections.SYSTEM_VAR_REFERENCE.forEachIndexed { index, (key, desc) ->
                                if (index > 0) {
                                    Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 6.dp))
                                }
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "{{$key}}", fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold, color = CrmColors.PrimaryDark,
                                        modifier = Modifier.weight(0.42f)
                                    )
                                    Text(
                                        text = desc, fontSize = 13.sp,
                                        color = CrmColors.TextSecondary,
                                        modifier = Modifier.weight(0.58f)
                                    )
                                }
                            }
                        }
                    }

                    if (configPage == "mensajes") {
                        SystemMessagesSection(
                            sections = sections,
                            steps = steps,
                            openGroup = nav.mensajesGroup,
                            focusKey = mensajesFocusKey,
                            onOpenGroup = { groupId, fieldKey ->
                                mensajesFocusKey = fieldKey
                                nav = ConfigNavState(
                                    page = "mensajes",
                                    mensajesGroup = groupId
                                )
                            },
                            onFocusConsumed = { mensajesFocusKey = null },
                            onSaveSystemMessage = onSaveSystemMessage,
                            onSaveGlobalErrors = onSaveGlobalErrors
                        )
                    }

                    if (configPage == "respaldo") {
                        // Una sola tarjeta: descargar/cargar, copias
                        // automáticas y contactos adentro.
                        ConfigCard("") {
                            ConfigSaveButton("Descargar crm.db", !sections.saving) {
                                backupCreateLauncher.launch("crm.db")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            ConfigSaveButton("Cargar crm.db", !sections.saving) {
                                restoreOpenLauncher.launch(arrayOf("*/*"))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Al cargar se revisa el archivo y se guarda copia de tus datos actuales antes de reemplazar. No incluye la sesión de WhatsApp.",
                                fontSize = 13.sp, color = CrmColors.TextSecondary
                            )
                            Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 12.dp))
                            Text(
                                text = "Copias automáticas", fontSize = 15.sp,
                                fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary
                            )
                            Text(
                                text = "Copia diaria automática. Se conservan 14.",
                                fontSize = 13.sp, color = CrmColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (sections.backups.isEmpty()) {
                                Text(
                                    text = if (sections.backupsLoaded) {
                                        "Todavía no hay copias automáticas. La primera se guarda al arrancar el bot."
                                    } else {
                                        "Cargando copias…"
                                    },
                                    fontSize = 13.sp, color = CrmColors.TextSecondary
                                )
                            }
                            sections.backups.forEach { backup ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Text(
                                        text = backup.name, fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    val kb = maxOf(1L, backup.sizeBytes / 1024)
                                    Text(
                                        text = "$kb KB" +
                                            if (backup.kind == "antes-de-restaurar") " · antes de restaurar" else "",
                                        fontSize = 12.sp, color = CrmColors.TextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Descargar", fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold, color = CrmColors.PrimaryDark,
                                            modifier = Modifier
                                                .background(CrmColors.PrimarySoft, RoundedCornerShape(999.dp))
                                                .clickable(enabled = !sections.saving) {
                                                    pendingBackupName = backup.name
                                                    backupFileCreateLauncher.launch(backup.name)
                                                }
                                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                        Text(
                                            text = "Restaurar", fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold, color = CrmColors.ErrorRed,
                                            modifier = Modifier
                                                .background(CrmColors.PrimarySoft, RoundedCornerShape(999.dp))
                                                .clickable(enabled = !sections.saving) {
                                                    confirmRestoreLocal = backup.name
                                                }
                                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                            Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 12.dp))
                            Text(
                                text = "Contactos", fontSize = 15.sp,
                                fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            ConfigSaveButton("Descargar contactos.xlsx", !sections.saving) {
                                exportCreateLauncher.launch("contactos.xlsx")
                            }
                        }
                    }
                }

                if (configPage == "movil") {
                    // Tu teléfono: vinculación de este teléfono. En
                    // la app no van Descargar APK ni generar el QR
                    // de vinculación (no se exponen por diseño); eso
                    // se hace en el panel de escritorio.
                    ConfigCard("Tu teléfono") {
                        ConfigRow(
                            "Bot de WhatsApp",
                            when (botConnected) {
                                true -> "Conectado"
                                false -> "Desconectado"
                                null -> "Sin comprobar"
                            },
                            valueColor = if (botConnected == true) CrmColors.PrimaryDark else CrmColors.ErrorRed
                        )
                        if (botConnected == false) {
                            Text(
                                text = "Escanea su QR en la lista de chats para conectarlo.",
                                fontSize = 13.sp, color = CrmColors.TextSecondary
                            )
                        }
                        ConfigRow("Dispositivos vinculados", if (mobile?.linked == true) "1/1" else "0/1")
                        ConfigRow(
                            "Registro de conexión",
                            if (lastConnError == null) "Sin fallos" else "Con fallo"
                        )
                        if (lastConnError != null) {
                            Text(
                                text = lastConnError, fontSize = 13.sp, color = CrmColors.ErrorRed
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Descargar la APK y generar el QR de vinculación se hace en el panel de escritorio. Desvincular no cierra la sesión de WhatsApp del bot.",
                            fontSize = 13.sp, color = CrmColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { confirmUnlink = true },
                            enabled = !sections.saving,
                            colors = ButtonDefaults.buttonColors(containerColor = CrmColors.ErrorRed),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(text = "Desvincular este teléfono", color = Color.White)
                        }
                    }
                    // Cloudflare: una sola tarjeta con estado honesto,
                    // URL con Copiar, un solo Guardar inteligente,
                    // interruptor, ruta, reiniciar y nota del token.
                    if (settings != null) {
                        ConfigCard("Cloudflare") {
                            val knownUrl = remember(settings, mobile) {
                                (mobile?.publicUrl?.ifBlank { null }
                                    ?: settings.mobilePublicUrl)
                            }
                            var publicUrlInput by remember(settings, mobile) {
                                mutableStateOf(knownUrl)
                            }
                            val knownAuto = mobile?.tunnelAuto ?: settings.mobileTunnelAuto
                            var tunnelAuto by remember(settings, mobile) {
                                mutableStateOf(knownAuto)
                            }
                            val knownPath = mobile?.tunnelPath?.ifBlank { null }
                                ?: settings.mobileTunnelPath
                            var tunnelPath by remember(settings, mobile) {
                                mutableStateOf(knownPath)
                            }
                            var copied by remember { mutableStateOf(false) }
                            var cloudflareStatus by remember { mutableStateOf("") }
                            LaunchedEffect(copied) {
                                if (copied) {
                                    delay(2000)
                                    copied = false
                                }
                            }
                            val tunnelState = mobile?.tunnelState ?: ""
                            Text(
                                text = BotSections.tunnelStatusText(
                                    tunnelState, mobile?.tunnelError ?: ""
                                ),
                                fontSize = 13.sp,
                                color = if (tunnelState == "running") {
                                    CrmColors.PrimaryDark
                                } else if (tunnelState == "failed" || tunnelState == "error") {
                                    CrmColors.ErrorRed
                                } else CrmColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(
                                value = publicUrlInput,
                                onValueChange = { publicUrlInput = it },
                                label = "URL pública (https://…)"
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val clipboard = LocalClipboardManager.current
                            val canCopy = BotSections.canCopyPublicUrl(publicUrlInput, mobile)
                            Button(
                                onClick = {
                                    val active = BotSections.activePublicUrl(mobile)
                                    if (active.isNotEmpty()) {
                                        clipboard.setText(AnnotatedString(active))
                                        copied = true
                                        cloudflareStatus = "URL copiada."
                                    }
                                },
                                enabled = canCopy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrmColors.PrimarySoft
                                ),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (copied) "Copiada" else "Copiar",
                                    color = CrmColors.PrimaryDark
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (mobile?.publicUrlSource == "manual") {
                                    "URL pegada a mano: el túnel automático no la pisa. Enciende el automático y guarda para que vuelva a actualizarla solo."
                                } else {
                                    "La app se conecta a esta dirección. Cambia en cada reinicio: genera un QR nuevo en el panel de escritorio."
                                },
                                fontSize = 13.sp, color = CrmColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            ConfigSwitchRow("Levantar el túnel solo al arrancar el bot", tunnelAuto) {
                                tunnelAuto = it
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionTextField(
                                value = tunnelPath,
                                onValueChange = { tunnelPath = it },
                                label = "Ruta de cloudflared.exe"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ConfigSaveButton("Guardar", !sections.saving) {
                                    val plan = BotSections.cloudflareSavePlan(
                                        fieldUrl = publicUrlInput,
                                        knownUrl = knownUrl,
                                        auto = tunnelAuto,
                                        knownAuto = knownAuto,
                                        path = tunnelPath,
                                        knownPath = knownPath
                                    )
                                    if (!plan.hasChanges) {
                                        cloudflareStatus = "Sin cambios."
                                    } else {
                                        cloudflareStatus = ""
                                        onSaveCloudflare(
                                            tunnelAuto, tunnelPath,
                                            publicUrlInput.trim(),
                                            plan.saveTunnel, plan.saveUrlAsManual
                                        )
                                    }
                                }
                                Button(
                                    onClick = onRestartTunnel,
                                    enabled = !sections.saving && tunnelAuto,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CrmColors.PrimarySoft
                                    ),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(text = "Reiniciar túnel", color = CrmColors.PrimaryDark)
                                }
                            }
                            if (cloudflareStatus.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = cloudflareStatus, fontSize = 13.sp,
                                    color = CrmColors.PrimaryDark
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Token del panel: el valor de API_TOKEN en tu archivo .env. No lo compartas.",
                                fontSize = 13.sp, color = CrmColors.TextSecondary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

/**
 * Mensajes del sistema agrupado (v2.6.3, paridad escritorio v33):
 * abre con buscador y los cuatro grupos como filas del menú de
 * Configuración con conteo total/editados; clic abre SOLO ese
 * grupo, editados primero, marca «Editado» y botón «Original»;
 * el buscador filtra entre todos los grupos y el resultado lleva
 * al mensaje; Errores globales es entrada propia en Validación,
 * cerrada por defecto. Vacío = texto de siempre en gris,
 * variables {hora}/{fecha} visibles. Guardar no saca de la
 * pantalla.
 */
@Composable
private fun SystemMessagesSection(
    sections: SectionsStore,
    steps: List<FlowStep>,
    openGroup: String?,
    focusKey: String?,
    onOpenGroup: (String, String?) -> Unit,
    onFocusConsumed: () -> Unit,
    onSaveSystemMessage: (String, String, (Boolean) -> Unit) -> Unit,
    onSaveGlobalErrors: (GlobalErrors, (Boolean) -> Unit) -> Unit
) {
    val data = sections.systemMessages
    var status by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    // Atrás con búsqueda en la entrada de mensajes limpia primero
    // (como los demás buscadores); dentro de un grupo manda la
    // pila de Configuración y regresa a esta entrada.
    BackHandler(enabled = query.isNotEmpty() && openGroup == null) { query = "" }
    SectionStateLine(
        loading = sections.systemMessagesLoading,
        error = sections.systemMessagesError,
        emptyText = "No se pudieron cargar los mensajes del sistema.",
        isEmpty = data == null
    )
    if (data == null) return

    if (openGroup == null) {
        // Buscador entre todos los grupos (píldora, como v33).
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                .background(CrmColors.CardBackground, RoundedCornerShape(999.dp))
                .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WaSearchIcon(CrmColors.TextSecondary, iconSize = 18.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Buscar mensaje…", fontSize = 15.sp,
                        color = CrmColors.TextSecondary
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, color = CrmColors.TextPrimary),
                    cursorBrush = SolidColor(CrmColors.BrandGreen),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                WaCloseIcon(
                    CrmColors.TextSecondary, iconSize = 18.dp,
                    modifier = Modifier.clickable { query = "" }
                )
            }
        }
        if (status.isNotBlank()) {
            Text(
                text = status, fontSize = 13.sp, color = CrmColors.PrimaryDark,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
            )
        }
        val hits = remember(data, query) {
            BotSections.searchSystemMessages(data, query)
        }
        if (query.isBlank()) {
            // Cuatro grupos como filas del menú principal, con
            // «14 mensajes · 1 editados» o «sin cambios».
            ConfigMenuGroup(data.groups.map { group ->
                {
                    ConfigMenuRow(
                        icon = { SystemMessageGroupIcon(group.id) },
                        title = group.title,
                        subtitle = BotSections.systemMessageGroupSubtitle(
                            group, data.values
                        )
                    ) { onOpenGroup(group.id, null) }
                }
            })
        } else if (hits.isEmpty()) {
            Text(
                text = "Sin mensajes que coincidan.", fontSize = 14.sp,
                color = CrmColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp)
            )
        } else {
            ConfigMenuGroup(hits.map { hit ->
                {
                    ConfigMenuRow(
                        icon = { SystemMessageGroupIcon(hit.group.id) },
                        title = hit.field.label,
                        subtitle = hit.group.title +
                            if (hit.edited) " · Editado" else ""
                    ) { onOpenGroup(hit.group.id, hit.field.key) }
                }
            })
        }
        return
    }

    if (openGroup == "errores") {
        GlobalErrorsCard(
            initial = data.globalErrors ?: GlobalErrors(
                active = true,
                menu = ErrorRule(3, "", "", "", ""),
                name = ErrorRule(3, "", "", "", ""),
                date = ErrorRule(3, "", "", "", ""),
                mediaAudio = "", mediaImage = ""
            ),
            steps = steps,
            saving = sections.saving,
            onSave = { ge ->
                onSaveGlobalErrors(ge) { ok ->
                    status = if (ok) "Guardado" else "No se pudo guardar"
                }
            }
        )
        if (status.isNotBlank()) {
            Text(
                text = status, fontSize = 13.sp, color = CrmColors.PrimaryDark,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
            )
        }
        return
    }

    val group = data.groups.firstOrNull { it.id == openGroup } ?: return
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Vacío = texto de siempre.",
            fontSize = 13.sp, color = CrmColors.TextSecondary,
            modifier = Modifier.weight(1f)
        )
        if (status.isNotBlank()) {
            Text(text = status, fontSize = 13.sp, color = CrmColors.PrimaryDark)
        }
    }
    if (group.id == "validacion") {
        // Errores globales: entrada propia, cerrada por defecto.
        ConfigMenuGroup(listOf({
            ConfigMenuRow(
                icon = {
                    StepTypeIcon(
                        type = "filtro", color = CrmColors.PrimaryDark,
                        iconSize = 20.dp
                    )
                },
                title = "Errores globales",
                subtitle = "Límite, mover a y mensajes de 2º/3er error"
            ) { onOpenGroup("errores", null) }
        }))
    }
    // Editados primero al entrar; el orden no se mueve bajo Hugo
    // mientras edita (escritorio ordena al pintar el grupo).
    val orderedFields = remember(group.id, group.fields) {
        BotSections.systemMessageFieldsEditedFirst(group, data.values)
    }
    ConfigCard("") {
        orderedFields.forEachIndexed { index, field ->
            if (index > 0) {
                Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
            }
            SystemMessageFieldEditor(
                field = field,
                defaultText = data.defaults[field.key] ?: "",
                savedValue = data.values[field.key] ?: "",
                highlighted = focusKey == field.key,
                onFocusConsumed = onFocusConsumed,
                onSave = { value ->
                    onSaveSystemMessage(field.key, value) { ok ->
                        status = if (ok) "Guardado" else "No se pudo guardar"
                    }
                }
            )
        }
    }
}

/** Icono de cada grupo, como SYSMSG_GROUP_META de escritorio. */
@Composable
private fun SystemMessageGroupIcon(groupId: String) {
    when (groupId) {
        "agenda" -> WaCalendarIcon(CrmColors.PrimaryDark, 20.dp)
        "botones" -> WaMenuListIcon(CrmColors.PrimaryDark, iconSize = 20.dp)
        "sistema" -> WaPhoneIcon(CrmColors.PrimaryDark, 20.dp)
        else -> StepTypeIcon(
            type = "filtro", color = CrmColors.PrimaryDark, iconSize = 20.dp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SystemMessageFieldEditor(
    field: SystemMessageField,
    defaultText: String,
    savedValue: String,
    highlighted: Boolean = false,
    onFocusConsumed: () -> Unit = {},
    onSave: (String) -> Unit
) {
    var value by remember(field.key, savedValue) { mutableStateOf(savedValue) }
    var lastSaved by remember(field.key, savedValue) { mutableStateOf(savedValue) }
    // Resultado del buscador (v33): lleva al mensaje, lo resalta
    // un momento y le da el foco, como escritorio.
    val focusRequester = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    var flash by remember(field.key) { mutableStateOf(false) }
    LaunchedEffect(highlighted) {
        if (highlighted) {
            flash = true
            bringIntoView.bringIntoView()
            delay(350)
            focusRequester.requestFocus()
            delay(1250)
            flash = false
            onFocusConsumed()
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .background(
                if (flash) CrmColors.PrimarySoft else Color.Transparent,
                RoundedCornerShape(12.dp)
            )
            .padding(if (flash) 8.dp else 0.dp)
    ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = field.label, fontSize = 14.sp, color = CrmColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (value.isNotBlank()) {
            // Marca «Editado» y botón «Original» (v33): Original
            // vacía el campo y guarda vacío = texto de siempre.
            Text(
                text = "Editado", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                color = CrmColors.PrimaryDark,
                modifier = Modifier
                    .background(CrmColors.PrimarySoft, RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Original", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                color = CrmColors.TextSecondary,
                modifier = Modifier
                    .border(1.dp, CrmColors.CardBorder, RoundedCornerShape(999.dp))
                    .clickable {
                        value = ""
                        lastSaved = ""
                        onSave("")
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
    if (field.vars.isNotEmpty()) {
        Text(
            text = field.vars.joinToString("  ") { "{$it}" },
            fontSize = 12.sp, color = CrmColors.PrimaryDark
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    TextField(
        value = value,
        onValueChange = { value = it },
        placeholder = {
            Text(text = defaultText, color = CrmColors.TextSecondary, fontSize = 14.sp)
        },
        singleLine = false,
        shape = RoundedCornerShape(BotSections.V27_INPUT_RADIUS_DP.dp),
        colors = TextFieldDefaults.textFieldColors(
            containerColor = CrmColors.InputBackground,
            focusedIndicatorColor = CrmColors.BrandGreen,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
            .onFocusChanged { state ->
                if (!state.isFocused && value.trim() != lastSaved.trim()) {
                    lastSaved = value.trim()
                    onSave(value)
                }
            }
    )
    if (field.hint.isNotBlank()) {
        Text(text = field.hint, fontSize = 12.sp, color = CrmColors.TextSecondary)
    }
    }
}

@Composable
private fun GlobalErrorsCard(
    initial: GlobalErrors,
    steps: List<FlowStep>,
    saving: Boolean,
    onSave: (GlobalErrors) -> Unit
) {
    var ge by remember(initial) { mutableStateOf(initial) }
    // Se abre solo si ya había textos de 2º/3er error (v32).
    var advancedOpen by remember(initial) {
        mutableStateOf(
            listOf(initial.menu, initial.name, initial.date)
                .any { it.err2.isNotBlank() || it.err3.isNotBlank() }
        )
    }
    ConfigCard("") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Errores globales", fontSize = 15.sp,
                fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = ge.active, onCheckedChange = { ge = ge.copy(active = it) })
        }
        val blocks = listOf(
            Triple("Menú", ge.menu) { rule: ErrorRule -> ge = ge.copy(menu = rule) },
            Triple("Nombre", ge.name) { rule: ErrorRule -> ge = ge.copy(name = rule) },
            Triple("Fecha", ge.date) { rule: ErrorRule -> ge = ge.copy(date = rule) }
        )
        blocks.forEach { (name, rule, onChange) ->
            Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
            Text(
                text = "$name: límite y mover a",
                fontSize = 14.sp, color = CrmColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "1 intento", 2 to "2 intentos", 3 to "3 intentos")
                    .forEach { (tries, label) ->
                        val selected = rule.tries.coerceIn(1, 3) == tries
                        Text(
                            text = label, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else CrmColors.PrimaryDark,
                            modifier = Modifier
                                .background(
                                    if (selected) CrmColors.BrandGreen else CrmColors.PrimarySoft,
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable { onChange(rule.copy(tries = tries)) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
            }
            Spacer(modifier = Modifier.height(8.dp))
            DestinationPicker(
                value = rule.fallback,
                onValueChange = { onChange(rule.copy(fallback = it)) },
                steps = steps,
                label = "Mover a"
            )
        }
        Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clickable { advancedOpen = !advancedOpen }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Mensajes de 2º y 3er error", fontSize = 14.sp,
                color = CrmColors.TextPrimary, modifier = Modifier.weight(1f)
            )
            Text(
                text = if (advancedOpen) "▴" else "▾",
                fontSize = 14.sp, color = CrmColors.TextSecondary
            )
        }
        if (advancedOpen) {
            val advBlocks = listOf(
                Triple("Menú", ge.menu) { rule: ErrorRule -> ge = ge.copy(menu = rule) },
                Triple("Nombre", ge.name) { rule: ErrorRule -> ge = ge.copy(name = rule) },
                Triple("Fecha", ge.date) { rule: ErrorRule -> ge = ge.copy(date = rule) }
            )
            advBlocks.forEach { (name, rule, onChange) ->
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(
                    value = rule.err2,
                    onValueChange = { onChange(rule.copy(err2 = it)) },
                    label = "$name: 2º error", singleLine = false
                )
                Spacer(modifier = Modifier.height(8.dp))
                SectionTextField(
                    value = rule.err3,
                    onValueChange = { onChange(rule.copy(err3 = it)) },
                    label = "$name: 3er error", singleLine = false
                )
            }
            Text(
                text = "Vacío = mensaje principal.",
                fontSize = 12.sp, color = CrmColors.TextSecondary
            )
        }
        Divider(color = CrmColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
        SectionTextField(
            value = ge.mediaAudio,
            onValueChange = { ge = ge.copy(mediaAudio = it) },
            label = "Audio / nota de voz", singleLine = false
        )
        Spacer(modifier = Modifier.height(8.dp))
        SectionTextField(
            value = ge.mediaImage,
            onValueChange = { ge = ge.copy(mediaImage = it) },
            label = "Imagen / video sin texto", singleLine = false
        )
        Text(
            text = "Vacío = silencio.",
            fontSize = 12.sp, color = CrmColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        ConfigSaveButton("Guardar errores globales", !saving) { onSave(ge) }
    }
}

// ------------------------------------------------ contactos (v2.5.0)
/**
 * Contactos guardados del bot, nativo (paridad v27): buscar, crear
 * (upsert POST /api/contacts/update, como saveNewContact), borrar
 * (POST /api/contacts/delete, como executeDelete) y tocar un
 * contacto abre su chat sin enviar nada. Vive en Configuración
 * para no romper la píldora de 5 secciones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    contacts: List<SavedContact>,
    saving: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenChat: (SavedContact) -> Unit,
    onCreate: (String, String, Boolean) -> Unit,
    onDelete: (SavedContact) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<SavedContact?>(null) }
    val visible = remember(contacts, query) { ChatMedia.filterContacts(contacts, query, Int.MAX_VALUE) }
    BackHandler {
        if (query.isNotEmpty()) query = "" else onBack()
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var enable by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(text = "Nuevo contacto", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
            text = {
                Column {
                    SectionTextField(value = name, onValueChange = { name = it }, label = "Nombre")
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionTextField(value = phone, onValueChange = { phone = it }, label = "Teléfono")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "Bot activado", fontSize = 15.sp, color = CrmColors.TextPrimary,
                            modifier = Modifier.weight(1f))
                        Switch(checked = enable, onCheckedChange = { enable = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onCreate(name.trim(), phone.trim(), enable); showCreate = false },
                    enabled = BotSections.isValidContactPhone(phone) && !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.BrandGreen)
                ) { Text(text = "Crear contacto", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }
    toDelete?.let { contact ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(text = "¿Eliminar contacto?", fontWeight = FontWeight.Bold, color = CrmColors.TextPrimary) },
            text = { Text(text = contact.name.ifBlank { contact.phone }) },
            confirmButton = {
                Button(
                    onClick = { onDelete(contact); toDelete = null },
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrmColors.ErrorRed)
                ) { Text(text = "Eliminar", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) {
                    Text(text = "Cancelar", color = CrmColors.TextSecondary)
                }
            }
        )
    }

    Scaffold(
        containerColor = CrmColors.GlobalBackground,
        topBar = { SectionTopBar("Contactos", onRefresh, onBack = onBack) },
        floatingActionButton = { SectionFab { showCreate = true } }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp)
        ) {
            item {
                SectionTextField(value = query, onValueChange = { query = it }, label = "Buscar contactos")
                Spacer(modifier = Modifier.height(8.dp))
                if (visible.isEmpty()) {
                    Text(text = "Sin contactos guardados.", fontSize = 15.sp,
                        color = CrmColors.TextSecondary, modifier = Modifier.padding(16.dp))
                }
            }
            items(visible, key = { it.phone }) { contact ->
                SectionCard(onClick = { onOpenChat(contact) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ContactAvatar(phone = contact.phone, sizeDp = 44)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = contact.name.ifBlank { contact.phone },
                                fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                color = CrmColors.TextPrimary, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(text = contact.phone, fontSize = 13.sp, color = CrmColors.TextSecondary)
                        }
                        WaCloseIcon(color = CrmColors.ErrorRed, iconSize = 18.dp,
                            modifier = Modifier.clickable { toDelete = contact }.padding(6.dp))
                    }
                }
            }
        }
    }
}

// ------------------------------------------------ nuevo chat (v2.5.0)
/**
 * Nuevo chat como escritorio v27: buscar entre contactos/chats o
 * escribir un número; tocar el resultado abre el chat SIN enviar
 * nada (POST /api/chats/open) y sin pantalla intermedia, como Hugo
 * lo dejó en escritorio. La bienvenida se manda desde el chat con
 * el rayito, igual que allá.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(
    contacts: List<SavedContact>,
    chats: List<ChatUser>,
    onBack: () -> Unit,
    onOpenExisting: (String) -> Unit,
    onOpenNumber: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    BackHandler {
        if (query.isNotEmpty()) query = "" else onBack()
    }
    val contactMatches = remember(contacts, query) {
        if (query.isBlank()) contacts else ChatMedia.filterContacts(contacts, query)
    }
    val digits = query.filter { it.isDigit() }
    Scaffold(
        containerColor = CrmColors.GlobalBackground,
        topBar = { SectionTopBar("Nuevo chat", onRefresh = {}, onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp)
        ) {
            item {
                SectionTextField(value = query, onValueChange = { query = it },
                    label = "Nombre o número de teléfono")
                Spacer(modifier = Modifier.height(8.dp))
                if (BotSections.isValidContactPhone(query)) {
                    SectionCard(onClick = { onOpenNumber(query.trim()) }) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            StepIconBox(type = "message")
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = "Abrir chat con $digits", fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp, color = CrmColors.TextPrimary)
                                Text(text = "Sin enviar nada", fontSize = 13.sp,
                                    color = CrmColors.TextSecondary)
                            }
                        }
                    }
                }
            }
            items(contactMatches, key = { "c-" + it.phone }) { contact ->
                SectionCard(onClick = { onOpenNumber(contact.phone) }) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        ContactAvatar(phone = contact.phone, sizeDp = 44)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(text = contact.name.ifBlank { contact.phone },
                                fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                color = CrmColors.TextPrimary, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(text = contact.phone, fontSize = 13.sp,
                                color = CrmColors.TextSecondary)
                        }
                    }
                }
            }
            if (query.isNotBlank()) {
                val chatMatches = chats.filter {
                    Models.foldSearch(it.displayName).contains(Models.foldSearch(query)) ||
                        it.phone.contains(digits.ifEmpty { query })
                }.take(20)
                items(chatMatches, key = { "u-" + it.phone }) { chat ->
                    SectionCard(onClick = { onOpenExisting(chat.phone) }) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            ContactAvatar(phone = chat.phone, sizeDp = 44)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = chat.displayName, fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp, color = CrmColors.TextPrimary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(text = chat.phone, fontSize = 13.sp,
                                    color = CrmColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------- pantalla de contacto (v2.4.6)
/**
 * Pantalla de contacto al tocar la cabecera del chat (v2.4.6), como
 * la captura de WhatsApp real que mandó Hugo: fondo negro en oscuro
 * (Surface), iniciales grandes centradas (sin foto real: el bot no
 * las guarda, igual que en la lista), nombre grande centrado,
 * número gris debajo, botones ovalados y filas con icono y texto.
 *
 * Adaptaciones nuestras:
 *  - Si no hay nombre, el número va arriba Y debajo.
 *  - Nombre y teléfono llevan su lapicito: editar guarda por
 *    POST /api/contacts/update (nombre) y, si el número cambia,
 *    POST /api/contacts/link-lid, EXACTAMENTE como escritorio
 *    (contacts.js confirmEditName).
 *  - Todas las variables del cliente como en escritorio: sistema +
 *    history + save_var del flujo, llenadas arriba, cada una con su
 *    lapicito; guardar manda historyVars en el mismo endpoint.
 *  - Botones solo reales: Llamar abre el marcador con el número y
 *    Compartir comparte el número. Buscar NO va: en la app no hay
 *    búsqueda dentro del chat y nada de botones de adorno.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactProfileScreen(
    chat: ChatUser?,
    phone: String,
    flowSaveVars: List<String> = emptyList(),
    onBack: () -> Unit,
    onSaveContact: ((ContactSaveRequest, (Boolean) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val baseChat = chat ?: ChatUser(
        phone = phone, name = "", lastMessage = "", lastActive = "",
        unreadCount = 0, botEnabled = true, currentStep = null, blocked = false
    )
    // Estado local editable: se actualiza solo si el servidor confirma.
    var contactName by remember(phone) { mutableStateOf(Models.contactName(baseChat)) }
    var contactPhone by remember(phone) { mutableStateOf(baseChat.phone) }
    var history by remember(phone) { mutableStateOf(baseChat.history) }
    var saving by remember { mutableStateOf(false) }
    // Qué se está editando: "nombre", "telefono" o la clave de variable.
    var editing by remember { mutableStateOf<String?>(null) }
    // Diálogo de edición encima trae su propio regreso.
    BackHandler { onBack() }
    var editValue by remember { mutableStateOf("") }

    fun save(request: ContactSaveRequest, onConfirmed: () -> Unit) {
        val saver = onSaveContact
        if (saver == null || saving) return
        saving = true
        saver(request) { ok ->
            saving = false
            if (ok) onConfirmed()
            editing = null
        }
    }

    val variables = Models.sortedContactVariables(history, flowSaveVars)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CrmColors.Surface)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WaBackIcon(
                color = CrmColors.TextPrimary,
                iconSize = 28.dp,
                modifier = Modifier.padding(8.dp).clickable { onBack() }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ContactAvatar(phone = contactPhone, sizeDp = 140)
        }
        Spacer(modifier = Modifier.height(16.dp))
        // Nombre centrado con su lapicito (número en ambos si no hay nombre).
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = contactName,
                color = CrmColors.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false)
            )
            WaPencilIcon(
                color = CrmColors.TextSecondary,
                iconSize = 20.dp,
                modifier = Modifier.padding(start = 8.dp).clickable {
                    editing = "nombre"
                    editValue = if (contactName == contactPhone) "" else contactName
                }
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = contactPhone,
                color = CrmColors.TextSecondary,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
            WaPencilIcon(
                color = CrmColors.TextSecondary,
                iconSize = 18.dp,
                modifier = Modifier.padding(start = 8.dp).clickable {
                    editing = "telefono"
                    editValue = contactPhone
                }
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        // Botones ovalados como en la captura, solo los reales.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(CrmColors.CardBackground, RoundedCornerShape(26.dp))
                        .clickable {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$contactPhone"))
                                )
                            } catch (e: Exception) {
                                Toast.makeText(context, "No se pudo abrir el marcador", Toast.LENGTH_SHORT).show()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    WaPhoneIcon(color = CrmColors.TextPrimary, iconSize = 24.dp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = "Llamar", color = CrmColors.TextPrimary, fontSize = 14.sp)
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(CrmColors.CardBackground, RoundedCornerShape(26.dp))
                        .clickable {
                            try {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, contactPhone)
                                }
                                context.startActivity(Intent.createChooser(send, "Compartir número"))
                            } catch (e: Exception) {
                                Toast.makeText(context, "No se pudo compartir", Toast.LENGTH_SHORT).show()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    WaShareIcon(color = CrmColors.TextPrimary, iconSize = 24.dp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = "Compartir", color = CrmColors.TextPrimary, fontSize = 14.sp)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Divider(color = CrmColors.Divider)
        // Todas las variables, llenadas arriba, editables con lapicito.
        Text(
            text = "Variables del flujo",
            color = CrmColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp)
        )
        for ((key, value) in variables) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        editing = key
                        editValue = value
                    }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WaDocIcon(color = CrmColors.TextSecondary, iconSize = 24.dp)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = key, color = CrmColors.TextPrimary, fontSize = 16.sp)
                    Text(
                        text = if (value.trim().isEmpty()) "(Vacía)" else value,
                        color = CrmColors.TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                WaPencilIcon(color = CrmColors.TextSecondary, iconSize = 18.dp)
            }
            Divider(color = CrmColors.Divider, modifier = Modifier.padding(start = 60.dp))
        }
        Spacer(modifier = Modifier.height(32.dp))
    }

    val editingKey = editing
    if (editingKey != null) {
        val title = when (editingKey) {
            "nombre" -> "Editar nombre"
            "telefono" -> "Editar teléfono"
            else -> "Editar $editingKey"
        }
        AlertDialog(
            onDismissRequest = { if (!saving) editing = null },
            title = { Text(text = title) },
            text = {
                TextField(
                    value = editValue,
                    onValueChange = { editValue = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        val value = editValue.trim()
                        when (editingKey) {
                            "nombre" -> {
                                if (value.isEmpty()) {
                                    Toast.makeText(context, "El nombre no puede estar vacío", Toast.LENGTH_SHORT).show()
                                } else {
                                    save(
                                        ContactSaveRequest(
                                            phone = contactPhone, name = value,
                                            botEnabled = baseChat.botEnabled
                                        )
                                    ) {
                                        contactName = value
                                        history = history + ("nombre" to value)
                                    }
                                }
                            }
                            "telefono" -> {
                                val digits = value.filter { it.isDigit() }
                                if (digits.length < 10) {
                                    Toast.makeText(context, "Escribe el número completo", Toast.LENGTH_SHORT).show()
                                } else if (Models.roomKey(digits) == Models.roomKey(contactPhone)) {
                                    editing = null
                                } else {
                                    save(
                                        ContactSaveRequest(
                                            phone = contactPhone,
                                            name = if (contactName == contactPhone) digits else contactName,
                                            botEnabled = baseChat.botEnabled,
                                            newPhone = digits
                                        )
                                    ) {
                                        contactPhone = digits
                                    }
                                }
                            }
                            else -> {
                                save(
                                    ContactSaveRequest(
                                        phone = contactPhone,
                                        name = if (contactName == contactPhone) contactPhone else contactName,
                                        botEnabled = baseChat.botEnabled,
                                        historyVars = mapOf(editingKey to value)
                                    )
                                ) {
                                    history = history + (editingKey to value)
                                }
                            }
                        }
                    }
                ) { Text(text = if (saving) "Guardando…" else "Guardar") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { editing = null }) {
                    Text(text = "Cancelar")
                }
            }
        )
    }
}

// ------------------------------------------------------- barra de navegación
/**
 * Barra inferior FLOTANTE (v2.4.2): una píldora redondeada estilo
 * Instagram (la captura que mandó Hugo), NO una barra pegada al
 * borde de abajo. La píldora flota por encima del contenido,
 * separada de los lados (16 dp) y del borde inferior (16 dp), con
 * sombra de 8 dp: alto 64 dp, esquina 32 dp (= alto / 2, píldora
 * perfecta), fondo oscuro (FloatingBarBackground) en los dos temas,
 * borde de 1 dp.
 *
 * OVERLAY DE VERDAD (v2.4.3, defecto 1): MainActivity ya NO la pone
 * en el bottomBar del Scaffold principal (eso le reservaba un hueco
 * y el contenido se cortaba contra la píldora). La pone en un Box a
 * pantalla completa con `Modifier.align(Alignment.BottomCenter)`
 * (parámetro `modifier`), POR ENCIMA del contenido. Las listas
 * reservan 96 dp al final (FLOATING_BAR_CONTENT_CLEARANCE_DP: 80 dp
 * de huella + 16 dp de aire) para que el último elemento suba por
 * encima de ella y se lea entero.
 *
 * SIN TEXTO (aclaración de Hugo: "QUÍTALE EL TEXTO, que queden solo
 * los iconos", como en Instagram, que no trae etiquetas): solo los
 * 5 iconos vectoriales estilo WhatsApp/Instagram (ver
 * BottomBarIcons.kt), a 28 dp, bien centrados en su hueco. El
 * estado activo se marca de dos formas a la vez: icono RELLENO en
 * verde de marca (#00A884) + píldora de fondo (SelectedIndicator)
 * detrás; los inactivos van en contorno gris claro (TextSecondary).
 * Cada botón lleva su nombre solo como descripción para el lector
 * de pantalla (contentDescription), no visible.
 *
 * Las 5 secciones son las de siempre (Chats, Flujo, Preguntas,
 * Agenda, Configuración; Contactos no está). La píldora va en las 5
 * pantallas principales y NO dentro del chat abierto: el chat es su
 * propio Scaffold con la barra de texto abajo, como en WhatsApp
 * (ver MainActivity: AppScreen.Chat no usa CrmBottomBar).
 */
@Composable
fun CrmBottomBar(
    current: Section,
    onSelect: (Section) -> Unit,
    modifier: Modifier = Modifier
) {
    // v2.5.6: dimensiones y posicion proporcionales a la captura
    // de Instagram de Hugo (861x146 px en 945 px de ancho), no dp
    // fijo: a 360 dp, 328x55,6 dp; a 411 dp, 374,5x63,5 dp.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent),
        contentAlignment = Alignment.BottomCenter
    ) {
        val screenWidthDp = maxWidth.value
        // v2.5.7: sin restar el inset de gestos; restarlo dejaba
        // la pildora pegada abajo, sobre el indicador (captura de
        // Hugo). El hueco de Instagram ya es desde el borde.
        val bottomPadDp = floatingBarBottomPadDp(screenWidthDp)
        Row(
            modifier = Modifier
                .padding(
                    start = floatingBarSideMarginDp(screenWidthDp).dp,
                    end = floatingBarSideMarginDp(screenWidthDp).dp,
                    bottom = bottomPadDp.dp
                )
                .fillMaxWidth()
                .height(floatingBarHeightDp(screenWidthDp).dp)
                .shadow(8.dp, RoundedCornerShape((floatingBarHeightDp(screenWidthDp) / 2f).dp))
                .background(CrmColors.FloatingBarBackground, RoundedCornerShape((floatingBarHeightDp(screenWidthDp) / 2f).dp))
                .border(1.dp, CrmColors.FloatingBarBorder, RoundedCornerShape((floatingBarHeightDp(screenWidthDp) / 2f).dp))
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (section in BOTTOM_SECTIONS) {
                val selected = current == section
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(section) }
                        .semantics { contentDescription = section.title },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(
                                width = floatingBarOvalWidthDp(screenWidthDp).dp,
                                height = floatingBarOvalHeightDp(screenWidthDp).dp
                            )
                            .background(
                                if (selected) CrmColors.SelectedIndicator else Color.Transparent,
                                RoundedCornerShape(999.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        SectionIcon(
                            section = section,
                            selected = selected,
                            iconSizeDp = floatingBarIconDp(screenWidthDp)
                        )
                    }
                }
            }
        }
    }
}
