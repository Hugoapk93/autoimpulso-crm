package com.hugo.whatsappcrm

import android.Manifest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.4 — Tres defectos que Hugo reportó con video y foto tras
 * instalar la v2.4.3:
 *
 *  1. Puerta de permisos: se auto-arrancaba al componer y el primer
 *     diálogo visible era el de la cámara, porque las
 *     notificaciones ya estaban negadas de forma permanente y
 *     RequestPermission devolvía false al instante. Ahora manda
 *     PermissionGateMachine (Kotlin puro): nada se lanza antes de
 *     tocar "Permitir", un solo lanzador secuencial, el botón queda
 *     deshabilitado mientras se espera respuesta, un falso
 *     silencioso es BLOQUEADO (se para y se ofrece ir a Ajustes)
 *     y el aviso rojo solo existe en el resumen.
 *  2. Buscador de la lista: el placeholder "Buscar chats" y el
 *     texto escrito NO SE VEÍAN (video: solo lupa y X). Causa: el
 *     TextField de Material3 1.0.1 sin etiqueta usa
 *     textFieldWithoutLabelPadding() = 16 dp arriba y abajo, y
 *     nuestro modificador .height(40.dp).padding(vertical = 4.dp)
 *     dejaba 32 - 32 = 0 dp para el texto. Ahora es BasicTextField
 *     con decorationBox propio, 48 dp (la altura real de WhatsApp
 *     medida en la captura: 121 px en 360 dp = ~46 dp).
 *  3. Oscuro azul marino: fondo y cabecera pasan a negro #0B141A
 *     y la píldora a #23282C (medidos en la foto real); en claro
 *     no cambia nada.
 *
 * NOTA v2.4.5: la puerta de permisos del punto 1 se ELIMINÓ a
 * pedido de Hugo (no pedía los permisos y su estado quedaba viejo
 * tras Ajustes). Las pruebas de ese punto se actualizaron a la
 * secuencia nueva cámara -> escáner -> notificaciones -> micrófono
 * sin pantalla previa; el detalle vive en V245Test.
 * Lo que NO se comprueba aquí (queda en vivo, con la APK de
 * Actions): los diálogos del sistema en el teléfono, que el texto
 * del buscador se vea y que el negro se vea como en la captura.
 */
class V244Test {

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

    private fun gateBlock(): String =
        // v2.4.5: ya no hay puerta; el bloque es el anfitrión de la
        // secuencia de arranque sin pantalla previa.
        screenBlock(
            mainSrc("AppScreens.kt"),
            "fun StartupPermissionSequenceHost",
            "// ------------------------------------------------------------ lista de chats"
        )

    private fun paletteHex(field: String, dark: Boolean): String {
        val src = mainSrc("CrmTheme.kt")
        val block = if (dark) src.substringAfter("val DarkPalette")
            else src.substringAfter("val LightPalette").substringBefore("val DarkPalette")
        val m = Regex("""$field\s*=\s*Color\(0x([0-9A-Fa-f]+)\)""").find(block)
            ?: throw AssertionError("no hay $field en la paleta")
        return m.groupValues[1].uppercase()
    }

    // --------------------------------- 1. permisos (actualizado v2.4.5)
    @Test
    fun `la maquina nace en espera y el primer dialogo es el de la camara`() {
        val machine = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = true
        )
        assertEquals(StartupPhase.IDLE, machine.phase)
        assertEquals(
            StartupAction.Launch(Manifest.permission.CAMERA),
            machine.start { false }
        )
        assertEquals("el segundo start se ignora", null, machine.start { false })
        // Sin puerta ni botón Permitir: la secuencia arranca sola.
        val host = gateBlock()
        assertTrue("arranca al montar el anfitrión", host.contains("LaunchedEffect(Unit)"))
        assertTrue(host.contains("machine.start"))
        assertFalse("sin pantalla previa", mainSrc("AppScreens.kt").contains("fun PermissionsGateScreen"))
    }

    @Test
    fun `el orden es camara escaner notificaciones y microfono con un solo lanzador`() {
        val machine = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = true
        )
        assertEquals(
            StartupAction.Launch(Manifest.permission.CAMERA),
            machine.start { false }
        )
        // Tras la cámara se abre el escáner QR, antes de notificaciones.
        assertEquals(
            StartupAction.OpenScanner,
            machine.onPermissionResult(Manifest.permission.CAMERA, true)
        )
        // v2.4.6: tras abrir el escáner se deja tomar el QR; los
        // otros permisos esperan a que la interfaz abra.
        assertEquals(StartupAction.WaitForInterface, machine.onScannerOpened())
        assertEquals(
            StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            machine.onInterfaceOpened()
        )
        assertEquals(
            StartupAction.Launch(AppPermissions.RECORD_AUDIO),
            machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true)
        )
        assertEquals(
            StartupAction.Done,
            machine.onPermissionResult(AppPermissions.RECORD_AUDIO, true)
        )
        assertEquals(StartupPhase.DONE, machine.phase)
        val host = gateBlock()
        assertEquals(1, host.split("= rememberLauncherForActivityResult(").size - 1)
        assertEquals(1, host.split("launcher.launch(action.permission)").size - 1)
        assertTrue(host.contains("RequestPermission()"))
        assertFalse(host.contains("RequestMultiplePermissions"))
    }

    @Test
    fun `sin respuesta del dialogo anterior no hay siguiente lanzamiento`() {
        val machine = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = true
        )
        machine.start { false }
        assertEquals(null, machine.start { false })
        assertEquals("callback de otro permiso se ignora", null,
            machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true))
        assertEquals(StartupPhase.ASKING, machine.phase)
    }

    @Test
    fun `no hay aviso rojo ni resumen de permisos en ninguna pantalla`() {
        val screens = mainSrc("AppScreens.kt")
        assertFalse(screens.contains("Algún permiso quedó negado"))
        assertFalse(screens.contains("Permisos para que la app funcione"))
        assertFalse(gateBlock().contains("Ir a Ajustes"))
    }

    @Test
    fun `el falso silencioso de un negado permanente no bloquea la secuencia`() {
        // Negado permanente: el sistema devuelve false sin diálogo.
        // La secuencia sigue: escáner, notificaciones, micrófono.
        val machine = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = true
        )
        machine.start { false }
        assertEquals(
            StartupAction.OpenScanner,
            machine.onPermissionResult(Manifest.permission.CAMERA, false)
        )
        assertEquals(
            StartupPermissionState.DENIED,
            machine.states[Manifest.permission.CAMERA]
        )
        // v2.4.6: tras abrir el escáner se deja tomar el QR; los
        // otros permisos esperan a que la interfaz abra.
        assertEquals(StartupAction.WaitForInterface, machine.onScannerOpened())
        assertEquals(
            StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            machine.onInterfaceOpened()
        )
        assertEquals(
            StartupAction.Launch(AppPermissions.RECORD_AUDIO),
            machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, false)
        )
        assertEquals(
            StartupAction.Done,
            machine.onPermissionResult(AppPermissions.RECORD_AUDIO, false)
        )
    }

    @Test
    fun `el negado sigue con el siguiente y el concedido se salta en silencio`() {
        val machine = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = false
        )
        machine.start { it == AppPermissions.POST_NOTIFICATIONS }
        // Cámara negada: sigue, notificaciones ya concedidas se saltan.
        assertEquals(
            StartupAction.Launch(AppPermissions.RECORD_AUDIO),
            machine.onPermissionResult(Manifest.permission.CAMERA, false)
        )
        assertEquals(
            StartupPermissionState.GRANTED,
            machine.states[AppPermissions.POST_NOTIFICATIONS]
        )
        assertEquals(
            StartupAction.Done,
            machine.onPermissionResult(AppPermissions.RECORD_AUDIO, true)
        )
    }

    @Test
    fun `MainActivity ya no tiene puerta ni segundo camino de notificaciones`() {
        val activity = mainSrc("MainActivity.kt")
        assertFalse(activity.contains("PermissionsGate"))
        assertFalse(activity.contains("requestNotificationPermissionIfNeeded"))
        assertFalse(activity.contains("REQ_NOTIFICATIONS"))
        assertFalse("sin requestPermissions de la API vieja", activity.contains("requestPermissions("))
        assertTrue(activity.contains("StartupPermissionSequenceHost"))
    }

    @Test
    fun `el escaner se abre en automatico sin boton`() {
        val src = mainSrc("AppScreens.kt")
        val scanner = screenBlock(src, "fun ScannerScreen", "// ------------------------------------------- secuencia de permisos v2.4.5")
        // v2.4.11: sin botón; apertura automática tras el permiso
        // y texto claro si quedó negado.
        assertFalse("sin botón de activar cámara", scanner.contains("Abrir cámara para escanear"))
        assertTrue("apertura automática tras el permiso", scanner.contains("if (!cameraOpened)"))
        assertTrue("texto claro si falta el permiso", scanner.contains("Falta el permiso de cámara"))
        assertTrue("re-chequeo al volver de Ajustes", scanner.contains("permissionRefreshTick"))
    }

    // ------------------------------------------------------- 2. buscador
    @Test
    fun `el buscador mide 48 dp, la altura real de WhatsApp medida en la captura`() {
        // Foto real 945x2048: píldora "Buscar..." de y=223 a y=343
        // = 121 px; la pantalla mide 360 dp de ancho.
        assertEquals(46.1f, 121f / (945f / 360f), 0.5f)
        assertEquals(48f, CHAT_LIST_SEARCH_HEIGHT_DP, 0.01f)
        assertEquals(0f, CHAT_LIST_SEARCH_VERTICAL_PADDING_DP, 0.01f)
        assertEquals(88f, chatListHeaderTotalDp(), 0.01f) // v2.4.7: buscador subido 8 dp
        val list = screenBlock(mainSrc("AppScreens.kt"), "fun ChatListScreen", "fun ChatRow")
        assertTrue("píldora perfecta: radio 24 dp = alto / 2", list.contains("RoundedCornerShape(24.dp)"))
    }

    @Test
    fun `el texto del buscador se ve con BasicTextField y decorationBox propio, sin el TextField que lo recortaba`() {
        val list = screenBlock(mainSrc("AppScreens.kt"), "fun ChatListScreen", "fun ChatRow")
        assertTrue("BasicTextField con control total del alto", list.contains("BasicTextField("))
        assertFalse(
            "ya no es el TextField de Material3 (16 dp arriba y abajo sin remedio)",
            list.contains("TextFieldDefaults.textFieldColors")
        )
        assertTrue("placeholder propio en el decorationBox", list.contains("if (query.isEmpty())"))
        assertTrue(list.contains("\"Buscar chats\""))
        assertTrue(
            "texto escrito con color explícito (TextPrimary)",
            list.contains("textStyle = TextStyle(color = CrmColors.TextPrimary, fontSize = 16.sp)")
        )
        assertTrue("cursor visible", list.contains("cursorBrush = SolidColor(CrmColors.TextPrimary)"))
        assertTrue(
            "el texto tiene los 48 dp enteros: padding horizontal fuera del alto",
            list.contains(".padding(horizontal = 12.dp)")
        )
        assertFalse(
            "sin padding vertical dentro del alto",
            list.contains("vertical = CHAT_LIST_SEARCH_VERTICAL_PADDING_DP.dp")
        )
        assertTrue("texto centrado verticalmente en la píldora", list.contains("verticalAlignment = Alignment.CenterVertically"))
        assertTrue("el buscador sigue filtrando", list.contains("Models.filterChats"))
    }

    @Test
    fun `la X borra y cierra el teclado`() {
        val list = screenBlock(mainSrc("AppScreens.kt"), "fun ChatListScreen", "fun ChatRow")
        assertTrue(list.contains("query = \"\""))
        assertTrue("al borrar se quita el foco", list.contains("searchFocusManager.clearFocus()"))
    }

    // --------------------------------------------- 3. oscuro negro real
    @Test
    fun `en oscuro el fondo y la cabecera son negro 0B141A y la pildora 23282C, en claro nada cambia`() {
        // Medido en la foto real de WhatsApp: fondo (11,16,20),
        // píldora (35,40,44); texto #E9EDEF, secundario #8696A0.
        assertEquals("FF0B141A", paletteHex("surface", true))
        assertEquals("FF0B141A", paletteHex("headerGreen", true))
        assertEquals("FF0B141A", paletteHex("chatBackground", true))
        assertEquals("FF23282C", paletteHex("searchBackground", true))
        assertEquals("FFE9EDEF", paletteHex("textPrimary", true))
        assertEquals("FF8696A0", paletteHex("textSecondary", true))
        val dark = mainSrc("CrmTheme.kt").substringAfter("val DarkPalette")
        assertFalse("sin azul marino #111B21 en los fondos oscuros", dark.contains("0xFF111B21"))
        // Las superficies elevadas siguen distinguiéndose del negro.
        assertEquals("FF1F2C34", paletteHex("cardBackground", true))
        assertEquals("FF1F2C34", paletteHex("incomingBubble", true))
        assertEquals("FF000000", paletteHex("floatingBarBackground", true)) // v2.4.6: píldora negra
        // Claro intacto.
        assertEquals("FFFFFFFF", paletteHex("surface", false))
        assertEquals("FF075E54", paletteHex("headerGreen", false))
        assertEquals("FFF0F2F5", paletteHex("searchBackground", false))
        assertEquals("FF111B21", paletteHex("textPrimary", false))
    }
}
