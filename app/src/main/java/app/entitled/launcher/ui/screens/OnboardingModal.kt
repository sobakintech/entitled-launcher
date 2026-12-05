package app.entitled.launcher.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.entitled.launcher.R
import app.entitled.launcher.ui.MainViewModel
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.HorizonGlassButton
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.liquidGlass

@Composable
fun OnboardingModal(
    viewModel: MainViewModel,
    onFinish: () -> Unit
) {
    val g = LocalGlassTokens.current
    val permissions by viewModel.permissions.collectAsState()
    val requiredGranted = permissions.allFilesAccess && permissions.installUnknownApps

    var step by remember { mutableIntStateOf(0) }

    LaunchedEffect(step) {
        if (step == 1) viewModel.refreshSystemState(force = true)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(30.dp))
                .background(g.modalFrost)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(g.specularTop, g.specularMid, g.specularBottom)),
                    shape = RoundedCornerShape(30.dp)
                )
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Centered 2-step progress indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(2) { idx ->
                        val active = idx == step
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 7.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "onbDotW"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (active) g.activePillBg else g.textMuted.copy(alpha = 0.4f),
                            animationSpec = tween(160),
                            label = "onbDotC"
                        )
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideIn = slideInHorizontally(tween(220)) { if (forward) it / 5 else -it / 5 }
                    val slideOut = slideOutHorizontally(tween(160)) { if (forward) -it / 5 else it / 5 }
                    (slideIn + fadeIn(tween(200))) togetherWith (slideOut + fadeOut(tween(130)))
                },
                label = "onboardingStep"
            ) { currentStep ->
                when (currentStep) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .shadow(16.dp, RoundedCornerShape(24.dp), ambientColor = HorizonColors.MetaBlue.copy(alpha = 0.45f))
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_art),
                                    contentDescription = "Entitled",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Welcome to Entitled",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = g.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Your spatial VR library and on-device sideloader for Meta Quest. Let's grant the required permissions to get started.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 420.dp)
                            )
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Grant permissions",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = g.textPrimary
                                )
                                Text(
                                    text = "Needed to download, extract, and install games directly on your headset.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = g.textSecondary
                                )
                            }

                            // Required permissions
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlass(shape = RoundedCornerShape(20.dp), strong = false)
                            ) {
                                OnboardingPermissionRow(
                                    title = "All files access",
                                    subtitle = "Extract game OBB data directly",
                                    granted = permissions.allFilesAccess,
                                    optional = false,
                                    onGrant = { viewModel.openAllFilesAccessSettings() }
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.75.dp,
                                    color = g.specularMid.copy(alpha = 0.7f)
                                )
                                OnboardingPermissionRow(
                                    title = "Install unknown apps",
                                    subtitle = "Finish APK installations",
                                    granted = permissions.installUnknownApps,
                                    optional = false,
                                    onGrant = { viewModel.openInstallUnknownAppsSettings() }
                                )
                            }

                            // Optional permissions
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Optional",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = g.textMuted,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(shape = RoundedCornerShape(20.dp), strong = false)
                                ) {
                                    OnboardingPermissionRow(
                                        title = "Playtime tracking",
                                        subtitle = "Show playtime badges and sort by recently played",
                                        granted = permissions.usageStatsAccess,
                                        optional = true,
                                        onGrant = { viewModel.openUsageStatsSettings() }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Equal-height footer buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step == 0) {
                    SpatialPrimaryPill(
                        label = "Get started",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        onClick = { step = 1 },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    HorizonGlassButton(
                        onClick = { step = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Back",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = g.textPrimary
                        )
                    }
                    SpatialPrimaryPill(
                        label = "Finish",
                        onClick = onFinish,
                        enabled = requiredGranted,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingPermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    optional: Boolean,
    onGrant: () -> Unit
) {
    val g = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = g.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = g.textMuted
            )
        }
        if (granted) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Granted",
                    tint = HorizonColors.StatusGreen,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Granted",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = HorizonColors.StatusGreen
                )
            }
        } else {
            OnboardingPill(
                label = "Grant",
                primary = !optional,
                onClick = onGrant
            )
        }
    }
}

@Composable
private fun OnboardingPill(
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(if (primary) g.activePillBg else g.baseFrost)
            .border(0.75.dp, if (primary) Color.Transparent else g.specularMid, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) g.activePillFg else g.textPrimary
        )
    }
}
