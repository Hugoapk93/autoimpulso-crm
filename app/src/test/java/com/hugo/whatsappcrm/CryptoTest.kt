package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CryptoTest {

    private fun crypto(): AesGcmCrypto {
        val key = TestKeyProvider.newKey()
        return AesGcmCrypto { key }
    }

    @Test
    fun `cifrar y descifrar es reversible`() {
        val c = crypto()
        val plain = """{"u":"https://x.trycloudflare.com","t":"${"a".repeat(64)}","d":"uuid-1"}"""
        assertEquals(plain, c.decrypt(c.encrypt(plain)))
    }

    @Test
    fun `cada cifrado sale distinto por el IV aleatorio`() {
        val c = crypto()
        assertNotEquals(c.encrypt("mismo texto"), c.encrypt("mismo texto"))
    }

    @Test
    fun `blob alterado no descifra`() {
        val c = crypto()
        val blob = c.encrypt("secreto")
        val altered = blob.dropLast(2) + if (blob.last() == 'a') "b" else "a"
        assertNull(c.decrypt(altered))
    }

    @Test
    fun `otra clave no descifra`() {
        val blob = crypto().encrypt("secreto")
        assertNull(crypto().decrypt(blob))
    }

    @Test
    fun `basura no descifra`() {
        val c = crypto()
        assertNull(c.decrypt("zzzz"))
        assertNull(c.decrypt(""))
        assertNull(c.decrypt("abcd"))
    }

    @Test
    fun `hex redondo`() {
        val bytes = byteArrayOf(0, 1, 127, -1, -128, 42)
        assertEquals(bytes.toList(), bytes.toHex().fromHex()!!.toList())
        assertNull("abc".fromHex()) // longitud impar
        assertNull("zz".fromHex()) // no hexadecimal
    }
}
