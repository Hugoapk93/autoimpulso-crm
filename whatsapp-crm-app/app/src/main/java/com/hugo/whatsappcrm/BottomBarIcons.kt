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
 * Iconos de la píldora flotante (v2.4.8): Hugo mandó una imagen de
 * los iconos de su escritorio y pidió copiarlos así en la píldora.
 * De arriba abajo en la imagen, todos de trazo fino, minimalistas,
 * de una sola línea (contorno, sin relleno, también el activo):
 *
 *  - Chats: globo de chat redondeado con su colita abajo.
 *  - Flujo: icono de nodos compartidos, tres círculos unidos por
 *    líneas (uno a la izquierda y dos a la derecha, como
 *    compartir).
 *  - Preguntas: signo de interrogación DENTRO de un círculo.
 *  - Agenda: calendario con dos anillas arriba y línea superior.
 *  - Configuración: engranaje clásico de dientes, con el círculo
 *    del centro.
 *
 * En blanco sobre la píldora negra, como ya estaba: activo en
 * blanco pleno con su cuadrado redondeado translúcido detrás
 * (como el calendario de la imagen, ver CrmBottomBar) e inactivos
 * en blanco al 62 %. Solo iconos, sin texto. Canvas vectorial sin
 * librerías ni emojis. Los huecos se recortan con el negro de la
 * píldora para que las líneas no crucen los círculos.
 */

@Composable
fun SectionIcon(section: Section, selected: Boolean, modifier: Modifier = Modifier, iconSizeDp: Float = FLOATING_BAR_ICON_SIZE_DP) {
    val content = CrmColors.FloatingBarContent
    val color = if (selected) content else content.copy(alpha = 0.62f)
    val bg = CrmColors.FloatingBarBackground
    val size = Modifier.size(iconSizeDp.dp).then(modifier)
    when (section) {
        Section.CHATS -> ChatBubbleIcon(color, bg, size, selected)
        Section.FLUJO -> FlowIcon(color, bg, size, selected)
        Section.PREGUNTAS -> FaqIcon(color, bg, size, selected)
        Section.AGENDA -> AgendaIcon(color, bg, size, selected)
        Section.CONFIG -> GearIcon(color, bg, size, selected)
        Section.CONTACTOS -> ChatBubbleIcon(color, bg, size, selected)
    }
}

/** Trazo fino de una sola línea, como los iconos de la imagen. */
private fun fineStroke(w: Float): Stroke =
    Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)

@Composable
private fun ChatBubbleIcon(color: Color, bg: Color, modifier: Modifier, filled: Boolean = false) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Globo de chat redondeado con su colita abajo a la
        // izquierda, como el de la imagen: contorno y nada dentro.
        val bubble = Path().apply {
            moveTo(w * 0.50f, h * 0.10f)
            quadraticBezierTo(w * 0.88f, h * 0.10f, w * 0.88f, h * 0.44f)
            quadraticBezierTo(w * 0.88f, h * 0.78f, w * 0.50f, h * 0.78f)
            quadraticBezierTo(w * 0.38f, h * 0.78f, w * 0.28f, h * 0.74f)
            quadraticBezierTo(w * 0.20f, h * 0.86f, w * 0.12f, h * 0.90f)
            quadraticBezierTo(w * 0.15f, h * 0.78f, w * 0.16f, h * 0.66f)
            quadraticBezierTo(w * 0.12f, h * 0.56f, w * 0.12f, h * 0.44f)
            quadraticBezierTo(w * 0.12f, h * 0.10f, w * 0.50f, h * 0.10f)
            close()
        }
        if (filled) drawPath(bubble, color) else drawPath(bubble, color, style = fineStroke(w))
    }
}

@Composable
private fun FlowIcon(color: Color, bg: Color, modifier: Modifier, filled: Boolean = false) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Nodos compartidos, como el de la imagen: un círculo a la
        // izquierda y dos a la derecha, unidos por dos líneas.
        val left = Offset(w * 0.24f, h * 0.50f)
        val topRight = Offset(w * 0.76f, h * 0.24f)
        val bottomRight = Offset(w * 0.76f, h * 0.76f)
        drawLine(color, left, topRight, strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        drawLine(color, left, bottomRight, strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        for (center in listOf(left, topRight, bottomRight)) {
            // Fondo de la píldora dentro del círculo para que la
            // línea no se vea cruzándolo.
            drawCircle(bg, w * 0.12f, center)
            if (filled) drawCircle(color, w * 0.12f, center)
            else drawCircle(color, w * 0.12f, center, style = fineStroke(w))
        }
    }
}

@Composable
private fun FaqIcon(color: Color, bg: Color, modifier: Modifier, filled: Boolean = false) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Signo de interrogación dentro de un círculo, como el de
        // la imagen, pero bien definido (v2.4.10, captura de
        // Hugo: no se distinguía qué icono era). El signo ya no
        // es un arco pequeño de trazo fino: es un trazo propio
        // más grande y más grueso (0,09 del ancho = 2,52 dp a
        // 28 dp, ver FAQ_ICON_GLYPH_STROKE_FRACTION), con la curva
        // arriba, la bajada al centro y el punto grande debajo;
        // el círculo crece a 0,42 de radio. Los otros 4 iconos
        // conservan su trazo fino de 0,055.
        if (filled) drawCircle(color, w * FAQ_ICON_CIRCLE_RADIUS_FRACTION, Offset(w * 0.50f, h * 0.50f))
        else drawCircle(
            color, w * FAQ_ICON_CIRCLE_RADIUS_FRACTION,
            Offset(w * 0.50f, h * 0.50f), style = fineStroke(w)
        )
        val glyphColor = if (filled) bg else color
        val glyph = Path().apply {
            moveTo(w * 0.375f, h * 0.365f)
            cubicTo(
                w * 0.385f, h * 0.255f,
                w * 0.615f, h * 0.255f,
                w * 0.625f, h * 0.365f
            )
            cubicTo(
                w * 0.630f, h * 0.450f,
                w * 0.500f, h * 0.475f,
                w * 0.500f, h * 0.565f
            )
            lineTo(w * 0.500f, h * 0.600f)
        }
        drawPath(
            glyph, glyphColor,
            style = Stroke(
                width = w * FAQ_ICON_GLYPH_STROKE_FRACTION,
                cap = StrokeCap.Round, join = StrokeJoin.Round
            )
        )
        drawCircle(glyphColor, w * FAQ_ICON_DOT_RADIUS_FRACTION, Offset(w * 0.50f, h * 0.720f))
    }
}

@Composable
private fun AgendaIcon(color: Color, bg: Color, modifier: Modifier, filled: Boolean = false) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Calendario como el de la imagen: rectángulo redondeado,
        // línea superior y dos anillas que salen por arriba.
        val frame = Offset(w * 0.16f, h * 0.20f)
        val frameSize = Size(w * 0.68f, h * 0.64f)
        val corner = CornerRadius(w * 0.10f, w * 0.10f)
        if (filled) drawRoundRect(color, topLeft = frame, size = frameSize, cornerRadius = corner)
        else drawRoundRect(color, topLeft = frame, size = frameSize, cornerRadius = corner, style = fineStroke(w))
        val lineColor = if (filled) bg else color
        drawLine(lineColor, Offset(w * 0.16f, h * 0.42f), Offset(w * 0.84f, h * 0.42f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.36f, h * 0.10f), Offset(w * 0.36f, h * 0.30f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.64f, h * 0.10f), Offset(w * 0.64f, h * 0.30f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
    }
}

@Composable
private fun GearIcon(color: Color, bg: Color, modifier: Modifier, filled: Boolean = false) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        // Engranaje clásico de dientes, como el de abajo del todo
        // en la imagen: una silueta de 8 dientes en el contorno
        // (radio exterior 0,42 y valle 0,34) con el círculo del
        // centro, todo en contorno de una sola línea.
        val teeth = 8
        val outerR = w * 0.42f
        val valleyR = w * 0.34f
        val gear = Path()
        for (i in 0 until teeth) {
            val centerAngle = -90.0 + i * (360.0 / teeth)
            // Valle, diente (borde ancho, no punta) y valle.
            val points = listOf(
                centerAngle - 18.0 to valleyR,
                centerAngle - 9.0 to outerR,
                centerAngle + 9.0 to outerR,
                centerAngle + 18.0 to valleyR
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
            drawCircle(bg, w * 0.14f, Offset(cx, cy))
        } else {
            drawPath(gear, color, style = fineStroke(w))
            drawCircle(color, w * 0.14f, Offset(cx, cy), style = fineStroke(w))
        }
    }
}
