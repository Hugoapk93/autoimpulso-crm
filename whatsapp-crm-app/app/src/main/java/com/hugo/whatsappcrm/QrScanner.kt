package com.hugo.whatsappcrm

import android.hardware.Camera
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.PlanarYUVLuminanceSource
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Escáner QR reutilizado de v1.1.0 (Camera1 + ZXing core 3.5.2, sin
 * CameraX/ML Kit): misma cámara trasera, mismo tamaño de vista previa
 * (la más pequeña >= 640 px), mismo decode a ~6 intentos/s con rotación
 * 90° del plano Y. Cambia solo la envoltura: antes vivía en MainActivity
 * (Views) y ahora es un controlador que Compose monta con AndroidView.
 */
class QrScannerController(
    private val onQrRead: (String) -> Unit
) : SurfaceHolder.Callback, Camera.PreviewCallback {

    private var camera: Camera? = null
    private var cameraId: Int = -1
    private var previewWidth = 0
    private var previewHeight = 0
    private var scanningEnabled = false
    private var decoding = false
    private var lastAttemptMs = 0L
    private var surfaceView: SurfaceView? = null
    private val decodeExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    /** true si el teléfono tiene cámara trasera. */
    fun hasBackCamera(): Boolean = findBackCamera() >= 0

    fun attach(surfaceView: SurfaceView) {
        this.surfaceView = surfaceView
        surfaceView.holder.addCallback(this)
    }

    fun start() {
        cameraId = findBackCamera()
        if (cameraId < 0) return
        scanningEnabled = true
        decoding = false
        val holder = surfaceView?.holder
        if (holder?.surface?.isValid == true) openCamera()
    }

    fun stop() {
        scanningEnabled = false
        try {
            camera?.setPreviewCallback(null)
            camera?.stopPreview()
            camera?.release()
        } catch (ignored: Exception) {
        }
        camera = null
    }

    fun pauseDecoding() {
        scanningEnabled = false
    }

    fun resumeDecoding() {
        if (camera != null) scanningEnabled = true
    }

    fun release() {
        stop()
        decodeExecutor.shutdownNow()
        surfaceView?.holder?.removeCallback(this)
        surfaceView = null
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
            val holder = surfaceView?.holder ?: return
            cam.setPreviewDisplay(holder)
            cam.setPreviewCallback(this)
            cam.startPreview()
        } catch (e: Exception) {
            camera = null
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (scanningEnabled) openCamera()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        stop()
    }

    override fun onPreviewFrame(data: ByteArray?, cam: Camera?) {
        if (!scanningEnabled || decoding || data == null) return
        val now = System.currentTimeMillis()
        if (now - lastAttemptMs < 150) return // ~6 intentos por segundo
        lastAttemptMs = now
        decoding = true
        val bytes = data.copyOf()
        val w = previewWidth
        val h = previewHeight
        decodeExecutor.execute {
            val text = tryDecodeQr(bytes, w, h)
            if (text != null) {
                scanningEnabled = false
                decoding = false
                onQrRead(text)
            } else {
                decoding = false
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
}
