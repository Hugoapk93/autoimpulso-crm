package com.hugo.whatsappcrm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceIdTest {

    private fun store(): SecureStore {
        val key = TestKeyProvider.newKey()
        return SecureStore(FakePrefs().prefs, AesGcmCrypto { key })
    }

    @Test
    fun `estable entre llamadas`() {
        val s = store()
        val a = DeviceId.getOrCreate(s)
        val b = DeviceId.getOrCreate(s)
        assertEquals(a, b)
    }

    @Test
    fun `formato UUID`() {
        val s = store()
        val id = DeviceId.getOrCreate(s)
        assertTrue(id.matches(Regex("[0-9a-f-]{36}")))
    }

    @Test
    fun `distinto tras borrar el almacen`() {
        val s = store()
        val a = DeviceId.getOrCreate(s)
        s.clear()
        val b = DeviceId.getOrCreate(s)
        assertNotEquals(a, b)
    }
}
