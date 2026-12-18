package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.14 — modificaciones de Hugo (2026-12-08, capturas en vivo):
 *  1. Cliente nuevo: la notificación muestra el número, no el estado.
 *  2. El nombre vuelto a dar reemplaza al anterior, como escritorio.
 *  3. Botones del filtro centrados.
 *  4. Notificación de filtro: máximo 3 botones, los del paso filtro.
 *  5. Confirmación de mover: solo "¿Mover a {{Nombre}} a {{paso}}?".
 *  6. Burbujas bien dibujadas (radio parejo, cola pequeña arriba).
 *  7. Barra de estado del color de la cabecera en cada tema.
 */
class V2414Test {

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

    // ----------------- 4. notificación de filtro: 3 del filtro
    @Test
    fun `filtro con tres opciones muestra las tres y no ver chat`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "filter", "title" to "Cliente en filtro: Luis",
                "body" to "Datos", "phone" to "528991234567", "url" to "",
                "stepId" to "FILTRO",
                "opt0_label" to "Aprobar", "opt0_step" to "APROBAR",
                "opt1_label" to "Citar", "opt1_step" to "CITAR",
                "opt2_label" to "Rechazar", "opt2_step" to "RECHAZAR"
            )
        )!!
        assertEquals(3, n.actions.size)
        val actions = NotificationActions.displayActionsFor(n)
        assertEquals(listOf("Aprobar", "Citar", "Rechazar"), actions.map { it.label })
        assertTrue(actions.all { it is NotificationDisplayAction.Filter })
        assertFalse(actions.any { it.label == "Ver chat" })
    }

    @Test
    fun `filtro con dos opciones completa con ver chat`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "filter", "title" to "t", "body" to "b",
                "phone" to "528991234567", "url" to "", "stepId" to "FILTRO",
                "opt0_label" to "Aprobar", "opt0_step" to "APROBAR",
                "opt1_label" to "Rechazar", "opt1_step" to "RECHAZAR"
            )
        )!!
        val actions = NotificationActions.displayActionsFor(n)
        assertEquals(listOf("Aprobar", "Rechazar", "Ver chat"), actions.map { it.label })
    }

    @Test
    fun `cliente nuevo sigue con ver chat como unico boton`() {
        val n = FcmPayload.parse(
            mapOf(
                "type" to "new_client", "title" to "Nuevo cliente: 528991234567",
                "body" to "Hola", "phone" to "528991234567", "url" to ""
            )
        )!!
        val actions = NotificationActions.displayActionsFor(n)
        assertEquals(listOf("Ver chat"), actions.map { it.label })
    }

    // ----------------- 2. el nombre se reemplaza como en escritorio
    @Test
    fun `user_update con history trae el nombre nuevo`() {
        val ev = SocketEvents.parseEvent(
            """42["user_update",{"phone":"528991234567","current_step":"FILTRO","history":{"nombre":"Luis David Arriazola Carrillo","fecha_nacimiento":"21/06/1978"}}]"""
        ) as SocketEvent.UserUpdate
        assertEquals("Luis David Arriazola Carrillo", ev.name)
        assertEquals("Luis David Arriazola Carrillo", ev.history?.get("nombre"))
    }

    @Test
    fun `el nombre vuelto a dar reemplaza al anterior en la lista`() {
        val store = ChatStore()
        store.applyUsers(
            listOf(
                ChatUser(
                    phone = "528991234567", name = "Luis",
                    lastMessage = "Hola", lastActive = "2026-12-08T09:23:00.000Z",
                    unreadCount = 0, botEnabled = true, currentStep = "PEDIR_NOMBRE",
                    blocked = false, history = mapOf("nombre" to "Luis")
                )
            )
        )
        assertEquals("Luis", store.chats[0].displayName)
        store.applyEvent(
            SocketEvent.UserUpdate(
                phone = "528991234567", name = null, botEnabled = true,
                currentStep = "FILTRO",
                history = mapOf("nombre" to "Luis David Arriazola Carrillo")
            )
        )
        assertEquals("Luis David Arriazola Carrillo", store.chats[0].displayName)
        assertEquals("Luis David Arriazola Carrillo", store.chats[0].history["nombre"])
    }

    @Test
    fun `history nombre manda sobre el nombre guardado viejo`() {
        val chat = ChatUser(
            phone = "528991234567", name = "Nombre Viejo",
            lastMessage = "", lastActive = "", unreadCount = 0,
            botEnabled = true, currentStep = null, blocked = false,
            history = mapOf("nombre" to "Nombre Nuevo")
        )
        assertEquals("Nombre Nuevo", Models.contactName(chat))
    }

    // ----------------- 3. botones del filtro centrados
    @Test
    fun `botones del filtro centrados sin scroll horizontal`() {
        val src = mainSrc("AppScreens.kt")
        val i = src.indexOf("if (filterOpts.isNotEmpty() && !showMovePanel)")
        assertTrue(i >= 0)
        val bloque = src.substring(i, i + 900)
        assertTrue(bloque.contains("Alignment.CenterHorizontally"))
        assertFalse(bloque.contains("horizontalScroll"))
    }

    // ----------------- 5. confirmación de mover, solo la pregunta
    @Test
    fun `confirmacion de mover solo pregunta con dos signos`() {
        assertEquals(
            "¿Mover a Luis David Arriazola Carrillo a Rechazar?",
            moveConfirmQuestion("Luis David Arriazola Carrillo", "Rechazar")
        )
        val src = mainSrc("AppScreens.kt")
        assertFalse(src.contains("Se mueve a \$name al paso"))
        assertFalse(src.contains("recibirá el mensaje de ese paso"))
        assertFalse(src.contains("Mover a \\\""))
        assertTrue(src.contains("moveConfirmQuestion(name, moveStep)"))
        assertTrue(src.contains("moveConfirmQuestion(name, filterOpt.label)"))
    }

    // ----------------- 6. burbujas bien dibujadas
    @Test
    fun `burbuja radio parejo y cola pequena arriba`() {
        assertEquals(10f, BUBBLE_CORNER_DP, 0.001f)
        assertEquals(2f, BUBBLE_TAIL_CORNER_DP, 0.001f)
        assertEquals(8f, BUBBLE_TAIL_SIZE_DP, 0.001f)
        val src = mainSrc("AppScreens.kt")
        val i = src.indexOf("fun MessageBubble(")
        val bloque = src.substring(i, src.indexOf("fun StickerBubble(", i))
        // Ya no el radio deforme 12 arriba / 2 abajo.
        assertFalse(bloque.contains("topStart = 12.dp"))
        assertFalse(bloque.contains("bottomEnd = if (fromMe) 2.dp"))
        assertTrue(bloque.contains("BUBBLE_CORNER_DP.dp"))
        assertTrue(bloque.contains("BUBBLE_TAIL_CORNER_DP.dp"))
        assertTrue(bloque.contains("BUBBLE_TAIL_SIZE_DP.dp"))
    }

    // ----------------- 7. barra de estado del color de la app
    @Test
    fun `barra de estado del color de la cabecera en cada tema`() {
        // Claro: cabecera #075E54; oscuro: cabecera/fondo #0B141A.
        assertEquals(0xFF075E54.toInt(), statusBarColorArgb(dark = false))
        assertEquals(0xFF0B141A.toInt(), statusBarColorArgb(dark = true))
        // Iconos claros legibles sobre cabecera oscura en ambos.
        assertFalse(statusBarLightIcons(dark = false))
        assertFalse(statusBarLightIcons(dark = true))
        val theme = mainSrc("CrmTheme.kt")
        assertTrue(theme.contains("window.statusBarColor = statusBarColorArgb(dark)"))
        val styles = projectFile("app/src/main/res/values/styles.xml").readText()
        assertTrue(styles.contains("android:statusBarColor\">#075E54"))
        val night = projectFile("app/src/main/res/values-night/styles.xml").readText()
        assertTrue(night.contains("android:statusBarColor\">#0B141A"))
    }

    // ----------------- versión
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
