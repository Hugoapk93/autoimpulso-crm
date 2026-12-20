package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.5.6 — Pildora con las dimensiones reales de Instagram,
 * proporcionales al ancho (captura de Hugo 945 px: pildora
 * 861x146 px, lados 42 px, hueco inferior 40 px, ovalo ~164x94,
 * icono ~57) y avatar con monito pastel como WhatsApp real. */
class V256Test {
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

    @Test fun `pildora proporcional a instagram a 360 y 411`() {
        // 360 dp: 328 x 55,6, lados 16, hueco inferior 15,2
        assertEquals(328f, floatingBarWidthDp(360f), 0.1f)
        assertEquals(55.62f, floatingBarHeightDp(360f), 0.1f)
        assertEquals(16f, floatingBarSideMarginDp(360f), 0.1f)
        assertEquals(15.24f, floatingBarBottomGapDp(360f), 0.1f)
        assertEquals(62.48f, floatingBarOvalWidthDp(360f), 0.1f)
        assertEquals(35.81f, floatingBarOvalHeightDp(360f), 0.1f)
        // 411 dp: crece con la pantalla, no se queda chica
        assertEquals(374.47f, floatingBarWidthDp(411f), 0.1f)
        assertEquals(63.50f, floatingBarHeightDp(411f), 0.1f)
        assertEquals(18.27f, floatingBarSideMarginDp(411f), 0.1f)
        assertEquals(17.40f, floatingBarBottomGapDp(411f), 0.1f)
        assertTrue(floatingBarHeightDp(411f) > floatingBarHeightDp(360f))
        // ya no es la de 42 dp que se miraba muy chiquita
        assertTrue(floatingBarHeightDp(360f) > 42f)
        val bar = mainSrc("AppScreens.kt").substringAfter("fun CrmBottomBar")
        assertTrue(bar.contains("BoxWithConstraints"))
        assertTrue(bar.contains("floatingBarHeightDp(screenWidthDp)"))
        assertTrue(bar.contains("floatingBarSideMarginDp(screenWidthDp)"))
        assertTrue(bar.contains("floatingBarBottomPadDp(screenWidthDp)"))
        // el ultimo chat no queda tapado ni a 411 dp
        assertTrue(FLOATING_BAR_LIST_BOTTOM_PADDING_DP >=
            floatingBarHeightDp(411f) + floatingBarBottomGapDp(411f) + 16f - 0.1f)
    }

    @Test fun `avatar con monito pastel sin iniciales`() {
        val screens = mainSrc("AppScreens.kt")
        assertFalse(screens.contains("InitialsAvatar"))
        assertTrue(screens.contains("fun ContactAvatar(phone: String"))
        val avatar = screens.substringAfter("fun ContactAvatar")
            .substringBefore("// -------------------------------------------------------------- escáner QR")
        assertTrue(avatar.contains("AVATAR_PASTEL_COLORS"))
        assertTrue(avatar.contains("AVATAR_PERSON_COLORS"))
        assertFalse(avatar.contains("Models.initials"))
        // lista, buscador/contactos, nuevo chat y pantalla de contacto
        assertTrue(screens.contains("ContactAvatar(phone = chat.phone)"))
        assertTrue(screens.contains("ContactAvatar(phone = contactPhone, sizeDp = 140)"))
        // pares pastel/monito alineados y estables por telefono
        assertEquals(Models.AVATAR_PASTEL_COLORS.size, Models.AVATAR_PERSON_COLORS.size)
        assertEquals(Models.avatarColorIndex("528991234567"),
            Models.avatarColorIndex("528991234567"))
    }

    @Test fun `version 2_5_6 artefacto fijo`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 40"))
        assertTrue(gradle.contains("versionName '2.6.4'"))
        val wf = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(wf.contains("name: Build WhatsApp CRM Nativa"))
        assertTrue(wf.contains("name: whatsapp-crm"))
        assertFalse(wf.contains("whatsapp-crm-2."))
    }
}
