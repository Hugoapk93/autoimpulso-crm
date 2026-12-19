package com.hugo.whatsappcrm

import android.Manifest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.6.1 — Hugo instalo la v2.6.0: la pildora del chat seguia
 * muy arriba, sobra la indicacion de permisos al abrir y el
 * permiso de notificaciones no salia al entrar. */
class V261Test {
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

    @Test fun `pildora del chat en la misma posicion que la principal`() {
        // Mismo hueco al borde inferior y mismo alto: el borde
        // superior de la caja coincide con el de la principal.
        for (w in listOf(360f, 411f)) {
            assertEquals(floatingBarBottomGapDp(w),
                chatFloatingInputBottomMarginDp(w), 0.01f)
            assertEquals(floatingBarTopFromBottomDp(w),
                chatFloatingInputTopFromBottomDp(w), 0.01f)
            assertEquals(floatingBarHeightDp(w),
                chatInputPillBaseHeightDp(w), 0.01f)
        }
        assertEquals(15.24f, chatFloatingInputBottomMarginDp(360f), 0.01f)
        assertEquals(17.40f, chatFloatingInputBottomMarginDp(411f), 0.01f)
        // La causa de que siguiera arriba: el Scaffold del chat
        // sumaba su inset de navegacion abajo. Ya no: insets en
        // cero y el margen es el hueco de la principal. Con
        // teclado sube pegada a el (imePadding) y el despeje
        // deja el ultimo mensaje entero por encima.
        val screens = mainSrc("AppScreens.kt")
        val chat = screens.substringAfter("val chatPillBaseHeightDp")
            .substringBefore("fun ChatListScreen(")
        assertTrue(chat.contains("contentWindowInsets = WindowInsets(0.dp)"))
        assertTrue(chat.contains(
            "bottom = chatFloatingInputBottomMarginDp(chatScreenWidthDp).dp"))
        assertFalse(chat.contains("CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP.dp"))
        assertTrue(chat.contains(".imePadding()"))
        assertTrue(chatFloatingInputClearsLastMessage(
            chatFloatingInputClearanceDp(false, false, false, 360f), 360f))
        assertTrue(chatFloatingInputClearsLastMessage(
            chatFloatingInputClearanceDp(false, false, false, 411f), 411f))
    }

    @Test fun `sin indicacion de permisos al abrir`() {
        val screens = mainSrc("AppScreens.kt")
        val scanner = screens.substringAfter("fun ScannerScreen(")
            .substringBefore("fun StartupPermissionSequenceHost(")
        // Fuera el texto de falta el permiso y ninguna pantalla
        // previa: directo al dialogo del sistema y a la camara.
        assertFalse(scanner.contains("Falta el permiso"))
        assertFalse(scanner.contains("actívalo en Ajustes"))
        // La instruccion de apuntar solo con la camara abierta.
        assertTrue(scanner.contains(
            "if (cameraOpened && hasCameraPermission) {\n" +
            "                Text(\n" +
            "                    text = \"Apunta la cámara"))
        // El dialogo lo sigue pidiendo la secuencia, paso 1.
        assertTrue(screens.contains("fun StartupPermissionSequenceHost("))
    }

    @Test fun `secuencia camara qr notificaciones microfono en una entrada`() {
        // Orden exacto en Android 13+.
        assertEquals(
            listOf(Manifest.permission.CAMERA,
                AppPermissions.POST_NOTIFICATIONS,
                AppPermissions.RECORD_AUDIO),
            AppPermissions.permissionRequestOrder(33))
        // Sin vinculo: camara -> abrir QR -> espera -> al abrir
        // la interfaz, notificaciones y luego microfono, uno
        // tras otro en la misma entrada.
        val m = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = true)
        assertEquals(StartupAction.Launch(Manifest.permission.CAMERA),
            m.start { false })
        assertEquals(StartupAction.OpenScanner,
            m.onPermissionResult(Manifest.permission.CAMERA, true))
        assertEquals(StartupAction.WaitForInterface, m.onScannerOpened())
        assertEquals(StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            m.onInterfaceOpened())
        assertEquals(StartupAction.Launch(AppPermissions.RECORD_AUDIO),
            m.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, true))
        assertEquals(StartupAction.Done,
            m.onPermissionResult(AppPermissions.RECORD_AUDIO, true))
        // Ya concedidos se saltan; negado permanente (false sin
        // dialogo) no traba: sigue y termina.
        val m2 = StartupPermissionMachine(
            AppPermissions.permissionRequestOrder(33),
            openScannerAfterCamera = false)
        assertEquals(StartupAction.Launch(AppPermissions.POST_NOTIFICATIONS),
            m2.start { it == Manifest.permission.CAMERA })
        assertEquals(StartupAction.Launch(AppPermissions.RECORD_AUDIO),
            m2.onPermissionResult(AppPermissions.POST_NOTIFICATIONS, false))
        assertEquals(StartupAction.Done,
            m2.onPermissionResult(AppPermissions.RECORD_AUDIO, false))
        // La causa de que notificaciones no saliera: targetSdk
        // 30 diferia el dialogo hasta el primer canal. Ahora 33
        // y la secuencia corre una vez mas al actualizar (clave
        // nueva), pidiendo solo lo que falte.
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("targetSdk 33"))
        assertFalse(gradle.contains("targetSdk 30\n"))
        val store = mainSrc("SecureStore.kt")
        assertTrue(store.contains("startup_permission_sequence_v261"))
        val manifest = projectFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.POST_NOTIFICATIONS"))
    }

    @Test fun `version y artefacto fijo`() {
        val gradle = projectFile("app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 38"))
        assertTrue(gradle.contains("versionName '2.6.2'"))
        val workflow = projectFile("../.github/workflows/build_whatsapp_crm.yml").readText()
        assertTrue(workflow.contains("name: Build WhatsApp CRM Nativa"))
        assertTrue(workflow.contains("name: whatsapp-crm"))
        assertFalse(workflow.contains("whatsapp-crm-2."))
    }
}
