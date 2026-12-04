package com.hugo.whatsappcrm

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

/**
 * QR de WhatsApp (Baileys) en nativo: GET /api/status trae el `qr` como
 * texto y ZXing core 3.5.2 (ya incluido para leer QR) también lo genera
 * (QRCodeWriter). Sin esto, sin WebView no habría forma de ver el QR del
 * bot desde el teléfono.
 */
object WaQr {
    fun bitmap(text: String, size: Int = 512): Bitmap? {
        if (text.isBlank()) return null
        return try {
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
                }
            }
            bmp
        } catch (e: Exception) {
            null
        }
    }
}
