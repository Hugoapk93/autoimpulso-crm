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
 * de WhatsApp. Desde v2.6.3 el oscuro es el negro de verdad de
 * escritorio v35, sin tono azulado: fondo #000000 en todas las
 * secciones, tarjetas #0d0d0d apenas por encima, entradas y
 * burbujas entrantes #1a1a1a, cabeceras #111111 un paso mas
 * arriba, activo/bordes #262626, modales/editor #1c1c1c, texto
 * #f2f2f2, secundario #b3b3b3, tenue #999999, salientes #005C4B
 * y verde WhatsApp intacto. La pildora principal sigue negra con
 * iconos blancos y la del chat conserva su diseno confirmado.
 * El modo claro no se toca.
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
     * el color de fondo del Scaffold (oscuro #000000, claro blanco),
     * así que en las capturas de Hugo (Flujo, Preguntas, Agenda) las
     * tarjetas eran invisibles: todo se veía como una lista continua.
     * Oscuro v35: #0d0d0d apenas sobre el negro; claro: blanco
     * sobre el fondo global #f0f2f5.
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
    /** Borde de 1 dp de la píldora (oscuro #262626; en claro gris suave). */
    val floatingBarBorder: Color,
    /**
     * Píldora de escribir del chat (v2.5.8, capturas de Hugo de
     * WhatsApp real en claro): BLANCA en claro con iconos grises y
     * texto negro, #1a1a1a en oscuro v35. La grabación y su vista
     * previa usan la misma píldora.
     */
    val chatInputPillBackground: Color,
    val chatInputPillContent: Color,
    val chatInputPillPlaceholder: Color,
    /** Iconos de la caja de escribir (cara, clip, camara, rayito):
     * grises en claro y gris claro en oscuro, como WhatsApp real;
     * el texto escrito va en chatInputPillContent. */
    val chatInputPillIcon: Color,
    /**
     * Cabecera DEL CHAT (v2.5.8, capturas de Hugo de WhatsApp real
     * en claro): fondo blanco, nombre negro, subtitulo gris y
     * flecha negra. Solo el chat: la lista y las secciones siguen
     * con su cabecera verde de siempre (headerGreen). En oscuro,
     * fondo #111111 y nombre #f2f2f2 (v35, sin azulado).
     */
    val chatHeaderBackground: Color,
    val chatHeaderContent: Color,
    val chatHeaderSecondary: Color,
    /**
     * Botón redondo de enviar/micrófono (v2.5.8, como WhatsApp
     * real): círculo NEGRO con el icono BLANCO en claro, y el
     * inverso en oscuro.
     */
    val sendButtonBackground: Color,
    val sendButtonContent: Color,
    // v2.5.0 sistema v27 (styles.css lote v27): fondo global, verde
    // oscuro de iconos/botones, verde suave de cajas de icono y
    // encabezado de seccion (view-header: #f0f2f5 claro, #111111 oscuro v35).
    val globalBackground: Color,
    val primaryDark: Color,
    val primarySoft: Color,
    val sectionHeaderBackground: Color,
    // v2.5.2 tarjeta de flujo v27: cabecera --bg-secondary claro
    // #e9edef / oscuro v35 rgba(0,0,0,.28) sobre #0d0d0d = #090909;
    // chip --bg-input (claro #f3f4f4, oscuro #1a1a1a).
    val flowCardHeaderBackground: Color,
    val flowChipBackground: Color,
    // v2.5.3 interior del editor (modal v27): hoja --modal-bg
    // (#ffffff claro, #1c1c1c oscuro v35), X circular --hover-soft sobre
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
    // v2.5.8 claro como WhatsApp real: pildora BLANCA con iconos
    // grises y texto negro; boton redondo NEGRO con microfono o
    // avioncito BLANCO (antes pildora negra y boton blanco).
    chatInputPillBackground = Color(0xFFFFFFFF),
    chatInputPillContent = Color(0xFF111B21),
    chatInputPillPlaceholder = Color(0xFF667781),
    chatInputPillIcon = Color(0xFF54656F),
    chatHeaderBackground = Color(0xFFFFFFFF),
    chatHeaderContent = Color(0xFF111B21),
    chatHeaderSecondary = Color(0xFF54656F),
    sendButtonBackground = Color(0xFF000000),
    sendButtonContent = Color(0xFFFFFFFF),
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
    headerGreen = Color(0xFF111111),
    brandGreen = Color(0xFF00A884),
    teal = Color(0xFF00A884),
    chatBackground = Color(0xFF000000),
    outgoingBubble = Color(0xFF005C4B),
    incomingBubble = Color(0xFF1A1A1A),
    textPrimary = Color(0xFFF2F2F2),
    textSecondary = Color(0xFFB3B3B3),
    unreadBadge = Color(0xFF25D366),
    ticksBlue = Color(0xFF53BDEB),
    ticksGrey = Color(0xFF999999),
    divider = Color(0xFF262626),
    placeholderBg = Color(0xFF0D0D0D),
    surface = Color(0xFF000000),
    cardBackground = Color(0xFF0D0D0D),
    cardBorder = Color(0xFF262626),
    searchBackground = Color(0xFF1A1A1A),
    inputBackground = Color(0xFF1A1A1A),
    inputBarBackground = Color(0xFF000000),
    dayChipBackground = Color(0xFF1A1A1A),
    selectedIndicator = Color(0x29FFFFFF),
    errorRed = Color(0xFFF15C6D),
    floatingBarBackground = Color(0xFF000000),
    floatingBarContent = Color(0xFFFFFFFF),
    floatingBarBorder = Color(0xFF262626),
    // v2.6.3 (v35 escritorio): pildora de escribir #1a1a1a (la
    // entrada de escritorio), iconos gris claro, texto #f2f2f2 y
    // boton redondo blanco con el microfono/avioncito negro, el
    // inverso del claro. Diseno y tamano intactos.
    chatInputPillBackground = Color(0xFF1A1A1A),
    chatInputPillContent = Color(0xFFF2F2F2),
    chatInputPillPlaceholder = Color(0xFF999999),
    chatInputPillIcon = Color(0xFFB3B3B3),
    chatHeaderBackground = Color(0xFF111111),
    chatHeaderContent = Color(0xFFF2F2F2),
    chatHeaderSecondary = Color(0xFFB3B3B3),
    sendButtonBackground = Color(0xFFFFFFFF),
    sendButtonContent = Color(0xFF000000),
    globalBackground = Color(0xFF000000),
    primaryDark = Color(0xFF25D366),
    primarySoft = Color(0x2400A884),
    sectionHeaderBackground = Color(0xFF111111),
    flowCardHeaderBackground = Color(0xFF090909),
    flowChipBackground = Color(0xFF1A1A1A),
    editorSheetBackground = Color(0xFF1C1C1C),
    editorCloseBackground = Color(0xFF2C2C2C),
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
    // oscuro #111111 v35), no el verde distinto del tema Material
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
                    // Diálogos/modales Material en el gris de modal
                    // v35 (#1c1c1c), no negro sobre negro ni el
                    // gris morado por defecto de Material.
                    surface = palette.editorSheetBackground,
                    onBackground = palette.textPrimary,
                    onSurface = palette.textPrimary,
                    surfaceVariant = Color(0xFF262626),
                    onSurfaceVariant = palette.textSecondary,
                    outline = Color(0xFF262626),
                    outlineVariant = Color(0xFF262626),
                    secondaryContainer = Color(0xFF1A1A1A),
                    onSecondaryContainer = palette.textPrimary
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
    val ChatInputPillIcon: Color @Composable get() = LocalCrmPalette.current.chatInputPillIcon
    val ChatHeaderBackground: Color @Composable get() = LocalCrmPalette.current.chatHeaderBackground
    val ChatHeaderContent: Color @Composable get() = LocalCrmPalette.current.chatHeaderContent
    val ChatHeaderSecondary: Color @Composable get() = LocalCrmPalette.current.chatHeaderSecondary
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
