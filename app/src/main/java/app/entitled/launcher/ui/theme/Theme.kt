package app.entitled.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Meta Horizon OS Spatial Liquid-Glass palette.
 * Translucent frosted white layers + Horizon Blue interactive accent + soft specular rims.
 */
object HorizonColors {
    val BackdropBase = Color(0xFF0E1118)
    val BackdropGlowBlue = Color(0xFF15428A)
    val BackdropGlowIndigo = Color(0xFF28205C)
    val BackdropGlowTeal = Color(0xFF0C3B4E)

    val MetaBlue = Color(0xFF0A84FF)
    val MetaBlueBright = Color(0xFF389BFF)
    val MetaBlueSoft = Color(0x330A84FF)

    val GlassFillTop = Color(0x26FFFFFF)
    val GlassFillMid = Color(0x14FFFFFF)
    val GlassFillBottom = Color(0x1BFFFFFF)
    val GlassFillStrong = Color(0x30FFFFFF)
    val GlassPanelDark = Color(0xCC181D29)
    val GlassDialogSurface = Color(0xEB1A202E)

    val SpecularTop = Color(0x52FFFFFF)
    val SpecularMid = Color(0x14FFFFFF)
    val SpecularBottom = Color(0x2EFFFFFF)

    val ActivePillFill = Color(0xF0FFFFFF)
    val ActivePillText = Color(0xFF0B101B)

    val StatusGreen = Color(0xFF32D74B)
    val StatusAmber = Color(0xFFFFD60A)
    val StatusRose = Color(0xFFFF453A)
    val StatusIndigo = Color(0xFF7D7AFF)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xB8FFFFFF)
    val TextMuted = Color(0x78FFFFFF)
}

private val HorizonDarkColorScheme = darkColorScheme(
    primary = HorizonColors.MetaBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF13335C),
    onPrimaryContainer = Color(0xFFD6EBFF),
    secondary = HorizonColors.StatusIndigo,
    onSecondary = Color.White,
    tertiary = HorizonColors.StatusGreen,
    onTertiary = Color(0xFF04200C),
    background = HorizonColors.BackdropBase,
    onBackground = HorizonColors.TextPrimary,
    surface = Color(0xFF171C28),
    onSurface = HorizonColors.TextPrimary,
    surfaceVariant = Color(0xFF22293B),
    onSurfaceVariant = HorizonColors.TextSecondary,
    outline = Color(0x33FFFFFF),
    error = HorizonColors.StatusRose,
    onError = Color.White
)

private val HorizonTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun EntitledTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HorizonDarkColorScheme,
        typography = HorizonTypography,
        content = content
    )
}
