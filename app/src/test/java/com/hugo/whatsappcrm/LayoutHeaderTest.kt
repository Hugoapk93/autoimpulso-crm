package com.hugo.whatsappcrm

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * v1.0.2: la app ya no tiene barra verde superior (v1.0.1) ni botón
 * flotante de menú (v1.0.2, Hugo lo pidió así). La cabecera era un
 * LinearLayout propio de 56 dp en activity_main.xml (el tema ya era
 * NoActionBar), no un ActionBar; el ⋮ era un ImageButton btnMenu de
 * 36 dp. Estas pruebas leen el XML real (sin inflar nada Android, que
 * en JVM solo son stubs) y comprueban:
 *  - no hay Toolbar, ni barra verde, ni título "WhatsApp CRM" en el layout
 *  - la raíz es FrameLayout y el WebView es a pantalla completa
 *  - NO hay botón flotante btnMenu ni ningún ImageButton superpuesto
 *  - MainActivity ya no tiene código de menú (showMenu / confirmUnlink /
 *    PopupMenu / AlertDialog) y el regreso automático al escáner sigue
 *    intacto: 401 en /api -> checkLinkAsync -> no vinculado -> escáner.
 */
class LayoutHeaderTest {

    /** Busca un archivo del proyecto subiendo desde el cwd (Gradle o run-tests.sh). */
    private fun findProjectFile(vararg rel: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            for (r in rel) {
                val f = File(dir, r)
                if (f.isFile) return f
            }
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró el archivo del proyecto: ${rel.joinToString()}")
    }

    private fun layoutDoc(): Element {
        val f = findProjectFile(
            "app/src/main/res/layout/activity_main.xml",
            "android/app/src/main/res/layout/activity_main.xml",
            "src/main/res/layout/activity_main.xml"
        )
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
        return doc.documentElement
    }

    private fun allElements(root: Element): List<Element> {
        val out = mutableListOf<Element>()
        fun walk(e: Element) {
            out += e
            val kids = e.childNodes
            for (i in 0 until kids.length) {
                val n = kids.item(i)
                if (n is Element) walk(n)
            }
        }
        walk(root)
        return out
    }

    private fun attr(e: Element, name: String): String {
        val a = e.attributes?.getNamedItem("android:$name")
        return a?.nodeValue ?: ""
    }

    @Test
    fun `la raiz es FrameLayout a pantalla completa, sin LinearLayout vertical de cabecera`() {
        val root = layoutDoc()
        assertEquals("FrameLayout", root.tagName)
        assertEquals("match_parent", attr(root, "layout_width"))
        assertEquals("match_parent", attr(root, "layout_height"))
    }

    @Test
    fun `no hay Toolbar ni ActionBar ni barra verde ni titulo de la app`() {
        val root = layoutDoc()
        val els = allElements(root)
        assertFalse(els.any { it.tagName == "Toolbar" || it.tagName == "androidx.appcompat.widget.Toolbar" })
        assertFalse(els.any { attr(it, "background") == "@color/brand_green" })
        assertFalse(els.any { attr(it, "text") == "@string/app_name" })
        assertFalse(els.any { attr(it, "layout_height") == "56dp" })
    }

    @Test
    fun `el tema sigue siendo NoActionBar`() {
        val f = findProjectFile(
            "app/src/main/res/values/styles.xml",
            "android/app/src/main/res/values/styles.xml",
            "src/main/res/values/styles.xml"
        )
        assertTrue(f.readText().contains("NoActionBar"))
    }

    @Test
    fun `el WebView es a pantalla completa`() {
        val root = layoutDoc()
        val web = allElements(root).first { it.tagName == "WebView" }
        assertEquals("match_parent", attr(web, "layout_width"))
        assertEquals("match_parent", attr(web, "layout_height"))
    }

    @Test
    fun `no hay boton flotante de menu ni ningun ImageButton superpuesto`() {
        val root = layoutDoc()
        val els = allElements(root)
        assertFalse(els.any { it.tagName == "ImageButton" })
        assertFalse(els.any { attr(it, "id") == "@+id/btnMenu" })
        assertFalse(els.any { attr(it, "background") == "@drawable/fab_menu_bg" })
        assertFalse(els.any { attr(it, "src") == "@drawable/ic_more" })
    }

    @Test
    fun `MainActivity ya no tiene codigo de menu`() {
        val f = findProjectFile(
            "app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "android/app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "src/main/java/com/hugo/whatsappcrm/MainActivity.kt"
        )
        val src = f.readText()
        assertFalse(src.contains("btnMenu"))
        assertFalse(src.contains("showMenu"))
        assertFalse(src.contains("confirmUnlink"))
        assertFalse(src.contains("PopupMenu"))
        assertFalse(src.contains("AlertDialog"))
        assertFalse(src.contains("R.string.menu_rescan"))
        assertFalse(src.contains("R.string.menu_unlink"))
    }

    @Test
    fun `el regreso automatico al escaner sigue intacto sin menu`() {
        val f = findProjectFile(
            "app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "android/app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "src/main/java/com/hugo/whatsappcrm/MainActivity.kt"
        )
        val src = f.readText()
        // 401 en /api -> comprobar vínculo; no vinculado -> borrar token
        // y volver al escáner con el mensaje de re-escanear.
        assertTrue(src.contains("onReceivedHttpError"))
        assertTrue(src.contains("statusCode == 401"))
        assertTrue(src.contains("checkLinkAsync()"))
        assertTrue(src.contains("LinkStatus.NOT_LINKED"))
        assertTrue(src.contains("store.clear()"))
        assertTrue(src.contains("showScanner(getString(R.string.relink_needed))"))
        // loadPanel sin vínculo guardado también cae al escáner.
        assertTrue(src.contains("store.loadLink() ?: run"))
        assertTrue(src.contains("checkLinkAsync"))
    }

    @Test
    fun `la version es 4 y 1_1_0`() {
        val f = findProjectFile(
            "app/build.gradle",
            "android/app/build.gradle"
        )
        val text = f.readText()
        assertTrue(text.contains("versionCode 4"))
        assertTrue(text.contains("versionName '1.1.0'"))
    }
}
