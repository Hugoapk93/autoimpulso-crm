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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Iconos de la píldora flotante (v2.4.6): Hugo pidió la píldora de
 * la pantalla principal NEGRA con los iconos en BLANCO, y otros
 * iconos que se miren más profesionales. Rediseño completo, trazo
 * fino y elegante (w * 0,065, más fino que el 0,075 anterior),
 * puntas y uniones redondeadas, geometría redondeada tipo
 * WhatsApp/Instagram, Canvas vectorial sin librerías ni emojis:
 *
 *  - Chats: globo redondeado con cola curva y dos líneas.
 *  - Flujo: nodos en cuadrados redondeados unidos en árbol.
 *  - Preguntas: círculo de ayuda con signo de interrogación.
 *  - Agenda: calendario redondeado con anillas y puntos de días.
 *  - Configuración: engranaje de 8 dientes cortos y centro hueco.
 *
 * La píldora es negra en los dos temas (FloatingBarBackground =
 * #000000); en claro también, como la de Instagram, y se distingue
 * del fondo blanco por contraste. Activo: icono BLANCO RELLENO +
 * píldora blanca translúcida detrás (SelectedIndicator); inactivo:
 * icono blanco en contorno al 62 % de opacidad. Solo iconos, sin
 * texto, como ya estaba. Los huecos de los rellenos se recortan
 * con el negro de la píldora.
 */

@Composable
fun SectionIcon(section: Section, selected: Boolean, modifier: Modifier = Modifier) {
    val color = if (selected) Color.White else Color.White.copy(alpha = 0.62f)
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

/** Trazo fino profesional: ~1,8 dp a 28 dp, uniones redondeadas. */
private fun fineStroke(w: Float): Stroke =
    Stroke(width = w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round)

@Composable
private fun ChatBubbleIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Globo redondeado con cola curva abajo a la izquierda.
        val bubble = Path().apply {
            moveTo(w * 0.24f, h * 0.10f)
            lineTo(w * 0.76f, h * 0.10f)
            quadraticBezierTo(w * 0.90f, h * 0.10f, w * 0.90f, h * 0.24f)
            lineTo(w * 0.90f, h * 0.56f)
            quadraticBezierTo(w * 0.90f, h * 0.70f, w * 0.76f, h * 0.70f)
            lineTo(w * 0.38f, h * 0.70f)
            quadraticBezierTo(w * 0.28f, h * 0.84f, w * 0.16f, h * 0.90f)
            quadraticBezierTo(w * 0.18f, h * 0.78f, w * 0.18f, h * 0.68f)
            quadraticBezierTo(w * 0.10f, h * 0.66f, w * 0.10f, h * 0.56f)
            lineTo(w * 0.10f, h * 0.24f)
            quadraticBezierTo(w * 0.10f, h * 0.10f, w * 0.24f, h * 0.10f)
            close()
        }
        val lineColor = if (filled) bg else color
        if (filled) drawPath(bubble, color) else drawPath(bubble, color, style = fineStroke(w))
        drawLine(lineColor, Offset(w * 0.28f, h * 0.32f), Offset(w * 0.72f, h * 0.32f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
        drawLine(lineColor, Offset(w * 0.28f, h * 0.50f), Offset(w * 0.56f, h * 0.50f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
    }
}

@Composable
private fun FlowIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Árbol de flujo: nodo superior unido a dos nodos inferiores,
        // cada nodo un cuadrado redondeado (más profesional que círculos).
        val node = w * 0.30f
        val topLeft = Offset(w * 0.35f, h * 0.08f)
        val leftLeft = Offset(w * 0.08f, h * 0.62f)
        val rightLeft = Offset(w * 0.62f, h * 0.62f)
        val corner = CornerRadius(w * 0.09f, w * 0.09f)
        // Conectores en codo redondeado desde el nodo superior.
        val elbow = Path().apply {
            moveTo(w * 0.50f, h * 0.38f)
            lineTo(w * 0.50f, h * 0.50f)
            quadraticBezierTo(w * 0.50f, h * 0.56f, w * 0.42f, h * 0.56f)
            lineTo(w * 0.28f, h * 0.56f)
            quadraticBezierTo(w * 0.23f, h * 0.56f, w * 0.23f, h * 0.62f)
        }
        val elbow2 = Path().apply {
            moveTo(w * 0.50f, h * 0.50f)
            quadraticBezierTo(w * 0.50f, h * 0.56f, w * 0.58f, h * 0.56f)
            lineTo(w * 0.72f, h * 0.56f)
            quadraticBezierTo(w * 0.77f, h * 0.56f, w * 0.77f, h * 0.62f)
        }
        drawPath(elbow, color, style = fineStroke(w))
        drawPath(elbow2, color, style = fineStroke(w))
        for (tl in listOf(topLeft, leftLeft, rightLeft)) {
            if (filled) {
                drawRoundRect(color, topLeft = tl, size = Size(node, node), cornerRadius = corner)
                drawCircle(bg, w * 0.045f, Offset(tl.x + node / 2f, tl.y + node / 2f))
            } else {
                drawRoundRect(color, topLeft = tl, size = Size(node, node), cornerRadius = corner, style = fineStroke(w))
            }
        }
    }
}

@Composable
private fun FaqIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Círculo de ayuda con interrogación, como los iconos
        // profesionales de soporte.
        val center = Offset(w * 0.50f, h * 0.50f)
        val markColor = if (filled) bg else color
        if (filled) {
            drawCircle(color, w * 0.42f, center)
        } else {
            drawCircle(color, w * 0.42f, center, style = fineStroke(w))
        }
        drawArc(
            color = markColor,
            startAngle = -210f,
            sweepAngle = 230f,
            useCenter = false,
            topLeft = Offset(w * 0.36f, h * 0.24f),
            size = Size(w * 0.28f, h * 0.28f),
            style = Stroke(width = w * 0.075f, cap = StrokeCap.Round)
        )
        drawLine(
            markColor, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.58f),
            strokeWidth = w * 0.075f, cap = StrokeCap.Round
        )
        drawCircle(markColor, w * 0.05f, Offset(w * 0.50f, h * 0.72f))
    }
}

@Composable
private fun AgendaIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val frame = Offset(w * 0.12f, h * 0.18f)
        val frameSize = Size(w * 0.76f, h * 0.72f)
        val detailColor = if (filled) bg else color
        if (filled) {
            drawRoundRect(color, topLeft = frame, size = frameSize, cornerRadius = CornerRadius(w * 0.12f, w * 0.12f))
        } else {
            drawRoundRect(color, topLeft = frame, size = frameSize, cornerRadius = CornerRadius(w * 0.12f, w * 0.12f), style = fineStroke(w))
        }
        drawLine(detailColor, Offset(w * 0.12f, h * 0.40f), Offset(w * 0.88f, h * 0.40f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
        drawLine(detailColor, Offset(w * 0.32f, h * 0.08f), Offset(w * 0.32f, h * 0.28f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        drawLine(detailColor, Offset(w * 0.68f, h * 0.08f), Offset(w * 0.68f, h * 0.28f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        for (cx in listOf(0.32f, 0.50f, 0.68f)) {
            drawCircle(detailColor, w * 0.045f, Offset(w * cx, h * 0.60f))
        }
        for (cx in listOf(0.32f, 0.50f)) {
            drawCircle(detailColor, w * 0.045f, Offset(w * cx, h * 0.76f))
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
        // 8 dientes cortos y simétricos alrededor del anillo.
        for (i in 0 until 8) {
            val angle = (i * 45f + 22.5f) * (Math.PI / 180.0)
            val r1 = w * 0.34f
            val r2 = w * 0.44f
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawLine(
                color,
                Offset(cx + dx * r1, cy + dy * r1),
                Offset(cx + dx * r2, cy + dy * r2),
                strokeWidth = w * 0.085f,
                cap = StrokeCap.Round
            )
        }
        if (filled) {
            drawCircle(color, w * 0.27f, Offset(cx, cy))
            drawCircle(bg, w * 0.12f, Offset(cx, cy))
        } else {
            drawCircle(color, w * 0.27f, Offset(cx, cy), style = fineStroke(w))
            drawCircle(color, w * 0.10f, Offset(cx, cy), style = fineStroke(w))
        }
    }
}
