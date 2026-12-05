package com.hugo.whatsappcrm

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Imágenes del bot nuevo ESM, dentro de la burbuja (v2.1.0).
 *
 * El bot guarda la multimedia que llega por WhatsApp en
 * `public/uploads/` y la sirve como archivo estático en
 * `express.static(public)` (src/app.js:75), SIN auth: un
 * `mediaUrl` es `/uploads/media_....jpeg` y se baja con un GET
 * normal a `<serverUrl>/uploads/...`. Aun así se manda el
 * `x-api-token` por si el bot algún día protege esa ruta: el
 * estático lo ignora hoy y no estorba.
 *
 * Sin Coil ni Glide (dependencia nueva, build sin verificar en
 * Actions): se baja con HttpURLConnection y se decodifica con
 * BitmapFactory, con downsampling a 1024 px como mucho para no
 * reventar la memoria con fotos grandes.
 */
object MediaLoader {

    /** Ancho/alto máximo de la imagen decodificada (px). */
    const val MAX_DIMENSION_PX = 1024

    /** Caché en memoria (LRU simple): url absoluta -> bitmap. */
    private val cache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean {
            return size > 32
        }
    }

    /**
     * URL absoluta de una imagen del bot. null si no hay media, si es
     * la cadena literal "null", si está en blanco o si no es una ruta
     * usable. Una URL http(s) ya absoluta se deja tal cual.
     */
    fun resolveMediaUrl(serverUrl: String, mediaUrl: String?): String? {
        val clean = Models.nullSafe(mediaUrl) ?: return null
        if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
        val base = serverUrl.trimEnd('/')
        if (base.isEmpty()) return null
        return base + "/" + clean.trimStart('/')
    }

    /** true si el mensaje es una imagen que se puede mostrar (foto o sticker). */
    fun isImageMedia(type: String?, mediaUrl: String?): Boolean {
        val t = type?.lowercase()?.trim() ?: ""
        if (t == "image" || t == "sticker") return true
        if (t == "video" || t == "audio" || t == "document" || t == "contact" || t == "poll") return false
        val lower = (mediaUrl ?: "").lowercase()
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif")
    }

    /** Etiqueta del archivo cuando NO es una imagen (vídeo, audio, documento...). */
    fun nonImageLabel(type: String?, mediaUrl: String?): String {
        return when (type?.lowercase()?.trim()) {
            "video" -> "🎥 Vídeo"
            "audio" -> "🎵 Audio"
            "sticker" -> "👾 Sticker"
            "document" -> "📄 Documento"
            "contact" -> "👤 Contacto"
            "poll" -> "📊 Encuesta"
            else -> {
                val lower = (mediaUrl ?: "").lowercase()
                when {
                    lower.endsWith(".mp4") || lower.endsWith(".mov") -> "🎥 Vídeo"
                    lower.endsWith(".ogg") || lower.endsWith(".mp3") -> "🎵 Audio"
                    lower.endsWith(".pdf") -> "📄 Documento"
                    else -> "📎 Multimedia"
                }
            }
        }
    }

    /**
     * Baja y decodifica una imagen. null si no se puede (404, no es
     * imagen, red caída). Nunca lanza: el llamador pinta el
     * placeholder. Usa la caché en memoria.
     */
    fun load(absoluteUrl: String, deviceToken: String?): Bitmap? {
        synchronized(cache) {
            cache[absoluteUrl]?.let { return it }
        }
        val bytes = try {
            download(absoluteUrl, deviceToken)
        } catch (e: Exception) {
            return null
        } ?: return null
        val bitmap = decodeScaled(bytes) ?: return null
        synchronized(cache) { cache[absoluteUrl] = bitmap }
        return bitmap
    }

    fun cached(absoluteUrl: String): Bitmap? = synchronized(cache) { cache[absoluteUrl] }

    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    /** Baja los bytes (público para probarlo sin decodificar en JVM). */
    fun download(absoluteUrl: String, deviceToken: String?): ByteArray? {
        val conn = (URL(absoluteUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "image/*, */*")
            if (!deviceToken.isNullOrBlank()) setRequestProperty("x-api-token", deviceToken)
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return null
        }
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input -> input.copyTo(out) }
        conn.disconnect()
        return out.toByteArray()
    }

    /** Decodifica con downsampling para que ningún lado pase de 1024 px. */
    internal fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > MAX_DIMENSION_PX || bounds.outHeight / sample > MAX_DIMENSION_PX) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
