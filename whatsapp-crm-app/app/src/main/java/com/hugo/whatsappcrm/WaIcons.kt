package com.hugo.whatsappcrm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/**
 * Iconos vectoriales estilo WhatsApp (v2.4.0): TODOS los iconos de
 * la interfaz se dibujan con Canvas (línea fina, trazo redondeado,
 * como los de la captura de WhatsApp real que mandó Hugo), SIN
 * emoji y SIN librería nueva de iconos.
 *
 * En la v2.3.0 la interfaz usaba emojis como iconos (clip,
 * micrófono, cámara, documento, contacto, encuesta, sticker,
 * rayo, calendario, tienda y recibo en el menú del clip, lupa en
 * el buscador, X para cerrar, punto rojo grabando, bandera de fin
 * del flujo): Hugo pidió quitarlos ("emojis horribles") y poner
 * iconos elegantes y exactos a los de WhatsApp. Cada icono se
 * dibuja en una caja de 24 dp, trazo de ~2 dp (w * 0.085), puntas
 * redondas.
 *
 * Los emojis que vienen DENTRO de los mensajes de los clientes y
 * del bot NO se tocan: son contenido, no interfaz (reacciones,
 * texto de los mensajes).
 *
 * Los iconos de la barra inferior (globo, nodos de flujo, ?,
 * calendario, engranaje) ya eran vectores desde la v2.2.0 y viven
 * en BottomBarIcons.kt; aquí solo están los que faltaban.
 */

// Trazo fino estilo WhatsApp: ~2 dp en un icono de 24 dp.
private fun DrawScope.waStroke(w: Float) =
    Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.waLine(color: Color, a: Offset, b: Offset, w: Float) {
    drawLine(color, a, b, strokeWidth = w * 0.085f, cap = StrokeCap.Round)
}

private fun DrawScope.waPath(color: Color, w: Float, build: Path.() -> Unit) {
    drawPath(Path().apply(build), color, style = waStroke(w))
}

private fun DrawScope.waFilledPath(color: Color, build: Path.() -> Unit) {
    drawPath(Path().apply(build), color)
}

@Composable
private fun WaCanvas(size: Dp, modifier: Modifier, draw: DrawScope.() -> Unit) {
    Canvas(modifier = modifier.then(Modifier.size(size)), onDraw = draw)
}

/** Clip (adjuntar), como el de WhatsApp: inclinado 45°. */
@Composable
fun WaClipIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        rotate(degrees = 45f) {
            // Lado derecho, arco inferior, lado izquierdo, arco
            // superior, bajada interior, arco interior, subida.
            waLine(color, Offset(w * 0.73f, h * 0.27f), Offset(w * 0.73f, h * 0.58f), w)
            drawArc(
                color, 0f, 180f, false,
                topLeft = Offset(w * 0.27f, h * 0.35f), size = Size(w * 0.46f, h * 0.46f),
                style = waStroke(w)
            )
            waLine(color, Offset(w * 0.27f, h * 0.58f), Offset(w * 0.27f, h * 0.25f), w)
            drawArc(
                color, 180f, 180f, false,
                topLeft = Offset(w * 0.27f, h * 0.10f), size = Size(w * 0.29f, h * 0.30f),
                style = waStroke(w)
            )
            waLine(color, Offset(w * 0.56f, h * 0.25f), Offset(w * 0.56f, h * 0.47f), w)
            drawArc(
                color, 0f, 180f, false,
                topLeft = Offset(w * 0.42f, h * 0.40f), size = Size(w * 0.14f, h * 0.14f),
                style = waStroke(w)
            )
            waLine(color, Offset(w * 0.42f, h * 0.47f), Offset(w * 0.42f, h * 0.35f), w)
        }
    }
}

/** Cámara (foto): rectángulo redondeado + lente + relieve superior. */
@Composable
fun WaCameraIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color, topLeft = Offset(w * 0.10f, h * 0.29f), size = Size(w * 0.80f, h * 0.54f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.12f, w * 0.12f),
            style = waStroke(w)
        )
        drawCircle(color, w * 0.15f, Offset(w * 0.50f, h * 0.56f), style = waStroke(w))
        waLine(color, Offset(w * 0.375f, h * 0.29f), Offset(w * 0.42f, h * 0.19f), w)
        waLine(color, Offset(w * 0.42f, h * 0.19f), Offset(w * 0.58f, h * 0.19f), w)
        waLine(color, Offset(w * 0.58f, h * 0.19f), Offset(w * 0.625f, h * 0.29f), w)
    }
}

/** Micrófono (grabar audio): cápsula RELLENA + arco + pie, como
 * el del botón blanco de WhatsApp (v2.4.8, video de Hugo). */
@Composable
fun WaMicIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color, topLeft = Offset(w * 0.375f, h * 0.08f), size = Size(w * 0.25f, h * 0.48f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.125f, w * 0.125f)
        )
        drawArc(
            color, 0f, 180f, false,
            topLeft = Offset(w * 0.27f, h * 0.42f), size = Size(w * 0.46f, h * 0.37f),
            style = waStroke(w)
        )
        waLine(color, Offset(w * 0.50f, h * 0.79f), Offset(w * 0.50f, h * 0.90f), w)
        waLine(color, Offset(w * 0.375f, h * 0.90f), Offset(w * 0.625f, h * 0.90f), w)
    }
}

/** Enviar: avioncito de papel relleno, como el del botón blanco
 * de WhatsApp (v2.4.8, video de Hugo: punta a la derecha y la
 * muesca de abajo). */
@Composable
fun WaSendIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waFilledPath(color) {
            moveTo(w * 0.14f, h * 0.18f)
            lineTo(w * 0.90f, h * 0.50f)
            lineTo(w * 0.14f, h * 0.82f)
            lineTo(w * 0.14f, h * 0.60f)
            lineTo(w * 0.48f, h * 0.50f)
            lineTo(w * 0.14f, h * 0.40f)
            close()
        }
    }
}

/** Cara sonriente (botón de emoji de la barra de texto). */
@Composable
fun WaSmileIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawCircle(color, w * 0.40f, Offset(w * 0.50f, h * 0.50f), style = waStroke(w))
        drawCircle(color, w * 0.045f, Offset(w * 0.35f, h * 0.42f))
        drawCircle(color, w * 0.045f, Offset(w * 0.65f, h * 0.42f))
        drawArc(
            color, 20f, 140f, false,
            topLeft = Offset(w * 0.31f, h * 0.44f), size = Size(w * 0.38f, h * 0.31f),
            style = waStroke(w)
        )
    }
}

/** Rayo (respuestas rápidas). */
@Composable
fun WaBoltIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waFilledPath(color) {
            moveTo(w * 0.54f, h * 0.08f)
            lineTo(w * 0.21f, h * 0.56f)
            lineTo(w * 0.44f, h * 0.56f)
            lineTo(w * 0.40f, h * 0.92f)
            lineTo(w * 0.79f, h * 0.44f)
            lineTo(w * 0.56f, h * 0.44f)
            close()
        }
    }
}

/** Lupa (buscar). */
@Composable
fun WaSearchIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawCircle(color, w * 0.27f, Offset(w * 0.46f, h * 0.46f), style = waStroke(w))
        waLine(color, Offset(w * 0.65f, h * 0.65f), Offset(w * 0.88f, h * 0.88f), w)
    }
}

/** Cerrar (X). */
@Composable
fun WaCloseIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waLine(color, Offset(w * 0.25f, h * 0.25f), Offset(w * 0.75f, h * 0.75f), w)
        waLine(color, Offset(w * 0.75f, h * 0.25f), Offset(w * 0.25f, h * 0.75f), w)
    }
}

/** Más (FAB "+"): dos trazos, como el botón de WhatsApp. */
@Composable
fun WaPlusIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waLine(color, Offset(w * 0.50f, h * 0.21f), Offset(w * 0.50f, h * 0.79f), w)
        waLine(color, Offset(w * 0.21f, h * 0.50f), Offset(w * 0.79f, h * 0.50f), w)
    }
}

/** Reproducir (triángulo relleno). */
@Composable
fun WaPlayIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waFilledPath(color) {
            moveTo(w * 0.33f, h * 0.21f)
            lineTo(w * 0.79f, h * 0.50f)
            lineTo(w * 0.33f, h * 0.79f)
            close()
        }
    }
}

/** Pausa (dos barras). */
@Composable
fun WaPauseIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color, topLeft = Offset(w * 0.29f, h * 0.21f), size = Size(w * 0.13f, h * 0.58f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.05f, w * 0.05f)
        )
        drawRoundRect(
            color, topLeft = Offset(w * 0.58f, h * 0.21f), size = Size(w * 0.13f, h * 0.58f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.05f, w * 0.05f)
        )
    }
}

/** Documento: hoja con esquina doblada y líneas de texto. */
@Composable
fun WaDocIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.25f, h * 0.10f)
            lineTo(w * 0.58f, h * 0.10f)
            lineTo(w * 0.75f, h * 0.27f)
            lineTo(w * 0.75f, h * 0.90f)
            lineTo(w * 0.25f, h * 0.90f)
            close()
        }
        waLine(color, Offset(w * 0.58f, h * 0.10f), Offset(w * 0.58f, h * 0.27f), w)
        waLine(color, Offset(w * 0.58f, h * 0.27f), Offset(w * 0.75f, h * 0.27f), w)
        waLine(color, Offset(w * 0.375f, h * 0.46f), Offset(w * 0.625f, h * 0.46f), w)
        waLine(color, Offset(w * 0.375f, h * 0.60f), Offset(w * 0.625f, h * 0.60f), w)
        waLine(color, Offset(w * 0.375f, h * 0.75f), Offset(w * 0.54f, h * 0.75f), w)
    }
}

/** Contacto: cabeza + hombros. */
@Composable
fun WaContactIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawCircle(color, w * 0.16f, Offset(w * 0.50f, h * 0.35f), style = waStroke(w))
        drawArc(
            color, 180f, 180f, false,
            topLeft = Offset(w * 0.21f, h * 0.54f), size = Size(w * 0.58f, h * 0.42f),
            style = waStroke(w)
        )
    }
}

/** Encuesta: tres barras. */
@Composable
fun WaPollIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        val r = androidx.compose.ui.geometry.CornerRadius(w * 0.04f, w * 0.04f)
        drawRoundRect(color, topLeft = Offset(w * 0.21f, h * 0.58f), size = Size(w * 0.14f, h * 0.32f), cornerRadius = r)
        drawRoundRect(color, topLeft = Offset(w * 0.43f, h * 0.42f), size = Size(w * 0.14f, h * 0.48f), cornerRadius = r)
        drawRoundRect(color, topLeft = Offset(w * 0.65f, h * 0.25f), size = Size(w * 0.14f, h * 0.65f), cornerRadius = r)
    }
}

/** Sticker: cuadrado redondeado con carita. */
@Composable
fun WaStickerIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color, topLeft = Offset(w * 0.15f, h * 0.15f), size = Size(w * 0.70f, h * 0.70f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.17f, w * 0.17f),
            style = waStroke(w)
        )
        drawCircle(color, w * 0.045f, Offset(w * 0.40f, h * 0.44f))
        drawCircle(color, w * 0.045f, Offset(w * 0.60f, h * 0.44f))
        drawArc(
            color, 20f, 140f, false,
            topLeft = Offset(w * 0.36f, h * 0.44f), size = Size(w * 0.28f, h * 0.24f),
            style = waStroke(w)
        )
    }
}

/** Calendario (evento / agenda): rectángulo + anillas + días. */
@Composable
fun WaCalendarIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color, topLeft = Offset(w * 0.125f, h * 0.21f), size = Size(w * 0.75f, h * 0.67f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f, w * 0.10f),
            style = waStroke(w)
        )
        waLine(color, Offset(w * 0.125f, h * 0.40f), Offset(w * 0.875f, h * 0.40f), w)
        waLine(color, Offset(w * 0.33f, h * 0.10f), Offset(w * 0.33f, h * 0.27f), w)
        waLine(color, Offset(w * 0.67f, h * 0.10f), Offset(w * 0.67f, h * 0.27f), w)
        drawCircle(color, w * 0.021f, Offset(w * 0.33f, h * 0.58f))
        drawCircle(color, w * 0.021f, Offset(w * 0.50f, h * 0.58f))
        drawCircle(color, w * 0.021f, Offset(w * 0.67f, h * 0.58f))
        drawCircle(color, w * 0.021f, Offset(w * 0.33f, h * 0.75f))
        drawCircle(color, w * 0.021f, Offset(w * 0.50f, h * 0.75f))
    }
}

/** Catálogo / tienda: toldo + cuerpo + puerta. */
@Composable
fun WaShopIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waFilledPath(color) {
            moveTo(w * 0.17f, h * 0.38f)
            lineTo(w * 0.23f, h * 0.17f)
            lineTo(w * 0.77f, h * 0.17f)
            lineTo(w * 0.83f, h * 0.38f)
            close()
        }
        waPath(color, w) {
            moveTo(w * 0.21f, h * 0.46f)
            lineTo(w * 0.21f, h * 0.88f)
            lineTo(w * 0.79f, h * 0.88f)
            lineTo(w * 0.79f, h * 0.46f)
        }
        waPath(color, w) {
            moveTo(w * 0.44f, h * 0.88f)
            lineTo(w * 0.44f, h * 0.62f)
            lineTo(w * 0.56f, h * 0.62f)
            lineTo(w * 0.56f, h * 0.88f)
        }
    }
}

/** Pedido: recibo con borde dentado y líneas. */
@Composable
fun WaReceiptIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.25f, h * 0.10f)
            lineTo(w * 0.75f, h * 0.10f)
            lineTo(w * 0.75f, h * 0.79f)
            lineTo(w * 0.69f, h * 0.90f)
            lineTo(w * 0.625f, h * 0.79f)
            lineTo(w * 0.56f, h * 0.90f)
            lineTo(w * 0.50f, h * 0.79f)
            lineTo(w * 0.44f, h * 0.90f)
            lineTo(w * 0.375f, h * 0.79f)
            lineTo(w * 0.31f, h * 0.90f)
            lineTo(w * 0.25f, h * 0.79f)
            close()
        }
        waLine(color, Offset(w * 0.375f, h * 0.29f), Offset(w * 0.625f, h * 0.29f), w)
        waLine(color, Offset(w * 0.375f, h * 0.46f), Offset(w * 0.625f, h * 0.46f), w)
        waLine(color, Offset(w * 0.375f, h * 0.63f), Offset(w * 0.56f, h * 0.63f), w)
    }
}

/** Vídeo: rectángulo + triángulo de reproducción. */
@Composable
fun WaVideoIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color, topLeft = Offset(w * 0.10f, h * 0.25f), size = Size(w * 0.56f, h * 0.50f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f, w * 0.10f),
            style = waStroke(w)
        )
        waFilledPath(color) {
            moveTo(w * 0.70f, h * 0.40f)
            lineTo(w * 0.90f, h * 0.52f)
            lineTo(w * 0.70f, h * 0.65f)
            close()
        }
    }
}

/** Imagen / foto: marco + sol + montañas. */
@Composable
fun WaImageIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color, topLeft = Offset(w * 0.125f, h * 0.21f), size = Size(w * 0.75f, h * 0.58f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f, w * 0.10f),
            style = waStroke(w)
        )
        drawCircle(color, w * 0.075f, Offset(w * 0.35f, h * 0.42f))
        waPath(color, w) {
            moveTo(w * 0.17f, h * 0.77f)
            lineTo(w * 0.40f, h * 0.52f)
            lineTo(w * 0.54f, h * 0.67f)
            lineTo(w * 0.69f, h * 0.54f)
            lineTo(w * 0.85f, h * 0.71f)
        }
    }
}

/** Audio / nota musical. */
@Composable
fun WaAudioIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawOval(color, topLeft = Offset(w * 0.235f, h * 0.68f), size = Size(w * 0.23f, h * 0.18f))
        waLine(color, Offset(w * 0.465f, h * 0.77f), Offset(w * 0.465f, h * 0.25f), w)
        waFilledPath(color) {
            moveTo(w * 0.465f, h * 0.25f)
            lineTo(w * 0.75f, h * 0.35f)
            lineTo(w * 0.465f, h * 0.48f)
            close()
        }
    }
}

/** Campana (notificaciones). */
@Composable
fun WaBellIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawArc(
            color, 180f, 180f, false,
            topLeft = Offset(w * 0.25f, h * 0.125f), size = Size(w * 0.50f, h * 0.44f),
            style = waStroke(w)
        )
        waLine(color, Offset(w * 0.26f, h * 0.34f), Offset(w * 0.21f, h * 0.62f), w)
        waLine(color, Offset(w * 0.74f, h * 0.34f), Offset(w * 0.79f, h * 0.62f), w)
        waLine(color, Offset(w * 0.19f, h * 0.62f), Offset(w * 0.81f, h * 0.62f), w)
        drawCircle(color, w * 0.06f, Offset(w * 0.50f, h * 0.76f))
    }
}

/** Atrás (cheurón ‹). */
@Composable
fun WaBackIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.625f, h * 0.21f)
            lineTo(w * 0.33f, h * 0.50f)
            lineTo(w * 0.625f, h * 0.79f)
        }
    }
}

/** Flash de la cámara (v2.4.9): rayo relleno; con [off] lleva la
 * diagonal de apagado, como el botón del video de WhatsApp. */
/**
 * Flecha a la derecha (v2.5.2): la de las filas de opcion de la
 * tarjeta de flujo de escritorio (fa-arrow-right en flow.js),
 * vectorial como el resto de iconos, sin emoji ni texto.
 */
@Composable
fun WaArrowRightIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waLine(color, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.82f, h * 0.50f), w)
        waPath(color, w) {
            moveTo(w * 0.56f, h * 0.24f)
            lineTo(w * 0.82f, h * 0.50f)
            lineTo(w * 0.56f, h * 0.76f)
        }
    }
}

@Composable
fun WaFlashIcon(color: Color, off: Boolean = false, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waFilledPath(color) {
            moveTo(w * 0.56f, h * 0.06f)
            lineTo(w * 0.24f, h * 0.54f)
            lineTo(w * 0.45f, h * 0.54f)
            lineTo(w * 0.42f, h * 0.94f)
            lineTo(w * 0.76f, h * 0.42f)
            lineTo(w * 0.55f, h * 0.42f)
            close()
        }
        if (off) {
            waLine(color, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.84f, h * 0.16f), w)
        }
    }
}

/** Cambiar de cámara (v2.4.9): dos flechas curvas en círculo,
 * como el botón del video de WhatsApp. */
@Composable
fun WaSwitchCameraIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    // v2.4.12 (captura de Hugo): el icono anterior eran dos arcos
    // casi cerrados (190 grados cada uno) que se encimaban y se
    // leían como una mancha. Ahora son dos flechas curvas claras,
    // opuestas, con trazo mas grueso y puntas triangulares rellenas,
    // como el de cambiar camara de WhatsApp: se distingue a 26 dp.
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Flecha superior: arco de izquierda a derecha por arriba.
        drawArc(
            color, 180f, 150f, false,
            topLeft = Offset(w * 0.14f, h * 0.14f), size = Size(w * 0.72f, h * 0.72f),
            style = stroke
        )
        // Punta de la flecha superior, a la derecha, rellena.
        waFilledPath(color) {
            moveTo(w * 0.98f, h * 0.34f)
            lineTo(w * 0.76f, h * 0.30f)
            lineTo(w * 0.84f, h * 0.52f)
            close()
        }
        // Flecha inferior: arco de derecha a izquierda por abajo.
        drawArc(
            color, 0f, 150f, false,
            topLeft = Offset(w * 0.14f, h * 0.14f), size = Size(w * 0.72f, h * 0.72f),
            style = stroke
        )
        // Punta de la flecha inferior, a la izquierda, rellena.
        waFilledPath(color) {
            moveTo(w * 0.02f, h * 0.66f)
            lineTo(w * 0.24f, h * 0.70f)
            lineTo(w * 0.16f, h * 0.48f)
            close()
        }
    }
}

// ------------------------------------------------------- fondo de garabatos
/**
 * Fondo del chat con el patron de garabatos de WhatsApp real
 * (v2.5.8, capturas de Hugo en claro): DENSO, con dibujitos
 * grandes casi tocandose (corazones, notas, camaras, regalos,
 * tazas, relojes, flores, llaves...), no el simbolito suelto por
 * celda de 132 dp de la v2.4.0. Vectores propios, SIN imagen
 * externa ni el patron copiado de WhatsApp. El patron es
 * determinista (semilla fija por celda): no cambia al recomponer
 * ni al hacer scroll. En claro el trazo es tierra tenue sobre el
 * beige; en oscuro, blanco tenue sobre negro #000000. El tema es el de
 * la APP (CrmColors.IsDarkTheme, que sigue el ajuste de Hugo),
 * no solo el del sistema.
 */
@Composable
fun WaDoodleBackground(modifier: Modifier = Modifier, darkOverride: Boolean? = null) {
    val dark = darkOverride ?: CrmColors.IsDarkTheme
    val base = if (dark) Color.White else Color(0xFF7A6A53)
    val alpha = if (dark) DOODLE_ALPHA_DARK else DOODLE_ALPHA_LIGHT
    val color = base.copy(alpha = alpha)
    Canvas(modifier = modifier) {
        val tile = DOODLE_TILE_DP.dp.toPx()
        val stroke = Stroke(
            width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round
        )
        val cols = (size.width / tile).toInt() + 1
        val rows = (size.height / tile).toInt() + 1
        for (cy in 0..rows) {
            for (cx in 0..cols) {
                for (i in 0 until DOODLE_GLYPHS_PER_TILE) {
                    val rnd = Random((cx * 131 + cy * 197 + i * 17 + 7).toLong())
                    // Rejilla 4 x 4 dentro de la celda, con jitter:
                    // los dibujos quedan repartidos y densos, como
                    // el patron real, sin amontonarse en un punto.
                    val col = i % 4
                    val row = i / 4
                    val ox = cx * tile + (col + 0.18f + rnd.nextFloat() * 0.64f) * tile / 4f
                    val oy = cy * tile + (row + 0.18f + rnd.nextFloat() * 0.64f) * tile / 4f
                    val s = (DOODLE_GLYPH_MIN_DP +
                        rnd.nextFloat() * (DOODLE_GLYPH_MAX_DP - DOODLE_GLYPH_MIN_DP)
                        ).dp.toPx() / 2f
                    val kind = rnd.nextInt(DOODLE_KINDS)
                    val angle = -24f + rnd.nextFloat() * 48f
                    translate(ox, oy) {
                        rotate(angle) { drawDoodle(kind, s, color, stroke) }
                    }
                }
                // Puntitos y cruces chicas entre los dibujos, como
                // el relleno del patron real.
                val rnd = Random((cx * 57 + cy * 91 + 3).toLong())
                repeat(6) {
                    val ox = cx * tile + rnd.nextFloat() * tile
                    val oy = cy * tile + rnd.nextFloat() * tile
                    val r = (1.2f + rnd.nextFloat() * 1.6f).dp.toPx()
                    if (rnd.nextBoolean()) {
                        drawCircle(color, r, Offset(ox, oy), style = stroke)
                    } else {
                        drawLine(color, Offset(ox - r, oy), Offset(ox + r, oy),
                            strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawLine(color, Offset(ox, oy - r), Offset(ox, oy + r),
                            strokeWidth = stroke.width, cap = StrokeCap.Round)
                    }
                }
            }
        }
    }
}

/** Dibujos distintos del patron de garabatos. */
private const val DOODLE_KINDS = 18

/**
 * Un garabato centrado en el origen, de radio aproximado [s], solo
 * trazo. Dibujos simples y reconocibles al tamano del fondo.
 */
private fun DrawScope.drawDoodle(kind: Int, s: Float, color: Color, style: Stroke) {
    fun path(build: Path.() -> Unit) = drawPath(Path().apply(build), color, style = style)
    fun line(a: Offset, b: Offset) =
        drawLine(color, a, b, strokeWidth = style.width, cap = StrokeCap.Round)
    when (kind) {
        0 -> path { // corazon
            moveTo(0f, s * 0.85f)
            cubicTo(-s * 1.25f, -s * 0.05f, -s * 0.72f, -s * 1.05f, 0f, -s * 0.38f)
            cubicTo(s * 0.72f, -s * 1.05f, s * 1.25f, -s * 0.05f, 0f, s * 0.85f)
            close()
        }
        1 -> path { // estrella de 4 puntas
            val k = s * 0.30f
            moveTo(0f, -s); lineTo(k, -k); lineTo(s, 0f); lineTo(k, k)
            lineTo(0f, s); lineTo(-k, k); lineTo(-s, 0f); lineTo(-k, -k); close()
        }
        2 -> { // nota musical
            drawCircle(color, s * 0.34f, Offset(-s * 0.42f, s * 0.62f), style = style)
            drawCircle(color, s * 0.34f, Offset(s * 0.55f, s * 0.42f), style = style)
            line(Offset(-s * 0.10f, s * 0.58f), Offset(-s * 0.10f, -s * 0.72f))
            line(Offset(s * 0.87f, s * 0.38f), Offset(s * 0.87f, -s * 0.92f))
            line(Offset(-s * 0.10f, -s * 0.72f), Offset(s * 0.87f, -s * 0.92f))
        }
        3 -> { // camara
            drawRoundRect(color, Offset(-s, -s * 0.62f), Size(s * 2f, s * 1.42f),
                androidx.compose.ui.geometry.CornerRadius(s * 0.28f, s * 0.28f), style = style)
            drawCircle(color, s * 0.40f, Offset(0f, s * 0.10f), style = style)
            path {
                moveTo(-s * 0.42f, -s * 0.62f); lineTo(-s * 0.24f, -s * 0.95f)
                lineTo(s * 0.24f, -s * 0.95f); lineTo(s * 0.42f, -s * 0.62f)
            }
        }
        4 -> path { // globo de chat
            moveTo(-s * 0.95f, -s * 0.72f); lineTo(s * 0.95f, -s * 0.72f)
            quadraticBezierTo(s * 1.08f, -s * 0.72f, s * 1.08f, -s * 0.45f)
            lineTo(s * 1.08f, s * 0.38f)
            quadraticBezierTo(s * 1.08f, s * 0.65f, s * 0.82f, s * 0.65f)
            lineTo(-s * 0.25f, s * 0.65f); lineTo(-s * 0.72f, s * 1.02f)
            lineTo(-s * 0.72f, s * 0.65f); lineTo(-s * 0.82f, s * 0.65f)
            quadraticBezierTo(-s * 1.08f, s * 0.65f, -s * 1.08f, s * 0.38f)
            lineTo(-s * 1.08f, -s * 0.45f)
            quadraticBezierTo(-s * 1.08f, -s * 0.72f, -s * 0.95f, -s * 0.72f)
            close()
        }
        5 -> { // regalo
            drawRect(color, Offset(-s * 0.82f, -s * 0.18f), Size(s * 1.64f, s * 1.05f), style = style)
            drawRect(color, Offset(-s * 0.95f, -s * 0.52f), Size(s * 1.9f, s * 0.36f), style = style)
            line(Offset(0f, -s * 0.52f), Offset(0f, s * 0.87f))
            drawCircle(color, s * 0.30f, Offset(-s * 0.34f, -s * 0.80f), style = style)
            drawCircle(color, s * 0.30f, Offset(s * 0.34f, -s * 0.80f), style = style)
        }
        6 -> { // carita
            drawCircle(color, s * 0.92f, Offset.Zero, style = style)
            drawCircle(color, s * 0.09f, Offset(-s * 0.34f, -s * 0.22f))
            drawCircle(color, s * 0.09f, Offset(s * 0.34f, -s * 0.22f))
            drawArc(color, 18f, 144f, false, Offset(-s * 0.52f, -s * 0.42f),
                Size(s * 1.04f, s * 1.04f), style = style)
        }
        7 -> { // palomita en circulo
            drawCircle(color, s * 0.95f, Offset.Zero, style = style)
            path {
                moveTo(-s * 0.48f, s * 0.02f); lineTo(-s * 0.14f, s * 0.40f)
                lineTo(s * 0.55f, -s * 0.42f)
            }
        }
        8 -> path { // lapiz
            moveTo(s * 0.62f, -s * 0.88f); lineTo(s * 0.95f, -s * 0.55f)
            lineTo(-s * 0.38f, s * 0.78f); lineTo(-s * 0.82f, s * 0.95f)
            lineTo(-s * 0.65f, s * 0.50f); close()
        }
        9 -> { // taza
            path {
                moveTo(-s * 0.85f, -s * 0.35f); lineTo(s * 0.62f, -s * 0.35f)
                lineTo(s * 0.50f, s * 0.72f); lineTo(-s * 0.72f, s * 0.72f); close()
            }
            drawArc(color, -72f, 144f, false, Offset(s * 0.42f, -s * 0.28f),
                Size(s * 0.72f, s * 0.80f), style = style)
            path {
                moveTo(-s * 0.35f, -s * 0.62f)
                quadraticBezierTo(-s * 0.15f, -s * 0.85f, -s * 0.35f, -s * 1.02f)
            }
            path {
                moveTo(s * 0.12f, -s * 0.62f)
                quadraticBezierTo(s * 0.32f, -s * 0.85f, s * 0.12f, -s * 1.02f)
            }
        }
        10 -> { // reloj
            drawCircle(color, s * 0.95f, Offset.Zero, style = style)
            line(Offset.Zero, Offset(0f, -s * 0.58f))
            line(Offset.Zero, Offset(s * 0.44f, s * 0.22f))
        }
        11 -> { // flor
            for (a in 0 until 5) {
                val ang = Math.toRadians((a * 72 - 90).toDouble())
                val cx = (Math.cos(ang) * s * 0.52f).toFloat()
                val cy = (Math.sin(ang) * s * 0.52f).toFloat()
                drawCircle(color, s * 0.40f, Offset(cx, cy), style = style)
            }
            drawCircle(color, s * 0.24f, Offset.Zero, style = style)
        }
        12 -> { // llave
            drawCircle(color, s * 0.52f, Offset(-s * 0.42f, -s * 0.42f), style = style)
            line(Offset(-s * 0.05f, -s * 0.05f), Offset(s * 0.85f, s * 0.85f))
            line(Offset(s * 0.45f, s * 0.45f), Offset(s * 0.82f, s * 0.30f))
            line(Offset(s * 0.72f, s * 0.72f), Offset(s * 1.02f, s * 0.52f))
        }
        13 -> { // paraguas
            drawArc(color, 180f, 180f, false, Offset(-s, -s * 0.85f),
                Size(s * 2f, s * 1.7f), style = style)
            line(Offset(0f, -s * 0.85f), Offset(0f, s * 0.72f))
            drawArc(color, 0f, 180f, false, Offset(-s * 0.02f, s * 0.42f),
                Size(s * 0.62f, s * 0.62f), style = style)
        }
        14 -> path { // casa
            moveTo(-s, -s * 0.08f); lineTo(0f, -s * 0.92f); lineTo(s, -s * 0.08f)
            moveTo(-s * 0.72f, -s * 0.34f); lineTo(-s * 0.72f, s * 0.88f)
            lineTo(s * 0.72f, s * 0.88f); lineTo(s * 0.72f, -s * 0.34f)
            moveTo(-s * 0.24f, s * 0.88f); lineTo(-s * 0.24f, s * 0.18f)
            lineTo(s * 0.24f, s * 0.18f); lineTo(s * 0.24f, s * 0.88f)
        }
        15 -> { // moneda con signo
            drawCircle(color, s * 0.95f, Offset.Zero, style = style)
            path {
                moveTo(s * 0.34f, -s * 0.42f)
                quadraticBezierTo(0f, -s * 0.68f, -s * 0.32f, -s * 0.42f)
                quadraticBezierTo(-s * 0.52f, -s * 0.10f, 0f, s * 0.02f)
                quadraticBezierTo(s * 0.52f, s * 0.14f, s * 0.32f, s * 0.44f)
                quadraticBezierTo(0f, s * 0.70f, -s * 0.34f, s * 0.44f)
            }
            line(Offset(0f, -s * 0.72f), Offset(0f, s * 0.72f))
        }
        16 -> path { // telefono
            moveTo(-s * 0.72f, -s * 0.82f)
            quadraticBezierTo(-s * 0.95f, -s * 0.82f, -s * 0.92f, -s * 0.45f)
            cubicTo(-s * 0.80f, s * 0.42f, -s * 0.42f, s * 0.80f, s * 0.45f, s * 0.92f)
            quadraticBezierTo(s * 0.82f, s * 0.95f, s * 0.82f, s * 0.72f)
            lineTo(s * 0.82f, s * 0.38f); lineTo(s * 0.38f, s * 0.24f)
            lineTo(s * 0.12f, s * 0.48f)
            cubicTo(-s * 0.24f, s * 0.24f, -s * 0.48f, 0f, -s * 0.62f, -s * 0.36f)
            lineTo(-s * 0.38f, -s * 0.62f); lineTo(-s * 0.52f, -s * 0.82f); close()
        }
        else -> { // libro
            path {
                moveTo(-s * 0.72f, -s * 0.88f); lineTo(s * 0.72f, -s * 0.88f)
                lineTo(s * 0.72f, s * 0.88f); lineTo(-s * 0.72f, s * 0.88f); close()
            }
            line(Offset(-s * 0.42f, -s * 0.88f), Offset(-s * 0.42f, s * 0.88f))
            line(Offset(-s * 0.08f, -s * 0.48f), Offset(s * 0.42f, -s * 0.48f))
            line(Offset(-s * 0.08f, -s * 0.12f), Offset(s * 0.42f, -s * 0.12f))
        }
    }
}

/** Lapicito de editar (v2.4.6, pantalla de contacto): lápiz diagonal. */
@Composable
fun WaPencilIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.16f, h * 0.84f)
            lineTo(w * 0.22f, h * 0.62f)
            lineTo(w * 0.68f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.32f)
            lineTo(w * 0.38f, h * 0.78f)
            close()
        }
        waLine(color, Offset(w * 0.60f, h * 0.24f), Offset(w * 0.76f, h * 0.40f), w)
    }
}

/** Teléfono (v2.4.6, botón Llamar de la pantalla de contacto). */
@Composable
fun WaPhoneIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.28f, h * 0.12f)
            quadraticBezierTo(w * 0.16f, h * 0.16f, w * 0.18f, h * 0.30f)
            quadraticBezierTo(w * 0.24f, h * 0.62f, w * 0.52f, h * 0.80f)
            quadraticBezierTo(w * 0.68f, h * 0.88f, w * 0.82f, h * 0.86f)
            lineTo(w * 0.86f, h * 0.70f)
            lineTo(w * 0.68f, h * 0.62f)
            lineTo(w * 0.56f, h * 0.70f)
            quadraticBezierTo(w * 0.40f, h * 0.56f, w * 0.34f, h * 0.38f)
            lineTo(w * 0.44f, h * 0.28f)
            lineTo(w * 0.36f, h * 0.12f)
            close()
        }
    }
}

/** Compartir (v2.4.6): flecha de reenviar, como en la captura. */
@Composable
fun WaShareIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.16f, h * 0.78f)
            quadraticBezierTo(w * 0.16f, h * 0.46f, w * 0.48f, h * 0.42f)
            lineTo(w * 0.64f, h * 0.42f)
        }
        waPath(color, w) {
            moveTo(w * 0.52f, h * 0.22f)
            lineTo(w * 0.84f, h * 0.44f)
            lineTo(w * 0.52f, h * 0.66f)
        }
    }
}

/** Editar en cuadro (v2.5.3, fa-edit de escritorio): cuadro + lapiz. */
@Composable
fun WaEditSquareIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.62f, h * 0.14f)
            lineTo(w * 0.20f, h * 0.14f)
            quadraticBezierTo(w * 0.12f, h * 0.14f, w * 0.12f, h * 0.22f)
            lineTo(w * 0.12f, h * 0.78f)
            quadraticBezierTo(w * 0.12f, h * 0.86f, w * 0.20f, h * 0.86f)
            lineTo(w * 0.78f, h * 0.86f)
            quadraticBezierTo(w * 0.86f, h * 0.86f, w * 0.86f, h * 0.78f)
            lineTo(w * 0.86f, h * 0.40f)
        }
        waPath(color, w) {
            moveTo(w * 0.42f, h * 0.62f)
            lineTo(w * 0.46f, h * 0.48f)
            lineTo(w * 0.78f, h * 0.16f)
            lineTo(w * 0.88f, h * 0.26f)
            lineTo(w * 0.56f, h * 0.58f)
            close()
        }
    }
}

/** Basura (v2.5.3, fa-trash): tapa, asa y cubo con rayas. */
@Composable
fun WaTrashIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waLine(color, Offset(w * 0.14f, h * 0.24f), Offset(w * 0.86f, h * 0.24f), w)
        waPath(color, w) {
            moveTo(w * 0.38f, h * 0.24f)
            lineTo(w * 0.42f, h * 0.12f)
            lineTo(w * 0.58f, h * 0.12f)
            lineTo(w * 0.62f, h * 0.24f)
        }
        waPath(color, w) {
            moveTo(w * 0.22f, h * 0.24f)
            lineTo(w * 0.27f, h * 0.82f)
            quadraticBezierTo(w * 0.28f, h * 0.88f, w * 0.34f, h * 0.88f)
            lineTo(w * 0.66f, h * 0.88f)
            quadraticBezierTo(w * 0.72f, h * 0.88f, w * 0.73f, h * 0.82f)
            lineTo(w * 0.78f, h * 0.24f)
        }
        waLine(color, Offset(w * 0.42f, h * 0.40f), Offset(w * 0.44f, h * 0.72f), w)
        waLine(color, Offset(w * 0.58f, h * 0.40f), Offset(w * 0.56f, h * 0.72f), w)
    }
}

/** Guardar (v2.5.3, fa-save): disquete. */
@Composable
fun WaSaveIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.16f, h * 0.12f)
            lineTo(w * 0.66f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.32f)
            lineTo(w * 0.86f, h * 0.88f)
            lineTo(w * 0.16f, h * 0.88f)
            close()
        }
        waPath(color, w) {
            moveTo(w * 0.30f, h * 0.12f)
            lineTo(w * 0.30f, h * 0.40f)
            lineTo(w * 0.66f, h * 0.40f)
            lineTo(w * 0.66f, h * 0.12f)
        }
        waPath(color, w) {
            moveTo(w * 0.30f, h * 0.88f)
            lineTo(w * 0.30f, h * 0.60f)
            lineTo(w * 0.72f, h * 0.60f)
            lineTo(w * 0.72f, h * 0.88f)
        }
    }
}

/** WhatsApp (v2.5.3, fab fa-whatsapp): globo con colita y telefono. */
@Composable
fun WaWhatsAppIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        drawArc(
            color, -40f, 300f, false,
            topLeft = Offset(w * 0.14f, h * 0.08f), size = Size(w * 0.72f, h * 0.72f),
            style = waStroke(w)
        )
        waPath(color, w) {
            moveTo(w * 0.24f, h * 0.66f)
            lineTo(w * 0.16f, h * 0.90f)
            lineTo(w * 0.42f, h * 0.80f)
        }
        waPath(color, w) {
            moveTo(w * 0.38f, h * 0.30f)
            quadraticBezierTo(w * 0.34f, h * 0.44f, w * 0.44f, h * 0.56f)
            quadraticBezierTo(w * 0.54f, h * 0.68f, w * 0.68f, h * 0.66f)
            lineTo(w * 0.66f, h * 0.56f)
            lineTo(w * 0.57f, h * 0.54f)
            quadraticBezierTo(w * 0.48f, h * 0.48f, w * 0.46f, h * 0.39f)
            lineTo(w * 0.48f, h * 0.30f)
            close()
        }
    }
}

/** Icono de lista del menu (v2.5.9, el de "Ver opciones"). */
@Composable
fun WaMenuListIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        for (i in 0..2) {
            val y = h * (0.28f + i * 0.22f)
            drawCircle(color, w * 0.045f, Offset(w * 0.20f, y))
            waLine(color, Offset(w * 0.34f, y), Offset(w * 0.84f, y), w)
        }
    }
}

/** Flecha curva de respuesta (v2.5.3, el ↩ de los botones del menu). */
@Composable
fun WaReplyIcon(color: Color, iconSize: Dp = 24.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width
        val h = size.height
        waPath(color, w) {
            moveTo(w * 0.84f, h * 0.78f)
            quadraticBezierTo(w * 0.84f, h * 0.44f, w * 0.50f, h * 0.40f)
            lineTo(w * 0.30f, h * 0.40f)
        }
        waPath(color, w) {
            moveTo(w * 0.44f, h * 0.20f)
            lineTo(w * 0.22f, h * 0.40f)
            lineTo(w * 0.44f, h * 0.60f)
        }
    }
}

/**
 * Icono de tipo de paso (v2.5.0, STEP_ICONS v25 de escritorio):
 * menu=lista, filtro=escudo, input=lapiz, message=globo,
 * cita=calendario con palomita, cancelar_cita=calendario con X,
 * espera_catalogo=cronometro, fin_bot=bandera. Mismo icono en la
 * tarjeta, el selector de tipo y el destino (v26/v27).
 */
@Composable
fun StepTypeIcon(type: String, color: Color, iconSize: Dp = 20.dp, modifier: Modifier = Modifier) {
    WaCanvas(iconSize, modifier) {
        val w = size.width; val h = size.height
        when (BotSections.stepIconKind(type)) {
            "menu" -> {
                for (i in 0..2) {
                    val y = h * (0.28f + i * 0.22f)
                    drawCircle(color, w * 0.045f, Offset(w * 0.22f, y))
                    waLine(color, Offset(w * 0.38f, y), Offset(w * 0.82f, y), w)
                }
            }
            "filtro" -> {
                waPath(color, w) {
                    moveTo(w * 0.50f, h * 0.12f)
                    lineTo(w * 0.80f, h * 0.24f); lineTo(w * 0.80f, h * 0.48f)
                    cubicTo(w * 0.80f, h * 0.70f, w * 0.66f, h * 0.82f, w * 0.50f, h * 0.90f)
                    cubicTo(w * 0.34f, h * 0.82f, w * 0.20f, h * 0.70f, w * 0.20f, h * 0.48f)
                    lineTo(w * 0.20f, h * 0.24f); close()
                }
                waLine(color, Offset(w * 0.38f, h * 0.50f), Offset(w * 0.47f, h * 0.60f), w)
                waLine(color, Offset(w * 0.47f, h * 0.60f), Offset(w * 0.64f, h * 0.40f), w)
            }
            "input" -> {
                waPath(color, w) {
                    moveTo(w * 0.68f, h * 0.16f); lineTo(w * 0.84f, h * 0.32f)
                    lineTo(w * 0.40f, h * 0.76f); lineTo(w * 0.20f, h * 0.82f)
                    lineTo(w * 0.26f, h * 0.62f); close()
                }
                waLine(color, Offset(w * 0.60f, h * 0.24f), Offset(w * 0.76f, h * 0.40f), w)
            }
            "cita", "cancelar_cita" -> {
                drawRoundRect(color, topLeft = Offset(w * 0.16f, h * 0.22f),
                    size = Size(w * 0.68f, h * 0.64f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f, w * 0.10f),
                    style = waStroke(w))
                waLine(color, Offset(w * 0.16f, h * 0.40f), Offset(w * 0.84f, h * 0.40f), w)
                waLine(color, Offset(w * 0.34f, h * 0.14f), Offset(w * 0.34f, h * 0.30f), w)
                waLine(color, Offset(w * 0.66f, h * 0.14f), Offset(w * 0.66f, h * 0.30f), w)
                if (type == "cita") {
                    waLine(color, Offset(w * 0.36f, h * 0.64f), Offset(w * 0.47f, h * 0.74f), w)
                    waLine(color, Offset(w * 0.47f, h * 0.74f), Offset(w * 0.66f, h * 0.54f), w)
                } else {
                    waLine(color, Offset(w * 0.40f, h * 0.56f), Offset(w * 0.62f, h * 0.76f), w)
                    waLine(color, Offset(w * 0.62f, h * 0.56f), Offset(w * 0.40f, h * 0.76f), w)
                }
            }
            "espera_catalogo" -> {
                drawCircle(color, w * 0.32f, Offset(w * 0.50f, h * 0.58f), style = waStroke(w))
                waLine(color, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.50f, h * 0.40f), w)
                waLine(color, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.64f, h * 0.66f), w)
                waLine(color, Offset(w * 0.38f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), w)
                waLine(color, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.26f), w)
            }
            "fin_bot" -> {
                waLine(color, Offset(w * 0.28f, h * 0.12f), Offset(w * 0.28f, h * 0.90f), w)
                waFilledPath(color) {
                    moveTo(w * 0.28f, h * 0.16f); lineTo(w * 0.80f, h * 0.28f)
                    lineTo(w * 0.28f, h * 0.44f); close()
                }
            }
            else -> {
                waPath(color, w) {
                    moveTo(w * 0.20f, h * 0.22f)
                    lineTo(w * 0.80f, h * 0.22f)
                    quadraticBezierTo(w * 0.86f, h * 0.22f, w * 0.86f, h * 0.30f)
                    lineTo(w * 0.86f, h * 0.58f)
                    quadraticBezierTo(w * 0.86f, h * 0.66f, w * 0.78f, h * 0.66f)
                    lineTo(w * 0.42f, h * 0.66f); lineTo(w * 0.24f, h * 0.84f)
                    lineTo(w * 0.24f, h * 0.66f)
                    quadraticBezierTo(w * 0.14f, h * 0.66f, w * 0.14f, h * 0.58f)
                    lineTo(w * 0.14f, h * 0.30f)
                    quadraticBezierTo(w * 0.14f, h * 0.22f, w * 0.20f, h * 0.22f)
                    close()
                }
            }
        }
    }
}
