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
 * Lo que NO se comprueba aquí (queda en vivo, con la APK de
 * Actions): que al tocar Permitir salga primero el diálogo de
 * notificaciones (o el resumen con "Ir a Ajustes" si ya están
 * bloqueadas), que el texto del buscador se vea en el teléfono y
 * que el negro se vea como en la captura real.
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
        screenBlock(
            mainSrc("AppScreens.kt"),
            "fun PermissionsGateScreen",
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

    // ------------------------------------------ 1. puerta de permisos
    @Test
    fun `la maquina nace en espera y nada se lanza antes de tocar Permitir`() {
        val machine = PermissionGateMachine(
            listOf(AppPermissions.POST_NOTIFICATIONS, Manifest.permission.CAMERA)
        )
        assertEquals(GatePhase.WAITING, machine.phase)
        assertEquals(
            mapOf(
                AppPermissions.POST_NOTIFICATIONS to GatePermissionState.PENDING,
                Manifest.permission.CAMERA to GatePermissionState.PENDING
            ),
            machine.states
        )
        assertTrue("el primer start arranca", machine.start({ false }, { false }) != null)
        assertEquals("el segundo start se ignora", null, machine.start({ false }, { false }))
        // La puerta ya no tiene auto-arranque: ningún LaunchedEffect
        // en el cuerpo (el comentario de arriba lo nombra, pero el
        // screenBlock empieza en "fun PermissionsGateScreen").
        val gate = gateBlock()
        assertFalse("sin auto-arranque al componer", gate.contains("LaunchedEffect"))
        assertFalse("sin el índice de la secuencia vieja", gate.contains("var index by remember"))
        assertTrue("la secuencia la arranca machine.start", gate.contains("machine.start("))
    }

    @Test
    fun `el orden es notificaciones primero y camara despues, con un solo lanzador secuencial`() {
        val machine = PermissionGateMachine(
            listOf(AppPermissions.POST_NOTIFICATIONS, Manifest.permission.CAMERA)
        )
        // Tocar "Permitir": solo sale el diálogo de notificaciones.
        assertEquals(
            GateAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            machine.start(isGranted = { false }, showRationale = { false })
        )
        assertEquals(GatePhase.ASKING, machine.phase)
        // Sin la respuesta del primero NO hay segundo lanzamiento:
        // la máquina no ofrece ninguna otra acción hasta
        // onPermissionResult; un segundo start se ignora.
        assertEquals(null, machine.start(isGranted = { false }, showRationale = { false }))
        // Respuesta del primero: ahora sí sale el de la cámara.
        assertEquals(
            GateAction.Launch(Manifest.permission.CAMERA),
            machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true, false)
        )
        // Respuesta del segundo: todo concedido, se entra directo.
        assertEquals(
            GateAction.EnterApp,
            machine.onPermissionResult(Manifest.permission.CAMERA, true, false)
        )
        assertEquals(GatePhase.DONE, machine.phase)
        assertEquals(
            setOf(AppPermissions.POST_NOTIFICATIONS, Manifest.permission.CAMERA),
            machine.granted
        )
        // Un solo lanzador en la puerta (el de la secuencia).
        val gate = gateBlock()
        assertEquals(1, gate.split("= rememberLauncherForActivityResult(").size - 1)
        assertEquals(1, gate.split("launcher.launch(action.permission)").size - 1)
        assertTrue("pide de uno en uno", gate.contains("RequestPermission()"))
        assertFalse("nada de pedir los dos juntos", gate.contains("RequestMultiplePermissions"))
    }

    @Test
    fun `el boton Permitir queda deshabilitado mientras se espera una respuesta`() {
        val gate = gateBlock()
        assertTrue(
            "Permitir solo habilitado en espera",
            gate.contains("enabled = (phase == GatePhase.WAITING)")
        )
        val machine = PermissionGateMachine(listOf(AppPermissions.POST_NOTIFICATIONS))
        machine.start(isGranted = { false }, showRationale = { false })
        // Callback tardío tras salir de ASKING: se ignora.
        machine.onContinue()
        assertEquals(null, machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true, false))
    }

    @Test
    fun `el aviso de negado solo existe en el resumen, nunca durante la secuencia`() {
        val gate = gateBlock()
        val summary = gate.substringAfter("if (phase == GatePhase.SUMMARY) {")
        assertTrue("el aviso rojo está en el resumen", summary.contains("Algún permiso quedó negado"))
        assertTrue("el resumen muestra el estado por permiso", summary.contains("\"concedido\""))
        assertTrue(summary.contains("\"negado\""))
        assertTrue(summary.contains("\"bloqueado\""))
        assertTrue("el resumen tiene botón Continuar", summary.contains("\"Continuar\""))
        assertFalse(
            "antes del resumen no hay aviso rojo",
            gate.substringBefore("if (phase == GatePhase.SUMMARY) {").contains("Algún permiso quedó negado")
        )
    }

    @Test
    fun `el caso bloqueado no se relanza y ofrece ir a Ajustes`() {
        // Decisión pura: pedido antes y sin rationale = BLOQUEADO.
        assertEquals(
            GateDecision.BLOCKED,
            PermissionGateMachine.decide(isGranted = false, askedBefore = true, showRationale = false)
        )
        assertEquals(
            "con rationale sí se puede volver a pedir",
            GateDecision.LAUNCH,
            PermissionGateMachine.decide(isGranted = false, askedBefore = true, showRationale = true)
        )
        assertEquals(
            GateDecision.SKIP_GRANTED,
            PermissionGateMachine.decide(isGranted = true, askedBefore = false, showRationale = false)
        )
        assertEquals(
            GateDecision.LAUNCH,
            PermissionGateMachine.decide(isGranted = false, askedBefore = false, showRationale = false)
        )
        // El video de Hugo: notificaciones ya bloqueadas -> falso
        // silencioso (false + rationale false) -> resumen, NO el
        // diálogo de la cámara.
        val machine = PermissionGateMachine(
            listOf(AppPermissions.POST_NOTIFICATIONS, Manifest.permission.CAMERA)
        )
        machine.start(isGranted = { false }, showRationale = { false })
        assertEquals(
            GateAction.ShowSummary,
            machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, false, false)
        )
        assertEquals(GatePhase.SUMMARY, machine.phase)
        assertEquals(
            GatePermissionState.BLOCKED,
            machine.states[AppPermissions.POST_NOTIFICATIONS]
        )
        assertEquals(
            "la cámara queda sin pedir: se pedirá en el escáner",
            GatePermissionState.PENDING,
            machine.states[Manifest.permission.CAMERA]
        )
        val gate = gateBlock()
        assertTrue("el resumen ofrece ir a Ajustes", gate.contains("Ir a Ajustes"))
        assertTrue(gate.contains("ACTION_APPLICATION_DETAILS_SETTINGS"))
        assertTrue("explica que el sistema ya no muestra el diálogo", gate.contains("ya no muestra el diálogo"))
    }

    @Test
    fun `el negado normal sigue con el siguiente permiso y el concedido se salta en silencio`() {
        val machine = PermissionGateMachine(
            listOf(AppPermissions.POST_NOTIFICATIONS, Manifest.permission.CAMERA)
        )
        machine.start(isGranted = { false }, showRationale = { false })
        // "No" normal (rationale true: el sistema lo volvería a
        // mostrar): DENIED y se sigue con la cámara.
        assertEquals(
            GateAction.Launch(Manifest.permission.CAMERA),
            machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, false, true)
        )
        assertEquals(GatePermissionState.DENIED, machine.states[AppPermissions.POST_NOTIFICATIONS])
        // Cámara ya concedida de antes: se salta y se entra directo.
        val machine2 = PermissionGateMachine(
            listOf(AppPermissions.POST_NOTIFICATIONS, Manifest.permission.CAMERA)
        )
        machine2.start(isGranted = { it == Manifest.permission.CAMERA }, showRationale = { false })
        assertEquals(
            "la cámara concedida no se lanza",
            GateAction.EnterApp,
            machine2.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true, false)
        )
        assertEquals(GatePermissionState.GRANTED, machine2.states[Manifest.permission.CAMERA])
    }

    @Test
    fun `MainActivity ya no tiene el segundo camino para pedir notificaciones`() {
        val activity = mainSrc("MainActivity.kt")
        assertFalse(activity.contains("requestNotificationPermissionIfNeeded"))
        assertFalse(activity.contains("REQ_NOTIFICATIONS"))
        assertFalse("sin requestPermissions de la API vieja", activity.contains("requestPermissions("))
    }

    @Test
    fun `la puerta no abre la camara, el escaner sigue siendo solo por boton`() {
        val gate = gateBlock()
        assertFalse("la puerta no toca el escáner", gate.contains("cameraOpened"))
        assertFalse(gate.contains("QrScanner"))
        val src = mainSrc("AppScreens.kt")
        val scanner = screenBlock(src, "fun ScannerScreen", "// ------------------------------------------------------- puerta de permisos")
        assertFalse("sin auto-arranque al componer", scanner.contains("LaunchedEffect(Unit)"))
        assertTrue("el botón sigue siendo el que abre la cámara", scanner.contains("Abrir cámara para escanear"))
    }

    // ------------------------------------------------------- 2. buscador
    @Test
    fun `el buscador mide 48 dp, la altura real de WhatsApp medida en la captura`() {
        // Foto real 945x2048: píldora "Buscar..." de y=223 a y=343
        // = 121 px; la pantalla mide 360 dp de ancho.
        assertEquals(46.1f, 121f / (945f / 360f), 0.5f)
        assertEquals(48f, CHAT_LIST_SEARCH_HEIGHT_DP, 0.01f)
        assertEquals(0f, CHAT_LIST_SEARCH_VERTICAL_PADDING_DP, 0.01f)
        assertEquals(96f, chatListHeaderTotalDp(), 0.01f)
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
        assertEquals("FF1F2C34", paletteHex("floatingBarBackground", true))
        // Claro intacto.
        assertEquals("FFFFFFFF", paletteHex("surface", false))
        assertEquals("FF075E54", paletteHex("headerGreen", false))
        assertEquals("FFF0F2F5", paletteHex("searchBackground", false))
        assertEquals("FF111B21", paletteHex("textPrimary", false))
    }
}
