package com.hugo.whatsappcrm

import android.Manifest
import android.os.Build

/**
 * Permisos que pide la app al arrancar (v2.2.0, pedido 4), en el
 * primer arranque, con explicación breve en español, ANTES de llegar
 * al escáner o a la lista.
 *
 *  - POST_NOTIFICATIONS (Android 13+, SDK 33): para que se vean los
 *    avisos FCM de cliente nuevo y de filtro. Con targetSdk 30 el
 *    sistema lo concede solo al instalar en Android 13, pero se pide
 *    igual por si el teléfono lo revocó; en Android 12 o menos no
 *    existe este permiso y no se pide.
 *  - CAMERA: para leer el QR de vinculación (sin ella no se puede
 *    escanear; el escáner lo vuelve a pedir cuando toque usarlo).
 *
 * Orden de petición (v2.4.3, defecto 2): DE UNO EN UNO, primero
 * NOTIFICACIONES y después CÁMARA (ver permissionRequestOrder).
 * Antes se pedían los dos juntos y al permitir la cámara el
 * escáner arrancaba solo sin dar chance a las notificaciones. Si
 * el usuario niega uno, se sigue con el siguiente sin crashear y
 * sin abrir la cámara; al final se entra a la app igual.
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

    /**
     * Orden en que se piden los permisos (v2.4.3, defecto 2): DE UNO
     * EN UNO, primero NOTIFICACIONES (solo en SDK 33+, donde existe)
     * y después CÁMARA. En SDK menor no existe el permiso de
     * notificaciones y solo se pide la cámara. Este orden es el que
     * manda la puerta de permisos; requiredPermissions() sigue
     * existiendo como el CONJUNTO de permisos que tocan (lo usa
     * anyMissing), sin orden de petición.
     */
    fun permissionRequestOrder(sdkInt: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdkInt >= 33) listOf(POST_NOTIFICATIONS, Manifest.permission.CAMERA)
        else listOf(Manifest.permission.CAMERA)

    /** ¿Falta alguno de los que tocan en esta versión? */
    fun anyMissing(granted: Set<String>, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        requiredPermissions(sdkInt).any { it !in granted }

    const val EXPLANATION_TITLE = "Permisos para que la app funcione"
    const val EXPLANATION_BODY =
        "La app necesita las notificaciones para avisarte cuando llegue un cliente nuevo " +
            "o un cliente entre en un filtro, y la cámara para leer el QR de vinculación. Sin ellos, la app sigue " +
            "funcionando, pero no podrás recibir avisos ni escanear el QR."
    const val CAMERA_LINE = "Cámara: para leer el QR de Configuración > Móvil."
    const val NOTIFICATIONS_LINE = "Notificaciones: para avisarte de clientes nuevos y filtros."
    const val MIC_LINE = "Micrófono: para grabar audios en el chat (se pide al tocar el micrófono)."
}
