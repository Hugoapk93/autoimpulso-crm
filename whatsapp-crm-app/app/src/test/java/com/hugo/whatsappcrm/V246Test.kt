package com.hugo.whatsappcrm

import android.Manifest
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.6 — Tres pedidos de Hugo tras confirmar la v2.4.5 en vivo:
 *  1. Notificaciones y micrófono se piden cuando el escaneo se
 *     cierra y la interfaz ya abre, no encima del escáner QR.
 *  2. Pantalla de contacto al tocar la cabecera del chat, como la
 *     captura de WhatsApp real: iniciales, nombre y teléfono (el
 *     número en ambos si no hay nombre), lapicitos que editan y
 *     todas las variables con las llenadas arriba, editables por
 *     POST /api/contacts/update con historyVars, el endpoint real
 *     de escritorio (contacts.js + routes.js:458).
 *  3. Píldora flotante negra con iconos blancos y más profesionales.
 */
class V246Test {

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

    private fun machineSinVinculo() = StartupPermissionMachine(
        AppPermissions.permissionRequestOrder(33),
        openScannerAfterCamera = true
    )

    private fun chat(
        name: String = "",
        phone: String = "528994610416",
        history: Map<String, String> = emptyMap()
    ) = ChatUser(phone, name, "", "", 0, true, null, false, history)

    // -------------------------------------- 1. momento de los permisos
    @Test
    fun `tras la camara se deja tomar el QR y nada se pide encima del escaner`() {
        val machine = machineSinVinculo()
        assertEquals(
            StartupAction.Launch(Manifest.permission.CAMERA),
            machine.start { false }
        )
        assertEquals(
            StartupAction.OpenScanner,
            machine.onPermissionResult(Manifest.permission.CAMERA, true)
        )
        // Escáner abierto: a esperar, ningún diálogo encima del QR.
        assertEquals(StartupAction.WaitForInterface, machine.onScannerOpened())
        assertEquals(StartupPhase.WAITING_INTERFACE, machine.phase)
        // Ni una respuesta inventada adelanta notificaciones.
        assertNull(machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true))
        assertEquals(StartupPhase.WAITING_INTERFACE, machine.phase)
    }

    @Test
    fun `cuando la interfaz abre se piden notificaciones y luego microfono`() {
        val machine = machineSinVinculo()
        machine.start { false }
        machine.onPermissionResult(Manifest.permission.CAMERA, true)
        machine.onScannerOpened()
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
    }

    @Test
    fun `con vinculo previo se piden al abrir la interfaz sin esperar escaner`() {
        val machine = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = false
        )
        assertEquals(
            StartupAction.Launch(Manifest.permission.CAMERA),
            machine.start { false }
        )
        // La interfaz ya está abierta: directo a notificaciones.
        assertEquals(
            StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            machine.onPermissionResult(Manifest.permission.CAMERA, true)
        )
    }

    @Test
    fun `ya concedidos no se vuelven a pedir ni al abrir la interfaz`() {
        val machine = machineSinVinculo()
        assertEquals(StartupAction.OpenScanner, machine.start { true })
        assertEquals(StartupAction.WaitForInterface, machine.onScannerOpened())
        assertEquals(StartupAction.Done, machine.onInterfaceOpened())
    }

    @Test
    fun `negar notificaciones no bloquea y sigue el microfono`() {
        val machine = machineSinVinculo()
        machine.start { false }
        machine.onPermissionResult(Manifest.permission.CAMERA, false)
        machine.onScannerOpened()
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
    fun `el anfitrion espera la interfaz y MainActivity le dice cuando abrio`() {
        val screens = mainSrc("AppScreens.kt")
        val host = screens.substringAfter("fun StartupPermissionSequenceHost")
            .substringBefore("// ------------------------------------------------------------ lista de chats")
        assertTrue(host.contains("interfaceOpen: Boolean"))
        assertTrue(host.contains("StartupAction.WaitForInterface"))
        assertTrue(host.contains("machine.onInterfaceOpened()"))
        assertTrue(host.contains("LaunchedEffect(interfaceOpen)"))
        val activity = mainSrc("MainActivity.kt")
        assertTrue(activity.contains("interfaceOpen = screen !is AppScreen.Scanner"))
    }

    // -------------------------------------- 2. pantalla de contacto
    @Test
    fun `sin nombre el numero va arriba y debajo`() {
        val sinNombre = chat(name = "")
        assertEquals("528994610416", Models.contactName(sinNombre))
        assertFalse(Models.hasContactName(sinNombre))
        // El nombre puede vivir en history, como en el panel.
        val enHistory = chat(history = mapOf("nombre" to "disponible"))
        assertEquals("disponible", Models.contactName(enHistory))
        assertTrue(Models.hasContactName(enHistory))
        val guardado = chat(name = "disponible")
        assertEquals("disponible", Models.contactName(guardado))
    }

    @Test
    fun `parseUser lee las variables de history`() {
        val user = Models.parseUser(
            JSONObject(
                """{"phone":"528994610416","name":"disponible","bot_enabled":true,
                   "history":{"nombre":"disponible","correo":"a@b.mx","curp":""}}"""
            )
        )
        assertEquals("a@b.mx", user.history["correo"])
        assertEquals("", user.history["curp"])
        assertEquals("disponible", Models.contactName(user))
    }

    @Test
    fun `todas las variables con las llenadas arriba como en escritorio`() {
        val vars = Models.sortedContactVariables(
            history = mapOf(
                "nombre" to "disponible",
                "correo" to "a@b.mx",
                "producto_interes" to "FT150",
                "extra_del_cliente" to "sí"
            ),
            flowSaveVars = listOf("monto_credito", "correo")
        )
        val keys = vars.map { it.first }
        // Ignoradas fuera; sistema + history + save_var dentro.
        assertFalse(keys.contains("nombre"))
        for (k in listOf(
            "producto_interes", "correo", "curp", "rfc", "telefono",
            "codigo_postal", "fecha_nacimiento", "extra_del_cliente",
            "monto_credito"
        )) assertTrue("falta $k", keys.contains(k))
        // Llenadas arriba (alfabético entre ellas), vacías después.
        val filled = vars.takeWhile { it.second.trim().isNotEmpty() }.map { it.first }
        assertEquals(listOf("correo", "extra_del_cliente", "producto_interes"), filled)
        assertTrue(vars.drop(filled.size).all { it.second.trim().isEmpty() })
    }

    @Test
    fun `la pantalla abre desde la cabecera y el switch no la abre`() {
        val screens = mainSrc("AppScreens.kt")
        val chatScreen = screens.substringAfter("fun ChatScreen(")
            .substringBefore("// ------------------------------------------- pantalla de contacto")
        assertTrue(chatScreen.contains("showContactProfile"))
        assertTrue(
            "la cabecera es tocable",
            chatScreen.contains("modifier = Modifier.clickable { showContactProfile = true }")
        )
        assertTrue("el switch sigue en actions", chatScreen.contains("onToggleBot(it)"))
        assertTrue(chatScreen.contains("ContactProfileScreen("))
    }

    @Test
    fun `la pantalla muestra iniciales nombre telefono lapicitos y variables`() {
        val screens = mainSrc("AppScreens.kt")
        val profile = screens.substringAfter("fun ContactProfileScreen(")
            .substringBefore("// ------------------------------------------------------- barra de navegación")
        assertTrue("iniciales grandes, sin foto", profile.contains("InitialsAvatar(phone = contactPhone, name = contactName, sizeDp = 140)"))
        assertTrue("nombre y teléfono", profile.contains("text = contactName") && profile.contains("text = contactPhone"))
        assertTrue("lapicitos", profile.split("WaPencilIcon(").size - 1 >= 3)
        assertTrue("variables llenadas arriba", profile.contains("Models.sortedContactVariables(history, flowSaveVars)"))
        assertTrue("vacía marcada", profile.contains("\"(Vacía)\""))
        assertTrue("volver", profile.contains("WaBackIcon("))
        // Botones solo reales: Llamar (marcador) y Compartir; sin Buscar.
        assertTrue(profile.contains("Intent.ACTION_DIAL"))
        assertTrue(profile.contains("Intent.ACTION_SEND"))
        assertFalse(profile.contains("text = \"Buscar\""))
    }

    @Test
    fun `guardar usa el endpoint real de escritorio con historyVars y link-lid`() {
        val api = mainSrc("CrmApi.kt")
        assertTrue(api.contains("fun updateContact("))
        assertTrue(api.contains("\"/api/contacts/update\""))
        assertTrue(api.contains("put(\"historyVars\", varsJson)"))
        assertTrue(api.contains("fun linkContactPhone("))
        assertTrue(api.contains("\"/api/contacts/link-lid\""))
        assertTrue(api.contains("put(\"lidPhone\", oldPhone)"))
        assertTrue(api.contains("put(\"realPhone\", newPhone)"))
        val activity = mainSrc("MainActivity.kt")
        assertTrue(activity.contains("api.updateContact("))
        assertTrue(activity.contains("api.linkContactPhone("))
        assertTrue(activity.contains("onSaveContact = { request, onResult -> saveContact(request, onResult) }"))
    }

    // -------------------------------------- 3. píldora negra, iconos blancos
    @Test
    fun `la pildora es negra en los dos temas`() {
        val theme = mainSrc("CrmTheme.kt")
        assertEquals(2, theme.split("floatingBarBackground = Color(0xFF000000)").size - 1)
        assertFalse(theme.contains("floatingBarBackground = Color(0xFF1F2C34)"))
        assertFalse(theme.contains("floatingBarBackground = Color(0xFF111B21)"))
    }

    @Test
    fun `los iconos son blancos y el activo se distingue relleno`() {
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue(icons.contains("if (selected) Color.White else Color.White.copy(alpha = 0.62f)"))
        assertFalse("sin verde en la píldora", icons.contains("BrandGreen"))
        assertFalse("sin gris de texto en la píldora", icons.contains("TextSecondary"))
        assertTrue("huecos recortados con el negro", icons.contains("CrmColors.FloatingBarBackground"))
        for (name in listOf("ChatBubbleIcon", "FlowIcon", "FaqIcon", "AgendaIcon", "GearIcon")) {
            assertTrue("falta $name", icons.contains("fun $name"))
        }
    }

    @Test
    fun `los iconos nuevos son profesionales de trazo fino sin texto`() {
        val icons = mainSrc("BottomBarIcons.kt")
        assertTrue("trazo minimalista muy fino (v2.4.7)", icons.contains("w * 0.055f"))
        assertTrue("uniones redondeadas", icons.contains("StrokeJoin.Round"))
        assertTrue("agenda en rectángulo redondeado minimalista", icons.contains("drawRoundRect"))
        val screens = mainSrc("AppScreens.kt")
        val bar = screens.substringAfter("fun CrmBottomBar")
        assertFalse("solo iconos, sin texto", bar.contains("text = section.title"))
        assertTrue(bar.contains("for (section in BOTTOM_SECTIONS)"))
    }

    @Test
    fun `version interna y artefacto fijo de Actions`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(Regex("""versionCode \d+""").containsMatchIn(gradle))
        assertTrue(Regex("""versionName '[0-9]+\.[0-9]+\.[0-9]+'""").containsMatchIn(gradle))
        val workflow = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.lines().any { it.trim() == "name: whatsapp-crm" })
        assertTrue(workflow.lines().any { it.trim() == "name: Build WhatsApp CRM Nativa" })
    }
}
