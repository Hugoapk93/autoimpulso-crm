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
 * Iconos propios de la barra inferior, rehechos en la v2.4.2 para la
 * píldora flotante estilo Instagram (sin texto, solo iconos):
 *
 *  - Chats: globo de diálogo con dos líneas de texto.
 *  - Flujo: tres nodos unidos (el flujo de pasos del bot).
 *  - Preguntas: globo con signo de interrogación.
 *  - Agenda: calendario con dos anillas.
 *  - Configuración: engranaje (rueda con 8 dientes).
 *
 * Trazo fino estilo WhatsApp/Instagram: ~2,1 dp a 28 dp de tamaño
 * (w * 0,075), puntas redondeadas, dibujados con Canvas (vectores de
 * Compose, sin librería nueva de iconos y sin emoji), centrados en su
 * hueco de 28 dp. El tamaño subió de 24 dp (v2.2.0) a 28 dp: sin
 * etiqueta debajo, el icono es lo único que se ve y manda en la
 * píldora, así que va más grande.
 *
 * Activo o inactivo se lee de dos formas a la vez, como en Instagram
 * (icono relleno) y como en WhatsApp (acento verde):
 *  - Activo: icono RELLENO en verde de marca (#00A884) + píldora de
 *    fondo (SelectedIndicator) detrás, en CrmBottomBar.
 *  - Inactivo: icono en CONTORNO, en gris claro (TextSecondary:
 *    #8696A0 en oscuro, #667781 en claro).
 * Los huecos y las líneas interiores de los iconos rellenos se
 * recortan con el color de fondo de la píldora
 * (FloatingBarBackground), no con blanco: en oscuro el blanco se
 * vería como un punto encima del icono.
 */

@Composable
fun SectionIcon(section: Section, selected: Boolean, modifier: Modifier = Modifier) {
    val color = if (selected) CrmColors.BrandGreen else CrmColors.TextSecondary
    val bg = CrmColors.FloatingBarBackground
    val size = Modifier.size(FLOATING_BAR_ICON_SIZE_DP.dp).then(modifier)
    when (section) {
        Section.CHATS -> ChatBubbleIcon(color, selected, bg, size)
        Section.FLUJO -> FlowIcon(color, selected, bg, size)
        Section.PREGUNTAS -> FaqIcon(color, selected, bg, size)
        Section.AGENDA -> AgendaIcon(color, selected, bg, size)
        Section.CONFIG -> GearIcon(color, selected, bg, size)
        Section.CONTACTOS -> ChatBubbleIcon(color, selected, bg, size)
    }
}

/** Trazo fino: ~2,1 dp a 28 dp (antes 0,09w ≈ 2,5 dp a 24 dp, más grueso). */
private fun fineStroke(w: Float): Stroke =
    Stroke(width = w * 0.075f, cap = StrokeCap.Round)

@Composable
private fun ChatBubbleIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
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
        val lineColor = if (filled) bg else color
        if (filled) drawPath(bubble, color) else drawPath(bubble, color, style = fineStroke(w))
        drawLine(lineColor, Offset(w * 0.28f, h * 0.30f), Offset(w * 0.72f, h * 0.30f), strokeWidth = w * 0.075f, cap = StrokeCap.Round)
        drawLine(lineColor, Offset(w * 0.28f, h * 0.50f), Offset(w * 0.58f, h * 0.50f), strokeWidth = w * 0.075f, cap = StrokeCap.Round)
    }
}

@Composable
private fun FlowIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val r = w * 0.16f
        val top = Offset(w * 0.50f, h * 0.22f)
        val left = Offset(w * 0.22f, h * 0.76f)
        val right = Offset(w * 0.78f, h * 0.76f)
        drawLine(color, top, left, strokeWidth = w * 0.07f, cap = StrokeCap.Round)
        drawLine(color, top, right, strokeWidth = w * 0.07f, cap = StrokeCap.Round)
        for (center in listOf(top, left, right)) {
            if (filled) {
                drawCircle(color, r, center)
            } else {
                drawCircle(color, r, center, style = fineStroke(w))
                drawCircle(bg, r * 0.45f, center)
            }
        }
    }
}

@Composable
private fun FaqIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tail = Path().apply {
            moveTo(w * 0.32f, h * 0.66f)
            lineTo(w * 0.22f, h * 0.92f)
            lineTo(w * 0.44f, h * 0.66f)
            close()
        }
        val markColor = if (filled) bg else color
        if (filled) {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.10f, h * 0.06f),
                size = Size(w * 0.80f, h * 0.62f),
                cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
            )
            drawPath(tail, color)
        } else {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.10f, h * 0.06f),
                size = Size(w * 0.80f, h * 0.62f),
                cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                style = fineStroke(w)
            )
            drawPath(tail, color, style = Stroke(width = w * 0.07f, cap = StrokeCap.Round))
        }
        // Signo de interrogación: arco + punto.
        drawArc(
            color = markColor,
            startAngle = -200f,
            sweepAngle = 220f,
            useCenter = false,
            topLeft = Offset(w * 0.36f, h * 0.16f),
            size = Size(w * 0.28f, h * 0.28f),
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
        )
        drawCircle(markColor, w * 0.055f, Offset(w * 0.50f, h * 0.56f))
    }
}

@Composable
private fun AgendaIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val frame = Offset(w * 0.10f, h * 0.16f)
        val frameSize = Size(w * 0.80f, h * 0.76f)
        val detailColor = if (filled) bg else color
        if (filled) {
            drawRoundRect(
                color = color,
                topLeft = frame,
                size = frameSize,
                cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
            )
        } else {
            drawRoundRect(
                color = color,
                topLeft = frame,
                size = frameSize,
                cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                style = fineStroke(w)
            )
        }
        drawLine(detailColor, Offset(w * 0.10f, h * 0.38f), Offset(w * 0.90f, h * 0.38f), strokeWidth = w * 0.075f, cap = StrokeCap.Round)
        drawLine(detailColor, Offset(w * 0.30f, h * 0.06f), Offset(w * 0.30f, h * 0.26f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
        drawLine(detailColor, Offset(w * 0.70f, h * 0.06f), Offset(w * 0.70f, h * 0.26f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
        // Marcas de días dentro del calendario.
        for (cx in listOf(0.32f, 0.52f, 0.72f)) {
            drawCircle(detailColor, w * 0.05f, Offset(w * cx, h * 0.58f))
        }
        for (cx in listOf(0.32f, 0.52f)) {
            drawCircle(detailColor, w * 0.05f, Offset(w * cx, h * 0.76f))
        }
    }
}

@Composable
private fun GearIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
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
                strokeWidth = w * 0.09f,
                cap = StrokeCap.Round
            )
        }
        if (filled) {
            drawCircle(color, w * 0.26f, Offset(cx, cy))
            drawCircle(bg, w * 0.11f, Offset(cx, cy))
        } else {
            drawCircle(color, w * 0.26f, Offset(cx, cy), style = fineStroke(w))
            drawCircle(color, w * 0.07f, Offset(cx, cy))
        }
    }
}
