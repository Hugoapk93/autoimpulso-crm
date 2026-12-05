package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.0.0 es NATIVA: no hay WebView en ninguna pantalla. Esta prueba lee
 * los archivos reales del proyecto (sin inflar nada Android, que en JVM
 * solo son stubs) y comprueba:
 *  - no existe activity_main.xml (el layout con WebView de v1.1.0)
 *  - ningún .kt importa android.webkit ni instancia WebView, ni usa
 *    addJavascriptInterface ni WebAppInterface
 *  - el manifiesto no declara nada de WebView
 *  - la versión es 8 / 2.2.1
 *  - las pantallas pendientes son marcadores "Próximamente en nativo"
 *    (v2.2.0: solo Contactos; Flujo, Preguntas, Agenda y Config ya
 *    son reales)
 *  - el regreso automático al escáner sigue intacto: 401 en /api ->
 *    checkLinkAsync -> no vinculado -> borrar token y escáner.
 *
 * OJO: la palabra "WebView" sí aparece en comentarios que explican que
 * NO hay WebView; por eso esta prueba busca usos de código (imports,
 * instanciación, puente JS), no la palabra suelta.
 */
class NoWebViewTest {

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

    private fun projectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            if (File(dir, "app/build.gradle").isFile) return dir
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró la raíz del proyecto (app/build.gradle)")
    }

    private fun allKotlinSources(): List<File> {
        val src = File(projectRoot(), "app/src/main/java")
        return src.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
    }

    private fun allResFiles(): List<File> {
        val res = File(projectRoot(), "app/src/main/res")
        return res.walkTopDown().filter { it.isFile }.toList()
    }

    @Test
    fun `no existe el layout con WebView de v1_1_0`() {
        assertFalse(File(projectRoot(), "app/src/main/res/layout/activity_main.xml").exists())
    }

    @Test
    fun `ningun kt importa android webkit ni instancia WebView`() {
        for (f in allKotlinSources()) {
            val src = f.readText()
            assertFalse("${f.name}: importa android.webkit", src.contains("android.webkit"))
            assertFalse("${f.name}: instancia WebView", src.contains("WebView("))
            assertFalse("${f.name}: tipo WebView", src.contains(": WebView"))
            assertFalse("${f.name}: puente JS", src.contains("addJavascriptInterface"))
            assertFalse("${f.name}: WebAppInterface", src.contains("WebAppInterface"))
            assertFalse("${f.name}: WebViewClient", src.contains("WebViewClient"))
            assertFalse("${f.name}: WebChromeClient", src.contains("WebChromeClient"))
            assertFalse("${f.name}: WebSettings", src.contains("WebSettings"))
        }
    }

    @Test
    fun `ningun xml ni el manifiesto mencionan WebView`() {
        for (f in allResFiles()) {
            assertFalse("${f.name}: menciona WebView", f.readText().contains("WebView"))
        }
        val manifest = File(projectRoot(), "app/src/main/AndroidManifest.xml").readText()
        assertFalse(manifest.contains("WebView"))
    }

    @Test
    fun `la version es 7 y 2_2_0`() {
        val text = findProjectFile("app/build.gradle", "android/app/build.gradle").readText()
        assertTrue(text.contains("versionCode 8"))
        assertTrue(text.contains("versionName '2.2.1'"))
    }

    @Test
    fun `las pantallas pendientes son marcadores sin datos falsos`() {
        val src = findProjectFile(
            "app/src/main/java/com/hugo/whatsappcrm/AppScreens.kt",
            "android/app/src/main/java/com/hugo/whatsappcrm/AppScreens.kt",
            "src/main/java/com/hugo/whatsappcrm/AppScreens.kt"
        ).readText()
        assertTrue(src.contains("Próximamente en nativo"))
        assertTrue(src.contains("Sin WebView y sin datos falsos"))
        // v2.2.0: solo Contactos sigue como marcador. Flujo, Preguntas,
        // Agenda y Configuración ya son pantallas reales (no marcadores).
        assertTrue("falta el marcador de CONTACTOS", src.contains("CONTACTOS"))
        for (fn in listOf("fun FlowScreen", "fun FaqScreen", "fun AgendaScreen", "fun ConfigScreen")) {
            assertTrue("falta la pantalla real $fn", src.contains(fn))
        }
        assertTrue("Flujo ya no es marcador", !placeholderContains(src, "FLUJO"))
        assertTrue("Config ya no es marcador", !placeholderContains(src, "CONFIG"))
    }

    private fun placeholderContains(src: String, section: String): Boolean {
        val block = src.substringAfter("val PLACEHOLDER_TEXT").substringBefore(")")
        return block.contains(section)
    }

    @Test
    fun `MainActivity usa Compose y no Views con WebView`() {
        val src = findProjectFile(
            "app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "android/app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "src/main/java/com/hugo/whatsappcrm/MainActivity.kt"
        ).readText()
        assertTrue(src.contains("ComponentActivity"))
        assertTrue(src.contains("setContent"))
        assertFalse(src.contains("setContentView"))
        assertFalse(src.contains("findViewById"))
    }

    @Test
    fun `el regreso automatico al escaner sigue intacto sin menu`() {
        val src = findProjectFile(
            "app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "android/app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt",
            "src/main/java/com/hugo/whatsappcrm/MainActivity.kt"
        ).readText()
        // 401 en /api -> comprobar vínculo; no vinculado -> borrar token
        // y volver al escáner con el mensaje de re-escanear.
        assertTrue(src.contains("checkLinkAsync()"))
        assertTrue(src.contains("LinkStatus.NOT_LINKED"))
        assertTrue(src.contains("store.clear()"))
        assertTrue(src.contains("AppScreen.Scanner(getString(R.string.relink_needed))"))
    }
}
