package com.hugo.whatsappcrm

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Guarda el vínculo cifrado: un solo blob AES-256/GCM en SharedPreferences
 * (la clave está en el Keystore). Ni la URL, ni el token, ni el deviceId
 * quedan nunca en texto plano ni se escriben en logs.
 *
 * El constructor con (prefs, crypto) existe para probar la lógica en JVM;
 * en la app se usa el constructor con Context.
 */
data class LinkData(val serverUrl: String, val deviceToken: String, val deviceId: String)

class SecureStore(
    private val prefs: SharedPreferences,
    private val crypto: AesGcmCrypto
) {
    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        AesGcmCrypto { KeystoreKeyProvider.getOrCreateKey() }
    )

    fun saveLink(serverUrl: String, deviceToken: String, deviceId: String) {
        val json = JSONObject().apply {
            put("u", serverUrl)
            put("t", deviceToken)
            put("d", deviceId)
        }.toString()
        prefs.edit().putString(KEY_LINK, crypto.encrypt(json)).apply()
    }

    fun loadLink(): LinkData? {
        val blob = prefs.getString(KEY_LINK, null) ?: return null
        val plain = crypto.decrypt(blob) ?: return null
        val json = try {
            JSONObject(plain)
        } catch (e: Exception) {
            return null
        }
        val u = Models.optStrOrEmpty(json, "u")
        val t = Models.optStrOrEmpty(json, "t")
        val d = Models.optStrOrEmpty(json, "d")
        if (u.isEmpty() || t.isEmpty() || d.isEmpty()) return null
        return LinkData(u, t, d)
    }

    fun saveDeviceId(deviceId: String) {
        prefs.edit().putString(KEY_DEVICE_ID, crypto.encrypt(deviceId)).apply()
    }

    fun loadDeviceId(): String? {
        val blob = prefs.getString(KEY_DEVICE_ID, null) ?: return null
        return crypto.decrypt(blob)?.takeIf { it.isNotBlank() }
    }

    /**
     * Token FCM del dispositivo (Firebase Cloud Messaging). Se guarda
     * cifrado igual que el vínculo, pero en clave aparte: el token es por
     * instalación, no por vínculo — sobrevive a desvincular y se vuelve a
     * enviar al servidor al vincularse de nuevo (clear() no lo borra).
     */
    fun saveFcmToken(token: String) {
        prefs.edit().putString(KEY_FCM_TOKEN, crypto.encrypt(token)).apply()
    }

    fun loadFcmToken(): String? {
        val blob = prefs.getString(KEY_FCM_TOKEN, null) ?: return null
        return crypto.decrypt(blob)?.takeIf { it.isNotBlank() }
    }

    /**
     * ¿Ya se pidieron los permisos en el primer arranque? (v2.2.0,
     * pedido 4). Se guarda cifrado como el resto, en clave aparte; no
     * es un secreto, pero así no se añade otra superficie de prefs.
     * clear() NO lo borra: preguntar una vez es suficiente, y si el
     * usuario negó un permiso se le vuelve a pedir cuando toque
     * usarlo (cámara en el escáner, notificaciones al vincular).
     */
    fun setPermissionsAsked() {
        prefs.edit().putString(KEY_PERMISSIONS_ASKED, crypto.encrypt("1")).apply()
    }

    val permissionsAsked: Boolean get() {
        val blob = prefs.getString(KEY_PERMISSIONS_ASKED, null) ?: return false
        return crypto.decrypt(blob) == "1"
    }

    /**
     * ¿Ya corrió la secuencia de permisos de arranque
     * (cámara -> escáner QR -> interfaz abierta -> notificaciones
     * -> micrófono, sin pantalla previa)? Clave NUEVA en v2.6.1
     * a propósito: con targetSdk 30 el dialogo de notificaciones
     * nunca salio al entrar (el sistema lo diferia hasta el
     * primer mensaje de un cliente), asi que quien actualice
     * debe ver la secuencia una vez mas ya con targetSdk 33;
     * lo ya concedido se salta en silencio y solo se pide lo
     * que falte. clear() NO lo borra. Si un permiso quedó
     * negado, se vuelve a pedir al usar la cámara o el
     * micrófono, no en cada arranque.
     */
    fun setStartupPermissionSequenceDone() {
        prefs.edit().putString(KEY_STARTUP_PERMISSION_SEQUENCE, crypto.encrypt("1")).apply()
    }

    val startupPermissionSequenceDone: Boolean get() {
        val blob = prefs.getString(KEY_STARTUP_PERMISSION_SEQUENCE, null) ?: return false
        return crypto.decrypt(blob) == "1"
    }

    /**
     * Último fallo de conexión, en texto (v2.2.0, pedido 2): el error
     * ya no se pinta en rojo en la lista; se guarda aquí y se ve en
     * Configuración > "Registro de conexión". Solo trae el mensaje de
     * la excepción (host, tipo de fallo); nunca el token.
     */
    fun saveLastConnectionError(text: String) {
        prefs.edit().putString(KEY_LAST_CONN_ERROR, crypto.encrypt(text.take(300))).apply()
    }

    fun loadLastConnectionError(): String? {
        val blob = prefs.getString(KEY_LAST_CONN_ERROR, null) ?: return null
        return crypto.decrypt(blob)?.takeIf { it.isNotBlank() }
    }

    /**
     * Vista de la pantalla de Flujo (v2.3.0): "niveles" o "todas".
     * Se guarda cifrada como el resto, en clave aparte; no es un
     * secreto, pero así no se añade otra superficie de prefs.
     * clear() NO la borra: es una preferencia de vista, como
     * permissionsAsked. Por defecto "niveles" (el panel arranca en
     * Por Niveles: isFlowFlatView = false en public/js/flow.js).
     */
    fun saveFlowViewMode(mode: String) {
        val safe = if (mode == BotSections.FLOW_VIEW_TODAS) BotSections.FLOW_VIEW_TODAS else BotSections.FLOW_VIEW_NIVELES
        prefs.edit().putString(KEY_FLOW_VIEW_MODE, crypto.encrypt(safe)).apply()
    }

    val flowViewMode: String get() {
        val blob = prefs.getString(KEY_FLOW_VIEW_MODE, null) ?: return BotSections.FLOW_VIEW_NIVELES
        val plain = crypto.decrypt(blob) ?: return BotSections.FLOW_VIEW_NIVELES
        return if (plain == BotSections.FLOW_VIEW_TODAS) BotSections.FLOW_VIEW_TODAS else BotSections.FLOW_VIEW_NIVELES
    }

    /** Tema (v2.5.1): sistema/claro/oscuro, preferencia local. */
    fun saveThemeMode(mode: String) {
        val safe = when (mode) {
            BotSections.THEME_CLARO -> BotSections.THEME_CLARO
            BotSections.THEME_OSCURO -> BotSections.THEME_OSCURO
            else -> BotSections.THEME_SISTEMA
        }
        prefs.edit().putString(KEY_THEME_MODE, crypto.encrypt(safe)).apply()
    }

    val themeMode: String get() {
        val blob = prefs.getString(KEY_THEME_MODE, null) ?: return BotSections.THEME_SISTEMA
        return when (crypto.decrypt(blob)) {
            BotSections.THEME_CLARO -> BotSections.THEME_CLARO
            BotSections.THEME_OSCURO -> BotSections.THEME_OSCURO
            else -> BotSections.THEME_SISTEMA
        }
    }

    fun clear() {
        // No se borra KEY_FCM_TOKEN: al revincular se reenvía el mismo
        // token; el servidor lo olvida al desvincular (vive junto al vínculo).
        prefs.edit().remove(KEY_LINK).remove(KEY_DEVICE_ID).apply()
    }

    val isLinked: Boolean get() = loadLink() != null

    companion object {
        const val PREFS_NAME = "whatsapp_crm_secure"
        const val KEY_LINK = "link_v1"
        const val KEY_DEVICE_ID = "device_id_v1"
        const val KEY_FCM_TOKEN = "fcm_token_v1"
        const val KEY_PERMISSIONS_ASKED = "permissions_asked_v1"
        const val KEY_STARTUP_PERMISSION_SEQUENCE = "startup_permission_sequence_v261"
        const val KEY_LAST_CONN_ERROR = "last_conn_error_v1"
        const val KEY_FLOW_VIEW_MODE = "flow_view_mode_v1"
        const val KEY_THEME_MODE = "theme_mode_v251"
    }
}
