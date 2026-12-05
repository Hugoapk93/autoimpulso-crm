package com.hugo.whatsappcrm

import android.Manifest
import android.os.Build

/**
 * Permisos que pide la app al arrancar (v2.2.0, pedido 4), en el
 * primer arranque, con explicación breve en español, ANTES de llegar
 * al escáner o a la lista.
 *
 *  - CAMERA: para leer el QR de vinculación (sin ella no se puede
 *    escanear; el escáner lo vuelve a pedir cuando toque usarlo).
 *  - POST_NOTIFICATIONS (Android 13+, SDK 33): para que se vean los
 *    avisos FCM de cliente nuevo y de filtro. Con targetSdk 30 el
 *    sistema lo concede solo al instalar en Android 13, pero se pide
 *    igual por si el teléfono lo revocó; en Android 12 o menos no
 *    existe este permiso y no se pide.
 *
 * Si el usuario los niega, la app sigue funcionando en lo que pueda
 * (lista y chat sin notificaciones; escáner con su propio aviso de
 * "sin permiso de cámara") y puede volver a pedirlos cuando toque
 * usar la cámara o las notificaciones. Nunca se crashea por un
 * permiso negado y nunca se bloquea la entrada a la app.
 *
 * La decisión de "ya se pidió una vez" vive en SecureStore
 * (permissionsAsked) para no preguntar en cada arranque.
 */
object AppPermissions {

    /**
     * Cadena literal, no Manifest.permission.POST_NOTIFICATIONS: ese
     * permiso no existe en el android.jar de API 30 que usa la suite
     * unitaria sin Gradle, y este archivo es puro (debe compilar ahí).
     * En el teléfono vale lo mismo ("android.permission.POST_NOTIFICATIONS").
     */
    const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"

    /** Micrófono (v2.3.0): para grabar audios en el chat. Se pide al
     * tocar el micrófono, no en el primer arranque (como la cámara
     * del escáner, que también se vuelve a pedir cuando toca usarla).
     * Manifest.permission.RECORD_AUDIO sí existe en API 30. */
    val RECORD_AUDIO = Manifest.permission.RECORD_AUDIO

    /** Permisos a pedir según la versión de Android del teléfono. */
    fun requiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        val out = mutableListOf(Manifest.permission.CAMERA)
        if (sdkInt >= 33) out += POST_NOTIFICATIONS
        return out
    }

    /** ¿Falta alguno de los que tocan en esta versión? */
    fun anyMissing(granted: Set<String>, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        requiredPermissions(sdkInt).any { it !in granted }

    const val EXPLANATION_TITLE = "Permisos para que la app funcione"
    const val EXPLANATION_BODY =
        "La app necesita la cámara para leer el QR de vinculación y " +
            "las notificaciones para avisarte cuando llegue un cliente nuevo " +
            "o un cliente entre en un filtro. Sin ellos, la app sigue " +
            "funcionando, pero no podrás escanear el QR ni recibir avisos."
    const val CAMERA_LINE = "Cámara: para leer el QR de Configuración > Móvil."
    const val NOTIFICATIONS_LINE = "Notificaciones: para avisarte de clientes nuevos y filtros."
    const val MIC_LINE = "Micrófono: para grabar audios en el chat (se pide al tocar el micrófono)."
}
