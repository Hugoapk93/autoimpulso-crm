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
    }
}
