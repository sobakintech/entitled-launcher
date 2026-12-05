package app.entitled.launcher.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.liquidGlass

@Composable
fun GlassShimmerTile(
    aspectRatio: Float = 16f / 9.2f,
    showLabelPlaceholder: Boolean = true,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerShift"
    )

    val base = if (g.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.45f)
    val highlight = if (g.isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.85f)

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shift * 600f - 260f, 0f),
        end = Offset(shift * 600f + 260f, 220f)
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clip(RoundedCornerShape(20.dp))
                .background(shimmerBrush)
                .border(1.dp, g.specularMid, RoundedCornerShape(20.dp))
        )
        if (showLabelPlaceholder) {
            Spacer(Modifier.height(9.dp))
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(11.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
        }
    }
}

@Composable
fun GlassShimmerGrid(
    columns: Int,
    spacingDp: Int,
    statusLabel: String,
    aspectRatio: Float = 16f / 9.2f
) {
    val g = LocalGlassTokens.current
    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            verticalArrangement = Arrangement.spacedBy(spacingDp.dp),
            horizontalArrangement = Arrangement.spacedBy(spacingDp.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize()
        ) {
            items(columns * 3) {
                GlassShimmerTile(aspectRatio = aspectRatio)
            }
        }

        // Centered frosted glass loading pill floating gently over the shimmer grid
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .liquidGlass(shape = CircleShape, strong = true)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.2.dp,
                color = HorizonColors.MetaBlueBright
            )
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.titleMedium,
                color = g.textPrimary
            )
        }
    }
}

@Composable
fun FloatingStatusPill(
    text: String,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    Row(
        modifier = modifier
            .liquidGlass(shape = CircleShape, strong = true)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(15.dp),
            strokeWidth = 2.dp,
            color = HorizonColors.MetaBlueBright
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = g.textPrimary
        )
    }
}
