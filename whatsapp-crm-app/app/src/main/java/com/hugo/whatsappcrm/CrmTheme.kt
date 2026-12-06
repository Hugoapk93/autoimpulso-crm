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
 * de WhatsApp, medidos en la captura real (v2.4.4): fondo #0B141A,
 * cabecera #0B141A (igual que el fondo, como en la captura),
 * entrantes #1F2C34, salientes #005C4B, texto #E9EDEF, secundario
 * #8696A0, búsqueda #23282C (antes #2A3942). En oscuro ya no queda
 * azul marino (#111B21 / #1F2C34) en los fondos: el fondo de
 * pantalla es negro #0B141A en toda la app y las superficies
 * elevadas (burbujas entrantes, tarjetas, campo de texto del chat,
 * píldora flotante) siguen en #1F2C34, como en WhatsApp real, para
 * distinguirse del fondo.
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
    /**
     * Tarjeta de sección (v2.2.1): color PROPIO, distinto del fondo de
     * la pantalla. Antes la tarjeta usaba `surface`, que es EXACTAMENTE
     * el color de fondo del Scaffold (oscuro #0B141A, claro blanco),
     * así que en las capturas de Hugo (Flujo, Preguntas, Agenda) las
     * tarjetas eran invisibles: todo se veía como una lista continua.
     * Oscuro: #1F2C34 (el gris verdoso de las burbujas entrantes de
     * WhatsApp); claro: #F0F2F5 sobre fondo blanco.
     */
    val cardBackground: Color,
    /** Borde de 1 dp de la tarjeta, para separarla aunque el color
     * se parezca al fondo en algún teléfono. */
    val cardBorder: Color,
    val searchBackground: Color,
    val inputBackground: Color,
    val inputBarBackground: Color,
    val dayChipBackground: Color,
    val selectedIndicator: Color,
    val errorRed: Color,
    /**
     * Fondo de la píldora flotante de navegación (v2.4.2, como la de
     * Instagram: oscura en los dos temas, como la píldora negra de la
     * captura). Oscuro: #1F2C34 (el gris verdoso de WhatsApp);
     * claro: #111B21 (casi negro, como la píldora de Instagram).
     */
    val floatingBarBackground: Color,
    /** Borde de 1 dp de la píldora (oscuro #2A3942; en claro no se ve). */
    val floatingBarBorder: Color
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
    cardBackground = Color(0xFFF0F2F5),
    cardBorder = Color(0xFFD9DEE3),
    searchBackground = Color(0xFFF0F2F5),
    inputBackground = Color(0xFFFFFFFF),
    inputBarBackground = Color(0xFFF0F2F5),
    dayChipBackground = Color(0xFFFFFFFF),
    selectedIndicator = Color(0xFFE6F4F1),
    errorRed = Color(0xFFB00020),
    floatingBarBackground = Color(0xFF111B21),
    floatingBarBorder = Color.Transparent
)

val DarkPalette = CrmPalette(
    headerGreen = Color(0xFF0B141A),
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
    placeholderBg = Color(0xFF0B141A),
    surface = Color(0xFF0B141A),
    cardBackground = Color(0xFF1F2C34),
    cardBorder = Color(0xFF2A3942),
    searchBackground = Color(0xFF23282C),
    inputBackground = Color(0xFF1F2C34),
    inputBarBackground = Color(0xFF0B141A),
    dayChipBackground = Color(0xFF182229),
    selectedIndicator = Color(0xFF1F3D36),
    errorRed = Color(0xFFF15C6D),
    floatingBarBackground = Color(0xFF1F2C34),
    floatingBarBorder = Color(0xFF2A3942)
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
    val CardBackground: Color @Composable get() = LocalCrmPalette.current.cardBackground
    val CardBorder: Color @Composable get() = LocalCrmPalette.current.cardBorder
    val SearchBackground: Color @Composable get() = LocalCrmPalette.current.searchBackground
    val InputBackground: Color @Composable get() = LocalCrmPalette.current.inputBackground
    val InputBarBackground: Color @Composable get() = LocalCrmPalette.current.inputBarBackground
    val DayChipBackground: Color @Composable get() = LocalCrmPalette.current.dayChipBackground
    val SelectedIndicator: Color @Composable get() = LocalCrmPalette.current.selectedIndicator
    val ErrorRed: Color @Composable get() = LocalCrmPalette.current.errorRed
    val FloatingBarBackground: Color @Composable get() = LocalCrmPalette.current.floatingBarBackground
    val FloatingBarBorder: Color @Composable get() = LocalCrmPalette.current.floatingBarBorder
}
