package com.hugo.whatsappcrm

import org.json.JSONArray
import org.json.JSONObject

/**
 * Multimedia del chat (v2.3.0): clip, audio, contacto y encuesta, contra
 * la API real del bot NUEVO ESM. Espejo del panel web (public/js/
 * chat/mediaUi.js, chatInput.js y utils.js). Todo puro Kotlin (sin
 * Android) para probarlo en JVM contra los mismos límites del panel.
 *
 * Endpoints verificados en src/api/routes.js (no supuestos):
 *  - POST /api/upload (multipart, campo `images`, hasta 10 archivos)
 *    -> {urls:['/uploads/<nombre>']}. La subida NO lleva JSON: es
 *    multipart/form-data. Exige `x-api-token` (router.use en la línea
 *    156: TODAS las rutas /api lo exigen; el deviceToken vale).
 *  - POST /api/send-message {phone, text, mediaUrl, mediaType,
 *    mimetype, fileName, contact, poll} -> {success:true}; 503 si el
 *    bot está offline. mediaType: 'image' (por defecto), 'document',
 *    'video', 'audio', 'sticker', 'contact', 'poll' (routes.js:554).
 *    contact: {displayName, vcard}; poll: {name, values:[...]}.
 *    src/services/messageSender.js: los archivos (documento, vídeo,
 *    audio, sticker) ya tienen que estar en public/uploads (los sube
 *    /api/upload); el audio se manda como audio NORMAL, no como nota
 *    de voz PTT (sin ptt:true).
 *
 * Límites del panel (public/js/utils.js):
 *  - Imagen ≤ 10 MB (MAX_IMAGE_BYTES), vídeo ≤ 50 MB, documento
 *    ≤ 50 MB. El sticker es una foto convertida a webp máx. 512 px
 *    (canvas en el panel; Bitmap en Android, ver MediaPicker).
 *  - Encuesta: pregunta + 2 a 12 opciones (mediaUi.js addPollOption
 *    corta en 12; sendPoll exige al menos 2).
 *
 * DIFERENCIA NATIVA — AUDIO (ver NOTAS.md): el panel graba con
 * MediaRecorder en webm/opus y manda audio/webm. En Android
 * MediaRecorder NO graba webm/opus de forma fiable: se graba en AAC
 * dentro de .m4a (MPEG_4/AAC) y se manda como mediaType 'audio',
 * mimetype 'audio/mp4', fileName 'audio.m4a'. Sigue siendo audio
 * normal (no PTT), igual que el panel. Sin verificar en vivo: si
 * WhatsApp rechaza el m4a, el envío falla y se avisa (como el panel
 * avisa del webm).
 */
data class SavedContact(val name: String, val phone: String)

object ChatMedia {

    const val MAX_IMAGE_BYTES = 10L * 1024 * 1024
    const val MAX_VIDEO_BYTES = 50L * 1024 * 1024
    const val MAX_DOC_BYTES = 50L * 1024 * 1024
    const val MAX_POLL_OPTIONS = 12
    const val MIN_POLL_OPTIONS = 2

    /** Tipo MIME del audio grabado en Android (AAC en .m4a). */
    const val AUDIO_MIMETYPE = "audio/mp4"

    /** Máximo de contactos que pinta el selector (panel: slice(0, 50)). */
    const val CONTACT_PICKER_MAX = 50

    // ---------------------------------------------------------- validación
    /**
     * Foto o vídeo del clip (utils.js validateMediaFile): el vídeo
     * hasta 50 MB; si no es vídeo, tiene que ser imagen ≤ 10 MB.
     * Devuelve el mensaje de error o null si pasa.
     */
    fun validateMediaFile(mimeType: String?, sizeBytes: Long): String? {
        if (mimeType != null && mimeType.startsWith("video/")) {
            if (sizeBytes > MAX_VIDEO_BYTES) {
                return "El video pesa ${sizeBytes / 1048576} MB, el máximo es 50 MB"
            }
            return null
        }
        return validateImageFile(mimeType, sizeBytes)
    }

    /** Solo imágenes ≤ 10 MB (utils.js validateImageFile). */
    fun validateImageFile(mimeType: String?, sizeBytes: Long): String? {
        if (mimeType == null || !mimeType.startsWith("image/")) return "Solo se permiten imágenes"
        if (sizeBytes > MAX_IMAGE_BYTES) {
            // Locale.US: en español el decimal sería coma ("10,5 MB").
            val mb = String.format(java.util.Locale.US, "%.1f", sizeBytes / 1048576.0)
            return "La imagen pesa $mb MB, el máximo es 10 MB"
        }
        return null
    }

    /** Documento (utils.js validateDocumentFile): cualquier tipo ≤ 50 MB. */
    fun validateDocumentFile(sizeBytes: Long): String? {
        if (sizeBytes > MAX_DOC_BYTES) {
            return "El archivo pesa ${sizeBytes / 1048576} MB, el máximo es 50 MB"
        }
        return null
    }

    /** Encuesta (mediaUi.js sendPoll): pregunta + 2 a 12 opciones. */
    fun validatePoll(question: String, options: List<String>): String? {
        if (question.isBlank()) return "Escribe la pregunta"
        val values = options.map { it.trim() }.filter { it.isNotEmpty() }
        if (values.size < MIN_POLL_OPTIONS) return "La encuesta necesita al menos 2 opciones"
        if (values.size > MAX_POLL_OPTIONS) return "Máximo 12 opciones"
        return null
    }

    // ------------------------------------------------------------- tipos
    /** 'video' si el MIME es vídeo; si no, 'image' (mediaUi.js). */
    fun mediaTypeFor(mimeType: String?): String =
        if (mimeType != null && mimeType.startsWith("video/")) "video" else "image"

    /** Nombre del audio grabado (panel: 'audio-<ts>.webm'; nativo: .m4a). */
    fun audioFileName(timestampMs: Long): String = "audio-$timestampMs.m4a"

    /** Nombre del sticker subido (panel: 'sticker-<ts>.webp'). */
    fun stickerFileName(timestampMs: Long): String = "sticker-$timestampMs.webp"

    /**
     * Temporizador de grabación (chatInput.js updateRecTimer): m:ss,
     * sin ceros a la izquierda en los minutos.
     */
    fun formatRecDuration(totalSeconds: Int): String {
        val s = totalSeconds.coerceAtLeast(0)
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    /**
     * Escala del sticker (mediaUi.js uploadChatSticker): el lado mayor
     * queda en 512 px como máximo; si ya cabe, no se escala (factor 1).
     */
    fun stickerScale(width: Int, height: Int): Float {
        val maxSide = maxOf(width, height)
        if (maxSide <= 0) return 1f
        return minOf(1f, 512f / maxSide)
    }

    /** Tamaño del sticker tras aplicar la escala (mínimo 1 px por lado). */
    fun stickerTargetSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = stickerScale(width, height)
        return maxOf(1, (width * scale).toInt()) to maxOf(1, (height * scale).toInt())
    }

    // -------------------------------------------------------------- vCard
    /**
     * vCard 3.0 del contacto (mediaUi.js sendContact, líneas exactas):
     * N, FN y TEL con waid. `phoneDigits` son solo dígitos.
     */
    fun buildVCard(displayName: String, phoneDigits: String): String {
        return listOf(
            "BEGIN:VCARD",
            "VERSION:3.0",
            "N:;$displayName;;;",
            "FN:$displayName",
            "TEL;type=CELL;type=VOICE;waid=$phoneDigits:+$phoneDigits",
            "END:VCARD"
        ).joinToString("\n")
    }

    // ------------------------------------------------------- cuerpo del envío
    /**
     * Cuerpo de POST /api/send-message con multimedia. Los campos
     * opcionales solo se añaden cuando tocan (como API.sendMessage del
     * panel, public/js/api.js): mediaUrl/mediaType/mimetype/fileName
     * para archivos; contact {displayName, vcard}; poll {name, values}.
     */
    fun buildSendMediaBody(
        phone: String,
        text: String,
        mediaUrl: String?,
        mediaType: String,
        mimetype: String?,
        fileName: String?,
        contact: SavedContact? = null,
        poll: Pair<String, List<String>>? = null
    ): String {
        return JSONObject().apply {
            put("phone", phone)
            put("text", text)
            if (mediaUrl != null) put("mediaUrl", mediaUrl)
            put("mediaType", mediaType)
            if (mimetype != null) put("mimetype", mimetype)
            if (fileName != null) put("fileName", fileName)
            if (contact != null) {
                val digits = contact.phone.filter { it.isDigit() }
                put("contact", JSONObject().apply {
                    put("displayName", contact.name.ifBlank { contact.phone })
                    put("vcard", buildVCard(contact.name.ifBlank { contact.phone }, digits))
                })
            }
            if (poll != null) {
                put("poll", JSONObject().apply {
                    put("name", poll.first)
                    put("values", JSONArray(poll.second))
                })
            }
        }.toString()
    }

    /** Primera URL de {urls:[...]} (la subida devuelve una por archivo). */
    fun parseUploadResponse(body: String): String? {
        return try {
            val urls = JSONObject(body).optJSONArray("urls") ?: return null
            if (urls.length() == 0) null else urls.optString(0, "").takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    // ------------------------------------------------------------ multipart
    /** Límite del cuerpo multipart (campo `images`, como /api/upload). */
    fun multipartContentType(boundary: String): String =
        "multipart/form-data; boundary=$boundary"

    /**
     * Cuerpo multipart con UN archivo en el campo `images` (multer:
     * upload.array('images', 10)). Es el mismo formato que FormData
     * del navegador: límite, Content-Disposition con filename,
     * Content-Type del archivo, bytes y cierre.
     */
    fun buildMultipartBody(
        boundary: String,
        fieldName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): ByteArray {
        val head = "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"$fieldName\"; filename=\"$fileName\"\r\n" +
            "Content-Type: $mimeType\r\n\r\n"
        val tail = "\r\n--$boundary--\r\n"
        val headBytes = head.toByteArray(Charsets.UTF_8)
        val tailBytes = tail.toByteArray(Charsets.UTF_8)
        val out = ByteArray(headBytes.size + bytes.size + tailBytes.size)
        headBytes.copyInto(out, 0)
        bytes.copyInto(out, headBytes.size)
        tailBytes.copyInto(out, headBytes.size + bytes.size)
        return out
    }

    // ------------------------------------------------------------ contactos
    /**
     * GET /api/contacts -> [{phone, name, ...}] (routes.js:915:
     * getAllContacts, ordenados por added_at descendente). Solo se
     * guardan nombre y teléfono; las filas sin teléfono no sirven.
     */
    fun parseContacts(body: String): List<SavedContact> {
        val arr = try {
            JSONArray(body)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<SavedContact>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val phone = Models.optStrOrEmpty(o, "phone")
            if (phone.isBlank()) continue
            out += SavedContact(
                name = Models.optStrOrEmpty(o, "name"),
                phone = phone
            )
        }
        return out
    }

    /**
     * Filtro del selector de contactos (mediaUi.js
     * renderContactPickerList): por nombre o por teléfono, sin
     * importar mayúsculas; como mucho 50 resultados.
     */
    fun filterContacts(contacts: List<SavedContact>, query: String, limit: Int = CONTACT_PICKER_MAX): List<SavedContact> {
        val q = query.lowercase().trim()
        val filtered = if (q.isEmpty()) contacts else contacts.filter {
            it.name.lowercase().contains(q) || it.phone.contains(q)
        }
        return filtered.take(limit)
    }

    // ------------------------------------------------------- botones filtro
    /**
     * Opciones del paso filtro actual (chatWindow.js
     * renderQuickReplies): solo si el paso existe y su tipo es
     * 'filtro' con opciones. Cualquier otro tipo (o paso
     * desconocido) no pinta botones.
     */
    fun filterOptions(step: FlowStep?): List<FlowOption> {
        if (step == null) return emptyList()
        if (step.type != "filtro") return emptyList()
        return step.options
    }

    /** Instante actual en ISO UTC (para las burbujas optimistas). */
    fun isoNowUtc(): String {
        return try {
            java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
        } catch (e: Exception) {
            ""
        }
    }

    // ------------------------------------------------- cámara en la app
    // Cámara dentro de la app (v2.4.9, video de Hugo): Camera1, la
    // misma del escáner QR, sin CameraX ni dependencias nuevas
    // (compileSdk 33 / Compose BOM 2022.12.00 se quedan como están;
    // CameraX pediría subir dependencias y re-verificar todo el
    // proyecto). Modos como WhatsApp: Video / Foto / Nota de video.
    // Foto captura JPEG y va a la misma vista previa con pie de
    // siempre; Video graba mp4 con MediaRecorder; Nota de video
    // graba con la frontal, máximo 60 s, y se envía como vídeo
    // normal (el bot no puede mandar la nota redonda de WhatsApp:
    // límite honesto, ver NOTAS.md).

    /** Modos de la cámara, en el orden del video: Video, Foto, Nota. */
    enum class CameraMode { VIDEO, FOTO, NOTA_VIDEO }

    /** Etiqueta de cada modo, como en el video. */
    fun cameraModeLabel(mode: CameraMode): String = when (mode) {
        CameraMode.VIDEO -> "Video"
        CameraMode.FOTO -> "Foto"
        CameraMode.NOTA_VIDEO -> "Nota de video"
    }

    /** La nota de video dura como máximo 60 s, como WhatsApp. */
    const val VIDEO_NOTE_MAX_SECONDS = 60

    /** Nombre de la foto capturada en la app. */
    fun cameraPhotoFileName(timestampMs: Long): String = "foto-$timestampMs.jpg"

    /** Nombre del vídeo grabado en la app. */
    fun cameraVideoFileName(timestampMs: Long): String = "video-$timestampMs.mp4"

    // --------------------------------- apertura de la cámara (v2.4.13)
    // BUG (Hugo, v2.4.12): al abrir la cámara por primera vez se
    // cerraba sola, hasta dos veces; a la tercera abría normal.
    // Causa en el código: ChatCameraScreen lanzaba DOS peticiones
    // de permiso en paralelo al componer, cada una en su propio
    // LaunchedEffect(Unit): la de CÁMARA (si faltaba) y la de
    // ALMACENAMIENTO para la tira de recientes (la primera vez,
    // storage_asked). Android solo muestra un diálogo de permiso
    // a la vez: la petición que pierde devuelve false sin diálogo
    // (cancelada), y el callback de cámara trataba ese false como
    // "negado" y cerraba la pantalla con onClose() — el único
    // onClose automático de la pantalla. Al reabrir ya no competía
    // la de almacenamiento (storage_asked ya estaba puesto) y la
    // cámara abría normal. Regla nueva, secuencial como la de
    // arranque (v2.4.5): NUNCA dos diálogos a la vez. Primero la
    // cámara; solo con la cámara concedida se pide el
    // almacenamiento, y su respuesta jamás cierra la cámara.

    /** Qué toca al abrir la cámara del chat (un solo diálogo a la vez). */
    enum class CameraOpenAction {
        /** Pedir el permiso de cámara y esperar SU respuesta. */
        ASK_CAMERA,
        /** Cámara concedida: pedir almacenamiento (tira de recientes). */
        ASK_STORAGE,
        /** Almacenamiento concedido: cargar la tira de recientes. */
        LOAD_RECENTS,
        /** Quedarse abierto sin tira (almacenamiento negado/ya pedido). */
        STAY_OPEN,
        /** Cámara negada de verdad: avisar y cerrar. */
        CLOSE_DENIED
    }

    /**
     * Primera acción al abrir la cámara. Sin permiso de cámara se
     * pide SOLO la cámara: el almacenamiento ni se toca hasta que
     * la cámara esté concedida (antes competían y la cancelada
     * cerraba la pantalla).
     */
    fun cameraOpenFirstAction(
        cameraGranted: Boolean,
        storageGranted: Boolean,
        storageAsked: Boolean
    ): CameraOpenAction = when {
        !cameraGranted -> CameraOpenAction.ASK_CAMERA
        storageGranted -> CameraOpenAction.LOAD_RECENTS
        !storageAsked -> CameraOpenAction.ASK_STORAGE
        else -> CameraOpenAction.STAY_OPEN
    }

    /**
     * Respuesta del diálogo de cámara. [callbackGranted] es lo que
     * devolvió el sistema y [realGranted] el estado REAL re-leído
     * con checkSelfPermission al volver: si el callback dijo false
     * pero el permiso está concedido (petición cancelada por otra
     * en paralelo, o concedido en Ajustes), la cámara se queda
     * abierta y sigue el paso del almacenamiento. Solo se cierra
     * si de verdad no hay permiso.
     */
    fun cameraPermissionResultAction(
        callbackGranted: Boolean,
        realGranted: Boolean,
        storageGranted: Boolean,
        storageAsked: Boolean
    ): CameraOpenAction =
        if (callbackGranted || realGranted) {
            cameraOpenFirstAction(
                cameraGranted = true,
                storageGranted = storageGranted,
                storageAsked = storageAsked
            )
        } else {
            CameraOpenAction.CLOSE_DENIED
        }

    /**
     * Respuesta del diálogo de almacenamiento: concedido carga la
     * tira; negado se queda sin tira. Nunca cierra la cámara.
     */
    fun storagePermissionResultAction(granted: Boolean): CameraOpenAction =
        if (granted) CameraOpenAction.LOAD_RECENTS else CameraOpenAction.STAY_OPEN

    /** Estados del flash que se ciclan al tocar el botón. */
    enum class FlashMode { OFF, ON, AUTO, TORCH }

    /**
     * Siguiente estado del flash: en Foto cicla apagado -> encendido
     * -> automático; grabando vídeo/nota, apagado -> linterna
     * (torch), que es lo único que Camera1 deja encendido fijo.
     */
    fun nextFlashMode(current: FlashMode, recordingMode: Boolean): FlashMode =
        if (recordingMode) {
            if (current == FlashMode.TORCH) FlashMode.OFF else FlashMode.TORCH
        } else {
            when (current) {
                FlashMode.OFF -> FlashMode.ON
                FlashMode.ON -> FlashMode.AUTO
                FlashMode.AUTO -> FlashMode.OFF
                FlashMode.TORCH -> FlashMode.OFF
            }
        }

    /**
     * Rotación de la VISTA PREVIA (setDisplayOrientation, fórmula
     * oficial de Camera1): [sensorOrientation] es el del
     * CameraInfo y [displayRotationDegrees] el de la pantalla
     * (0/90/180/270).
     *
     * BUG v2.4.9 corregido en v2.4.10 (video de Hugo: con la
     * frontal aparecía de cabeza): faltaba la compensación del
     * espejo de la frontal. La fórmula oficial es, para frontal,
     * (360 - ((sensor + pantalla) % 360)) % 360; sin ese paso la
     * frontal típica (sensor 270, pantalla vertical) daba 270 en
     * vez de 90: exactamente 180° de más, de cabeza. La trasera
     * típica (sensor 90, vertical) sigue en 90, como ya se veía
     * bien en el video.
     */
    fun cameraDisplayRotationDegrees(
        frontFacing: Boolean,
        sensorOrientation: Int,
        displayRotationDegrees: Int
    ): Int {
        return if (frontFacing) {
            (360 - ((sensorOrientation + displayRotationDegrees) % 360)) % 360
        } else {
            (sensorOrientation - displayRotationDegrees + 360) % 360
        }
    }

    /**
     * Rotación de la CAPTURA sin espejo: la que necesita el
     * vídeo grabado (MediaRecorder.setOrientationHint) para
     * reproducirse derecho. No lleva la compensación del espejo
     * de la vista previa, porque el archivo no va espejado: la
     * frontal típica (sensor 270, vertical) pide 270 y la
     * trasera típica (sensor 90) pide 90. Es la fórmula que ya
     * usaba la v2.4.9 para todo; el error era usarla también
     * para la vista previa y para la foto espejada.
     */
    fun cameraCaptureRotationDegrees(
        frontFacing: Boolean,
        sensorOrientation: Int,
        displayRotationDegrees: Int
    ): Int {
        return if (frontFacing) {
            (sensorOrientation + displayRotationDegrees) % 360
        } else {
            (sensorOrientation - displayRotationDegrees + 360) % 360
        }
    }

    /**
     * Elige el tamaño de foto: el mayor que no pase de 1920x1080
     * (suficiente para WhatsApp y por debajo del límite de 10 MB
     * del panel con JPEG al 90 %); si todos pasan, el menor.
     * [sizes] son pares (ancho, alto) tal como los da Camera1
     * (en paisaje). null si no hay tamaños.
     */
    fun choosePictureSize(sizes: List<Pair<Int, Int>>): Pair<Int, Int>? {
        if (sizes.isEmpty()) return null
        val within = sizes.filter { it.first <= 1920 && it.second <= 1080 }
        return if (within.isNotEmpty()) {
            within.maxByOrNull { it.first.toLong() * it.second }
        } else {
            sizes.minByOrNull { it.first.toLong() * it.second }
        }
    }

    /**
     * Elige el tamaño de vista previa/grabación: el más cercano a
     * 1280x720 sin pasarse mucho (vídeo que el bot acepta, ≤ 50 MB
     * con el tope de MediaRecorder); si todos son menores, el mayor.
     */
    fun chooseVideoSize(sizes: List<Pair<Int, Int>>): Pair<Int, Int>? {
        if (sizes.isEmpty()) return null
        val within = sizes.filter { it.first <= 1280 && it.second <= 720 }
        return if (within.isNotEmpty()) {
            within.maxByOrNull { it.first.toLong() * it.second }
        } else {
            sizes.minByOrNull { it.first.toLong() * it.second }
        }
    }
}
