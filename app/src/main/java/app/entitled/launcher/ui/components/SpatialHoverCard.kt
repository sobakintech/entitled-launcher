package app.entitled.launcher.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.entitled.launcher.ui.theme.LocalGlassTokens
import kotlin.math.abs

private val CardShape = RoundedCornerShape(20.dp)
private val HoverSheenBrush = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.55f),
        Color.Transparent,
        Color.White.copy(alpha = 0.12f)
    )
)
private val HoveredBorderBrush = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.85f),
        Color.White.copy(alpha = 0.25f),
        Color.White.copy(alpha = 0.55f)
    )
)
private val IdleDarkBorderBrush = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.22f),
        Color.White.copy(alpha = 0.04f),
        Color.White.copy(alpha = 0.12f)
    )
)
private val IdleLightBorderBrush = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.65f),
        Color.White.copy(alpha = 0.04f),
        Color.White.copy(alpha = 0.35f)
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpatialHoverCard(
    label: String,
    aspectRatio: Float = 16f / 9.2f,
    showLabelAlways: Boolean = true,
    isStarred: Boolean = false,
    accentBorder: Color? = null,
    selectedDim: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onSecondaryClick: (() -> Unit)? = null,
    onHoverChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    hoverOverlay: @Composable BoxScope.(hoverAlpha: Float) -> Unit = {},
    persistentOverlay: @Composable BoxScope.() -> Unit = {},
    artwork: @Composable BoxScope.() -> Unit
) {
    val g = LocalGlassTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val currentOnSecondaryClick by rememberUpdatedState(onSecondaryClick)
    val currentOnHoverChange by rememberUpdatedState(onHoverChange)

    var isHovered by remember { mutableStateOf(false) }
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    var targetTiltX by remember { mutableFloatStateOf(0f) }
    var targetTiltY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        onDispose {
            if (isHovered) currentOnHoverChange(false)
        }
    }

    // Keep animation states un-delegated so reading .value inside graphicsLayer stays in the GPU draw phase (zero recompositions!)
    val scaleState = animateFloatAsState(
        targetValue = when {
            isPressed -> 0.97f
            isHovered -> 1.06f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "cardScale"
    )

    val rotXState = animateFloatAsState(
        targetValue = if (isHovered) targetTiltX else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rotX"
    )
    val rotYState = animateFloatAsState(
        targetValue = if (isHovered) targetTiltY else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rotY"
    )

    val hoverAlphaState = animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        animationSpec = tween(160),
        label = "hoverAlpha"
    )

    val labelAlphaState = animateFloatAsState(
        targetValue = if (showLabelAlways || isHovered) 1f else 0f,
        animationSpec = tween(150),
        label = "labelAlpha"
    )

    val borderBrush = remember(accentBorder, isHovered, g.isDark) {
        when {
            accentBorder != null -> Brush.linearGradient(
                listOf(accentBorder, accentBorder.copy(alpha = 0.45f))
            )
            isHovered -> HoveredBorderBrush
            g.isDark -> IdleDarkBorderBrush
            else -> IdleLightBorderBrush
        }
    }

    Column(
        modifier = modifier
            .zIndex(if (isHovered) 10f else 0f)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
                rotationX = rotXState.value
                rotationY = rotYState.value
                cameraDistance = 14f * density
                alpha = if (selectedDim) 0.55f else 1f
            }
            .onSizeChanged { cardSize = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> {
                                isHovered = true
                                currentOnHoverChange(true)
                            }
                            PointerEventType.Move -> {
                                if (!isHovered) {
                                    isHovered = true
                                    currentOnHoverChange(true)
                                }
                                val pos = event.changes.firstOrNull()?.position
                                if (pos != null && cardSize.width > 0 && cardSize.height > 0) {
                                    val nx = ((pos.x / cardSize.width) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                                    val ny = ((pos.y / cardSize.height) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                                    val newY = nx * 5.0f
                                    val newX = -ny * 5.0f
                                    // Deadzone prevents VR controller ray jitter from waking springs every frame
                                    if (abs(newY - targetTiltY) > 0.45f) targetTiltY = newY
                                    if (abs(newX - targetTiltX) > 0.45f) targetTiltX = newX
                                }
                            }
                            PointerEventType.Exit -> {
                                isHovered = false
                                targetTiltX = 0f
                                targetTiltY = 0f
                                currentOnHoverChange(false)
                            }
                            PointerEventType.Press -> {
                                if (event.buttons.isSecondaryPressed) {
                                    val cb = currentOnSecondaryClick
                                    if (cb != null) {
                                        event.changes.forEach { it.consume() }
                                        cb()
                                    }
                                }
                            }
                        }
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .shadow(
                    elevation = 8.dp,
                    shape = CardShape,
                    ambientColor = Color.Black.copy(alpha = 0.50f),
                    spotColor = Color.Black.copy(alpha = 0.60f)
                )
                .clip(CardShape)
                .border(if (isHovered || accentBorder != null) 1.5.dp else 1.dp, borderBrush, CardShape)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
        ) {
            artwork()

            if (isHovered) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = hoverAlphaState.value * 0.24f }
                        .background(HoverSheenBrush)
                )
            }

            persistentOverlay()
            if (isHovered) {
                hoverOverlay(hoverAlphaState.value)
            }
        }

        Spacer(Modifier.height(7.dp))

        Text(
            text = if (isStarred) "★ $label" else label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isHovered) FontWeight.SemiBold else FontWeight.Medium,
                shadow = if (g.isDark) Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f) else null
            ),
            color = if (isHovered) g.textPrimary else g.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .graphicsLayer { alpha = labelAlphaState.value }
        )
    }
}
