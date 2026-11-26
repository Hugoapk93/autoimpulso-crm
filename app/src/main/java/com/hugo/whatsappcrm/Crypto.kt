package com.hugo.whatsappcrm

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256/GCM con IV aleatorio de 12 B. Formato del blob: hex(iv || ciphertext+tag).
 * Es JCE puro (sin android.util.Base64) para que la lógica se pueda probar
 * en la JVM con una clave generada; en el teléfono la clave vive en el
 * Android Keystore y nunca sale de él.
 */
class AesGcmCrypto(private val keyProvider: () -> SecretKey) {

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        val iv = cipher.iv // 12 B aleatorios
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return (iv + ct).toHex()
    }

    /** null si el blob está corrupto, truncado o se cifró con otra clave. */
    fun decrypt(blob: String): String? {
        return try {
            val raw = blob.fromHex() ?: return null
            if (raw.size < 12 + 16) return null
            val iv = raw.copyOfRange(0, 12)
            val ct = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }
}

private val HEX = "0123456789abcdef".toCharArray()

fun ByteArray.toHex(): String {
    val out = CharArray(size * 2)
    for (i in indices) {
        val v = this[i].toInt() and 0xFF
        out[i * 2] = HEX[v ushr 4]
        out[i * 2 + 1] = HEX[v and 0x0F]
    }
    return String(out)
}

fun String.fromHex(): ByteArray? {
    if (length % 2 != 0) return null
    val out = ByteArray(length / 2)
    for (i in out.indices) {
        val hi = HEX.indexOf(this[i * 2].lowercaseChar())
        val lo = HEX.indexOf(this[i * 2 + 1].lowercaseChar())
        if (hi < 0 || lo < 0) return null
        out[i] = ((hi shl 4) or lo).toByte()
    }
    return out
}

/** Clave AES-256 en el Android Keystore: se crea una vez, no se exporta. */
object KeystoreKeyProvider {
    private const val ALIAS = "whatsapp_crm_link_key"

    fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }
}
