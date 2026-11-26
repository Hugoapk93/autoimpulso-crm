package com.hugo.whatsappcrm

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Clave AES-256 en memoria, solo para las pruebas JVM. */
object TestKeyProvider {
    fun newKey(): SecretKey {
        val kg = KeyGenerator.getInstance("AES")
        kg.init(256)
        return kg.generateKey()
    }
}
