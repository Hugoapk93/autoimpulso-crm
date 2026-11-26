package com.hugo.whatsappcrm

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * Fake de SharedPreferences en memoria (JVM pura, sin Robolectric ni
 * Android). SecureStore solo usa getString/putString/remove/edit/apply,
 * así que el proxy cubre su superficie real.
 */
class FakePrefs {
    val map = mutableMapOf<String, String>()

    private lateinit var editor: SharedPreferences.Editor

    init {
        editor = Proxy.newProxyInstance(
            FakePrefs::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
            InvocationHandler { _, m, a ->
                when (m.name) {
                    "putString" -> {
                        map[a!![0] as String] = a[1] as String
                        editor
                    }
                    "remove" -> {
                        map.remove(a!![0] as String)
                        editor
                    }
                    "clear" -> {
                        map.clear()
                        editor
                    }
                    "commit" -> true
                    "apply" -> null
                    else -> throw UnsupportedOperationException(m.name)
                }
            }
        ) as SharedPreferences.Editor
    }

    val prefs: SharedPreferences = Proxy.newProxyInstance(
        FakePrefs::class.java.classLoader,
        arrayOf(SharedPreferences::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                "getString" -> map[args!![0] as String] ?: args[1] as String?
                "contains" -> map.containsKey(args!![0] as String)
                "getAll" -> map.toMap()
                "edit" -> editor
                else -> throw UnsupportedOperationException(method.name)
            }
        }
    ) as SharedPreferences
}

class SecureStoreTest {

    private fun store(): Pair<SecureStore, FakePrefs> {
        val fake = FakePrefs()
        val key = TestKeyProvider.newKey()
        val crypto = AesGcmCrypto { key }
        return SecureStore(fake.prefs, crypto) to fake
    }

    @Test
    fun `guardar y cargar el vinculo`() {
        val (s, _) = store()
        s.saveLink("https://x.trycloudflare.com", "tok123", "dev-1")
        val link = s.loadLink()
        assertEquals("https://x.trycloudflare.com", link?.serverUrl)
        assertEquals("tok123", link?.deviceToken)
        assertEquals("dev-1", link?.deviceId)
        assertTrue(s.isLinked)
    }

    @Test
    fun `nada guardado en texto plano`() {
        val (s, fake) = store()
        s.saveLink("https://x.trycloudflare.com", "tok123", "dev-1")
        s.saveDeviceId("dev-1")
        val raw = fake.map.values.joinToString(" ")
        assertFalse(raw.contains("trycloudflare"))
        assertFalse(raw.contains("tok123"))
        assertFalse(raw.contains("dev-1"))
    }

    @Test
    fun `clear borra todo`() {
        val (s, _) = store()
        s.saveLink("https://x.trycloudflare.com", "tok123", "dev-1")
        s.saveDeviceId("dev-1")
        s.clear()
        assertNull(s.loadLink())
        assertNull(s.loadDeviceId())
        assertFalse(s.isLinked)
    }

    @Test
    fun `blob corrupto no se carga`() {
        val (s, fake) = store()
        s.saveLink("https://x.trycloudflare.com", "tok123", "dev-1")
        fake.map[SecureStore.KEY_LINK] = "basura-no-hex"
        assertNull(s.loadLink())
        assertFalse(s.isLinked)
    }

    @Test
    fun `deviceId se guarda y se lee`() {
        val (s, _) = store()
        assertNull(s.loadDeviceId())
        s.saveDeviceId("uuid-abc")
        assertEquals("uuid-abc", s.loadDeviceId())
    }
}
