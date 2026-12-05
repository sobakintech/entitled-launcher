package app.entitled.launcher.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class GlassTokens(
    val isDark: Boolean,
    val baseFrost: Color,
    val strongFrost: Color,
    val modalFrost: Color,
    val highlightTop: Color,
    val highlightMid: Color,
    val highlightBottom: Color,
    val specularTop: Color,
    val specularMid: Color,
    val specularBottom: Color,
    val activePillBg: Color,
    val activePillFg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val DarkGlassTokens = GlassTokens(
    isDark = true,
    baseFrost = Color(0x78141A27),
    strongFrost = Color(0xA6192030),
    modalFrost = Color(0xE8171D2B),
    highlightTop = Color(0x2BFFFFFF),
    highlightMid = Color(0x10FFFFFF),
    highlightBottom = Color(0x18FFFFFF),
    specularTop = Color(0x5AFFFFFF),
    specularMid = Color(0x16FFFFFF),
    specularBottom = Color(0x30FFFFFF),
    activePillBg = Color(0xF5FFFFFF),
    activePillFg = Color(0xFF0C1220),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xC4FFFFFF),
    textMuted = Color(0x80FFFFFF)
)

val LightGlassTokens = GlassTokens(
    isDark = false,
    baseFrost = Color(0x72FFFFFF),
    strongFrost = Color(0x9EFFFFFF),
    modalFrost = Color(0xE8F3F7FD),
    highlightTop = Color(0x88FFFFFF),
    highlightMid = Color(0x38FFFFFF),
    highlightBottom = Color(0x4EFFFFFF),
    specularTop = Color(0xCCFFFFFF),
    specularMid = Color(0x40FFFFFF),
    specularBottom = Color(0x75FFFFFF),
    activePillBg = Color(0xE61F2633),
    activePillFg = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B)
)

val LocalGlassTokens = compositionLocalOf { DarkGlassTokens }

fun Modifier.optionalBlur(radius: Dp): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.dp) {
        this.blur(radius)
    } else {
        this
    }

@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    tint: Color? = null,
    borderWidth: Dp = 1.dp
): Modifier {
    val g = LocalGlassTokens.current
    val fillBrush = remember(g.isDark, strong, tint) {
        if (tint != null) {
            Brush.verticalGradient(
                listOf(
                    tint.copy(alpha = if (strong) 0.36f else 0.24f),
                    tint.copy(alpha = if (strong) 0.20f else 0.12f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(g.highlightTop, g.highlightMid, g.highlightBottom)
            )
        }
    }

    val rimBrush = remember(g.isDark) {
        Brush.linearGradient(
            colors = listOf(g.specularTop, g.specularMid, g.specularBottom)
        )
    }

    return this
        .clip(shape)
        .background(if (strong) g.strongFrost else g.baseFrost)
        .background(fillBrush)
        .border(borderWidth, rimBrush, shape)
}

@Composable
fun GlassContainer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    tint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(shape = shape, strong = strong, tint = tint),
        content = content
    )
}

@Composable
fun HorizonFilterPill(
    label: String,
    selected: Boolean,
    accent: Color? = null,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    val activeBg = accent ?: g.activePillBg
    val activeFg = when {
        accent == null -> g.activePillFg
        accent == HorizonColors.StatusAmber || accent == HorizonColors.StatusGreen -> Color(0xFF0A140B)
        else -> Color.White
    }

    val modifier = if (selected) {
        Modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(activeBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
    } else {
        Modifier
            .height(38.dp)
            .liquidGlass(shape = CircleShape, strong = false)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) activeFg else g.textSecondary
        )
    }
}

@Composable
fun HorizonPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = HorizonColors.MetaBlue,
    contentColor: Color = Color.White,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(42.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = Color.White.copy(alpha = 0.14f),
            disabledContentColor = LocalGlassTokens.current.textMuted
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
        content = content
    )
}

@Composable
fun HorizonGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .height(42.dp)
            .liquidGlass(shape = CircleShape, strong = true)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}

@Composable
fun GlassBadgePill(
    text: String,
    bg: Color,
    fg: Color = Color.White,
    borderColor: Color = Color.White.copy(alpha = 0.28f)
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, borderColor, CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}
