package app.entitled.launcher.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.entitled.launcher.data.model.WallpaperStyle

data class WallpaperPalette(
    val baseTop: Color,
    val baseBottom: Color,
    val orb1: Color,
    val orb2: Color,
    val orb3: Color,
    val swatchColors: List<Color>
)

fun paletteFor(style: WallpaperStyle): WallpaperPalette = when (style) {
    WallpaperStyle.HORIZON_BLUE -> WallpaperPalette(
        baseTop = Color(0xFF0E1526),
        baseBottom = Color(0xFF080B12),
        orb1 = Color(0xFF1D6CE0),
        orb2 = Color(0xFF4F3CC9),
        orb3 = Color(0xFF0C6E8C),
        swatchColors = listOf(Color(0xFF1D6CE0), Color(0xFF4F3CC9), Color(0xFF0E1526))
    )
    WallpaperStyle.GLACIER_FROST -> WallpaperPalette(
        baseTop = Color(0xFFDCEBFF),
        baseBottom = Color(0xFFB5D6FA),
        orb1 = Color(0xFFFFFFFF),
        orb2 = Color(0xFF84C1FF),
        orb3 = Color(0xFF9CB4FF),
        swatchColors = listOf(Color(0xFFEAF4FF), Color(0xFF8CC5FF), Color(0xFF9EB5FF))
    )
    WallpaperStyle.AURORA_SILK -> WallpaperPalette(
        baseTop = Color(0xFF0A1B24),
        baseBottom = Color(0xFF0B1020),
        orb1 = Color(0xFF14B8A6),
        orb2 = Color(0xFF6366F1),
        orb3 = Color(0xFF0EA5E9),
        swatchColors = listOf(Color(0xFF14B8A6), Color(0xFF6366F1), Color(0xFF0B1524))
    )
    WallpaperStyle.TWILIGHT_BLOOM -> WallpaperPalette(
        baseTop = Color(0xFF1F122B),
        baseBottom = Color(0xFF0D0A16),
        orb1 = Color(0xFFC026D3),
        orb2 = Color(0xFFF97316),
        orb3 = Color(0xFF4F46E5),
        swatchColors = listOf(Color(0xFFC026D3), Color(0xFFF97316), Color(0xFF1F122B))
    )
    WallpaperStyle.EMERALD_MIST -> WallpaperPalette(
        baseTop = Color(0xFF0A1D19),
        baseBottom = Color(0xFF071110),
        orb1 = Color(0xFF10B981),
        orb2 = Color(0xFF0284C7),
        orb3 = Color(0xFF0D9488),
        swatchColors = listOf(Color(0xFF10B981), Color(0xFF0284C7), Color(0xFF0A1D19))
    )
    WallpaperStyle.PURE_OBSIDIAN -> WallpaperPalette(
        baseTop = Color(0xFF14161B),
        baseBottom = Color(0xFF090A0D),
        orb1 = Color(0xFF2A303D),
        orb2 = Color(0xFF1F2430),
        orb3 = Color(0xFF252A36),
        swatchColors = listOf(Color(0xFF2D3340), Color(0xFF151820), Color(0xFF090A0D))
    )
    WallpaperStyle.QUEST_TRANSLUCENT -> WallpaperPalette(
        baseTop = Color(0xB80E121A),
        baseBottom = Color(0xCC0A0D14),
        orb1 = Color(0x4026589E),
        orb2 = Color(0x36362C6E),
        orb3 = Color(0x30144F63),
        swatchColors = listOf(Color(0xFF3E4C66), Color(0xFF1E2636), Color(0xFF0F141F))
    )
}

@Composable
fun SpatialWallpaperCanvas(
    style: WallpaperStyle,
    modifier: Modifier = Modifier
) {
    val palette = paletteFor(style)
    val animSpec = tween<Color>(durationMillis = 520)
    val baseTop by animateColorAsState(palette.baseTop, animSpec, label = "wpBaseTop")
    val baseBottom by animateColorAsState(palette.baseBottom, animSpec, label = "wpBaseBot")
    val orb1 by animateColorAsState(palette.orb1, animSpec, label = "wpOrb1")
    val orb2 by animateColorAsState(palette.orb2, animSpec, label = "wpOrb2")
    val orb3 by animateColorAsState(palette.orb3, animSpec, label = "wpOrb3")

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val baseBrush = Brush.verticalGradient(listOf(baseTop, baseBottom))
                val c1 = Offset(w * 0.16f, h * 0.10f)
                val r1 = w * 0.58f
                val b1 = Brush.radialGradient(listOf(orb1.copy(alpha = 0.52f), Color.Transparent), c1, r1)
                val c2 = Offset(w * 0.86f, h * 0.24f)
                val r2 = w * 0.54f
                val b2 = Brush.radialGradient(listOf(orb2.copy(alpha = 0.46f), Color.Transparent), c2, r2)
                val c3 = Offset(w * 0.46f, h * 0.94f)
                val r3 = w * 0.52f
                val b3 = Brush.radialGradient(listOf(orb3.copy(alpha = 0.36f), Color.Transparent), c3, r3)

                onDrawBehind {
                    drawRect(brush = baseBrush)
                    drawCircle(brush = b1, radius = r1, center = c1)
                    drawCircle(brush = b2, radius = r2, center = c2)
                    drawCircle(brush = b3, radius = r3, center = c3)
                }
            }
    )
}
