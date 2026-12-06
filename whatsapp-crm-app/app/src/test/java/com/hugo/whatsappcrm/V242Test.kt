package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.2 — Barra inferior FLOTANTE estilo Instagram (captura que
 * mandó Hugo) + aclaración: SIN TEXTO, solo iconos, e iconos
 * mejorados (trazo fino, elegantes, exactos, bien centrados, activo
 * bien marcado, inactivos en gris claro).
 *
 *  1. La barra ya no es una barra pegada al borde: es una píldora
 *     redondeada (64 dp de alto, esquina 32 dp = alto / 2), fondo
 *     oscuro en los dos temas, flotando por encima del contenido,
 *     separada 16 dp de los lados y 16 dp del borde inferior, con
 *     sombra de 8 dp.
 *  2. Sin etiquetas visibles: solo los 5 iconos vectoriales, a 28 dp
 *     (antes 24 dp), con trazo fino (~2,1 dp). El activo va RELLENO
 *     en verde de marca + píldora de fondo; el inactivo, en contorno
 *     gris claro. El nombre de cada sección solo queda como
 *     descripción de accesibilidad (contentDescription), no visible.
 *  3. El contenido no queda tapado: la píldora ocupa 80 dp desde el
 *     borde inferior y el último elemento puede subir hasta 96 dp;
 *     las listas llevan su espacio al final (96 dp en las 5
 *     pantallas: Chats y Configuración con
 *     FLOATING_BAR_LIST_BOTTOM_PADDING_DP, Flujo/Preguntas/Agenda
 *     con FAB_BOTTOM_PADDING_DP, subido de 88 a 96 en v2.4.3).
 *  4. El FAB "+" no choca con la píldora: queda 16 dp por encima
 *     de ella (96 dp del borde inferior).
 *  5. Dentro del chat abierto NO hay píldora: el chat es su propio
 *     Scaffold con la barra de texto abajo, como en WhatsApp.
 *
 * Actualizado en v2.4.3: la píldora ya es un OVERLAY de verdad
 * (MainActivity ya no usa bottomBar) y el Scaffold principal ya no
 * reserva los 80 dp de la huella, así que las listas deben reservar
 * los 96 dp enteros: 16 dp ya NO bastan en Chats/Configuración ni
 * 88 dp en Flujo/Preguntas/Agenda.
 *
 * Lo que NO se comprueba aquí (queda en vivo, con la APK de
 * Actions): que la píldora se vea flotando al ojo como la de
 * Instagram, que los iconos se vean elegantes y exactos, y que el
 * último elemento no quede tapado en el teléfono de Hugo.
 */
class V242Test {

    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }

    private fun mainSrc(name: String): String =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/$name").readText()

    // ---------------------------------------------------------- 1. medidas
    @Test
    fun `la pildora es flotante con las medidas de Instagram`() {
        assertEquals(64f, FLOATING_BAR_HEIGHT_DP, 0.01f)
        assertEquals(32f, FLOATING_BAR_CORNER_DP, 0.01f)
        assertTrue("píldora perfecta: esquina = alto / 2", floatingBarIsPill())
        assertEquals(16f, FLOATING_BAR_SIDE_MARGIN_DP, 0.01f)
        assertEquals(16f, FLOATING_BAR_BOTTOM_MARGIN_DP, 0.01f)
        assertEquals(28f, FLOATING_BAR_ICON_SIZE_DP, 0.01f)
        assertEquals(80f, FLOATING_BAR_FOOTPRINT_DP, 0.01f)
        assertEquals(80f, floatingBarTopFromBottomDp(), 0.01f)
        assertEquals(96f, FLOATING_BAR_CONTENT_CLEARANCE_DP, 0.01f)
        val src = mainSrc("AppScreens.kt")
        val bar = src.substringAfter("fun CrmBottomBar")
        assertTrue("alto 64 dp", bar.contains(".height(FLOATING_BAR_HEIGHT_DP.dp)"))
        assertTrue("esquina 32 dp", bar.contains("RoundedCornerShape(FLOATING_BAR_CORNER_DP.dp)"))
        assertTrue("márgenes 16 dp", bar.contains("FLOATING_BAR_SIDE_MARGIN_DP.dp"))
        assertTrue("separada del borde inferior", bar.contains("FLOATING_BAR_BOTTOM_MARGIN_DP.dp"))
        assertTrue("sombra", bar.contains(".shadow(8.dp, RoundedCornerShape(FLOATING_BAR_CORNER_DP.dp))"))
        assertTrue("fondo oscuro de la píldora", bar.contains("CrmColors.FloatingBarBackground"))
        assertTrue("borde de la píldora", bar.contains("CrmColors.FloatingBarBorder"))
        assertFalse("no es una barra pegada al borde: no usa el fondo de la pantalla", bar.contains("CrmColors.Surface"))
    }

    @Test
    fun `la paleta de la pildora es oscura en los dos temas`() {
        val theme = mainSrc("CrmTheme.kt")
        assertTrue("oscuro #1F2C34", theme.contains("floatingBarBackground = Color(0xFF1F2C34)"))
        assertTrue("claro #111B21, casi negro como Instagram", theme.contains("floatingBarBackground = Color(0xFF111B21)"))
        assertTrue("acceso FloatingBarBackground", theme.contains("val FloatingBarBackground"))
        assertTrue("acceso FloatingBarBorder", theme.contains("val FloatingBarBorder"))
    }

    // ------------------------------------------------------- 2. sin texto
    @Test
    fun `la pildora lleva solo iconos, sin etiquetas visibles`() {
        val src = mainSrc("AppScreens.kt")
        val bar = src.substringAfter("fun CrmBottomBar")
        assertTrue("las 5 secciones", bar.contains("for (section in BOTTOM_SECTIONS)"))
        assertTrue("icono vectorial por sección", bar.contains("SectionIcon(section = section, selected = selected)"))
        assertFalse("ningún texto con el título", bar.contains("text = section.title"))
        assertFalse("sin etiqueta en negrita: ya no hay etiquetas", bar.contains("FontWeight.Bold"))
        assertTrue("el nombre solo como accesibilidad", bar.contains("contentDescription = section.title"))
        assertTrue("píldora del activo", bar.contains("CrmColors.SelectedIndicator"))
    }

    @Test
    fun `los iconos son de 28 dp, trazo fino, rellenos si activos y en gris si no`() {
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue("tamaño 28 dp", icons.contains("Modifier.size(FLOATING_BAR_ICON_SIZE_DP.dp)"))
        assertTrue("trazo fino ~2,1 dp", icons.contains("w * 0.075f"))
        assertTrue("activo verde de marca", icons.contains("CrmColors.BrandGreen"))
        assertTrue("inactivo gris claro", icons.contains("CrmColors.TextSecondary"))
        assertTrue("el activo se rellena", icons.contains("filled: Boolean"))
        assertTrue("los huecos se recortan con el fondo de la píldora", icons.contains("CrmColors.FloatingBarBackground"))
        for (name in listOf("ChatBubbleIcon", "FlowIcon", "FaqIcon", "AgendaIcon", "GearIcon")) {
            assertTrue("falta el icono $name", icons.contains(name))
        }
        assertTrue(icons.contains("Canvas"))
        assertFalse("sin emojis en los iconos", icons.contains("📎") || icons.contains("🎤"))
    }

    // ------------------------------------------- 3. contenido sin tapar
    @Test
    fun `el contenido puede subir por encima de la pildora`() {
        // v2.4.3: la píldora es un overlay y el Scaffold ya no
        // reserva nada, así que cada lista debe reservar los 96 dp
        // enteros. 16 dp (lo que bastaba en v2.4.2) y 88 dp ya NO
        // bastan; 0 dp tampoco.
        assertEquals(96f, FLOATING_BAR_LIST_BOTTOM_PADDING_DP, 0.01f)
        assertEquals(96, BotSections.FAB_BOTTOM_PADDING_DP)
        assertTrue("96 dp bastan en Chats y Configuración", floatingBarListClearsPill(FLOATING_BAR_LIST_BOTTOM_PADDING_DP))
        assertTrue("96 dp bastan en Flujo/Preguntas/Agenda", floatingBarListClearsPill(BotSections.FAB_BOTTOM_PADDING_DP.toFloat()))
        assertFalse("16 dp ya no bastan (v2.4.2)", floatingBarListClearsPill(16f))
        assertFalse("88 dp ya no bastan (v2.4.2)", floatingBarListClearsPill(88f))
        assertFalse("0 dp no bastaría", floatingBarListClearsPill(0f))
        val src = mainSrc("AppScreens.kt")
        val chats = src.substringAfter("fun ChatListScreen").substringBefore("fun ChatRow")
        assertTrue("Chats reserva espacio al final", chats.contains("contentPadding = PaddingValues(bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp)"))
        val config = src.substringAfter("fun ConfigScreen")
        assertTrue("Configuración reserva espacio al final", config.contains("bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp"))
        assertTrue("Flujo reserva 96 dp por el FAB", src.contains("bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp"))
    }

    // ------------------------------------------------- 4. el FAB no choca
    @Test
    fun `el FAB queda por encima de la pildora sin chocar`() {
        assertEquals(96f, floatingBarFabBottomFromBottomDp(), 0.01f)
        assertTrue("el FAB queda 16 dp por encima de la píldora", floatingBarFabClearsPill())
        assertTrue(
            "el FAB queda por encima de la parte superior de la píldora",
            floatingBarFabBottomFromBottomDp() > floatingBarTopFromBottomDp()
        )
        // v2.4.3: la elevación es la huella de la píldora (80 dp)
        // sobre el inset de 16 dp del Scaffold de la sección.
        assertEquals(80f, FLOATING_BAR_FAB_LIFT_DP, 0.01f)
        assertEquals(FLOATING_BAR_FOOTPRINT_DP, FLOATING_BAR_FAB_LIFT_DP, 0.01f)
        assertEquals(16f, SECTION_FAB_SCAFFOLD_INSET_DP, 0.01f)
        val fab = mainSrc("AppScreens.kt").substringAfter("private fun SectionFab").substringBefore("private fun SectionTopBar")
        assertTrue("SectionFab se eleva sobre la píldora", fab.contains("Modifier.padding(bottom = FLOATING_BAR_FAB_LIFT_DP.dp)"))
    }

    // -------------------------------------------------- 5. sin píldora en el chat
    @Test
    fun `dentro del chat abierto no hay pildora flotante`() {
        val activity = mainSrc("MainActivity.kt")
        val chat = activity.substringAfter("is AppScreen.Chat ->")
        assertFalse("el chat no usa la barra inferior", chat.contains("CrmBottomBar"))
        assertTrue("el chat usa su pantalla con la barra de texto", chat.contains("ChatScreen("))
        val screens = mainSrc("AppScreens.kt")
        val chatScreen = screens.substringAfter("fun ChatScreen").substringBefore("fun MediaViewer")
        assertTrue("la barra de texto sigue con el placeholder Mensaje", chatScreen.contains("Text(\"Mensaje\", color = CrmColors.TextSecondary, maxLines = 1)"))
    }
}
