package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.4.12 — Hugo probó la v2.4.11 (capturas de cámara y chat) y
 * pidió 4 mejoras:
 *  1. Cámara: icono de voltear mejor definido y galería/voltear
 *     simétricos, cada uno en su esquina, misma altura y separación.
 *  2. Rayito y diagonal "/": al presionarlo se escribe la "/" y
 *     se despliega la lista; al ocultarlo la diagonal desaparece;
 *     "/" manual despliega y lo que sigue filtra los pasos por
 *     nombre, como el panel de escritorio (chatInput.js).
 *  3. Píldora y botón más anchos: márgenes laterales menores.
 *  4. Buscador de chats: bug visual (pegado a la cabecera y al
 *     primer chat, que se veía recortado) y buscar por paso.
 */
class V2412Test {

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

    private fun chatScreen(): String =
        mainSrc("AppScreens.kt").substringAfter("fun ChatScreen(")
            .substringBefore("// ------------------------------------------- pantalla de contacto")

    // Ids reales del flujo (fixture de V220Test, del bot): los
    // mismos que usa el cajón de flujo del panel.
    private val stepIds = listOf("BIENVENIDA", "MENU_PRINCIPAL", "REAGENDAR_CITA")

    // ----------------- 1. cámara simétrica e icono de voltear
    @Test
    fun `galeria y voltear simetricos cada uno en su esquina`() {
        // Medidas: mismo diámetro, mismo icono, misma distancia a
        // su borde; el centro de cada uno queda a 54 dp de su
        // esquina y el disparo (76 dp) centrado entre los dos.
        assertEquals(52f, CAMERA_SIDE_BUTTON_DP, 0.01f)
        assertEquals(26f, CAMERA_SIDE_ICON_DP, 0.01f)
        assertEquals(28f, CAMERA_CONTROLS_SIDE_MARGIN_DP, 0.01f)
        assertEquals(76f, CAMERA_SHUTTER_DP, 0.01f)
        assertEquals(54f, cameraSideButtonCenterFromEdgeDp(), 0.01f)

        val cam = mainSrc("ChatCamera.kt")
        val row = cam.substringAfter("CAMERA_CONTROLS_SIDE_MARGIN_DP")
            .substringBefore("Spacer(modifier = Modifier.height(14.dp))")
        // Los dos botones usan las mismas constantes.
        assertEquals(2, row.split("sizeDp = CAMERA_SIDE_BUTTON_DP.toInt()").size - 1)
        assertEquals(2, row.split("iconSize = CAMERA_SIDE_ICON_DP.dp").size - 1)
        // Orden: galería (izquierda), hueco flexible, disparo,
        // hueco flexible, voltear (derecha). Sin huecos fijos que
        // peguen el voltear al disparo, como antes.
        val galleryIdx = row.indexOf("WaImageIcon(")
        val shutterIdx = row.indexOf("CAMERA_SHUTTER_DP")
        val flipIdx = row.indexOf("WaSwitchCameraIcon(")
        assertTrue("galería a la izquierda", galleryIdx in 0 until shutterIdx)
        assertTrue("voltear a la derecha del disparo", flipIdx > shutterIdx)
        assertEquals(2, row.split("Spacer(modifier = Modifier.weight(1f))").size - 1)
        assertFalse("sin hueco fijo de 52 dp", row.contains("Spacer(modifier = Modifier.size(52.dp))"))
        assertTrue("misma altura: fila centrada verticalmente",
            row.contains("verticalAlignment = Alignment.CenterVertically"))
    }

    @Test
    fun `el icono de voltear camara se distingue`() {
        val icons = mainSrc("WaIcons.kt")
        val flip = icons.substringAfter("fun WaSwitchCameraIcon")
            .substringBefore("// ------------------------------------------------------- fondo de garabatos")
        // Antes: dos arcos de 190 grados encimados, trazo 0,085.
        // Ahora: dos arcos de 150 grados opuestos, trazo 0,10 y
        // puntas triangulares rellenas.
        assertFalse("sin arcos encimados de 190 grados", flip.contains("190f"))
        assertEquals(2, flip.split("150f").size - 1)
        assertTrue("trazo mas grueso", flip.contains("w * 0.10f"))
        assertEquals(2, flip.split("waFilledPath(color)").size - 1)
    }

    // ----------------- 2. rayito y diagonal "/"
    @Test
    fun `la diagonal activa sigue la regla del panel de escritorio`() {
        // quickQuery() del panel: "/" al inicio o tras un espacio,
        // seguida de letras/dígitos/guion bajo hasta el cursor.
        assertEquals("", Models.quickSlashQuery("/", 1)?.query)
        assertEquals("menu", Models.quickSlashQuery("/menu", 5)?.query)
        assertEquals("MENU_P", Models.quickSlashQuery("hola /MENU_P", 12)?.query)
        assertEquals(5, Models.quickSlashQuery("hola /MENU_P", 12)?.slashIndex)
        // Pegada a una palabra no dispara; con espacio tras la
        // consulta tampoco; sin diagonal, null.
        assertNull(Models.quickSlashQuery("hola/menu", 9))
        assertNull(Models.quickSlashQuery("/menu ", 6))
        assertNull(Models.quickSlashQuery("hola", 4))
        assertNull(Models.quickSlashQuery("", 0))
    }

    @Test
    fun `el rayito escribe la diagonal y al ocultarlo desaparece`() {
        // Caja vacía: "/" y cursor tras ella.
        val (t1, c1) = Models.insertQuickSlash("", 0, 0)
        assertEquals("/", t1); assertEquals(1, c1)
        // Con mensaje ya escrito y cursor pegado a la palabra: se
        // pinta " /" sin borrar el mensaje, como insertQuickSlash().
        val (t2, c2) = Models.insertQuickSlash("Hola, te escribo", 16, 16)
        assertEquals("Hola, te escribo /", t2); assertEquals(18, c2)
        // Tras un espacio no se duplica el espacio.
        val (t3, _) = Models.insertQuickSlash("Hola ", 5, 5)
        assertEquals("Hola /", t3)
        // Si ya hay diagonal activa no se pinta otra.
        val (t4, _) = Models.insertQuickSlash("/menu", 5, 5)
        assertEquals("/menu", t4)

        // Al ocultar: la diagonal y la consulta desaparecen y el
        // mensaje anterior se conserva entero.
        val (r1, rc1) = Models.removeQuickSlash("/", 1)
        assertEquals("", r1); assertEquals(0, rc1)
        val (r2, rc2) = Models.removeQuickSlash("Hola, te escribo /menu", 22)
        assertEquals("Hola, te escribo", r2); assertEquals(16, rc2)
        val (r3, _) = Models.removeQuickSlash("/reagendar", 10)
        assertEquals("", r3)
        // Sin diagonal activa no se toca el borrador.
        val (r4, rc4) = Models.removeQuickSlash("Hola", 4)
        assertEquals("Hola", r4); assertEquals(4, rc4)
    }

    @Test
    fun `lo escrito tras la diagonal filtra los pasos por nombre`() {
        assertEquals(stepIds, Models.filterStepIds(stepIds, ""))
        assertEquals(listOf("MENU_PRINCIPAL"), Models.filterStepIds(stepIds, "menu"))
        assertEquals(listOf("MENU_PRINCIPAL"), Models.filterStepIds(stepIds, "MENU_P"))
        assertEquals(listOf("MENU_PRINCIPAL"), Models.filterStepIds(stepIds, "principal"))
        assertEquals(listOf("REAGENDAR_CITA"), Models.filterStepIds(stepIds, "cita"))
        assertEquals(listOf("BIENVENIDA"), Models.filterStepIds(stepIds, "bien"))
        assertTrue(Models.filterStepIds(stepIds, "xyz").isEmpty())
    }

    @Test
    fun `un paso con diagonal nunca se manda como texto`() {
        // Como handleQuickSend() del panel.
        val solo = Models.resolveQuickSlashSend("/", stepIds)
        assertTrue(solo.handled); assertNull(solo.stepId); assertNull(solo.error)
        val exacto = Models.resolveQuickSlashSend("/menu_principal", stepIds)
        assertTrue(exacto.handled); assertEquals("MENU_PRINCIPAL", exacto.stepId)
        val parcial = Models.resolveQuickSlashSend("/reagendar", stepIds)
        assertEquals("REAGENDAR_CITA", parcial.stepId)
        val extra = Models.resolveQuickSlashSend("hola /menu", stepIds)
        assertTrue(extra.handled); assertNull(extra.stepId)
        assertTrue(extra.error!!.contains("sin texto extra"))
        val noExiste = Models.resolveQuickSlashSend("/xyz", stepIds)
        assertTrue(noExiste.handled)
        assertTrue(noExiste.error!!.contains("No existe el paso"))
        val normal = Models.resolveQuickSlashSend("Hola, ¿cómo estás?", stepIds)
        assertFalse(normal.handled)
    }

    @Test
    fun `el rayito y la diagonal manual estan cableados en el chat`() {
        val chat = chatScreen()
        // Abrir pinta la diagonal; cerrar la quita.
        assertTrue("abrir escribe la diagonal",
            chat.contains("fun openMovePanel()") &&
                chat.contains("Models.insertQuickSlash("))
        assertTrue("cerrar quita la diagonal",
            chat.contains("fun closeMovePanel()") &&
                chat.contains("Models.removeQuickSlash("))
        assertTrue("el rayito alterna abrir/cerrar",
            chat.contains("if (showMovePanel) {\n                                            closeMovePanel()\n                                        } else {\n                                            openMovePanel()"))
        // "/" manual despliega y borrarla cierra.
        assertTrue("diagonal manual despliega",
            chat.contains("val slash = Models.quickSlashQuery(") &&
                chat.contains("showMovePanel = true"))
        // La lista se filtra por lo escrito tras la diagonal.
        assertTrue("filtro en vivo de pasos",
            chat.contains("Models.filterStepIds(") &&
                chat.contains("Sin respuestas que coincidan"))
        // Enviar intercepta el "/paso" y confirma mover, sin
        // mandarlo como texto; la confirmación sigue igual.
        assertTrue("enviar intercepta la diagonal",
            chat.contains("Models.resolveQuickSlashSend(") &&
                chat.contains("confirmMoveStep = quick.stepId"))
        assertTrue("sigue moviendo por el mismo camino",
            chat.contains("confirmMoveStep = step.id"))
        // Respuesta rápida del clip también pinta la diagonal.
        assertTrue("clip respuesta rapida abre con diagonal",
            chat.substringAfter("\"Respuesta rápida\" ->").contains("openMovePanel()"))
    }

    // ----------------- 3. píldora y botón más anchos
    @Test
    fun `la pildora y el boton abarcan mas ancho`() {
        // Antes: márgenes de 16 dp por lado y botón de 48 dp.
        // Ahora: 8 dp por lado y botón de 52 dp. A 360 dp la fila
        // ocupa 360 - 16 = 344 dp (antes 328 dp) y la píldora
        // mide 344 - 8 de hueco - 52 de botón = 284 dp.
        assertEquals(8f, CHAT_FLOATING_INPUT_SIDE_MARGIN_DP, 0.01f)
        assertEquals(55.62f, CHAT_FLOATING_INPUT_BUTTON_SIZE_DP, 0.01f)
        assertEquals(360f * 40f / 945f, CHAT_FLOATING_INPUT_BOTTOM_MARGIN_DP, 0.01f)
        assertEquals(8f, CHAT_FLOATING_INPUT_SHADOW_DP, 0.01f)
        val rowWidth = 360f - 2f * CHAT_FLOATING_INPUT_SIDE_MARGIN_DP
        assertEquals(344f, rowWidth, 0.01f)
        assertEquals(280.38f, rowWidth - 8f - CHAT_FLOATING_INPUT_BUTTON_SIZE_DP, 0.01f)
        // El botón sigue siendo un círculo centrado con la
        // píldora de 60 dp (v2.5.8, alto real): 52 + 4 arriba y
        // 4 abajo = 60.
        assertEquals(
            CHAT_FLOATING_INPUT_PILL_HEIGHT_DP,
            CHAT_FLOATING_INPUT_BUTTON_SIZE_DP, 0.01f
        )
        val chat = chatScreen()
        assertTrue("botón circular con sombra",
            chat.contains(".size(chatInputButtonSizeDp(chatScreenWidthDp).dp).shadow(CHAT_FLOATING_INPUT_SHADOW_DP.dp, CircleShape)"))
        // El campo de texto sigue cabiendo: 116 dp libres.
        assertEquals(112.38f, Models.inputPillTextWidthDp(360f), 0.01f)
        assertTrue(Models.messagePlaceholderFits(360f))
    }

    // ----------------- 4. buscador: bug visual y buscar por paso
    @Test
    fun `el buscador tiene aire fuera de la pildora`() {
        // Bug visual reproducido en el código: padding vertical
        // de 0 dp, píldora pegada a la cabecera (40 dp) y al
        // primer chat; al hacer scroll el primer chat se veía
        // recortado contra su borde inferior. Ahora 8 dp de aire
        // arriba y abajo, fuera de la píldora, que sigue en 48 dp.
        assertEquals(8f, CHAT_LIST_SEARCH_VERTICAL_PADDING_DP, 0.01f)
        assertEquals(48f, CHAT_LIST_SEARCH_HEIGHT_DP, 0.01f)
        assertEquals(48f, chatListSearchTopDp(), 0.01f)
        assertEquals(104f, chatListHeaderTotalDp(), 0.01f)
        val list = mainSrc("AppScreens.kt")
            .substringAfter("fun ChatListScreen").substringBefore("fun ChatRow")
        assertTrue("aire vertical antes del alto y del fondo",
            list.contains("vertical = CHAT_LIST_SEARCH_VERTICAL_PADDING_DP.dp") &&
                list.indexOf("vertical = CHAT_LIST_SEARCH_VERTICAL_PADDING_DP.dp") <
                    list.indexOf(".height(CHAT_LIST_SEARCH_HEIGHT_DP.dp)"))
        assertTrue("el buscador sigue antes que la lista",
            list.indexOf("\"Buscar chats\"") in 0 until list.indexOf("LazyColumn("))
    }

    @Test
    fun `el buscador encuentra por el paso actual del cliente`() {
        fun chat(name: String, phone: String, step: String?) = ChatUser(
            phone = phone, name = name, lastMessage = "Hola",
            lastActive = "2026-12-07T10:00:00.000Z", unreadCount = 0,
            botEnabled = true, currentStep = step, blocked = false
        )
        val chats = listOf(
            chat("William Rodrigo Suárez", "528991234567", "MENU_PRINCIPAL"),
            chat("Karen Arleth Fernandez", "528997654321", "REAGENDAR_CITA"),
            chat("Rebeca Pereza Herrada", "528995555555", "BIENVENIDA"),
            chat("Sin Paso", "528990000000", null)
        )
        // Por paso, con y sin guion bajo, sin importar mayúsculas.
        assertEquals(
            listOf("William Rodrigo Suárez"),
            Models.filterChats(chats, "menu principal").map { it.name }
        )
        assertEquals(
            listOf("William Rodrigo Suárez"),
            Models.filterChats(chats, "MENU_PRINCIPAL").map { it.name }
        )
        assertEquals(
            listOf("Karen Arleth Fernandez"),
            Models.filterChats(chats, "reagendar").map { it.name }
        )
        assertEquals(
            listOf("Rebeca Pereza Herrada"),
            Models.filterChats(chats, "bienvenida").map { it.name }
        )
        // Y lo de siempre sigue: nombre sin acentos y teléfono.
        assertEquals(
            listOf("William Rodrigo Suárez"),
            Models.filterChats(chats, "suarez").map { it.name }
        )
        assertEquals(
            listOf("Karen Arleth Fernandez"),
            Models.filterChats(chats, "7654321").map { it.name }
        )
        assertEquals(4, Models.filterChats(chats, "").size)
        assertTrue(Models.filterChats(chats, "nadie").isEmpty())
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
