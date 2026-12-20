package com.hugo.whatsappcrm

import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.6.4 — firma fija. Sin signingConfig, cada compilacion de
 * GitHub Actions firmaba la APK debug con una clave nueva y
 * Android rechazaba instalar encima ("conflicto con un
 * paquete"); Hugo desinstalaba y perdia la vinculacion en cada
 * actualizacion. Ahora el keystore debug vive en el repo
 * (whatsapp-crm-app/keystore/debug.keystore, claves estandar de
 * debug) y toda compilacion firma igual. */
class V264Test {
    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }

    @Test
    fun gradleFirmaDebugConKeystoreDelRepo() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("signingConfigs"))
        assertTrue(gradle.contains("storeFile file('../keystore/debug.keystore')"))
        assertTrue(gradle.contains("storePassword 'android'"))
        assertTrue(gradle.contains("keyAlias 'androiddebugkey'"))
        assertTrue(gradle.contains("keyPassword 'android'"))
        assertTrue(gradle.contains("signingConfig signingConfigs.debug"))
    }

    @Test
    fun keystoreAbreConClavesEstandarYHuellaFija() {
        val ksFile = projectFile("keystore/debug.keystore")
        val ks = KeyStore.getInstance("JKS")
        ksFile.inputStream().use { ks.load(it, "android".toCharArray()) }
        assertTrue(ks.containsAlias("androiddebugkey"))
        // La clave privada abre con la clave estandar de debug.
        assertTrue(ks.getKey("androiddebugkey", "android".toCharArray()) != null)
        val cert = ks.getCertificate("androiddebugkey")
        val huella = MessageDigest.getInstance("SHA-256")
            .digest(cert.encoded)
            .joinToString("") { "%02x".format(it) }
        // Huella de la firma de la app: si este valor cambia, las
        // actualizaciones dejaran de instalarse encima otra vez.
        assertEquals(
            "a584d782bd698d286ae31deb39c9766ef0549d99956cc16562eea24d1e0ebd12",
            huella)
    }

    @Test
    fun copiaSueltaEnRaizDelLoteEsLaMisma() {
        // Hugo descarga debug.keystore de la raiz del lote y lo
        // sube a whatsapp-crm-app/keystore/ en GitHub: tiene que
        // ser byte a byte el mismo archivo que usa Gradle.
        val enRepo = projectFile("keystore/debug.keystore").readBytes()
        // En el repo (GitHub Actions) la copia suelta no existe:
        // solo vive en la raiz del lote para que Hugo la descargue.
        val suelto = try {
            projectFile("debug.keystore")
        } catch (e: AssertionError) {
            org.junit.Assume.assumeTrue("sin copia suelta (repo)", false)
            return
        }
        assertTrue(enRepo.contentEquals(suelto.readBytes()))
    }

    /** Corrección de Hugo: la cabecera no se toca. En v2.6.3 el
     * Atrás grande en píldora de 40 dp cambió la cabecera que en
     * móvil funcionaba perfecto; v2.6.4 restaura SectionTopBar
     * exactamente como en v2.6.2, con su botón minimalista de
     * regreso (flecha 22 dp, sin píldora ni texto). El retroceso
     * protagonista se mantiene solo fuera de la cabecera:
     * píldora principal oculta dentro de secciones, aterrizar en
     * el menú principal y atrás un nivel cada vez. */
    @Test
    fun cabeceraExactaComoV262() {
        val screens = projectFile(
            "app/src/main/java/com/hugo/whatsappcrm/AppScreens.kt").readText()
        val topBar = screens.substringAfter("@Composable\nprivate fun SectionTopBar")
            .substringBefore("/** Caja de icono de paso")
        // Bloque exacto de v2.6.2, comparado contra sus archivos.
        val esperado = """(title: String, onRefresh: () -> Unit, onBack: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = BotSections.V27_HEADER_MIN_HEIGHT_DP.dp)
            .background(CrmColors.SectionHeaderBackground)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            WaBackIcon(color = CrmColors.PrimaryDark, iconSize = 22.dp,
                modifier = Modifier.padding(end = 10.dp).clickable { onBack() })
        }
        Text(text = title, color = CrmColors.TextPrimary, fontSize = 19.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        // v2.5.5: sin boton Actualizar (pedido de Hugo); cada
        // seccion refresca al entrar (loadSection en MainActivity).
    }
}

"""
        assertEquals(esperado, topBar)
        assertFalse(screens.contains("bigBack"))
        // Lo que no toca la cabecera se mantiene (v33).
        val main = projectFile(
            "app/src/main/java/com/hugo/whatsappcrm/MainActivity.kt").readText()
        assertTrue(main.contains(
            "if (!(s.section == Section.CONFIG && configSubsectionOpen))"))
        assertTrue(main.contains("configEntryTick++"))
        assertTrue(screens.contains(
            "BackHandler(enabled = nav.page != null)"))
    }

    @Test
    fun versionSubeYArtefactoFijo() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 40"))
        assertTrue(gradle.contains("versionName '2.6.4'"))
        val workflow = projectFile(".github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.contains("name: whatsapp-crm"))
        assertTrue(!workflow.contains("whatsapp-crm-2."))
    }
}
