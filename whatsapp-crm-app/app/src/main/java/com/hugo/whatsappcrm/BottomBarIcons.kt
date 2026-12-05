package com.hugo.whatsappcrm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Iconos propios de la barra inferior (v2.2.0, pedido 3): dibujados
 * con Canvas (vectores de Compose, sin librería nueva de iconos y sin
 * emoji). Cada sección tiene su dibujo, distinto a simple vista:
 *
 *  - Chats: globo de diálogo con dos líneas de texto.
 *  - Flujo: tres nodos unidos (el flujo de pasos del bot).
 *  - Preguntas: globo con signo de interrogación.
 *  - Agenda: calendario con dos anillas.
 *  - Configuración: engranaje (rueda con 8 dientes).
 *
 * El icono activo va en verde de marca y el inactivo en gris; el
 * estado activo además lleva la píldora de fondo y la etiqueta en
 * negrita (ver CrmBottomBar). El tamaño es 24 dp, como un icono de
 * navegación normal.
 */

@Composable
fun SectionIcon(section: Section, selected: Boolean, modifier: Modifier = Modifier) {
    val color = if (selected) CrmColors.BrandGreen else CrmColors.TextSecondary
    val size = Modifier.size(24.dp).then(modifier)
    when (section) {
        Section.CHATS -> ChatBubbleIcon(color, size)
        Section.FLUJO -> FlowIcon(color, size)
        Section.PREGUNTAS -> FaqIcon(color, size)
        Section.AGENDA -> AgendaIcon(color, size)
        Section.CONFIG -> GearIcon(color, size)
        Section.CONTACTOS -> ChatBubbleIcon(color, size)
    }
}

@Composable
private fun ChatBubbleIcon(color: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bubble = Path().apply {
            moveTo(w * 0.12f, h * 0.08f)
            lineTo(w * 0.88f, h * 0.08f)
            lineTo(w * 0.88f, h * 0.68f)
            lineTo(w * 0.30f, h * 0.68f)
            lineTo(w * 0.18f, h * 0.92f)
            lineTo(w * 0.18f, h * 0.68f)
            lineTo(w * 0.12f, h * 0.68f)
            close()
        }
        drawPath(bubble, color, style = Stroke(width = w * 0.09f, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.28f, h * 0.30f), Offset(w * 0.72f, h * 0.30f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.28f, h * 0.50f), Offset(w * 0.58f, h * 0.50f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
    }
}

@Composable
private fun FlowIcon(color: Color, modifier: Modifier) {
    // El hueco de cada nodo es el fondo de la superficie, no blanco:
    // en tema oscuro el blanco se vería como un punto encima del nodo.
    val hole = CrmColors.Surface
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val r = w * 0.16f
        val top = Offset(w * 0.50f, h * 0.22f)
        val left = Offset(w * 0.22f, h * 0.76f)
        val right = Offset(w * 0.78f, h * 0.76f)
        drawLine(color, top, left, strokeWidth = w * 0.07f, cap = StrokeCap.Round)
        drawLine(color, top, right, strokeWidth = w * 0.07f, cap = StrokeCap.Round)
        drawCircle(color, r, top)
        drawCircle(color, r, left)
        drawCircle(color, r, right)
        drawCircle(hole, r * 0.45f, top)
        drawCircle(hole, r * 0.45f, left)
        drawCircle(hole, r * 0.45f, right)
    }
}

@Composable
private fun FaqIcon(color: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.10f, h * 0.06f),
            size = Size(w * 0.80f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        )
        val tail = Path().apply {
            moveTo(w * 0.32f, h * 0.66f)
            lineTo(w * 0.22f, h * 0.92f)
            lineTo(w * 0.44f, h * 0.66f)
            close()
        }
        drawPath(tail, color, style = Stroke(width = w * 0.08f, cap = StrokeCap.Round))
        // Signo de interrogación: arco + punto.
        drawArc(
            color = color,
            startAngle = -200f,
            sweepAngle = 220f,
            useCenter = false,
            topLeft = Offset(w * 0.36f, h * 0.16f),
            size = Size(w * 0.28f, h * 0.28f),
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        )
        drawCircle(color, w * 0.055f, Offset(w * 0.50f, h * 0.56f))
    }
}

@Composable
private fun AgendaIcon(color: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.10f, h * 0.16f),
            size = Size(w * 0.80f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        )
        drawLine(color, Offset(w * 0.10f, h * 0.38f), Offset(w * 0.90f, h * 0.38f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.06f), Offset(w * 0.30f, h * 0.26f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.70f, h * 0.06f), Offset(w * 0.70f, h * 0.26f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
        // Dos marcas de días dentro del calendario.
        drawCircle(color, w * 0.05f, Offset(w * 0.32f, h * 0.58f))
        drawCircle(color, w * 0.05f, Offset(w * 0.52f, h * 0.58f))
        drawCircle(color, w * 0.05f, Offset(w * 0.72f, h * 0.58f))
        drawCircle(color, w * 0.05f, Offset(w * 0.32f, h * 0.76f))
        drawCircle(color, w * 0.05f, Offset(w * 0.52f, h * 0.76f))
    }
}

@Composable
private fun GearIcon(color: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        // 8 dientes: rayas cortas alrededor del centro.
        for (i in 0 until 8) {
            val angle = (i * 45f) * (Math.PI / 180.0)
            val r1 = w * 0.32f
            val r2 = w * 0.46f
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawLine(
                color,
                Offset(cx + dx * r1, cy + dy * r1),
                Offset(cx + dx * r2, cy + dy * r2),
                strokeWidth = w * 0.11f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(color, w * 0.26f, Offset(cx, cy), style = Stroke(width = w * 0.09f))
        drawCircle(color, w * 0.07f, Offset(cx, cy))
    }
}
