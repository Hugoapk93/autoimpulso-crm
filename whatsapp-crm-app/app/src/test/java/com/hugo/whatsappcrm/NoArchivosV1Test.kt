package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * v2.0.1: guardia contra el fallo de build de GitHub Actions del 2026-12-04.
 * La v2.0.0 eliminó el layout WebView y sus strings, pero al copiar el lote
 * encima del repo con la v1.1.0 los archivos viejos SOBREVIVIERON (copiar
 * encima no borra nada) y AAPT falló: activity_main.xml pedía
 * @string/web_error y @string/retry, que ya no existen. Además el test
 * viejo LayoutHeaderTest y el puente WebAppInterface hacían fallar los
 * tests de v2. Esta prueba falla si alguno de esos 5 archivos vuelve a
 * aparecer en el proyecto.
 */
class NoArchivosV1Test {

    private fun projectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            if (File(dir, "app/build.gradle").isFile) return dir
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró la raíz del proyecto (app/build.gradle)")
    }

    private fun noExiste(rel: String) {
        assertFalse(
            "Archivo viejo de v1.1.0 que debe estar borrado: $rel",
            File(projectRoot(), rel).exists()
        )
    }

    @Test
    fun `no existe el layout con WebView de v1_1_0`() {
        noExiste("app/src/main/res/layout/activity_main.xml")
    }

    @Test
    fun `no existe el marco del escaner viejo`() {
        noExiste("app/src/main/res/drawable/scanner_frame.xml")
    }

    @Test
    fun `no existe el puente JS de la WebView`() {
        noExiste("app/src/main/java/com/hugo/whatsappcrm/WebAppInterface.kt")
    }

    @Test
    fun `no existe el test viejo de la cabecera v1`() {
        noExiste("app/src/test/java/com/hugo/whatsappcrm/LayoutHeaderTest.kt")
    }

    @Test
    fun `no existe el script viejo de chequeo FCM`() {
        noExiste("tools/check-fcm-compile.sh")
    }
}
