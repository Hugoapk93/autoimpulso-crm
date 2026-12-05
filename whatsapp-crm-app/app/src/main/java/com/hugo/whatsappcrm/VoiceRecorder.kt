package com.hugo.whatsappcrm

import android.media.MediaRecorder
import java.io.File

/**
 * Grabación de audio del chat (v2.3.0).
 *
 * DIFERENCIA CON EL PANEL (ver ChatMedia.kt y NOTAS.md): el panel
 * graba con MediaRecorder en webm/opus y manda audio/webm. En Android
 * MediaRecorder NO graba webm/opus de forma fiable, así que aquí se
 * graba en AAC dentro de .m4a (MPEG_4/AAC) y se manda como mediaType
 * 'audio', mimetype 'audio/mp4', fileName 'audio.m4a'. Sigue siendo
 * audio NORMAL (no nota de voz PTT), igual que el panel: el servidor
 * lo manda sin ptt:true (messageSender.js).
 *
 * El archivo vive en cacheDir (se borra con cancel() o tras enviarlo,
 * para no dejar audios en el teléfono). stop() puede fallar si la
 * grabación fue demasiado corta: en ese caso devuelve null y borra
 * el archivo, en vez de crashear.
 */
class VoiceRecorder(private val cacheDir: File) {

    private var recorder: MediaRecorder? = null
    private var outFile: File? = null
    private var startMs: Long = 0L

    val isRecording: Boolean get() = recorder != null

    /** Segundos grabados hasta ahora (0 si no está grabando). */
    fun elapsedSeconds(nowMs: Long = System.currentTimeMillis()): Int {
        if (recorder == null) return 0
        return ((nowMs - startMs) / 1000).toInt().coerceAtLeast(0)
    }

    /** Empieza a grabar. false si el micrófono no se pudo abrir. */
    fun start(): Boolean {
        if (recorder != null) return false
        val file = File(cacheDir, ChatMedia.audioFileName(System.currentTimeMillis()))
        val rec = try {
            MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            try {
                file.delete()
            } catch (ignored: Exception) {
            }
            return false
        }
        recorder = rec
        outFile = file
        startMs = System.currentTimeMillis()
        return true
    }

    /**
     * Para y devuelve el archivo .m4a (o null si no había nada que
     * guardar). El llamador decide enviarlo o borrarlo.
     */
    fun stop(): File? {
        val rec = recorder ?: return null
        recorder = null
        val file = outFile
        outFile = null
        try {
            rec.stop()
        } catch (e: Exception) {
            try {
                file?.delete()
            } catch (ignored: Exception) {
            }
            try {
                rec.release()
            } catch (ignored: Exception) {
            }
            return null
        }
        try {
            rec.release()
        } catch (ignored: Exception) {
        }
        if (file == null || !file.exists() || file.length() == 0L) {
            try {
                file?.delete()
            } catch (ignored: Exception) {
            }
            return null
        }
        return file
    }

    /** Cancela: para y borra el archivo. */
    fun cancel() {
        val rec = recorder
        recorder = null
        val file = outFile
        outFile = null
        if (rec != null) {
            try {
                rec.stop()
            } catch (ignored: Exception) {
            }
            try {
                rec.release()
            } catch (ignored: Exception) {
            }
        }
        try {
            file?.delete()
        } catch (ignored: Exception) {
        }
    }
}
