package com.hugo.whatsappcrm

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Camera
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.PlanarYUVLuminanceSource
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Actividad única de la app.
 *  - Sin vínculo guardado: escáner QR a pantalla completa.
 *  - Con vínculo: WebView a pantalla completa con el panel.
 * Nunca hay pantalla en blanco: si el vínculo deja de valer, se vuelve
 * al escáner con el mensaje de que hay que escanear de nuevo.
 */
class MainActivity : android.app.Activity(), SurfaceHolder.Callback, Camera.PreviewCallback {

    private lateinit var store: SecureStore
    private lateinit var scannerView: View
    private lateinit var webView: WebView
    private lateinit var webErrorView: View
    private lateinit var txtScannerError: TextView
    private lateinit var scannerProgress: ProgressBar
    private lateinit var surfaceView: SurfaceView

    private var camera: Camera? = null
    private var cameraId: Int = -1
    private var previewWidth = 0
    private var previewHeight = 0
    private var scanningEnabled = false
    private var decoding = false
    private var lastAttemptMs = 0L
    private var lastBadQr = ""
    private var lastBadQrMs = 0L
    private var checkingLink = false
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    /** Deep link del chat que pidió una notificación FCM ("/#activity?chat=...").
     * Se consume al cargar el panel: un solo salto por toque. */
    private var fcmDeepLink: String? = null

    private val decodeExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val repo = LinkingRepository()
    private val linkChecker = LinkChecker()
    private val fcmRegistrar = FcmTokenRegistrar()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = SecureStore(this)

        scannerView = findViewById(R.id.scannerView)
        webView = findViewById(R.id.webView)
        webErrorView = findViewById(R.id.webErrorView)
        txtScannerError = findViewById(R.id.txtScannerError)
        scannerProgress = findViewById(R.id.scannerProgress)
        surfaceView = findViewById(R.id.cameraPreview)

        findViewById<Button>(R.id.btnRetryWeb).setOnClickListener { loadPanel() }

        setupWebView()
        surfaceView.holder.addCallback(this)

        // Toque de una notificación FCM: abrir el panel en ese chat.
        fcmDeepLink = FcmPayload.chatUrlFromExtras(
            intent?.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_PHONE),
            intent?.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_URL)
        )

        if (store.isLinked) {
            showWebView()
            requestNotificationPermissionIfNeeded()
            registerFcmTokenIfLinked()
        } else {
            showScanner(null)
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        fcmDeepLink = FcmPayload.chatUrlFromExtras(
            intent?.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_PHONE),
            intent?.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_URL)
        )
        if (webView.visibility == View.VISIBLE) loadPanel()
        else if (store.isLinked) showWebView()
    }

    /**
     * Envía el token FCM al servidor (si hay vínculo). Si Firebase no está
     * configurado (sin google-services.json real, sin Play Services) el
     * token falla y la app sigue funcionando sin notificaciones: no se
     * muestra nada al usuario y no se crashea.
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

    /** Android 13+: permiso para mostrar notificaciones. Con targetSdk 30
     * el sistema lo concede solo al instalar, así que esto casi nunca
     * muestra el diálogo; queda para cuando se suba el targetSdk. Se usa
     * el literal porque compileSdk es 30 y TIRAMISU/POST_NOTIFICATIONS
     * (API 33) no existen en ese android.jar. */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") !=
                PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf("android.permission.POST_NOTIFICATIONS"),
                REQ_NOTIFICATIONS
            )
        }
    }

    // ------------------------------------------------------------- escáner
    // v1.0.2: sin menú en el teléfono (Hugo lo pidió así). No hay botón ⋮
    // ni "Volver a escanear" / "Desvincular" manual: el re-escaneo es
    // automático (checkLinkAsync: si /mobile/me dice no vinculado, se
    // borra el token y se vuelve al escáner) y Desvincular se hace desde
    // el panel de la PC, en Configuración > Móvil. No hay gesto oculto.

    private fun showScanner(message: String?) {
        stopCamera()
        webView.visibility = View.GONE
        webErrorView.visibility = View.GONE
        scannerView.visibility = View.VISIBLE
        if (message != null) showScannerError(message) else txtScannerError.visibility = View.GONE
        scannerProgress.visibility = View.GONE
        when {
            checkSelfPermission(Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED -> startScanner()
            shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> {
                Toast.makeText(this, R.string.scan_need_camera, Toast.LENGTH_LONG).show()
                requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
            }
            else -> requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
        }
    }

    private fun showScannerError(msg: String) {
        txtScannerError.text = msg
        txtScannerError.visibility = View.VISIBLE
    }

    private fun startScanner() {
        cameraId = findBackCamera()
        if (cameraId < 0) {
            showScannerError(getString(R.string.scan_no_camera_device))
            return
        }
        scanningEnabled = true
        decoding = false
        if (surfaceView.holder.surface?.isValid == true) openCamera()
    }

    private fun findBackCamera(): Int {
        val n = Camera.getNumberOfCameras()
        val info = Camera.CameraInfo()
        for (i in 0 until n) {
            Camera.getCameraInfo(i, info)
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) return i
        }
        return -1
    }

    private fun openCamera() {
        if (camera != null || !scanningEnabled) return
        try {
            val cam = Camera.open(cameraId)
            camera = cam
            val params = cam.parameters
            val sizes = params.supportedPreviewSizes
            // La más pequeña que dé detalle para el QR (menos CPU por frame).
            val size = sizes?.filter { it.width >= 640 }?.minByOrNull { it.width * it.height }
                ?: sizes?.firstOrNull()
            size?.let {
                previewWidth = it.width
                previewHeight = it.height
                params.setPreviewSize(it.width, it.height)
            }
            params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                .takeIf { params.supportedFocusModes?.contains(it) == true }
                ?: params.focusMode
            cam.parameters = params
            cam.setDisplayOrientation(90)
            cam.setPreviewDisplay(surfaceView.holder)
            cam.setPreviewCallback(this)
            cam.startPreview()
        } catch (e: Exception) {
            showScannerError(getString(R.string.scan_no_camera_device))
            camera = null
        }
    }

    private fun stopCamera() {
        scanningEnabled = false
        try {
            camera?.setPreviewCallback(null)
            camera?.stopPreview()
            camera?.release()
        } catch (ignored: Exception) {
        }
        camera = null
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (scannerView.visibility == View.VISIBLE && scanningEnabled) openCamera()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
    override fun surfaceDestroyed(holder: SurfaceHolder) = stopCamera()

    override fun onPreviewFrame(data: ByteArray?, cam: Camera?) {
        if (!scanningEnabled || decoding || data == null) return
        val now = System.currentTimeMillis()
        if (now - lastAttemptMs < 150) return // ~6 intentos por segundo como mucho
        lastAttemptMs = now
        decoding = true
        val bytes = data.copyOf()
        val w = previewWidth
        val h = previewHeight
        decodeExecutor.execute {
            val text = tryDecodeQr(bytes, w, h)
            runOnUiThread {
                decoding = false
                if (text != null) onQrRead(text)
            }
        }
    }

    /** Decodifica el frame tal cual y rotado 90° (la cámara entrega paisaje). */
    private fun tryDecodeQr(data: ByteArray, w: Int, h: Int): String? {
        if (w <= 0 || h <= 0 || data.size < w * h) return null
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val reader = QRCodeReader()
        val attempts = listOf(
            Triple(data, w, h),
            Triple(rotateYuv90(data, w, h), h, w)
        )
        for ((bytes, bw, bh) in attempts) {
            try {
                val source = PlanarYUVLuminanceSource(bytes, bw, bh, 0, 0, bw, bh, false)
                val result = reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
                return result.text
            } catch (ignored: Exception) {
            }
        }
        return null
    }

    /** Rota solo el plano Y (luminancia, lo único que lee ZXing) 90° a la derecha. */
    private fun rotateYuv90(data: ByteArray, w: Int, h: Int): ByteArray {
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                out[x * h + (h - y - 1)] = data[y * w + x]
            }
        }
        return out
    }

    private fun onQrRead(text: String) {
        if (!scanningEnabled) return
        when (val parsed = QrParser.parse(text)) {
            is QrParseResult.Error -> {
                // No bloquearse: avisa y sigue escaneando (sin repetir el
                // mismo QR malo cada 150 ms).
                val now = System.currentTimeMillis()
                if (text != lastBadQr || now - lastBadQrMs > 3000) {
                    lastBadQr = text
                    lastBadQrMs = now
                    showScannerError(getString(R.string.scan_bad_qr))
                }
            }
            is QrParseResult.Ok -> {
                scanningEnabled = false
                scannerProgress.visibility = View.VISIBLE
                txtScannerError.visibility = View.GONE
                thread {
                    val deviceId = DeviceId.getOrCreate(store)
                    val result = repo.pair(parsed.payload.serverUrl, parsed.payload.code, deviceId)
                    runOnUiThread {
                        scannerProgress.visibility = View.GONE
                        when (result) {
                            is PairResult.Ok -> {
                                store.saveLink(parsed.payload.serverUrl, result.deviceToken, deviceId)
                                Toast.makeText(this, R.string.scan_linked, Toast.LENGTH_SHORT).show()
                                showWebView()
                                requestNotificationPermissionIfNeeded()
                                registerFcmTokenIfLinked()
                            }
                            is PairResult.Error -> {
                                showScannerError(result.message)
                                scanningEnabled = true
                            }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------- WebView

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = true
            // El panel usa fetch/XHR; el puente Android cubre el token.
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        webView.addJavascriptInterface(
            WebAppInterface { store.loadLink()?.deviceToken },
            "Android"
        )
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                val host = request.url.host ?: return false
                val serverHost = try {
                    android.net.Uri.parse(store.loadLink()?.serverUrl ?: "").host
                } catch (e: Exception) {
                    null
                }
                // Dentro del panel nos quedamos; lo demás, al navegador.
                return if (host == serverHost) {
                    false
                } else {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    true
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse
            ) {
                // Un 401 en /api = el token ya no vale -> comprobar vínculo.
                if (errorResponse.statusCode == 401 && request.url.toString().contains("/api/")) {
                    checkLinkAsync()
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    webErrorView.visibility = View.VISIBLE
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                webErrorView.visibility = View.GONE
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            // Subida de archivos del panel (fotos de los pasos del flujo).
            override fun onShowFileChooser(
                view: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                startActivityForResult(
                    Intent.createChooser(intent, getString(R.string.open_browser)),
                    REQ_FILES
                )
                return true
            }
        }
    }

    private fun showWebView() {
        stopCamera()
        scannerView.visibility = View.GONE
        webErrorView.visibility = View.GONE
        webView.visibility = View.VISIBLE
        loadPanel()
    }

    private fun loadPanel() {
        val link = store.loadLink() ?: run {
            showScanner(getString(R.string.relink_needed))
            return
        }
        webErrorView.visibility = View.GONE
        val deepLink = fcmDeepLink
        fcmDeepLink = null
        webView.loadUrl(
            link.serverUrl.trimEnd('/') + (deepLink ?: ""),
            mapOf("X-Device-Token" to link.deviceToken)
        )
    }

    /** Comprueba GET /mobile/me; si dice no vinculado, vuelve al escáner. */
    private fun checkLinkAsync() {
        if (checkingLink) return
        val link = store.loadLink() ?: return
        checkingLink = true
        thread {
            val status = linkChecker.check(link.serverUrl, link.deviceToken)
            runOnUiThread {
                checkingLink = false
                when (status) {
                    LinkStatus.NOT_LINKED -> {
                        store.clear()
                        showScanner(getString(R.string.relink_needed))
                    }
                    LinkStatus.UNKNOWN -> {
                        Toast.makeText(this, R.string.no_connection, Toast.LENGTH_SHORT).show()
                    }
                    LinkStatus.LINKED -> Unit
                }
            }
        }
    }

    // ------------------------------------------------------------- ciclo

    override fun onResume() {
        super.onResume()
        if (scannerView.visibility == View.VISIBLE) {
            if (checkSelfPermission(Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                startScanner()
            }
        } else if (webView.visibility == View.VISIBLE) {
            checkLinkAsync()
        }
    }

    override fun onPause() {
        super.onPause()
        if (scannerView.visibility == View.VISIBLE) stopCamera()
    }

    override fun onDestroy() {
        decodeExecutor.shutdownNow()
        stopCamera()
        super.onDestroy()
    }

    override fun onBackPressed() {
        if (webView.visibility == View.VISIBLE && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startScanner()
            } else {
                showScannerError(getString(R.string.scan_no_camera))
                Toast.makeText(this, R.string.scan_need_camera, Toast.LENGTH_LONG).show()
            }
        }
        // REQ_NOTIFICATIONS: si lo niega, simplemente no hay notificaciones
        // del sistema; la app sigue igual. No se insiste.
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FILES) return
        val cb = fileChooserCallback
        fileChooserCallback = null
        if (cb == null || resultCode != RESULT_OK) {
            cb?.onReceiveValue(null)
            return
        }
        val uris = mutableListOf<Uri>()
        data?.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) uris += clip.getItemAt(i).uri
        }
        data?.data?.let { uris += it }
        cb.onReceiveValue(uris.toTypedArray())
    }

    companion object {
        private const val REQ_CAMERA = 1001
        private const val REQ_FILES = 1002
        private const val REQ_NOTIFICATIONS = 1003
    }
}
