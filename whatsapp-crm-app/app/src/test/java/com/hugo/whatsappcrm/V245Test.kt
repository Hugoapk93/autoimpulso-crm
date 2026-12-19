package com.hugo.whatsappcrm

import android.Manifest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.5 — Hugo eliminó la pantalla principal de permisos porque
 * no los pedía y su estado quedaba viejo tras activar Cámara,
 * Micrófono y Notificaciones en Ajustes (video: la puerta seguía
 * diciendo "Notificaciones: bloqueado, Cámara: sin pedir").
 *
 * Nuevo flujo, forzando el diálogo del sistema de cada permiso,
 * uno esperando la respuesta del anterior, sin pantalla previa:
 *  1. CÁMARA y abre la cámara del escáner QR (sin vínculo).
 *  2. NOTIFICACIONES en automático tras el paso del QR, sin
 *     esperar a que llegue un cliente nuevo.
 *  3. MICRÓFONO en automático.
 * El estado se re-revisa al volver de Ajustes (onResume) y un
 * permiso ya concedido no se vuelve a pedir. Negar uno no bloquea.
 */
class V245Test {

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

    private fun block(src: String, start: String, end: String): String =
        src.substringAfter(start).substringBefore(end)

    private fun hostBlock(): String = block(
        mainSrc("AppScreens.kt"),
        "fun StartupPermissionSequenceHost",
        "// ------------------------------------------------------------ lista de chats"
    )

    private fun machineSinVinculo() = StartupPermissionMachine(
        AppPermissions.permissionRequestOrder(33),
        openScannerAfterCamera = true
    )

    @Test
    fun `ya no existe la pantalla principal de permisos en ninguna parte`() {
        val screens = mainSrc("AppScreens.kt")
        val activity = mainSrc("MainActivity.kt")
        assertFalse(screens.contains("PermissionsGateScreen"))
        assertFalse(screens.contains("Permisos para que la app funcione"))
        assertFalse(activity.contains("PermissionsGate"))
        assertFalse("sin AppScreen de puerta", screens.contains("object PermissionsGate"))
        // Se entra directo: escáner sin vínculo, lista con vínculo.
        assertTrue(activity.contains("enterApp()"))
        assertTrue(activity.contains("StartupPermissionSequenceHost"))
    }

    @Test
    fun `el orden forzado es camara notificaciones y microfono`() {
        assertEquals(
            listOf(
                "android.permission.CAMERA",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.RECORD_AUDIO"
            ),
            AppPermissions.permissionRequestOrder(33)
        )
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"),
            AppPermissions.permissionRequestOrder(30)
        )
    }

    @Test
    fun `primero dialogo de camara y luego se abre el escaner QR`() {
        val machine = machineSinVinculo()
        assertEquals(
            StartupAction.Launch(Manifest.permission.CAMERA),
            machine.start { false }
        )
        assertEquals(StartupPhase.ASKING, machine.phase)
        assertEquals(
            StartupAction.OpenScanner,
            machine.onPermissionResult(Manifest.permission.CAMERA, true)
        )
        assertEquals(StartupPhase.OPENING_SCANNER, machine.phase)
    }

    @Test
    fun `notificaciones se pide en automatico tras el QR sin esperar un cliente`() {
        val machine = machineSinVinculo()
        machine.start { false }
        machine.onPermissionResult(Manifest.permission.CAMERA, true)
        // Al abrirse el escáner, el siguiente diálogo sale solo.
        // v2.4.6: tras abrir el escáner se deja tomar el QR; los
        // otros permisos esperan a que la interfaz abra.
        assertEquals(StartupAction.WaitForInterface, machine.onScannerOpened())
        assertEquals(
            StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            machine.onInterfaceOpened()
        )
        // Y después, también en automático, el micrófono.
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
    fun `con la camara ya concedida no se pide y se abre el escaner directo`() {
        val machine = machineSinVinculo()
        assertEquals(
            StartupAction.OpenScanner,
            machine.start { it == Manifest.permission.CAMERA }
        )
        assertEquals(
            StartupPermissionState.GRANTED,
            machine.states[Manifest.permission.CAMERA]
        )
        // v2.4.6: tras abrir el escáner se deja tomar el QR; los
        // otros permisos esperan a que la interfaz abra.
        assertEquals(StartupAction.WaitForInterface, machine.onScannerOpened())
        assertEquals(
            StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            machine.onInterfaceOpened()
        )
    }

    @Test
    fun `un permiso ya concedido no se vuelve a pedir en ningun paso`() {
        val machine = machineSinVinculo()
        // Todo concedido a mano en Ajustes, como en el video de Hugo:
        // ningún diálogo, solo abrir el escáner y terminar.
        assertEquals(StartupAction.OpenScanner, machine.start { true })
        assertEquals(StartupAction.WaitForInterface, machine.onScannerOpened())
        assertEquals(StartupAction.Done, machine.onInterfaceOpened())
        assertEquals(
            setOf(
                Manifest.permission.CAMERA,
                AppPermissions.POST_NOTIFICATIONS,
                AppPermissions.RECORD_AUDIO
            ),
            machine.granted
        )
    }

    @Test
    fun `negar un permiso no bloquea y la secuencia sigue hasta el final`() {
        val machine = machineSinVinculo()
        machine.start { false }
        assertEquals(
            StartupAction.OpenScanner,
            machine.onPermissionResult(Manifest.permission.CAMERA, false)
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
        assertTrue(machine.granted.isEmpty())
    }

    @Test
    fun `con vinculo no se abre el escaner pero el orden se mantiene`() {
        val machine = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = false
        )
        assertEquals(
            StartupAction.Launch(Manifest.permission.CAMERA),
            machine.start { false }
        )
        assertEquals(
            StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            machine.onPermissionResult(Manifest.permission.CAMERA, true)
        )
        assertEquals(
            StartupAction.Launch(AppPermissions.RECORD_AUDIO),
            machine.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true)
        )
        assertEquals(
            StartupAction.Done,
            machine.onPermissionResult(AppPermissions.RECORD_AUDIO, true)
        )
    }

    @Test
    fun `refresh reconoce lo activado en Ajustes y nunca degrada un concedido`() {
        val machine = machineSinVinculo()
        machine.start { false }
        machine.onPermissionResult(Manifest.permission.CAMERA, false)
        assertEquals(
            StartupPermissionState.DENIED,
            machine.states[Manifest.permission.CAMERA]
        )
        // Hugo activa todo en Ajustes y vuelve a la app (onResume).
        val refreshed = machine.refresh { true }
        assertEquals(StartupPermissionState.GRANTED, refreshed[Manifest.permission.CAMERA])
        assertEquals(
            StartupPermissionState.GRANTED,
            refreshed[AppPermissions.POST_NOTIFICATIONS]
        )
        assertEquals(
            StartupPermissionState.GRANTED,
            refreshed[AppPermissions.RECORD_AUDIO]
        )
        // Un refresh posterior sin permiso no degrada lo concedido.
        val again = machine.refresh { false }
        assertEquals(StartupPermissionState.GRANTED, again[Manifest.permission.CAMERA])
    }

    @Test
    fun `onResume re-revisa permisos y el escaner lee el estado real`() {
        val activity = mainSrc("MainActivity.kt")
        val resume = block(activity, "override fun onResume()", "override fun onPause()")
        assertTrue("tick de re-chequeo en onResume", resume.contains("permissionRefreshTick++"))
        assertTrue(
            "re-chequea la cámara real antes de reanudar",
            resume.contains("Manifest.permission.CAMERA") &&
                resume.contains("PackageManager.PERMISSION_GRANTED")
        )
        val scanner = block(
            mainSrc("AppScreens.kt"),
            "fun ScannerScreen",
            "// ------------------------------------------- secuencia de permisos v2.4.5"
        )
        assertTrue(scanner.contains("permissionRefreshTick"))
        assertTrue(
            "el escáner vuelve a leer checkSelfPermission",
            scanner.contains("LaunchedEffect(permissionRefreshTick)")
        )
        assertTrue(
            "si se activó en Ajustes, la cámara se abre al volver",
            scanner.contains("if (!cameraOpened)")
        )
    }

    @Test
    fun `el anfitrion es secuencial sin pantalla y abre el escaner en su paso`() {
        val host = hostBlock()
        assertEquals(1, host.split("= rememberLauncherForActivityResult(").size - 1)
        assertTrue(host.contains("RequestPermission()"))
        assertFalse(host.contains("RequestMultiplePermissions"))
        assertTrue("arranca solo, sin botón previo", host.contains("LaunchedEffect(Unit)"))
        assertTrue(host.contains("machine.onScannerOpened()"))
        assertTrue(host.contains("onOpenScanner()"))
        assertTrue(
            "re-chequeo al volver de Ajustes",
            host.contains("machine.refresh")
        )
        assertFalse("sin textos rojos encimados", host.contains("Algún permiso"))
        val activity = mainSrc("MainActivity.kt")
        assertTrue(
            "sin vínculo se abre el escáner tras la cámara",
            activity.contains("openScannerAfterCamera = !store.isLinked")
        )
        assertFalse("v2.4.11: sin botón ni autoOpenCamera, abre sola tras el permiso", activity.contains("autoOpenCamera"))
    }

    @Test
    fun `la secuencia corre una vez tras actualizar y sobrevive a desvincular`() {
        // Clave nueva: quien viene de la v2.4.4 (puerta eliminada)
        // ve la secuencia nueva una vez aunque permissionsAsked ya
        // estuviera puesto.
        val storeSrc = mainSrc("SecureStore.kt")
        assertTrue(storeSrc.contains("startup_permission_sequence_v261"))
        val fake = FakePrefs()
        val key = TestKeyProvider.newKey()
        val store = SecureStore(fake.prefs, AesGcmCrypto { key })
        assertFalse(store.startupPermissionSequenceDone)
        store.setPermissionsAsked()
        assertFalse(
            "el flag viejo no salta la secuencia nueva",
            store.startupPermissionSequenceDone
        )
        store.setStartupPermissionSequenceDone()
        assertTrue(store.startupPermissionSequenceDone)
        store.saveLink("https://x.trycloudflare.com", "tok123", "dev-1")
        store.clear()
        assertNull(store.loadLink())
        assertTrue("sobrevive a desvincular", store.startupPermissionSequenceDone)
    }

    @Test
    fun `camara y microfono se vuelven a pedir al usarlos si faltan`() {
        val screens = mainSrc("AppScreens.kt")
        val scanner = block(
            screens,
            "fun ScannerScreen",
            "// ------------------------------------------- secuencia de permisos v2.4.5"
        )
        // v2.4.11: Hugo eliminó el botón del escáner; ya no
        // vuelve a pedir la cámara ahí. La pide la secuencia de
        // arranque y el escáner abre sola tras el permiso, con
        // texto claro si quedó negado.
        assertFalse(
            "el escáner ya no pide la cámara con botón",
            scanner.contains("permissionLauncher.launch(Manifest.permission.CAMERA)")
        )
        assertTrue(
            "abre en automático tras el permiso",
            scanner.contains("if (!cameraOpened)")
        )
        assertTrue(
            "el micrófono vuelve a pedir RECORD_AUDIO al tocarlo",
            screens.contains("micLauncher.launch(AppPermissions.RECORD_AUDIO)")
        )
        assertTrue(
            "y re-chequea el permiso en el momento de usarlo",
            screens.contains("checkSelfPermission(context, AppPermissions.RECORD_AUDIO)")
        )
    }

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
