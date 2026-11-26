package com.hugo.whatsappcrm

import java.util.UUID

/**
 * Identificador estable por instalación: se genera una vez (UUID) y se
 * guarda cifrado. Es el deviceId que se manda en POST /api/mobile/pair.
 */
object DeviceId {
    fun getOrCreate(store: SecureStore): String {
        store.loadDeviceId()?.let { return it }
        val id = UUID.randomUUID().toString()
        store.saveDeviceId(id)
        return id
    }
}
