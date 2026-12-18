package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.13 — Hugo probó la v2.4.12 en vivo y reportó 2 bugs y
 * 1 optimización:
 *  1. La cámara se cerraba sola al abrirla las primeras veces
 *     (hasta dos veces; a la tercera abría normal).
 *  2. Al abrir el teclado, la píldora y el botón de enviar se
 *     ocultaban por un momento; deben subir al instante con él.
 *  3. El buscador de chats busca por letra escrita, gasta
 *     recursos y se mira lento: optimizarlo.
 */
class V2413Test {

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

    // ----------------- 1. la cámara ya no se cierra sola
    @Test
    fun `al abrir la camara solo se pide un permiso a la vez`() {
        // Sin permiso de cámara se pide SOLO la cámara: el
        // almacenamiento ni se toca hasta que esté concedida.
        // Antes los dos diálogos competían al componer y el
        // cancelado devolvía false y cerraba la pantalla.
        assertEquals(
            ChatMedia.CameraOpenAction.ASK_CAMERA,
            ChatMedia.cameraOpenFirstAction(
                cameraGranted = false, storageGranted = false, storageAsked = false
            )
        )
        assertEquals(
            ChatMedia.CameraOpenAction.ASK_CAMERA,
            ChatMedia.cameraOpenFirstAction(
                cameraGranted = false, storageGranted = true, storageAsked = true
            )
        )
        // Cámara concedida: ahora sí el paso del almacenamiento.
        assertEquals(
            ChatMedia.CameraOpenAction.ASK_STORAGE,
            ChatMedia.cameraOpenFirstAction(
                cameraGranted = true, storageGranted = false, storageAsked = false
            )
        )
        assertEquals(
            ChatMedia.CameraOpenAction.LOAD_RECENTS,
            ChatMedia.cameraOpenFirstAction(
                cameraGranted = true, storageGranted = true, storageAsked = true
            )
        )
        // Almacenamiento ya pedido y negado: se queda abierta sin
        // tira, sin insistir en cada apertura.
        assertEquals(
            ChatMedia.CameraOpenAction.STAY_OPEN,
            ChatMedia.cameraOpenFirstAction(
                cameraGranted = true, storageGranted = false, storageAsked = true
            )
        )
    }

    @Test
    fun `un false de callback con permiso real no cierra la camara`() {
        // El bug: la petición cancelada por la otra en paralelo
        // devolvía false sin diálogo y la pantalla se cerraba.
        // Si el estado REAL re-leído dice concedido, se queda.
        assertEquals(
            ChatMedia.CameraOpenAction.ASK_STORAGE,
            ChatMedia.cameraPermissionResultAction(
                callbackGranted = false, realGranted = true,
                storageGranted = false, storageAsked = false
            )
        )
        assertEquals(
            ChatMedia.CameraOpenAction.LOAD_RECENTS,
            ChatMedia.cameraPermissionResultAction(
                callbackGranted = false, realGranted = true,
                storageGranted = true, storageAsked = true
            )
        )
        // Concedido normal: sigue el paso del almacenamiento.
        assertEquals(
            ChatMedia.CameraOpenAction.STAY_OPEN,
            ChatMedia.cameraPermissionResultAction(
                callbackGranted = true, realGranted = true,
                storageGranted = false, storageAsked = true
            )
        )
        // Negado de verdad (callback y estado real en false): cierra.
        assertEquals(
            ChatMedia.CameraOpenAction.CLOSE_DENIED,
            ChatMedia.cameraPermissionResultAction(
                callbackGranted = false, realGranted = false,
                storageGranted = false, storageAsked = false
            )
        )
    }

    @Test
    fun `negar el almacenamiento nunca cierra la camara`() {
        assertEquals(
            ChatMedia.CameraOpenAction.STAY_OPEN,
            ChatMedia.storagePermissionResultAction(granted = false)
        )
        assertEquals(
            ChatMedia.CameraOpenAction.LOAD_RECENTS,
            ChatMedia.storagePermissionResultAction(granted = true)
        )
    }

    @Test
    fun `la camara pide los permisos en secuencia y re-revisa al volver`() {
        val cam = mainSrc("ChatCamera.kt")
        // Un solo arranque secuencial: ya no hay dos
        // LaunchedEffect(Unit) lanzando diálogos en paralelo.
        assertEquals(1, cam.split("\n    LaunchedEffect(Unit) {").size - 1)
        assertTrue(cam.contains("ChatMedia.cameraOpenFirstAction("))
        assertTrue(cam.contains("ChatMedia.cameraPermissionResultAction("))
        // El almacenamiento solo se lanza desde runStorageStep(),
        // que solo se llama con la cámara concedida.
        assertEquals(1, cam.split("storageLauncher.launch(").size - 1)
        assertTrue(cam.contains("fun runStorageStep()"))
        // Estado adyacente: al volver de Ajustes (ON_RESUME) se
        // re-revisa el estado real de cámara y almacenamiento.
        assertTrue(cam.contains("Lifecycle.Event.ON_RESUME"))
        assertTrue(cam.contains("LocalLifecycleOwner.current"))
    }

    // ----------------- 2. la píldora sube al instante con el teclado
    @Test
    fun `el teclado ya no oculta la pildora ni el boton`() {
        // Causa: el manifiesto no declaraba windowSoftInputMode
        // (adjustUnspecified) y el sistema desplazaba la ventana
        // al abrir el teclado; la caja flotante se ocultaba un
        // momento detrás de él y luego saltaba a su lugar.
        val manifest = projectFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:windowSoftInputMode=\"adjustResize\""))

        val screens = mainSrc("AppScreens.kt")
        val chat = screens.substringAfter("fun ChatScreen(")
            .substringBefore("// ------------------------------------------- pantalla de contacto")
        // La columna de la caja flotante sigue el teclado con
        // imePadding: sube pegada a él, sin parpadeo.
        assertTrue(chat.contains(".imePadding()"))
        // Y sigue conteniendo la píldora, el botón, los emojis y
        // la hoja del clip, que ocupan el lugar del teclado.
        val imeIdx = chat.indexOf(".imePadding()")
        assertTrue(chat.indexOf("EmojiPickerPanel(") > imeIdx)
        assertTrue(chat.indexOf("ClipSheet(") > imeIdx)
        assertTrue(chat.indexOf("WaSendIcon(") > imeIdx)
    }

    // ----------------- 3. buscador optimizado
    private fun chat(name: String, phone: String, last: String, step: String?) = ChatUser(
        phone = phone, name = name, lastMessage = last,
        lastActive = "2026-12-07T10:00:00.000Z", unreadCount = 0,
        botEnabled = true, currentStep = step, blocked = false
    )

    private val chats = listOf(
        chat("William Rodrigo Suárez", "528991234567", "Gracias", "MENU_PRINCIPAL"),
        chat("Karen Arleth Fernandez", "528997654321", "Pues mande mis vacaciones", "REAGENDAR_CITA"),
        chat("Rebeca Pereza Herrada", "528995555555", "¡Buenos días, Rebeca!", "BIENVENIDA"),
        chat("Sin Paso", "528990000000", "Hola", null)
    )

    @Test
    fun `el indice del buscador da lo mismo que filtrar directo`() {
        val index = Models.chatSearchIndex(chats)
        // Nombre sin acentos, teléfono, último mensaje, paso con y
        // sin guion bajo, vacío y sin resultados: mismo resultado.
        for (q in listOf(
            "suarez", "7654321", "vacaciones", "buenos dias",
            "menu principal", "MENU_PRINCIPAL", "reagendar",
            "bienvenida", "", "nadie", "52899"
        )) {
            assertEquals(
                "consulta: $q",
                Models.filterChats(chats, q).map { it.phone },
                Models.filterChatIndex(index, q).map { it.phone }
            )
        }
        // Y lo esperado, no solo lo mismo: por paso aparecen.
        assertEquals(
            listOf("William Rodrigo Suárez"),
            Models.filterChatIndex(index, "menu principal").map { it.name }
        )
        assertEquals(4, Models.filterChatIndex(index, "").size)
    }

    @Test
    fun `el indice normaliza una sola vez por lista`() {
        val index = Models.chatSearchIndex(chats)
        // Los textos ya vienen normalizados en el índice: filtrar
        // por tecla ya no normaliza nombre/mensaje/paso de cada
        // chat (antes: Normalizer + Regex nuevo en cada foldSearch).
        assertEquals("william rodrigo suarez", index[0].foldedName)
        assertEquals("gracias", index[0].foldedLastMessage)
        assertEquals("menu principal", index[0].foldedStep)
        assertEquals("528991234567", index[0].phoneDigits)
        assertEquals(null, index[3].foldedStep)
        // foldSearch conserva su semántica con y sin acentos.
        assertEquals("jose angel", Models.foldSearch("  José Ángel "))
        assertEquals("menu_principal", Models.foldSearch("MENU_PRINCIPAL"))
    }

    @Test
    fun `buscar en una lista grande con el indice es correcto`() {
        // Misma lista grande de la medición (2.000 chats, pasos
        // reales del flujo): el índice encuentra los 400 de cada
        // paso sin rehacer la normalización en cada tecla.
        val steps = listOf(
            "BIENVENIDA", "MENU_PRINCIPAL", "REAGENDAR_CITA",
            "FILTRO_CREDITO", "ESPERA_RESPUESTA"
        )
        val big = (0 until 2000).map { i ->
            chat(
                "Cliente Número $i José Ángel",
                "52899" + i.toString().padStart(7, '0'),
                "¡Buenas noticias! Ya podemos iniciar tu solicitud de préstamo $i",
                steps[i % steps.size]
            )
        }
        val index = Models.chatSearchIndex(big)
        assertEquals(2000, index.size)
        assertEquals(400, Models.filterChatIndex(index, "menu principal").size)
        assertEquals(400, Models.filterChatIndex(index, "REAGENDAR_CITA").size)
        assertEquals(2000, Models.filterChatIndex(index, "prestamo").size)
        assertEquals(2000, Models.filterChatIndex(index, "").size)
    }

    @Test
    fun `la lista espera una pausa corta antes de filtrar`() {
        // Pausa corta: se sigue sintiendo inmediata al parar de
        // escribir, pero teclear rápido ya no filtra en cada tecla.
        assertEquals(150L, Models.SEARCH_DEBOUNCE_MS)
        val screens = mainSrc("AppScreens.kt")
        val list = screens.substringAfter("fun ChatListScreen(")
            .substringBefore("fun ChatRow(")
        assertTrue(list.contains("delay(Models.SEARCH_DEBOUNCE_MS)"))
        assertTrue(list.contains("remember(store.chats) { Models.chatSearchIndex(store.chats) }"))
        assertTrue(list.contains("Models.filterChatIndex(searchIndex, effectiveQuery)"))
        // Ya no se filtra directo en cada recomposición.
        assertFalse(list.contains("Models.filterChats(store.chats, query)"))
        // Borrar la consulta filtra al instante, sin espera.
        assertTrue(list.contains("if (query.isBlank())"))
    }

    // ------------------------------------------------------------- version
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
