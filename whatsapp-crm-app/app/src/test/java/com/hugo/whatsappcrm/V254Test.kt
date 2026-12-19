package com.hugo.whatsappcrm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.5.4 — Hugo probo la v2.5.3 en vivo: al abrir el editor parece
 * una tarjeta dentro de otra (hoja interior con fondo y borde) y hay
 * dos controles para cerrar (lapicito en la cabecera y X circular
 * interior). Arreglo: una sola tarjeta, editor directo en su cuerpo,
 * y el lapiz se convierte en X en modo edicion.
 */
class V254Test {

    private fun projectFile(rel: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, rel)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró: $rel")
    }

    private fun screens() =
        projectFile("app/src/main/java/com/hugo/whatsappcrm/AppScreens.kt").readText()

    private fun cardSrc(): String = screens()
        .substringAfter("private fun FlowStepCard(")
        .substringBefore("private fun CreateFlowStepDialog(")

    private fun editorSrc(): String = screens()
        .substringAfter("private fun FlowStepEditor(")
        .substringBefore("private fun VariableChips(")

    @Test
    fun `una sola superficie el editor vive en el cuerpo de la tarjeta`() {
        val editor = editorSrc()
        // Sin hoja interior: ni fondo, ni borde, ni padding de hoja.
        assertFalse(editor.contains(".background(\n                CrmColors.EditorSheetBackground"))
        assertFalse(editor.contains("V27_EDITOR_SHEET_RADIUS_DP"))
        assertFalse(editor.contains("V27_EDITOR_SHEET_PAD_DP"))
        assertTrue(editor.contains("Column(modifier = Modifier.fillMaxWidth())"))
        // «Editar Paso» queda como titulo de seccion, sin tarjeta propia.
        assertTrue(editor.contains("text = \"Editar Paso\""))
        assertTrue(editor.contains("WaEditSquareIcon(color = CrmColors.BrandGreen"))
        // Los campos de la v2.5.3 siguen todos.
        assertTrue(editor.contains("EditorLabel(\"Nombre / ID del Paso (Tarjeta)\")"))
        assertTrue(editor.contains("text = \"Así lo verá el cliente\""))
        assertTrue(editor.contains("text = \"Guardar Paso\""))
        // La unica superficie es la tarjeta (SectionCard) con su
        // cabecera arriba: icono, nombre e insignia de clientes.
        val card = cardSrc()
        assertTrue(card.contains("SectionCard {"))
        assertTrue(card.contains("StepIconBox(type = step.type)"))
        assertTrue(card.contains("clientCount.toString()"))
        assertEquals(1, card.split("SectionCard {").size - 1)
    }

    @Test
    fun `lapiz en reposo y X en edicion un solo control de cerrar`() {
        val card = cardSrc()
        // Condicional por modo en el mismo sitio de la cabecera.
        assertTrue(card.contains("if (expanded) {"))
        assertTrue(card.contains("WaCloseIcon("))
        assertTrue(card.contains("WaPencilIcon("))
        // Ambos tocan el mismo toggle: lapiz abre, X cierra.
        assertEquals(2, card.split("modifier = Modifier.clickable { onToggleEdit() }").size - 1)
        // Sin X circular interior en el editor.
        val editor = editorSrc()
        assertFalse(editor.contains("EditorCloseBackground"))
        assertFalse(editor.contains("V27_EDITOR_CLOSE_DP"))
    }

    @Test
    fun `cerrar guardar y borrar regresan sin duplicados`() {
        val flow = screens().substringAfter("fun FlowScreen(")
            .substringBefore("private fun FlowStepCard")
        // Una tarjeta y un editor por paso, en su sitio.
        assertEquals(1, flow.split("FlowStepCard(").size - 1)
        assertEquals(1, flow.split("FlowStepEditor(").size - 1)
        // Toggle: tocar abre, tocar de nuevo (la X) cierra.
        assertTrue(flow.contains("selectedId = if (expanded) null else step.id"))
        // Guardar, borrar y cerrar vuelven a la lista.
        // v2.6.2: +1 por el gesto atras que cierra el editor.
        assertEquals(4, flow.split("selectedId = null").size - 1)
        // Por niveles / Todas intactos (Hugo: era scroll en la captura).
        assertTrue(flow.contains("label = \"Por niveles\""))
        assertTrue(flow.contains("label = \"Todas\""))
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
