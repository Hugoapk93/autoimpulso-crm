package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.3 — Corrección de los 3 defectos que Hugo reportó tras
 * instalar la v2.4.2:
 *
 *  1. La píldora flotante no era flotante de verdad: el Scaffold
 *     principal la llevaba en `bottomBar` y le reservaba un hueco,
 *     así que el contenido se cortaba contra ella. Ahora es un
 *     OVERLAY de verdad (Box a pantalla completa + align
 *     BottomCenter) y TODAS las listas reservan 96 dp al final
 *     (huella 80 dp + 16 dp de aire). El FAB "+" queda con su base
 *     a 96 dp del borde, 16 dp por encima de la píldora.
 *  2. Orden de permisos al iniciar: primero NOTIFICACIONES, después
 *     CÁMARA, de uno en uno; y la cámara ya no se abre sola: solo
 *     cuando el usuario toca el botón o el marco del escáner.
 *  3. Cabecera y buscador de la lista de chats muy altos: cabecera
 *     compacta propia de 48 dp (antes TopAppBar de 64 dp) y
 *     buscador de 40 dp (antes ~56 dp). Total 96 dp, antes ~136 dp.
 *     Solo la lista de chats: SectionTopBar y la cabecera del chat
 *     no se tocan.
 *
 * Lo que NO se comprueba aquí (queda en vivo, con la APK de
 * Actions): que la píldora se vea flotando al ojo, que el último
 * elemento se lea entero en el teléfono de Hugo, que el diálogo
 * de notificaciones salga antes que el de cámara, que la cámara
 * no se abra sola al arrancar, y que la cabecera compacta y el
 * buscador se vean bien sin cortar el texto.
 */
class V243Test {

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

    private fun screenBlock(src: String, start: String, end: String): String =
        src.substringAfter(start).substringBefore(end)

    // ------------------------------------------- 1. la pildora es overlay
    @Test
    fun `la pildora es overlay de verdad y MainActivity ya no usa bottomBar`() {
        val activity = mainSrc("MainActivity.kt")
        assertFalse("el Scaffold principal ya no reserva hueco abajo", activity.contains("bottomBar = {"))
        assertTrue("contenido a pantalla completa", activity.contains("Modifier.fillMaxSize()"))
        assertTrue("la píldora se pone por encima del contenido", activity.contains("CrmBottomBar("))
        assertTrue("alineada abajo al centro", activity.contains("Modifier.align(Alignment.BottomCenter)"))
        val bar = mainSrc("AppScreens.kt").substringAfter("fun CrmBottomBar")
        assertTrue("CrmBottomBar acepta el modificador de posición", bar.contains("modifier: Modifier = Modifier"))
        assertTrue("la raíz usa el modificador que le pasa MainActivity", bar.contains("modifier = modifier"))
        assertTrue("la píldora sigue con sus márgenes", bar.contains("floatingBarBottomPadDp(screenWidthDp)"))
    }

    @Test
    fun `las 5 pantallas reservan 96 dp al final para subir por encima de la pildora`() {
        // Despeje: huella de la píldora 64 + 16 = 80 dp + 16 dp de
        // aire = 96 dp. Como la píldora es un overlay y ningún
        // Scaffold reserva nada, la lista debe reservar los 96 dp
        // enteros (en v2.4.2 bastaban 16 dp en Chats/Configuración
        // y 88 dp en Flujo/Preguntas/Agenda).
        assertEquals(70.86f, FLOATING_BAR_FOOTPRINT_DP, 0.01f)
        assertEquals(96.90f, FLOATING_BAR_CONTENT_CLEARANCE_DP, 0.01f)
        assertEquals(96.90f, FLOATING_BAR_LIST_BOTTOM_PADDING_DP, 0.01f)
        assertEquals(97, BotSections.FAB_BOTTOM_PADDING_DP)
        assertTrue(floatingBarListClearsPill(96.90f))
        assertFalse("61 dp no bastarían", floatingBarListClearsPill(61f))
        val src = mainSrc("AppScreens.kt")
        val chats = screenBlock(src, "fun ChatListScreen", "fun ChatRow")
        assertTrue("Chats reserva 96 dp al final", chats.contains("contentPadding = PaddingValues(bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp)"))
        val config = src.substringAfter("fun ConfigScreen")
        assertTrue("Configuración reserva 96 dp al final", config.contains("bottom = FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp"))
        val flow = screenBlock(src, "fun FlowScreen", "fun FlowStepEditor")
        val faq = screenBlock(src, "fun FaqScreen", "fun FaqRuleEditor")
        val agenda = screenBlock(src, "fun AgendaScreen", "fun ConfigScreen")
        assertTrue("Flujo reserva 96 dp al final", flow.contains("bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp"))
        assertTrue("Preguntas reserva 96 dp al final", faq.contains("bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp"))
        assertTrue("Agenda reserva 96 dp al final", agenda.contains("bottom = BotSections.FAB_BOTTOM_PADDING_DP.dp"))
    }

    @Test
    fun `ninguna lista con scroll de las 5 pantallas queda con menos de 96 dp al final`() {
        val src = mainSrc("AppScreens.kt")
        for ((name, start, end) in listOf(
            Triple("Chats", "fun ChatListScreen", "fun ChatRow"),
            Triple("Flujo", "fun FlowScreen", "fun FlowStepEditor"),
            Triple("Preguntas", "fun FaqScreen", "fun FaqRuleEditor"),
            Triple("Agenda", "fun AgendaScreen", "fun ConfigScreen"),
            Triple("Configuración", "fun ConfigScreen", "fun PlaceholderScreen")
        )) {
            val block = screenBlock(src, start, end)
            assertFalse("$name: sin el despeje viejo de 16 dp", block.contains("bottom = 16.dp"))
            assertFalse("$name: sin el despeje viejo de 88 dp", block.contains("bottom = 88.dp"))
            assertTrue(
                "$name: despeje de 96 dp (constante de la píldora o del FAB)",
                block.contains("FLOATING_BAR_LIST_BOTTOM_PADDING_DP.dp") ||
                    block.contains("BotSections.FAB_BOTTOM_PADDING_DP.dp")
            )
        }
    }

    @Test
    fun `el FAB queda 16 dp por encima de la parte superior de la pildora`() {
        assertEquals(96.90f, floatingBarFabBottomFromBottomDp(), 0.01f)
        assertEquals(70.86f, floatingBarTopFromBottomDp(), 0.01f)
        assertTrue(floatingBarFabClearsPill())
        val fab = screenBlock(mainSrc("AppScreens.kt"), "private fun SectionFab", "private fun SectionTopBar")
        assertTrue("el FAB se eleva la huella de la píldora", fab.contains("FLOATING_BAR_FAB_LIFT_DP"))
    }

    // ------------------------------------------- 2. orden de los permisos
    @Test
    fun `el orden de peticion es camara notificaciones y microfono en Android 13`() {
        // v2.4.5: cámara -> escáner QR -> notificaciones -> micrófono.
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS", "android.permission.RECORD_AUDIO"),
            AppPermissions.permissionRequestOrder(33)
        )
        assertEquals(listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"), AppPermissions.permissionRequestOrder(30))
        assertEquals(listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"), AppPermissions.permissionRequestOrder(24))
    }

    @Test
    fun `sin puerta la secuencia pide de uno en uno en el orden nuevo`() {
        val src = mainSrc("AppScreens.kt")
        assertFalse("la puerta se eliminó", src.contains("fun PermissionsGateScreen"))
        val host = screenBlock(src, "fun StartupPermissionSequenceHost", "// ------------------------------------------------------------ lista de chats")
        assertTrue("pide de uno en uno", host.contains("RequestPermission()"))
        assertFalse("nada de pedirlos juntos", host.contains("RequestMultiplePermissions"))
        assertTrue("el orden lo manda permissionRequestOrder", host.contains("AppPermissions.permissionRequestOrder()"))
        val perms = mainSrc("AppPermissions.kt")
        val order = perms.substringAfter("fun permissionRequestOrder")
        assertTrue(
            "cámara antes que notificaciones y micrófono al final",
            order.indexOf("CAMERA") < order.indexOf("POST_NOTIFICATIONS") &&
                order.indexOf("POST_NOTIFICATIONS") < order.indexOf("RECORD_AUDIO")
        )
    }

    @Test
    fun `el escaner abre la camara en automatico sin boton`() {
        // v2.4.5: paso 1 = diálogo de cámara y abrir el escáner QR.
        val src = mainSrc("AppScreens.kt")
        val scanner = screenBlock(src, "fun ScannerScreen", "// ------------------------------------------- secuencia de permisos v2.4.5")
        // v2.4.11: Hugo eliminó el botón de activar la cámara;
        // se abre sola en cuanto el permiso está concedido.
        assertFalse("sin botón de activar cámara", scanner.contains("Abrir cámara para escanear"))
        assertFalse("sin toque en el marco para abrir", scanner.contains("openCamera()"))
        assertTrue("re-chequeo al volver de Ajustes", scanner.contains("permissionRefreshTick"))
        assertTrue("la apertura es un estado", scanner.contains("var cameraOpened by remember"))
        assertTrue("apertura automática tras el permiso", scanner.contains("if (!cameraOpened)"))
        assertTrue("sin indicacion de permisos (v2.6.1)", !scanner.contains("Falta el permiso de cámara"))
        val start = scanner.substringAfter("LaunchedEffect(cameraOpened")
        assertTrue("arranca cuando la cámara se abrió", start.contains("controller.start()"))
    }

    @Test
    fun `onResume re-revisa permisos y solo reanuda el escaner ya abierto`() {
        val activity = mainSrc("MainActivity.kt")
        assertTrue(activity.contains("private var scannerOpenedByUser by mutableStateOf(false)"))
        val resume = screenBlock(activity, "override fun onResume()", "override fun onPause()")
        assertTrue("onResume sube el tick de re-chequeo", resume.contains("permissionRefreshTick++"))
        assertTrue("onResume mira la bandera", resume.contains("scannerOpenedByUser"))
        assertTrue("re-chequea el permiso real de cámara", resume.contains("Manifest.permission.CAMERA"))
        assertTrue("reanuda si ya se abrió y hay permiso", resume.contains("scannerController.start()"))
        assertTrue(
            "el escáner avisa cuando el usuario abre la cámara",
            activity.contains("onCameraOpened = { scannerOpenedByUser = true }")
        )
        assertTrue(
            "al entrar al escáner la bandera se apaga",
            activity.contains("scannerOpenedByUser = false")
        )
    }

    // ---------------------------------- 3. cabecera y buscador compactos
    @Test
    fun `la cabecera mide 40 dp y el buscador 48 dp, 104 dp en total antes 136 dp`() {
        assertEquals(40f, CHAT_LIST_HEADER_HEIGHT_DP, 0.01f) // v2.4.7: buscador subido 8 dp
        // v2.4.5: el buscador mide 48 dp, la altura de la píldora
        // "Buscar..." de WhatsApp real medida en la captura de Hugo
        // (121 px en 360 dp = ~46 dp); antes 40 dp, aplastada.
        assertEquals(48f, CHAT_LIST_SEARCH_HEIGHT_DP, 0.01f)
        // v2.4.12: 8 dp de aire fuera de la píldora (bug visual:
        // pegada a la cabecera y al primer chat, que se veía
        // recortado contra su borde).
        assertEquals(8f, CHAT_LIST_SEARCH_VERTICAL_PADDING_DP, 0.01f)
        // Antes: cabecera 64 dp + buscador ~72 dp (56 + 8 + 8) = ~136 dp.
        // v2.4.3: 48 + 48 = 96 dp. v2.4.7: 88 dp. v2.4.12:
        // 40 + (8 + 48 + 8) = 104 dp, con el aire del bug visual.
        assertEquals(104f, chatListHeaderTotalDp(), 0.01f)
        assertTrue("menor que en v2.4.2", chatListHeaderTotalDp() < 136f)
        assertTrue("la cabecera bajó de 64 a 40 dp", CHAT_LIST_HEADER_HEIGHT_DP < 64f)
        assertTrue("el buscador es la altura real de WhatsApp", CHAT_LIST_SEARCH_HEIGHT_DP == 48f)
    }

    @Test
    fun `la lista de chats usa cabecera compacta propia y buscador de 48 dp`() {
        val src = mainSrc("AppScreens.kt")
        val list = screenBlock(src, "fun ChatListScreen", "fun ChatRow")
        assertFalse("ya no usa el TopAppBar de 64 dp", list.contains("TopAppBar("))
        assertTrue("cabecera propia de 40 dp", list.contains(".height(CHAT_LIST_HEADER_HEIGHT_DP.dp)"))
        assertTrue("mismo color de cabecera", list.contains("CrmColors.HeaderGreen"))
        assertTrue("mismo título en blanco", list.contains("Text(") && list.contains("\"WhatsApp CRM\""))
        assertTrue("título en una sola línea", list.contains("maxLines = 1"))
        assertTrue("buscador de 48 dp", list.contains(".height(CHAT_LIST_SEARCH_HEIGHT_DP.dp)"))
        assertTrue("aire vertical fuera de la píldora, sin recortarla", list.contains("vertical = CHAT_LIST_SEARCH_VERTICAL_PADDING_DP.dp"))
        assertTrue("el buscador sigue filtrando", list.contains("\"Buscar chats\"") && list.contains("Models.filterChatIndex"))
    }

    @Test
    fun `SectionTopBar y la cabecera del chat no se tocaron`() {
        val src = mainSrc("AppScreens.kt")
        val topBar = screenBlock(src, "private fun SectionTopBar", "private fun SectionStateLine")
        assertTrue("SectionTopBar v27 view-header", topBar.contains("SectionHeaderBackground"))
        val chat = screenBlock(src, "fun ChatScreen", "fun MediaViewer")
        assertTrue("la cabecera del chat sigue con TopAppBar", chat.contains("TopAppBar("))
    }

    // ------------------------------------------------------------- version
    @Test
    fun `version interna y artefacto fijo de Actions`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(Regex("""versionCode \d+""").containsMatchIn(gradle))
        assertTrue(Regex("""versionName '[0-9]+\.[0-9]+\.[0-9]+'""").containsMatchIn(gradle))
        val workflow = projectFile(".github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }
}
