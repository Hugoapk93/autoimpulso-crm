package com.hugo.whatsappcrm

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.Camera
import android.media.CamcorderProfile
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import android.view.Surface
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Cámara dentro de la app (v2.4.9, video de Hugo de WhatsApp real):
 * al tocar la cámara de la píldora ya no se abre el selector de
 * archivos; se abre esta pantalla a pantalla completa, como en el
 * video: X para cerrar y flash arriba, tira de fotos recientes de
 * la galería abajo, galería a la izquierda, botón grande de
 * disparo en el centro, cambiar cámara a la derecha y modos
 * Video / Foto / Nota de video abajo.
 *
 * Motor: Camera1 (android.hardware.Camera), la misma cámara del
 * escáner QR (QrScanner.kt) con vista previa en TextureView
 * recortada a pantalla completa sin estirar, sin CameraX ni
 * dependencias nuevas:
 * el proyecto va con compileSdk 33 y Compose BOM 2022.12.00 y
 * CameraX pediría subir dependencias y re-verificar todo. Foto
 * captura JPEG (máx. 1920x1080, ver ChatMedia.choosePictureSize)
 * y va a la misma vista previa con pie de siempre; Video graba
 * mp4 con MediaRecorder (perfil 720p si el teléfono lo tiene,
 * tope 48 MB para no pasar el límite de 50 MB del bot); Nota de
 * video graba con la frontal, máximo 60 s, con la máscara redonda
 * en la vista previa, y se envía como vídeo normal porque el bot
 * no puede mandar la nota redonda de WhatsApp (límite honesto).
 * Cada botón visible funciona: si la cámara no tiene flash (la
 * frontal típica), el botón de flash no se pinta. Hay UN solo
 * botón de flash, el de arriba (v2.4.11: Hugo eliminó el segundo
 * rayo que iba al lado del capturador).
 */
@Composable
fun ChatCameraScreen(
    onClose: () -> Unit,
    // Foto capturada, vídeo grabado o reciente tocado: el chat lo
    // manda a la vista previa con pie de siempre.
    onMediaPicked: (PickedFile) -> Unit,
    // Botón de galería: el selector de foto/video de siempre.
    onOpenGallery: () -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(ChatMedia.CameraMode.FOTO) }
    var frontFacing by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(ChatMedia.FlashMode.OFF) }
    var flashSupported by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recSeconds by remember { mutableStateOf(0) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var recentUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var recentThumbs by remember { mutableStateOf<Map<Uri, Bitmap>>(emptyMap()) }

    val controller = remember {
        ChatCameraController(
            cacheDir = context.cacheDir,
            onPhoto = { picked -> onMediaPicked(picked) },
            onVideo = { picked -> onMediaPicked(picked) },
            onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() },
            onFlashSupported = { supported -> flashSupported = supported },
            onRecordingStopped = { recording = false }
        )
    }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }

    // Permisos al abrir la cámara, SECUENCIALES (v2.4.13, bug de
    // Hugo: la cámara se cerraba sola las primeras veces y a la
    // tercera abría normal). Antes había DOS LaunchedEffect(Unit)
    // lanzando en paralelo el diálogo de CÁMARA y el de
    // ALMACENAMIENTO (tira de recientes, la primera vez): Android
    // solo muestra un diálogo de permiso a la vez, la petición
    // que pierde devuelve false sin diálogo y el callback de
    // cámara lo tomaba como "negado" y cerraba la pantalla. Ahora
    // un solo paso a la vez (ChatMedia.cameraOpenFirstAction):
    // primero la cámara; solo con la cámara concedida se pide el
    // almacenamiento, y su respuesta jamás cierra la cámara.
    var storageGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    // El paso del almacenamiento ya se hizo en esta apertura (se
    // pidió o ya estaba concedido/pedido antes): no se repite al
    // volver de Ajustes ni al recomponer.
    var storageStepDone by remember { mutableStateOf(false) }

    fun storageAskedBefore(): Boolean =
        context.getSharedPreferences("chat_camera", Context.MODE_PRIVATE)
            .getBoolean("storage_asked", false)

    val storageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        // Negar el almacenamiento solo deja la cámara sin tira de
        // recientes; nunca la cierra (v2.4.13).
        storageGranted = granted
        storageStepDone = true
    }

    // Paso del almacenamiento, SOLO con la cámara ya concedida.
    fun runStorageStep() {
        if (storageStepDone) return
        when (ChatMedia.cameraOpenFirstAction(
            cameraGranted = true,
            storageGranted = storageGranted,
            storageAsked = storageAskedBefore()
        )) {
            ChatMedia.CameraOpenAction.ASK_STORAGE -> {
                storageStepDone = true
                // Solo se pide la primera vez que se abre la cámara;
                // si se niega, no se insiste en cada apertura.
                context.getSharedPreferences("chat_camera", Context.MODE_PRIVATE)
                    .edit().putBoolean("storage_asked", true).apply()
                storageLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            else -> storageStepDone = true
        }
    }

    // Permiso de cámara: ya se pide al arrancar (v2.4.5); si quedó
    // negado, se vuelve a pedir aquí, en el momento de usarla.
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        // Re-leer el estado REAL al volver: un false de callback
        // con el permiso concedido (petición cancelada, o concedido
        // en Ajustes) no cierra la cámara (v2.4.13).
        val realGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        when (ChatMedia.cameraPermissionResultAction(
            callbackGranted = granted,
            realGranted = realGranted,
            storageGranted = storageGranted,
            storageAsked = storageAskedBefore()
        )) {
            ChatMedia.CameraOpenAction.CLOSE_DENIED -> {
                hasCameraPermission = false
                Toast.makeText(context, "Sin permiso de cámara no se puede abrir la cámara", Toast.LENGTH_LONG).show()
                onClose()
            }
            else -> {
                hasCameraPermission = true
                runStorageStep()
            }
        }
    }

    // Un solo arranque secuencial: cámara primero; el
    // almacenamiento espera a que la cámara esté concedida.
    LaunchedEffect(Unit) {
        when (ChatMedia.cameraOpenFirstAction(
            cameraGranted = hasCameraPermission,
            storageGranted = storageGranted,
            storageAsked = storageAskedBefore()
        )) {
            ChatMedia.CameraOpenAction.ASK_CAMERA ->
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            else -> runStorageStep()
        }
    }

    // Al volver de Ajustes se re-revisa el estado real (v2.4.13,
    // estado adyacente): si Hugo activó la cámara o el
    // almacenamiento a mano, se reconoce al regresar, sin cerrar
    // ni quedarse con el estado viejo.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val camNow = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (camNow && !hasCameraPermission) {
                    hasCameraPermission = true
                    runStorageStep()
                }
                val storageNow = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
                if (storageNow && !storageGranted) storageGranted = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(storageGranted) {
        if (!storageGranted) return@LaunchedEffect
        val uris = withContext(Dispatchers.IO) { loadRecentMediaUris(context) }
        recentUris = uris
        val thumbs = withContext(Dispatchers.IO) {
            uris.mapNotNull { uri -> loadThumbnail(context, uri)?.let { uri to it } }.toMap()
        }
        recentThumbs = thumbs
    }

    // La cámara sigue al estado: frontal/trasera, flash y modo.
    LaunchedEffect(hasCameraPermission, frontFacing, flash, mode) {
        if (hasCameraPermission) controller.applyState(context, frontFacing, flash, mode)
    }

    // Temporizador de grabación y tope de la nota de video (60 s).
    LaunchedEffect(recording, mode) {
        if (!recording) return@LaunchedEffect
        recSeconds = 0
        while (recording) {
            delay(500)
            recSeconds = controller.recordingSeconds()
            if (mode == ChatMedia.CameraMode.NOTA_VIDEO &&
                recSeconds >= ChatMedia.VIDEO_NOTE_MAX_SECONDS
            ) {
                controller.stopRecording()
            }
        }
    }

    fun startRecording(withAudio: Boolean) {
        if (controller.startRecording(mode, withAudio)) {
            recording = true
            recSeconds = 0
        }
    }
    var pendingRecord by remember { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (pendingRecord) {
            pendingRecord = false
            if (!granted) {
                Toast.makeText(context, "Sin permiso de micrófono el vídeo va sin audio", Toast.LENGTH_LONG).show()
            }
            startRecording(withAudio = granted)
        }
    }
    fun onShutter() {
        when (mode) {
            ChatMedia.CameraMode.FOTO -> controller.takePhoto()
            ChatMedia.CameraMode.VIDEO, ChatMedia.CameraMode.NOTA_VIDEO -> {
                if (recording) {
                    controller.stopRecording()
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    startRecording(withAudio = true)
                } else {
                    pendingRecord = true
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    BackHandler {
        if (recording) {
            controller.cancelRecording()
            recording = false
        } else {
            onClose()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).also { controller.attach(it) }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        // Máscara redonda de la nota de video, como WhatsApp: solo
        // se ve el círculo del centro.
        if (mode == ChatMedia.CameraMode.NOTA_VIDEO) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = minOf(size.width, size.height) * 0.42f
                val center = Offset(size.width / 2f, size.height * 0.42f)
                val mask = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            center.x - radius, center.y - radius,
                            center.x + radius, center.y + radius
                        )
                    )
                }
                drawPath(mask, Color.Black.copy(alpha = 0.88f))
                drawCircle(Color.White.copy(alpha = 0.65f), radius, center, style = Stroke(width = 2f))
            }
        }

        // Arriba: cerrar a la izquierda, flash a la derecha (como el
        // video). Grabando, el tiempo va en el centro.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CameraCircleButton(onClick = {
                if (recording) controller.cancelRecording()
                onClose()
            }) {
                WaCloseIcon(color = Color.White, iconSize = 22.dp)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (recording) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(10.dp).background(Color(0xFFE53935), CircleShape))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = ChatMedia.formatRecDuration(recSeconds),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
            }
            if (flashSupported) {
                CameraCircleButton(onClick = {
                    flash = ChatMedia.nextFlashMode(flash, mode != ChatMedia.CameraMode.FOTO)
                }) {
                    Box(contentAlignment = Alignment.Center) {
                        WaFlashIcon(
                            color = Color.White,
                            off = flash == ChatMedia.FlashMode.OFF,
                            iconSize = 22.dp
                        )
                        if (flash == ChatMedia.FlashMode.AUTO) {
                            Text(
                                text = "A",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 14.dp, top = 12.dp)
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.size(44.dp))
            }
        }

        // Abajo: tira de recientes, controles y modos, como el video.
        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
        ) {
            if (!recording && recentUris.isNotEmpty()) {
                Box(
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                        .width(36.dp).height(4.dp)
                        .background(Color.White.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(recentUris) { uri ->
                        val thumb = recentThumbs[uri]
                        Box(
                            modifier = Modifier.size(width = 64.dp, height = 72.dp)
                                .background(Color(0xFF1F2C34))
                                .clickable {
                                    val picked = MediaPicker.readPickedFile(context, uri)
                                    if (picked == null) {
                                        Toast.makeText(context, "No se pudo leer ese archivo", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val err = ChatMedia.validateMediaFile(picked.mimeType, picked.sizeBytes)
                                        if (err != null) {
                                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                        } else {
                                            onMediaPicked(picked)
                                        }
                                    }
                                }
                        ) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = "Foto reciente",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            // v2.4.12 (captura de Hugo): galería y cambiar cámara
            // cada uno en su esquina, simétricos: mismo diámetro
            // (52 dp), mismo icono (26 dp), misma altura (centrados
            // con el disparo) y misma distancia a su borde (28 dp).
            // Antes la fila llevaba un hueco de 52 dp a cada lado
            // del disparo con SpaceBetween, así que el de voltear
            // no quedaba en su esquina: quedaba pegado al disparo y
            // se veía más chico y desalineado que el de galería.
            // Ahora los huecos son flexibles (weight) y empujan
            // cada botón a su esquina; el disparo queda centrado.
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = CAMERA_CONTROLS_SIDE_MARGIN_DP.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraCircleButton(sizeDp = CAMERA_SIDE_BUTTON_DP.toInt(), onClick = {
                    if (!recording) onOpenGallery()
                }) {
                    WaImageIcon(color = Color.White, iconSize = CAMERA_SIDE_ICON_DP.dp)
                }
                Spacer(modifier = Modifier.weight(1f))
                // Botón grande de disparo: blanco en Foto, rojo al
                // grabar vídeo/nota (cuadrado para parar).
                Box(
                    modifier = Modifier.size(CAMERA_SHUTTER_DP.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clickable { onShutter() },
                    contentAlignment = Alignment.Center
                ) {
                    if (recording) {
                        Box(
                            modifier = Modifier.size(28.dp)
                                .background(Color(0xFFE53935), RoundedCornerShape(6.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize().background(
                                if (mode == ChatMedia.CameraMode.FOTO) Color.White else Color(0xFFE53935),
                                CircleShape
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                CameraCircleButton(sizeDp = CAMERA_SIDE_BUTTON_DP.toInt(), onClick = {
                    if (!recording && controller.hasFrontCamera() && controller.hasBackCamera()) {
                        frontFacing = !frontFacing
                    }
                }) {
                    WaSwitchCameraIcon(color = Color.White, iconSize = CAMERA_SIDE_ICON_DP.dp)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (m in listOf(
                    ChatMedia.CameraMode.VIDEO,
                    ChatMedia.CameraMode.FOTO,
                    ChatMedia.CameraMode.NOTA_VIDEO
                )) {
                    val selected = m == mode
                    Text(
                        text = ChatMedia.cameraModeLabel(m),
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .background(
                                if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                if (!recording && m != mode) {
                                    val wasNote = mode == ChatMedia.CameraMode.NOTA_VIDEO
                                    mode = m
                                    if (m == ChatMedia.CameraMode.NOTA_VIDEO) {
                                        // La nota va con la frontal, como WhatsApp.
                                        if (controller.hasFrontCamera()) frontFacing = true
                                    } else if (wasNote) {
                                        frontFacing = false
                                    }
                                    if (m == ChatMedia.CameraMode.FOTO &&
                                        flash == ChatMedia.FlashMode.TORCH
                                    ) {
                                        flash = ChatMedia.FlashMode.OFF
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

/** Botón redondo oscuro translúcido de la cámara, como el video. */
@Composable
private fun CameraCircleButton(
    sizeDp: Int = 44,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier.size(sizeDp.dp)
            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** Recientes de la galería (imágenes y vídeos), los 20 últimos. */
private fun loadRecentMediaUris(context: Context): List<Uri> {
    val found = mutableListOf<Pair<Long, Uri>>()
    val collections = listOf(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    )
    for (collection in collections) {
        try {
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED),
                null, null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                var count = 0
                while (cursor.moveToNext() && count < 20) {
                    if (idIdx < 0) break
                    val id = cursor.getLong(idIdx)
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    found.add(date to ContentUris.withAppendedId(collection, id))
                    count++
                }
            }
        } catch (e: Exception) {
            // Sin permiso o sin galería: la tira simplemente no sale.
        }
    }
    return found.sortedByDescending { it.first }.take(20).map { it.second }
}

/** Miniatura de un reciente (loadThumbnail en API 29+). */
private fun loadThumbnail(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= 29) {
            context.contentResolver.loadThumbnail(uri, Size(192, 216), null)
        } else {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                BitmapFactory.decodeStream(input, null, options)
            }
        }
    } catch (e: Exception) {
        null
    }
}

/**
 * Controlador Camera1 de la cámara del chat: misma base que el
 * escáner QR (SurfaceView + Camera.open), con captura de foto,
 * grabación de vídeo con MediaRecorder y flash. Todo defensivo:
 * cualquier fallo de la cámara avisa con [onError] y no tumba la
 * app; [release] suelta cámara y grabador siempre.
 */
class ChatCameraController(
    private val cacheDir: File,
    private val onPhoto: (PickedFile) -> Unit,
    private val onVideo: (PickedFile) -> Unit,
    private val onError: (String) -> Unit,
    private val onFlashSupported: (Boolean) -> Unit,
    private val onRecordingStopped: () -> Unit
) : TextureView.SurfaceTextureListener {

    private var camera: Camera? = null
    private var cameraId: Int = -1
    private var frontFacing: Boolean = false
    private var flash: ChatMedia.FlashMode = ChatMedia.FlashMode.OFF
    private var mode: ChatMedia.CameraMode = ChatMedia.CameraMode.FOTO
    private var textureView: TextureView? = null
    private var previewWidth: Int = 0
    private var previewHeight: Int = 0
    private var surfaceReady: Boolean = false
    private var recorder: MediaRecorder? = null
    private var recordFile: File? = null
    private var recordStartMs: Long = 0L
    private var displayRotationDegrees: Int = 0

    fun hasBackCamera(): Boolean = findCamera(front = false) >= 0
    fun hasFrontCamera(): Boolean = findCamera(front = true) >= 0

    fun attach(view: TextureView) {
        textureView = view
        view.surfaceTextureListener = this
        if (view.isAvailable) surfaceReady = true
    }

    /** Aplica frontal/trasera, flash y modo; reabre si cambió el lado. */
    fun applyState(
        context: Context,
        front: Boolean,
        flashMode: ChatMedia.FlashMode,
        cameraMode: ChatMedia.CameraMode
    ) {
        displayRotationDegrees = displayRotationDegrees(context)
        val sideChanged = front != frontFacing
        frontFacing = front
        flash = flashMode
        mode = cameraMode
        if (recorder != null) {
            // Grabando, el flash (linterna) sí se puede tocar.
            applyFlashOnly()
            return
        }
        if (sideChanged && camera != null) {
            closeCamera()
        }
        if (camera == null) {
            if (surfaceReady) openCamera()
        } else {
            applyParameters()
        }
    }

    fun takePhoto() {
        val cam = camera ?: run {
            onError("La cámara aún no está lista")
            return
        }
        try {
            cam.takePicture(null, null) { data, c ->
                try {
                    val picked = rotatePhoto(data)
                    if (picked != null) {
                        onPhoto(picked)
                    } else {
                        onError("No se pudo guardar la foto")
                    }
                } catch (e: Exception) {
                    onError("No se pudo guardar la foto")
                }
                try {
                    c.startPreview()
                } catch (ignored: Exception) {
                }
            }
        } catch (e: Exception) {
            onError("No se pudo tomar la foto")
        }
    }

    fun startRecording(cameraMode: ChatMedia.CameraMode, withAudio: Boolean): Boolean {
        val cam = camera ?: run {
            onError("La cámara aún no está lista")
            return false
        }
        val surfaceTexture = textureView?.surfaceTexture ?: run {
            onError("La cámara aún no está lista")
            return false
        }
        val file = File(cacheDir, ChatMedia.cameraVideoFileName(System.currentTimeMillis()))
        val rec = MediaRecorder()
        return try {
            cam.unlock()
            rec.setCamera(cam)
            if (withAudio) rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setVideoSource(MediaRecorder.VideoSource.CAMERA)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            val profile = camcorderProfile()
            if (profile != null) {
                rec.setVideoSize(profile.videoFrameWidth, profile.videoFrameHeight)
                rec.setVideoFrameRate(profile.videoFrameRate)
                rec.setVideoEncodingBitRate(profile.videoBitRate)
                rec.setVideoEncoder(profile.videoCodec)
                if (withAudio) {
                    rec.setAudioEncodingBitRate(profile.audioBitRate)
                    rec.setAudioChannels(profile.audioChannels)
                    rec.setAudioSamplingRate(profile.audioSampleRate)
                    rec.setAudioEncoder(profile.audioCodec)
                }
            } else {
                val size = ChatMedia.chooseVideoSize(
                    cam.parameters.supportedVideoSizes?.map { it.width to it.height }
                        ?: cam.parameters.supportedPreviewSizes.map { it.width to it.height }
                )
                if (size != null) rec.setVideoSize(size.first, size.second)
                rec.setVideoFrameRate(30)
                rec.setVideoEncodingBitRate(2_500_000)
                rec.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                if (withAudio) rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            }
            rec.setOrientationHint(captureRotationDegrees())
            rec.setOutputFile(file.absolutePath)
            rec.setPreviewDisplay(Surface(surfaceTexture))
            // Tope por debajo del límite de 50 MB del bot.
            rec.setMaxFileSize(48L * 1024 * 1024)
            if (cameraMode == ChatMedia.CameraMode.NOTA_VIDEO) {
                rec.setMaxDuration(ChatMedia.VIDEO_NOTE_MAX_SECONDS * 1000)
            }
            rec.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                ) {
                    stopRecording()
                }
            }
            rec.prepare()
            rec.start()
            recorder = rec
            recordFile = file
            recordStartMs = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            try {
                rec.reset()
                rec.release()
            } catch (ignored: Exception) {
            }
            try {
                cam.lock()
                cam.startPreview()
            } catch (ignored: Exception) {
            }
            try {
                file.delete()
            } catch (ignored: Exception) {
            }
            onError("No se pudo empezar a grabar el vídeo")
            false
        }
    }

    fun recordingSeconds(): Int =
        if (recorder == null) 0
        else ((System.currentTimeMillis() - recordStartMs) / 1000).toInt()

    /** Para de grabar y entrega el vídeo a la vista previa. */
    fun stopRecording() {
        val file = finishRecording()
        onRecordingStopped()
        if (file == null || !file.exists() || file.length() == 0L) {
            onError("La grabación quedó vacía")
            return
        }
        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            null
        }
        if (bytes == null) {
            onError("No se pudo leer el vídeo grabado")
            return
        }
        onVideo(
            PickedFile(
                bytes = bytes,
                fileName = file.name,
                mimeType = "video/mp4",
                sizeBytes = bytes.size.toLong(),
                uri = Uri.fromFile(file)
            )
        )
    }

    /** Para de grabar y descarta el vídeo (cerrar/Atrás grabando). */
    fun cancelRecording() {
        val file = finishRecording()
        try {
            file?.delete()
        } catch (ignored: Exception) {
        }
    }

    private fun finishRecording(): File? {
        val rec = recorder ?: return null
        recorder = null
        try {
            rec.stop()
        } catch (ignored: Exception) {
            // Parar demasiado pronto lanza; el archivo puede valer o no.
        }
        try {
            rec.reset()
            rec.release()
        } catch (ignored: Exception) {
        }
        try {
            camera?.lock()
            camera?.startPreview()
        } catch (ignored: Exception) {
        }
        val file = recordFile
        recordFile = null
        return file
    }

    fun release() {
        cancelRecording()
        closeCamera()
        textureView?.surfaceTextureListener = null
        textureView = null
        surfaceReady = false
    }

    // ---------------------------------------------------------- interno
    private fun findCamera(front: Boolean): Int {
        val wanted = if (front) Camera.CameraInfo.CAMERA_FACING_FRONT
        else Camera.CameraInfo.CAMERA_FACING_BACK
        val info = Camera.CameraInfo()
        for (i in 0 until Camera.getNumberOfCameras()) {
            Camera.getCameraInfo(i, info)
            if (info.facing == wanted) return i
        }
        return -1
    }

    private fun openCamera() {
        if (camera != null || !surfaceReady) return
        var id = findCamera(frontFacing)
        if (id < 0) id = findCamera(!frontFacing)
        if (id < 0) {
            onError("Este teléfono no tiene cámara disponible")
            return
        }
        cameraId = id
        try {
            val cam = Camera.open(id)
            camera = cam
            val surfaceTexture = textureView?.surfaceTexture ?: return
            cam.setPreviewTexture(surfaceTexture)
            applyParameters()
            cam.startPreview()
        } catch (e: Exception) {
            camera = null
            onError("No se pudo abrir la cámara")
        }
    }

    private fun closeCamera() {
        try {
            camera?.stopPreview()
            camera?.release()
        } catch (ignored: Exception) {
        }
        camera = null
        cameraId = -1
    }

    private fun applyParameters() {
        val cam = camera ?: return
        try {
            val params = cam.parameters
            val preview = ChatMedia.chooseVideoSize(
                params.supportedPreviewSizes.map { it.width to it.height }
            )
            if (preview != null) {
                params.setPreviewSize(preview.first, preview.second)
                previewWidth = preview.first
                previewHeight = preview.second
            }
            val picture = ChatMedia.choosePictureSize(
                params.supportedPictureSizes.map { it.width to it.height }
            )
            if (picture != null) params.setPictureSize(picture.first, picture.second)
            params.jpegQuality = 90
            val focusModes = params.supportedFocusModes ?: emptyList()
            params.focusMode = when {
                mode != ChatMedia.CameraMode.FOTO &&
                    focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO) ->
                    Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) ->
                    Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                else -> params.focusMode
            }
            val flashModes = params.supportedFlashModes ?: emptyList()
            onFlashSupported(flashModes.isNotEmpty())
            val wantedFlash = when (flash) {
                ChatMedia.FlashMode.OFF -> Camera.Parameters.FLASH_MODE_OFF
                ChatMedia.FlashMode.ON -> Camera.Parameters.FLASH_MODE_ON
                ChatMedia.FlashMode.AUTO -> Camera.Parameters.FLASH_MODE_AUTO
                ChatMedia.FlashMode.TORCH -> Camera.Parameters.FLASH_MODE_TORCH
            }
            if (flashModes.contains(wantedFlash)) params.flashMode = wantedFlash
            cam.parameters = params
            cam.setDisplayOrientation(displayRotationDegreesForCamera())
            updatePreviewTransform()
        } catch (e: Exception) {
            // Parámetros no aceptados: la cámara sigue con los suyos.
        }
    }

    /** ¿La cámara abierta es de verdad la frontal? (puede haber
     * caído a la trasera si el teléfono no tiene frontal). */
    private fun actualFrontFacing(): Boolean {
        if (cameraId < 0) return frontFacing
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(cameraId, info)
        return info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
    }

    /**
     * Rotación de la vista previa (setDisplayOrientation), con la
     * compensación del espejo en frontal (v2.4.10: sin ella Hugo
     * aparecía de cabeza con la frontal, 270° en vez de 90°).
     */
    private fun displayRotationDegreesForCamera(): Int {
        if (cameraId < 0) return 90
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(cameraId, info)
        return ChatMedia.cameraDisplayRotationDegrees(
            frontFacing = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT,
            sensorOrientation = info.orientation,
            displayRotationDegrees = displayRotationDegrees
        )
    }

    /**
     * Rotación de la captura sin espejo, para el
     * setOrientationHint del vídeo: el archivo no va espejado y
     * necesita su propia rotación (frontal típica 270°) para
     * reproducirse derecho. No es la de la vista previa.
     */
    private fun captureRotationDegrees(): Int {
        if (cameraId < 0) return 90
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(cameraId, info)
        return ChatMedia.cameraCaptureRotationDegrees(
            frontFacing = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT,
            sensorOrientation = info.orientation,
            displayRotationDegrees = displayRotationDegrees
        )
    }

    /**
     * Gira la foto JPEG para que quede derecha (y espejo en
     * frontal, como se vio en la vista previa). El orden importa
     * (v2.4.10): primero el espejo y después girar con la
     * rotación DE LA VISTA PREVIA (frontal típica 90°). Con la
     * rotación de captura (270°) tras el espejo, la foto frontal
     * salía de cabeza igual que la vista previa de la v2.4.9.
     * En trasera ambas rotaciones coinciden (90°) y no cambia.
     */
    private fun rotatePhoto(data: ByteArray): PickedFile? {
        val src = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return null
        val front = actualFrontFacing()
        val rotation = displayRotationDegreesForCamera()
        val matrix = Matrix()
        if (front) matrix.postScale(-1f, 1f)
        if (rotation != 0) matrix.postRotate(rotation.toFloat())
        val out = if (rotation == 0 && !front) {
            src
        } else {
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        }
        val bytes = ByteArrayOutputStream().use { stream ->
            if (!out.compress(Bitmap.CompressFormat.JPEG, 90, stream)) return null
            stream.toByteArray()
        }
        return PickedFile(
            bytes = bytes,
            fileName = ChatMedia.cameraPhotoFileName(System.currentTimeMillis()),
            mimeType = "image/jpeg",
            sizeBytes = bytes.size.toLong()
        )
    }

    private fun camcorderProfile(): CamcorderProfile? {
        if (cameraId < 0) return null
        return when {
            CamcorderProfile.hasProfile(cameraId, CamcorderProfile.QUALITY_720P) ->
                CamcorderProfile.get(cameraId, CamcorderProfile.QUALITY_720P)
            CamcorderProfile.hasProfile(cameraId, CamcorderProfile.QUALITY_480P) ->
                CamcorderProfile.get(cameraId, CamcorderProfile.QUALITY_480P)
            else -> null
        }
    }

    private fun displayRotationDegrees(context: Context): Int {
        val rotation = try {
            (context as? Activity)?.windowManager?.defaultDisplay?.rotation
        } catch (e: Exception) {
            null
        } ?: Surface.ROTATION_0
        return when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }

    /** Solo el flash, sin tocar lo demás (grabando vídeo). */
    private fun applyFlashOnly() {
        val cam = camera ?: return
        try {
            val params = cam.parameters
            val flashModes = params.supportedFlashModes ?: emptyList()
            val wantedFlash = when (flash) {
                ChatMedia.FlashMode.OFF -> Camera.Parameters.FLASH_MODE_OFF
                ChatMedia.FlashMode.ON -> Camera.Parameters.FLASH_MODE_ON
                ChatMedia.FlashMode.AUTO -> Camera.Parameters.FLASH_MODE_AUTO
                ChatMedia.FlashMode.TORCH -> Camera.Parameters.FLASH_MODE_TORCH
            }
            if (flashModes.contains(wantedFlash)) {
                params.flashMode = wantedFlash
                cam.parameters = params
            }
        } catch (e: Exception) {
        }
    }

    /**
     * Recorta la vista previa a pantalla completa sin estirarla
     * (como WhatsApp): escala el TextureView para cubrir y deja
     * fuera lo que sobra, en vez de deformar la imagen.
     */
    private fun updatePreviewTransform() {
        val view = textureView ?: return
        val viewWidth = view.width
        val viewHeight = view.height
        if (viewWidth == 0 || viewHeight == 0 || previewWidth == 0 || previewHeight == 0) return
        val rotated = displayRotationDegreesForCamera() % 180 != 0
        val pw = if (rotated) previewHeight.toFloat() else previewWidth.toFloat()
        val ph = if (rotated) previewWidth.toFloat() else previewHeight.toFloat()
        val scale = maxOf(viewWidth / pw, viewHeight / ph)
        val matrix = Matrix()
        matrix.setScale(
            scale * pw / viewWidth,
            scale * ph / viewHeight,
            viewWidth / 2f,
            viewHeight / 2f
        )
        view.setTransform(matrix)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        surfaceReady = true
        if (camera == null) {
            openCamera()
        } else {
            try {
                camera?.setPreviewTexture(surface)
                camera?.startPreview()
                updatePreviewTransform()
            } catch (e: Exception) {
            }
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        updatePreviewTransform()
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        surfaceReady = false
        cancelRecording()
        closeCamera()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}
