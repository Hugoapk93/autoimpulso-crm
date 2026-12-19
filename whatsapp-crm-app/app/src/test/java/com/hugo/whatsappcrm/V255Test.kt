package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.5.5 — Configuracion en lista como escritorio, sin Actualizar,
 * pildora Instagram medida de la captura de Hugo (859x116 px a
 * 2,75 px/dp = 312x42 dp, lados 16 dp) y gestos transparentes. */
class V255Test {
    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }
    private fun mainSrc(name: String) =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/$name").readText()

    @Test fun `configuracion es lista agrupada y cada fila entra a su ajuste`() {
        val config = mainSrc("AppScreens.kt").substringAfter("fun ConfigScreen")
            .substringBefore("fun ContactsScreen")
        for (g in listOf("PREFERENCIAS", "PERSONALIZACIÓN DEL BOT", "RESPALDO", "MÓVIL"))
            assertTrue(g, config.contains("ConfigGroupTitle(\"$g\")"))
        assertTrue(mainSrc("AppScreens.kt").contains("private fun ConfigMenuRow"))
        for (id in listOf("sistema","negocio","horarios","variables","errores","recordatorio",
            "respaldo","token","exportar","bot","url","tunel","telefono")) {
            assertTrue(id, config.contains("configPage = \"$id\""))
            assertTrue(id, config.contains("if (configPage == \"$id\")"))
        }
        assertTrue("regreso", config.contains("onBack = if (configPage != null)"))
        assertTrue("contactos sigue", config.contains("onOpenContacts"))
    }

    @Test fun `sin boton Actualizar en los apartados`() {
        val screens = mainSrc("AppScreens.kt")
        assertFalse(screens.contains("text = \"Actualizar\","))
        val top = screens.substringAfter("private fun SectionTopBar")
            .substringBefore("private fun StepIconBox")
        assertFalse(top.contains("\"Actualizar\""))
    }

    @Test fun `pildora instagram medida blanca en claro icono solido`() {
        assertEquals(55.62f, FLOATING_BAR_HEIGHT_DP, 0.01f)
        assertEquals(27.81f, FLOATING_BAR_CORNER_DP, 0.01f)
        assertEquals(16f, FLOATING_BAR_SIDE_MARGIN_DP, 0.01f)
        assertEquals(15.24f, FLOATING_BAR_BOTTOM_MARGIN_DP, 0.1f)
        assertEquals(21.71f, FLOATING_BAR_ICON_SIZE_DP, 0.01f)
        val theme = mainSrc("CrmTheme.kt")
        assertTrue(theme.contains("floatingBarBackground = Color(0xFFFFFFFF)"))
        assertTrue(theme.contains("floatingBarContent = Color(0xFF000000)"))
        assertTrue(theme.contains("selectedIndicator = Color(0xFFF0F2F5)"))
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue(icons.contains("filled: Boolean"))
        assertTrue(icons.contains("FloatingBarContent"))
        val bar = mainSrc("AppScreens.kt").substringAfter("fun CrmBottomBar")
        assertTrue(bar.contains("floatingBarOvalWidthDp(screenWidthDp)"))
    }

    @Test fun `barra de gestos transparente sin franja solida`() {
        val theme = mainSrc("CrmTheme.kt")
        assertTrue(theme.contains("window.navigationBarColor = android.graphics.Color.TRANSPARENT"))
        assertTrue(theme.contains("isNavigationBarContrastEnforced = false"))
        assertTrue(theme.contains("setDecorFitsSystemWindows(window, false)"))
        // v2.5.7: la caja del chat ya no suma el inset de gestos
        // a su margen (quedaba muy arriba); sube con imePadding.
        assertFalse(mainSrc("AppScreens.kt").contains("navigationBarsPadding()"))
        assertTrue(mainSrc("AppScreens.kt").contains(".imePadding()"))
        assertTrue(mainSrc("MainActivity.kt").contains("statusBarsPadding()"))
    }

    @Test fun `version 2_5_5 artefacto fijo`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 36"))
        assertTrue(gradle.contains("versionName '2.6.0'"))
        val wf = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(wf.contains("name: Build WhatsApp CRM Nativa"))
        assertTrue(wf.contains("name: whatsapp-crm"))
        assertFalse(wf.contains("whatsapp-crm-2."))
    }
}
