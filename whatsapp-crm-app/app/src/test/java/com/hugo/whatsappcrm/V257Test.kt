package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.5.7 — Posicion de las dos pildoras e iconos al escribir.
 * Hugo probo la v2.5.6: tamano perfecto, pero la pildora principal
 * muy abajo (sobre el indicador) y la del chat muy arriba. Al
 * escribir, camara y rayito se esconden como WhatsApp real. */
class V257Test {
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

    @Test fun `pildora principal a la posicion de instagram sin restar inset`() {
        // Hueco inferior = el medido en Instagram, desde el borde:
        // 15,2 dp a 360 y 17,4 dp a 411 (antes se le restaba el
        // inset de gestos y quedaba en 4 dp, pegada abajo).
        assertEquals(15.24f, floatingBarBottomPadDp(360f), 0.1f)
        assertEquals(17.40f, floatingBarBottomPadDp(411f), 0.1f)
        assertEquals(floatingBarBottomGapDp(360f), floatingBarBottomPadDp(360f), 0.01f)
        assertTrue(floatingBarBottomPadDp(360f) > 4f)
        // El tamano no cambia: el que Hugo confirmo perfecto.
        assertEquals(55.62f, floatingBarHeightDp(360f), 0.1f)
        assertEquals(63.50f, floatingBarHeightDp(411f), 0.1f)
        val bar = mainSrc("AppScreens.kt").substringAfter("fun CrmBottomBar")
        assertTrue(bar.contains("floatingBarBottomPadDp(screenWidthDp)"))
        assertFalse(bar.contains("navInsetDp"))
        // El despeje de las listas ya cubre alto + hueco + aire.
        assertTrue(FLOATING_BAR_LIST_BOTTOM_PADDING_DP >=
            floatingBarHeightDp(411f) + floatingBarBottomPadDp(411f) + 16f - 0.1f)
    }

    @Test fun `caja del chat pegada abajo sin doble inset`() {
        // Solo el margen de 16 dp desde el borde; antes se sumaba
        // el inset de gestos y flotaba muy arriba.
        assertEquals(16f, CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP, 0.01f)
        assertEquals(72f, chatFloatingInputTopFromBottomDp(), 0.01f)
        assertEquals(88f, CHAT_FLOATING_INPUT_CLEARANCE_DP, 0.01f)
        val screens = mainSrc("AppScreens.kt")
        assertFalse(screens.contains("navigationBarsPadding()"))
        // Con teclado sube pegada a el, sin hueco ni salto.
        assertTrue(screens.contains(".imePadding()"))
    }

    @Test fun `al escribir se esconden camara y rayito queda el clip`() {
        // Caja vacia: camara y rayito visibles, boton microfono.
        assertTrue(chatCameraIconVisible(""))
        assertTrue(chatBoltIconVisible("", movePanelOpen = false))
        assertFalse(chatSendButtonShowsPlane(""))
        // Escribiendo: desaparecen, boton enviar.
        assertFalse(chatCameraIconVisible("h"))
        assertFalse(chatCameraIconVisible("Hola"))
        assertFalse(chatBoltIconVisible("Hola", movePanelOpen = false))
        assertTrue(chatSendButtonShowsPlane("Hola"))
        // Con la lista del rayito abierta se queda para cerrarla.
        assertTrue(chatBoltIconVisible("/", movePanelOpen = true))
        val screens = mainSrc("AppScreens.kt")
        assertTrue(screens.contains("if (chatCameraIconVisible(draft.text)) WaCameraIcon("))
        assertTrue(screens.contains(
            "onExecuteStep != null && chatBoltIconVisible(draft.text, showMovePanel)"))
        // El clip y la cara no se esconden nunca.
        assertTrue(screens.contains("WaClipIcon("))
        assertTrue(screens.contains("WaSmileIcon("))
    }

    @Test fun `version 2_5_7 artefacto fijo`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 33"))
        assertTrue(gradle.contains("versionName '2.5.7'"))
        val wf = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(wf.contains("name: Build WhatsApp CRM Nativa"))
        assertTrue(wf.contains("name: whatsapp-crm"))
        assertFalse(wf.contains("whatsapp-crm-2."))
    }
}
