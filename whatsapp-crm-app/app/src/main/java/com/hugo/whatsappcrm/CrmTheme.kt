package com.hugo.whatsappcrm

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Colores de WhatsApp real, los mismos del panel web: cabecera verde
 * oscuro, burbujas salientes verdes (#DCF8C6), entrantes blancas, fondo
 * del chat #ECE5DD, palomita leída #53BDEB (chatWindow.js).
 */
object CrmColors {
    val HeaderGreen = Color(0xFF075E54)
    val BrandGreen = Color(0xFF00A884)
    val Teal = Color(0xFF128C7E)
    val ChatBackground = Color(0xFFECE5DD)
    val OutgoingBubble = Color(0xFFDCF8C6)
    val IncomingBubble = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF111B21)
    val TextSecondary = Color(0xFF667781)
    val UnreadBadge = Color(0xFF25D366)
    val TicksBlue = Color(0xFF53BDEB)
    val TicksGrey = Color(0xFF8696A0)
    val Divider = Color(0xFFE9EDEF)
    val PlaceholderBg = Color(0xFFF0F2F5)
}

val CrmColorScheme = lightColorScheme(
    primary = CrmColors.BrandGreen,
    onPrimary = Color.White,
    secondary = CrmColors.Teal,
    background = Color.White,
    surface = Color.White,
    onBackground = CrmColors.TextPrimary,
    onSurface = CrmColors.TextPrimary
)
