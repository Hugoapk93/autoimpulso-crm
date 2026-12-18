package com.hugo.whatsappcrm

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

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
     * Fondo de la píldora flotante de navegación (v2.4.6, pedido de
     * Hugo): NEGRO #000000 en los dos temas, con los iconos en
     * blanco (ver BottomBarIcons.kt). En claro se distingue del
     * fondo blanco por contraste, como la píldora de Instagram.
     */
    val floatingBarBackground: Color,
    val floatingBarContent: Color,
    /** Borde de 1 dp de la píldora (oscuro #2A3942; en claro no se ve). */
    val floatingBarBorder: Color,
    /**
     * Píldora de escribir del chat (v2.4.8, pedido de Hugo con
     * video de WhatsApp real): NEGRA #000000 con los iconos y el
     * texto en BLANCO y el placeholder "Mensaje" en gris claro,
     * en los dos temas (en claro se distingue del fondo claro por
     * contraste, como la píldora de navegación). La grabación y su
     * vista previa usan la misma píldora negra.
     */
    val chatInputPillBackground: Color,
    val chatInputPillContent: Color,
    val chatInputPillPlaceholder: Color,
    /**
     * Botón redondo de enviar/micrófono (v2.4.8, como WhatsApp):
     * círculo BLANCO con el avioncito o el micrófono en NEGRO, en
     * los dos temas.
     */
    val sendButtonBackground: Color,
    val sendButtonContent: Color,
    // v2.5.0 sistema v27 (styles.css lote v27): fondo global, verde
    // oscuro de iconos/botones, verde suave de cajas de icono y
    // encabezado de seccion (view-header: #f0f2f5 claro, #202c33 oscuro).
    val globalBackground: Color,
    val primaryDark: Color,
    val primarySoft: Color,
    val sectionHeaderBackground: Color,
    // v2.5.2 tarjeta de flujo v27: cabecera --bg-secondary claro
    // #e9edef / oscuro rgba(0,0,0,.28) sobre #111b21 = #0c1216;
    // chip --hover-soft sobre la tarjeta (claro #f3f4f4, oscuro #1e282d).
    val flowCardHeaderBackground: Color,
    val flowChipBackground: Color,
    // v2.5.3 interior del editor (modal v27): hoja --modal-bg
    // (#ffffff claro, #233138 oscuro), X circular --hover-soft sobre
    // la hoja, y rojo de la basura --danger/--danger-soft.
    val editorSheetBackground: Color,
    val editorCloseBackground: Color,
    val danger: Color,
    val dangerSoft: Color,
    /** Tema oscuro activo (para garabatos de la burbuja). */
    val isDarkTheme: Boolean,
    // La lista del rayito (v2.4.9) vive DENTRO de la píldora de
    // escribir crecida: usa su mismo fondo negro, sin color propio.
)

val LightPalette = CrmPalette(
    headerGreen = Color(0xFF075E54),
    brandGreen = Color(0xFF00A884),
    teal = Color(0xFF128C7E),
    chatBackground = Color(0xFFEFEAE2),
    outgoingBubble = Color(0xFFD9FDD3),
    incomingBubble = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF111B21),
    textSecondary = Color(0xFF54656F),
    unreadBadge = Color(0xFF25D366),
    ticksBlue = Color(0xFF53BDEB),
    ticksGrey = Color(0xFF8696A0),
    divider = Color(0xFFE9EDEF),
    placeholderBg = Color(0xFFF0F2F5),
    surface = Color(0xFFFFFFFF),
    cardBackground = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE3E7EA),
    searchBackground = Color(0xFFF0F2F5),
    inputBackground = Color(0xFFFFFFFF),
    inputBarBackground = Color(0xFFF0F2F5),
    dayChipBackground = Color(0xFFFFFFFF),
    selectedIndicator = Color(0xFFF0F2F5),
    errorRed = Color(0xFFB00020),
    floatingBarBackground = Color(0xFFFFFFFF),
    floatingBarContent = Color(0xFF000000),
    floatingBarBorder = Color(0xFFE3E7EA),
    chatInputPillBackground = Color(0xFF000000),
    chatInputPillContent = Color(0xFFFFFFFF),
    chatInputPillPlaceholder = Color(0xFF8696A0),
    sendButtonBackground = Color(0xFFFFFFFF),
    sendButtonContent = Color(0xFF000000),
    globalBackground = Color(0xFFF0F2F5),
    primaryDark = Color(0xFF008069),
    primarySoft = Color(0x1A00A884),
    sectionHeaderBackground = Color(0xFFF0F2F5),
    flowCardHeaderBackground = Color(0xFFE9EDEF),
    flowChipBackground = Color(0xFFF3F4F4),
    editorSheetBackground = Color(0xFFFFFFFF),
    editorCloseBackground = Color(0xFFF2F3F4),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0x14EF4444),
    isDarkTheme = false
)

val DarkPalette = CrmPalette(
    headerGreen = Color(0xFF0B141A),
    brandGreen = Color(0xFF00A884),
    teal = Color(0xFF00A884),
    chatBackground = Color(0xFF0B141A),
    outgoingBubble = Color(0xFF005C4B),
    incomingBubble = Color(0xFF202C33),
    textPrimary = Color(0xFFE9EDEF),
    textSecondary = Color(0xFFAEBAC1),
    unreadBadge = Color(0xFF25D366),
    ticksBlue = Color(0xFF53BDEB),
    ticksGrey = Color(0xFF8696A0),
    divider = Color(0xFF222D34),
    placeholderBg = Color(0xFF0B141A),
    surface = Color(0xFF0B141A),
    cardBackground = Color(0xFF111B21),
    cardBorder = Color(0xFF2A3942),
    searchBackground = Color(0xFF1F2C34),
    inputBackground = Color(0xFF1F2C34),
    inputBarBackground = Color(0xFF0B141A),
    dayChipBackground = Color(0xFF182229),
    selectedIndicator = Color(0x29FFFFFF),
    errorRed = Color(0xFFF15C6D),
    floatingBarBackground = Color(0xFF000000),
    floatingBarContent = Color(0xFFFFFFFF),
    floatingBarBorder = Color(0xFF2A3942),
    chatInputPillBackground = Color(0xFF000000),
    chatInputPillContent = Color(0xFFFFFFFF),
    chatInputPillPlaceholder = Color(0xFF8696A0),
    sendButtonBackground = Color(0xFFFFFFFF),
    sendButtonContent = Color(0xFF000000),
    globalBackground = Color(0xFF0B141A),
    primaryDark = Color(0xFF25D366),
    primarySoft = Color(0x2400A884),
    sectionHeaderBackground = Color(0xFF202C33),
    flowCardHeaderBackground = Color(0xFF0C1216),
    flowChipBackground = Color(0xFF1E282D),
    editorSheetBackground = Color(0xFF233138),
    editorCloseBackground = Color(0xFF2D3A42),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0x14EF4444),
    isDarkTheme = true
)

val LocalCrmPalette = staticCompositionLocalOf { LightPalette }

/** Tema de la app: paleta + MaterialTheme según el modo del teléfono. */
@Composable
fun CrmTheme(themeMode: String = BotSections.THEME_SISTEMA, content: @Composable () -> Unit) {
    // v2.5.1: Modo Oscuro de Configuración (sistema/claro/oscuro);
    // por defecto sigue al teléfono, como hasta la v2.5.0.
    val dark = BotSections.resolveDarkTheme(themeMode, isSystemInDarkTheme())
    val palette = if (dark) DarkPalette else LightPalette
    // Barra de estado (v2.4.14, pedido de Hugo): del mismo color
    // que la cabecera de la app en cada tema (claro #075E54,
    // oscuro #0B141A), no el verde distinto del tema Material
    // por defecto que se veía en sus capturas. La cabecera es
    // oscura en los dos temas, así que los iconos de la barra
    // (hora, batería) van claros y legibles en ambos: se quita
    // LIGHT_STATUS_BAR si algún tema lo hubiera puesto.
    val view = LocalView.current
    val context = LocalContext.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = statusBarColorArgb(dark)
        // v2.5.5: barra de gestos transparente como Instagram:
        // sin franja solida, el contenido pasa detras y el
        // indicador se ve sobre el contenido.
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        var flags = window.decorView.systemUiVisibility
        flags = if (statusBarLightIcons(dark)) {
            flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        } else {
            flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        }
        @Suppress("DEPRECATION")
        flags = if (dark) {
            flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        } else {
            flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = flags
    }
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
            // v2.5.0: radios v27 (9/12/16/20); los botones Material
            // toman la forma grande redondeada, como la pildora
            // 999px de escritorio.
            shapes = Shapes(
                extraSmall = RoundedCornerShape(9.dp),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(20.dp),
                extraLarge = RoundedCornerShape(28.dp)
            ),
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
    val FloatingBarContent: Color @Composable get() = LocalCrmPalette.current.floatingBarContent
    val FloatingBarBorder: Color @Composable get() = LocalCrmPalette.current.floatingBarBorder
    val ChatInputPillBackground: Color @Composable get() = LocalCrmPalette.current.chatInputPillBackground
    val ChatInputPillContent: Color @Composable get() = LocalCrmPalette.current.chatInputPillContent
    val ChatInputPillPlaceholder: Color @Composable get() = LocalCrmPalette.current.chatInputPillPlaceholder
    val SendButtonBackground: Color @Composable get() = LocalCrmPalette.current.sendButtonBackground
    val SendButtonContent: Color @Composable get() = LocalCrmPalette.current.sendButtonContent
    val GlobalBackground: Color @Composable get() = LocalCrmPalette.current.globalBackground
    val PrimaryDark: Color @Composable get() = LocalCrmPalette.current.primaryDark
    val PrimarySoft: Color @Composable get() = LocalCrmPalette.current.primarySoft
    val SectionHeaderBackground: Color @Composable get() = LocalCrmPalette.current.sectionHeaderBackground
    val FlowCardHeaderBackground: Color @Composable get() = LocalCrmPalette.current.flowCardHeaderBackground
    val FlowChipBackground: Color @Composable get() = LocalCrmPalette.current.flowChipBackground
    val EditorSheetBackground: Color @Composable get() = LocalCrmPalette.current.editorSheetBackground
    val EditorCloseBackground: Color @Composable get() = LocalCrmPalette.current.editorCloseBackground
    val Danger: Color @Composable get() = LocalCrmPalette.current.danger
    val DangerSoft: Color @Composable get() = LocalCrmPalette.current.dangerSoft
    val IsDarkTheme: Boolean @Composable get() = LocalCrmPalette.current.isDarkTheme
}
