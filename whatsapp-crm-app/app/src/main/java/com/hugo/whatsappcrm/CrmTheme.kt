package com.hugo.whatsappcrm

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme

/**
 * Colores de WhatsApp real, los mismos del panel web (v2.0.0), ahora
 * en claro Y en oscuro (v2.1.0).
 *
 * El tema sigue al del teléfono (isSystemInDarkTheme): en claro se
 * ve claro y en oscuro oscuro, como la captura de WhatsApp real en
 * oscuro que mandó Hugo como referencia. Los valores oscuros son los
 * de WhatsApp: fondo #0B141A, cabecera #1F2C34, entrantes #1F2C34,
 * salientes #005C4B, texto #E9EDEF, secundario #8696A0, búsqueda
 * #2A3942.
 *
 * `CrmColors` sigue siendo el punto de acceso de siempre, pero ahora
 * sus valores se leen de la paleta activa (CompositionLocal): las
 * pantallas no cambian y el tema sí.
 */
data class CrmPalette(
    val headerGreen: Color,
    val brandGreen: Color,
    val teal: Color,
    val chatBackground: Color,
    val outgoingBubble: Color,
    val incomingBubble: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val unreadBadge: Color,
    val ticksBlue: Color,
    val ticksGrey: Color,
    val divider: Color,
    val placeholderBg: Color,
    val surface: Color,
    val searchBackground: Color,
    val inputBackground: Color,
    val inputBarBackground: Color,
    val dayChipBackground: Color,
    val selectedIndicator: Color,
    val errorRed: Color
)

val LightPalette = CrmPalette(
    headerGreen = Color(0xFF075E54),
    brandGreen = Color(0xFF00A884),
    teal = Color(0xFF128C7E),
    chatBackground = Color(0xFFECE5DD),
    outgoingBubble = Color(0xFFDCF8C6),
    incomingBubble = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF111B21),
    textSecondary = Color(0xFF667781),
    unreadBadge = Color(0xFF25D366),
    ticksBlue = Color(0xFF53BDEB),
    ticksGrey = Color(0xFF8696A0),
    divider = Color(0xFFE9EDEF),
    placeholderBg = Color(0xFFF0F2F5),
    surface = Color(0xFFFFFFFF),
    searchBackground = Color(0xFFF0F2F5),
    inputBackground = Color(0xFFFFFFFF),
    inputBarBackground = Color(0xFFF0F2F5),
    dayChipBackground = Color(0xFFFFFFFF),
    selectedIndicator = Color(0xFFE6F4F1),
    errorRed = Color(0xFFB00020)
)

val DarkPalette = CrmPalette(
    headerGreen = Color(0xFF1F2C34),
    brandGreen = Color(0xFF00A884),
    teal = Color(0xFF00A884),
    chatBackground = Color(0xFF0B141A),
    outgoingBubble = Color(0xFF005C4B),
    incomingBubble = Color(0xFF1F2C34),
    textPrimary = Color(0xFFE9EDEF),
    textSecondary = Color(0xFF8696A0),
    unreadBadge = Color(0xFF25D366),
    ticksBlue = Color(0xFF53BDEB),
    ticksGrey = Color(0xFF8696A0),
    divider = Color(0xFF222D34),
    placeholderBg = Color(0xFF111B21),
    surface = Color(0xFF111B21),
    searchBackground = Color(0xFF2A3942),
    inputBackground = Color(0xFF1F2C34),
    inputBarBackground = Color(0xFF111B21),
    dayChipBackground = Color(0xFF182229),
    selectedIndicator = Color(0xFF1F3D36),
    errorRed = Color(0xFFF15C6D)
)

val LocalCrmPalette = staticCompositionLocalOf { LightPalette }

/** Tema de la app: paleta + MaterialTheme según el modo del teléfono. */
@Composable
fun CrmTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(LocalCrmPalette provides palette) {
        MaterialTheme(
            colorScheme = if (dark) {
                darkColorScheme(
                    primary = palette.brandGreen,
                    onPrimary = Color.White,
                    secondary = palette.teal,
                    background = palette.surface,
                    surface = palette.surface,
                    onBackground = palette.textPrimary,
                    onSurface = palette.textPrimary
                )
            } else {
                lightColorScheme(
                    primary = palette.brandGreen,
                    onPrimary = Color.White,
                    secondary = palette.teal,
                    background = Color.White,
                    surface = Color.White,
                    onBackground = palette.textPrimary,
                    onSurface = palette.textPrimary
                )
            },
            content = content
        )
    }
}

/**
 * Acceso de siempre a los colores: cada valor se lee de la paleta
 * activa, así que en oscuro valen los oscuros y en claro los claros.
 * Solo se puede leer dentro de un @Composable (todas las pantallas
 * lo son).
 */
object CrmColors {
    val HeaderGreen: Color @Composable get() = LocalCrmPalette.current.headerGreen
    val BrandGreen: Color @Composable get() = LocalCrmPalette.current.brandGreen
    val Teal: Color @Composable get() = LocalCrmPalette.current.teal
    val ChatBackground: Color @Composable get() = LocalCrmPalette.current.chatBackground
    val OutgoingBubble: Color @Composable get() = LocalCrmPalette.current.outgoingBubble
    val IncomingBubble: Color @Composable get() = LocalCrmPalette.current.incomingBubble
    val TextPrimary: Color @Composable get() = LocalCrmPalette.current.textPrimary
    val TextSecondary: Color @Composable get() = LocalCrmPalette.current.textSecondary
    val UnreadBadge: Color @Composable get() = LocalCrmPalette.current.unreadBadge
    val TicksBlue: Color @Composable get() = LocalCrmPalette.current.ticksBlue
    val TicksGrey: Color @Composable get() = LocalCrmPalette.current.ticksGrey
    val Divider: Color @Composable get() = LocalCrmPalette.current.divider
    val PlaceholderBg: Color @Composable get() = LocalCrmPalette.current.placeholderBg
    val Surface: Color @Composable get() = LocalCrmPalette.current.surface
    val SearchBackground: Color @Composable get() = LocalCrmPalette.current.searchBackground
    val InputBackground: Color @Composable get() = LocalCrmPalette.current.inputBackground
    val InputBarBackground: Color @Composable get() = LocalCrmPalette.current.inputBarBackground
    val DayChipBackground: Color @Composable get() = LocalCrmPalette.current.dayChipBackground
    val SelectedIndicator: Color @Composable get() = LocalCrmPalette.current.selectedIndicator
    val ErrorRed: Color @Composable get() = LocalCrmPalette.current.errorRed
}
