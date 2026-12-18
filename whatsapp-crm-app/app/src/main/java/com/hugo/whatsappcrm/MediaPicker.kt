package com.hugo.whatsappcrm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream

/**
 * Archivos elegidos del teléfono (v2.3.0, clip del chat).
 *
 * El selector es ActivityResultContracts.OpenDocument (sin librerías
 * nuevas): Foto/Video con los MIME de imagen y de vídeo, Documento
 * con cualquier tipo, Sticker con los MIME de imagen. Aquí solo se
 * lee el contenido del Uri y se convierte el sticker; la validación
 * de tamaño/tipo vive en ChatMedia (pura, probada en JVM) y la subida
 * en CrmApi.
 */
data class PickedFile(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    /** Uri original, para previsualizar el vídeo sin copiarlo. */
    val uri: Uri? = null
)

object MediaPicker {

    /**
     * Lee un Uri del selector: bytes, nombre, MIME y tamaño. null si
     * no se pudo leer (el selector se cerró o el archivo ya no
     * existe). El nombre viene de OpenableColumns.DISPLAY_NAME; si
     * no lo trae, se usa el último segmento del Uri.
     */
    fun readPickedFile(context: Context, uri: Uri): PickedFile? {
        val resolver = context.contentResolver
        var displayName: String? = null
        var size = -1L
        try {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (e: Exception) {
            // Sin metadatos se sigue: el nombre y el tamaño se sacan del contenido.
        }
        val bytes = try {
            resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        } catch (e: Exception) {
            return null
        }
        val mime = try {
            resolver.getType(uri)
        } catch (e: Exception) {
            null
        } ?: guessMime(displayName)
        val name = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "archivo"
        return PickedFile(
            bytes = bytes,
            fileName = name,
            mimeType = mime,
            sizeBytes = if (size >= 0) size else bytes.size.toLong(),
            uri = uri
        )
    }

    /** MIME por extensión, solo para cuando el sistema no lo da. */
    fun guessMime(fileName: String?): String {
        return when (fileName?.substringAfterLast('.', "")?.lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "txt" -> "text/plain"
            "zip" -> "application/zip"
            "mp3" -> "audio/mpeg"
            "ogg", "opus" -> "audio/ogg"
            "m4a" -> "audio/mp4"
            else -> "application/octet-stream"
        }
    }

    /** Decodifica una imagen para la vista previa (null si no es imagen). */
    fun decodeBitmap(bytes: ByteArray): Bitmap? {
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Convierte una foto a sticker (mediaUi.js uploadChatSticker):
     * se escala para que el lado mayor quede en 512 px y se exporta
     * a webp con calidad 92, que es lo que WhatsApp usa para
     * stickers. null si la foto no se pudo leer. El nombre del
     * archivo subido lo pone ChatMedia.stickerFileName.
     */
    fun stickerBytes(bytes: ByteArray): ByteArray? {
        val src = decodeBitmap(bytes) ?: return null
        return try {
            val (w, h) = ChatMedia.stickerTargetSize(src.width, src.height)
            val scaled = if (w == src.width && h == src.height) src
            else Bitmap.createScaledBitmap(src, w, h, true)
            val out = ByteArrayOutputStream()
            val ok = scaled.compress(Bitmap.CompressFormat.WEBP, 92, out)
            if (scaled !== src) {
                try {
                    scaled.recycle()
                } catch (ignored: Exception) {
                }
            }
            try {
                src.recycle()
            } catch (ignored: Exception) {
            }
            if (!ok) null else out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }
}
