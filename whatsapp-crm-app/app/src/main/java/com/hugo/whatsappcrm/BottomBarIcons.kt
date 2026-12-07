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
 * Iconos de la píldora flotante (v2.4.7): Hugo probó la v2.4.6
 * ("Quedó muy bien") pero los iconos siguen sin gustarle: el de
 * Configuración, la "tuerquita", parece un sol. Rediseño
 * MINIMALISTA de verdad, formas básicas y trazo muy fino
 * (w * 0,05, ~1,4 dp a 28 dp), sin detalles innecesarios,
 * blancos sobre la píldora negra como ya estaba, Canvas
 * vectorial sin librerías ni emojis:
 *
 *  - Chats: solo el globo con su cola, sin líneas dentro.
 *  - Flujo: tres círculos pequeños unidos por dos líneas rectas.
 *  - Preguntas: solo el signo de interrogación, sin círculo.
 *  - Agenda: rectángulo redondeado, línea superior y dos
 *    anillas, sin puntos de días.
 *  - Configuración: engranaje/tuerca de 6 dientes CORTOS
 *    integrados en el contorno (silueta de una sola pieza, con
 *    el hueco del centro), NO rayos largos alrededor de un
 *    círculo: ya no parece un sol.
 *
 * La píldora es negra en los dos temas (FloatingBarBackground =
 * #000000). Activo: icono BLANCO RELLENO + píldora blanca
 * translúcida detrás (SelectedIndicator); inactivo: icono blanco
 * en contorno al 62 % de opacidad. Solo iconos, sin texto. Los
 * huecos de los rellenos se recortan con el negro de la píldora.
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

/** Trazo minimalista: muy fino (~1,4 dp a 28 dp), uniones redondeadas. */
private fun fineStroke(w: Float): Stroke =
    Stroke(width = w * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)

@Composable
private fun ChatBubbleIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Solo el globo con su cola abajo a la izquierda, sin
        // líneas dentro: la forma básica y nada más.
        val bubble = Path().apply {
            moveTo(w * 0.26f, h * 0.12f)
            lineTo(w * 0.74f, h * 0.12f)
            quadraticBezierTo(w * 0.88f, h * 0.12f, w * 0.88f, h * 0.26f)
            lineTo(w * 0.88f, h * 0.54f)
            quadraticBezierTo(w * 0.88f, h * 0.68f, w * 0.74f, h * 0.68f)
            lineTo(w * 0.40f, h * 0.68f)
            quadraticBezierTo(w * 0.30f, h * 0.82f, w * 0.16f, h * 0.88f)
            quadraticBezierTo(w * 0.19f, h * 0.76f, w * 0.19f, h * 0.66f)
            quadraticBezierTo(w * 0.12f, h * 0.64f, w * 0.12f, h * 0.54f)
            lineTo(w * 0.12f, h * 0.26f)
            quadraticBezierTo(w * 0.12f, h * 0.12f, w * 0.26f, h * 0.12f)
            close()
        }
        if (filled) drawPath(bubble, color) else drawPath(bubble, color, style = fineStroke(w))
    }
}

@Composable
private fun FlowIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Tres círculos pequeños unidos por dos líneas rectas: el
        // árbol del flujo en su forma más simple.
        val top = Offset(w * 0.50f, h * 0.22f)
        val left = Offset(w * 0.24f, h * 0.78f)
        val right = Offset(w * 0.76f, h * 0.78f)
        drawLine(color, top, left, strokeWidth = w * 0.05f, cap = StrokeCap.Round)
        drawLine(color, top, right, strokeWidth = w * 0.05f, cap = StrokeCap.Round)
        for (center in listOf(top, left, right)) {
            if (filled) {
                drawCircle(color, w * 0.11f, center)
            } else {
                // Fondo de la píldora dentro del círculo para que
                // la línea no se vea cruzándolo.
                drawCircle(bg, w * 0.11f, center)
                drawCircle(color, w * 0.11f, center, style = fineStroke(w))
            }
        }
    }
}

@Composable
private fun FaqIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Solo el signo de interrogación, sin el círculo alrededor.
        // Activo e inactivo se distinguen por el blanco pleno
        // contra el blanco al 62 % y la píldora de detrás.
        drawArc(
            color = color,
            startAngle = -210f,
            sweepAngle = 230f,
            useCenter = false,
            topLeft = Offset(w * 0.32f, h * 0.12f),
            size = Size(w * 0.36f, h * 0.36f),
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
        )
        drawLine(
            color, Offset(w * 0.50f, h * 0.48f), Offset(w * 0.50f, h * 0.60f),
            strokeWidth = w * 0.055f, cap = StrokeCap.Round
        )
        drawCircle(color, w * 0.055f, Offset(w * 0.50f, h * 0.80f))
    }
}

@Composable
private fun AgendaIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Rectángulo redondeado, línea superior y dos anillas, sin
        // puntos de días.
        val frame = Offset(w * 0.16f, h * 0.20f)
        val frameSize = Size(w * 0.68f, h * 0.64f)
        val corner = CornerRadius(w * 0.10f, w * 0.10f)
        if (filled) {
            drawRoundRect(color, topLeft = frame, size = frameSize, cornerRadius = corner)
            drawLine(bg, Offset(w * 0.16f, h * 0.42f), Offset(w * 0.84f, h * 0.42f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
        } else {
            drawRoundRect(color, topLeft = frame, size = frameSize, cornerRadius = corner, style = fineStroke(w))
            drawLine(color, Offset(w * 0.16f, h * 0.42f), Offset(w * 0.84f, h * 0.42f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
        }
        drawLine(color, Offset(w * 0.36f, h * 0.10f), Offset(w * 0.36f, h * 0.30f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.64f, h * 0.10f), Offset(w * 0.64f, h * 0.30f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
    }
}

@Composable
private fun GearIcon(color: Color, filled: Boolean, bg: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        // Engranaje/tuerca minimalista: UNA silueta de 6 dientes
        // cortos integrados en el contorno (radio exterior 0,41 y
        // valle 0,33: el diente sobresale solo 0,08 del ancho,
        // ~2,2 dp), con el hueco del centro. Sin líneas que salgan
        // del círculo: no es un sol.
        val teeth = 6
        val outerR = w * 0.41f
        val valleyR = w * 0.33f
        val gear = Path()
        for (i in 0 until teeth) {
            val centerAngle = -90.0 + i * (360.0 / teeth)
            // Valle, diente (borde ancho, no punta) y valle.
            val points = listOf(
                centerAngle - 26.0 to valleyR,
                centerAngle - 14.0 to outerR,
                centerAngle + 14.0 to outerR,
                centerAngle + 26.0 to valleyR
            )
            for ((index, point) in points.withIndex()) {
                val angle = point.first * (Math.PI / 180.0)
                val x = cx + cos(angle).toFloat() * point.second
                val y = cy + sin(angle).toFloat() * point.second
                if (i == 0 && index == 0) gear.moveTo(x, y) else gear.lineTo(x, y)
            }
        }
        gear.close()
        if (filled) {
            drawPath(gear, color)
            drawCircle(bg, w * 0.13f, Offset(cx, cy))
        } else {
            drawPath(gear, color, style = fineStroke(w))
            drawCircle(color, w * 0.13f, Offset(cx, cy), style = fineStroke(w))
        }
    }
}
