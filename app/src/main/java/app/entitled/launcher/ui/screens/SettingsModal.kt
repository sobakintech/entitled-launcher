package app.entitled.launcher.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.entitled.launcher.BuildConfig
import app.entitled.launcher.data.launcher.QuestPlatform
import app.entitled.launcher.data.model.WallpaperStyle
import app.entitled.launcher.data.network.SelfUpdateState
import app.entitled.launcher.ui.FormatUtils
import app.entitled.launcher.ui.MainViewModel
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.HorizonGlassButton
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.liquidGlass
import app.entitled.launcher.ui.theme.paletteFor

private enum class SettingsSection(
    val title: String,
    val icon: ImageVector
) {
    APPEARANCE("Appearance", Icons.Rounded.Palette),
    LIBRARY("Library", Icons.Rounded.GridView),
    SIDELOADING("Sideloading", Icons.Rounded.Download)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsModal(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val g = LocalGlassTokens.current
    val mirrorConfig by viewModel.mirrorConfig.collectAsState()
    val prefs by viewModel.launcherPrefs.collectAsState()
    val permissions by viewModel.permissions.collectAsState()
    val storage by viewModel.storage.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()
    val selfUpdateState by viewModel.selfUpdateState.collectAsState()

    val appLabelsByPkg = remember(installedApps, prefs.customLabels) {
        installedApps.associate { app ->
            app.packageName to (prefs.customLabels[app.packageName]?.takeIf { it.isNotBlank() } ?: app.label)
        }
    }

    var activeSection by remember { mutableStateOf(SettingsSection.APPEARANCE) }
    var channelInput by remember(mirrorConfig.telegramChannel) { mutableStateOf(mirrorConfig.telegramChannel) }
    var apiKeyInput by remember(mirrorConfig.apiKey) { mutableStateOf(mirrorConfig.apiKey) }
    var clientIdInput by remember(mirrorConfig.clientId) { mutableStateOf(mirrorConfig.clientId) }
    var buildSecretInput by remember(mirrorConfig.buildSecret) { mutableStateOf(mirrorConfig.buildSecret) }
    var showSecret by remember { mutableStateOf(false) }
    var showAdvancedMirror by remember { mutableStateOf(false) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var runTestAfterNotifGrant by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemState(force = true)
        if (granted && runTestAfterNotifGrant) {
            runTestAfterNotifGrant = false
            viewModel.testPowerDisconnectAlert()
        } else {
            runTestAfterNotifGrant = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.40f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxWidth(0.88f)
                .fillMaxHeight(0.84f)
                .clip(RoundedCornerShape(30.dp))
                .background(g.modalFrost)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(g.specularTop, g.specularMid, g.specularBottom)),
                    shape = RoundedCornerShape(30.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            // Left navigation sidebar
            Column(
                modifier = Modifier
                    .width(216.dp)
                    .fillMaxHeight()
                    .background(Color.Black.copy(alpha = if (g.isDark) 0.22f else 0.04f))
                    .padding(horizontal = 16.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = g.textPrimary
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.textMuted
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    SettingsSection.entries.forEach { section ->
                        SidebarNavItem(
                            title = section.title,
                            icon = section.icon,
                            selected = activeSection == section,
                            onClick = { activeSection = section }
                        )
                    }
                }

                // Subtle update check + device summary anchored at sidebar bottom
                val vrOs = QuestPlatform.getVrOsVersion()
                val osLine = if (QuestPlatform.isQuest()) "Horizon OS v$vrOs" else "Android ${Build.VERSION.RELEASE}"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val updateStatusText = when (val st = selfUpdateState) {
                        is SelfUpdateState.Available -> "Update ${st.release.tag}"
                        is SelfUpdateState.Downloading -> "Updating ${(st.progress * 100).toInt()}%"
                        is SelfUpdateState.Installing -> "Installing…"
                        SelfUpdateState.Checking -> "Checking…"
                        SelfUpdateState.UpToDate -> "Up to date"
                        is SelfUpdateState.Error -> "Check failed"
                        SelfUpdateState.Idle -> "Check for updates"
                    }
                    val updateAvailable = selfUpdateState is SelfUpdateState.Available
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (updateAvailable) HorizonColors.MetaBlue.copy(alpha = 0.22f) else g.baseFrost)
                            .border(
                                0.75.dp,
                                if (updateAvailable) HorizonColors.MetaBlueBright.copy(alpha = 0.6f) else g.specularMid,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(
                                enabled = selfUpdateState !is SelfUpdateState.Checking &&
                                    selfUpdateState !is SelfUpdateState.Downloading &&
                                    selfUpdateState !is SelfUpdateState.Installing
                            ) {
                                if (updateAvailable) viewModel.installSelfUpdate()
                                else viewModel.checkForAppUpdate(silent = false)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selfUpdateState is SelfUpdateState.UpToDate) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = HorizonColors.StatusGreen,
                                modifier = Modifier.size(15.dp)
                            )
                        } else if (updateAvailable) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(HorizonColors.MetaBlueBright)
                            )
                        }
                        Text(
                            text = updateStatusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (updateAvailable) FontWeight.SemiBold else FontWeight.Medium,
                            color = when {
                                updateAvailable -> Color.White
                                selfUpdateState is SelfUpdateState.UpToDate -> HorizonColors.StatusGreen
                                selfUpdateState is SelfUpdateState.Error -> HorizonColors.StatusRose
                                else -> g.textSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = osLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = g.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${FormatUtils.formatBytes(storage.availableBytes)} free",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.textMuted
                        )
                    }
                }
            }

            // Subtle vertical hairline divider
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(0.75.dp)
                    .background(g.specularMid)
            )

            // Right detail pane (no bottom padding on outer container so scroll runs cleanly to bottom edge)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 26.dp, end = 26.dp, top = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = activeSection.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = g.textPrimary
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .liquidGlass(shape = CircleShape, strong = false)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = g.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Compact frosted update banner when a newer GitHub release is available or downloading
                when (val st = selfUpdateState) {
                    is SelfUpdateState.Available,
                    is SelfUpdateState.Downloading,
                    is SelfUpdateState.Installing -> {
                        val rel = when (st) {
                            is SelfUpdateState.Available -> st.release
                            is SelfUpdateState.Downloading -> st.release
                            is SelfUpdateState.Installing -> st.release
                            else -> null
                        }
                        if (rel != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 14.dp)
                                    .liquidGlass(shape = RoundedCornerShape(18.dp), strong = false, tint = HorizonColors.MetaBlue)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when (st) {
                                                is SelfUpdateState.Downloading -> "Downloading ${rel.tag}…"
                                                is SelfUpdateState.Installing -> "Confirm system install prompt…"
                                                else -> "Update ${rel.tag} available"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = g.textPrimary
                                        )
                                        if (rel.apkSizeBytes > 0L) {
                                            Text(
                                                text = FormatUtils.formatBytes(rel.apkSizeBytes),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.textMuted
                                            )
                                        }
                                    }
                                    if (st is SelfUpdateState.Available) {
                                        SmallSettingsPill(
                                            label = "Update",
                                            primary = true,
                                            onClick = { viewModel.installSelfUpdate() }
                                        )
                                    }
                                }
                                if (st is SelfUpdateState.Downloading) {
                                    LinearProgressIndicator(
                                        progress = { st.progress.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape),
                                        color = HorizonColors.MetaBlueBright,
                                        trackColor = g.textMuted.copy(alpha = 0.22f)
                                    )
                                }
                            }
                        }
                    }
                    else -> Unit
                }

                AnimatedContent(
                    targetState = activeSection,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                    label = "settingsSectionContent",
                    modifier = Modifier.weight(1f)
                ) { section ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        when (section) {
                            SettingsSection.APPEARANCE -> {
                                SettingsGroup(title = "Glass theme") {
                                    SettingsRow(
                                        title = "Surface style",
                                        subtitle = "Choose dark or frosted light glass"
                                    ) {
                                        SegmentedChoiceBar(
                                            options = listOf("Dark" to true, "Light" to false),
                                            selected = prefs.darkGlass,
                                            onSelect = viewModel::setDarkGlass
                                        )
                                    }
                                }

                                SettingsGroup(title = "Wallpaper") {
                                    FlowRow(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        WallpaperStyle.entries.forEach { style ->
                                            val selected = prefs.wallpaperStyle == style
                                            val pal = paletteFor(style)
                                            val scale by animateFloatAsState(
                                                targetValue = if (selected) 1.08f else 1f,
                                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                                label = "swatchScale"
                                            )
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(74.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { viewModel.setWallpaperStyle(style) }
                                                    .padding(vertical = 4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(50.dp)
                                                        .graphicsLayer {
                                                            scaleX = scale
                                                            scaleY = scale
                                                        }
                                                        .clip(CircleShape)
                                                        .background(Brush.linearGradient(pal.swatchColors))
                                                        .border(
                                                            width = if (selected) 2.5.dp else 1.dp,
                                                            color = if (selected) HorizonColors.MetaBlueBright else Color.White.copy(alpha = 0.28f),
                                                            shape = CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = if (style == WallpaperStyle.GLACIER_FROST) Color(0xFF0F172A) else Color.White,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = style.displayName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (selected) g.textPrimary else g.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            SettingsSection.LIBRARY -> {
                                SettingsGroup(title = "Layout") {
                                    SettingsRow(
                                        title = "Columns",
                                        subtitle = "Apps per row"
                                    ) {
                                        SegmentedChoiceBar(
                                            options = listOf("3" to 3, "4" to 4, "5" to 5, "6" to 6),
                                            selected = prefs.gridColumns,
                                            onSelect = viewModel::updateGridColumns
                                        )
                                    }
                                    SettingsHairline()
                                    val spacingPreset = when {
                                        prefs.cardSpacingDp <= 14 -> 12
                                        prefs.cardSpacingDp <= 22 -> 18
                                        else -> 26
                                    }
                                    SettingsRow(
                                        title = "Spacing",
                                        subtitle = "Gap between tiles"
                                    ) {
                                        SegmentedChoiceBar(
                                            options = listOf("Tight" to 12, "Normal" to 18, "Airy" to 26),
                                            selected = spacingPreset,
                                            onSelect = viewModel::updateCardSpacing
                                        )
                                    }
                                }

                                SettingsGroup(title = "Cards") {
                                    SettingsToggleRow(
                                        title = "Landscape banners",
                                        subtitle = "Use 16:9 cover art where available",
                                        checked = prefs.useLandscapeBanners,
                                        onCheckedChange = viewModel::setUseLandscapeBanners
                                    )
                                    SettingsHairline()
                                    SettingsToggleRow(
                                        title = "Always show titles",
                                        subtitle = "Keep app names visible below tiles",
                                        checked = prefs.showLabelsAlways,
                                        onCheckedChange = viewModel::setShowLabelsAlways
                                    )
                                    SettingsHairline()
                                    SettingsToggleRow(
                                        title = "Source badges",
                                        subtitle = "Mark sideloaded and SideQuest apps",
                                        checked = prefs.showSourceBadges,
                                        onCheckedChange = viewModel::setShowSourceBadges
                                    )
                                    SettingsHairline()
                                    SettingsToggleRow(
                                        title = "System apps",
                                        subtitle = "Include preinstalled Horizon OS apps",
                                        checked = prefs.showSystemApps,
                                        onCheckedChange = viewModel::setShowSystemApps
                                    )
                                    SettingsHairline()
                                    SettingsRow(
                                        title = "Playtime tracking",
                                        subtitle = "Show playtime when hovering a game tile"
                                    ) {
                                        if (permissions.usageStatsAccess) {
                                            StatusDotLabel("Granted", HorizonColors.StatusGreen)
                                        } else {
                                            SmallSettingsPill(
                                                label = "Grant",
                                                primary = true,
                                                onClick = { viewModel.openUsageStatsSettings() }
                                            )
                                        }
                                    }
                                }

                                if (prefs.groups.isNotEmpty()) {
                                    SettingsGroup(title = "Groups") {
                                        prefs.groups.forEachIndexed { idx, grp ->
                                            if (idx > 0) SettingsHairline()
                                            SettingsRow(
                                                title = grp.name,
                                                subtitle = "${grp.packages.size} ${if (grp.packages.size == 1) "app" else "apps"}"
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .liquidGlass(shape = CircleShape, strong = false)
                                                        .clickable { viewModel.deleteGroup(grp.id) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete group",
                                                        tint = HorizonColors.StatusRose,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (prefs.hiddenPackages.isNotEmpty()) {
                                    SettingsGroup(title = "Hidden apps") {
                                        prefs.hiddenPackages.toList().forEachIndexed { idx, pkg ->
                                            if (idx > 0) SettingsHairline()
                                            SettingsRow(
                                                title = appLabelsByPkg[pkg] ?: pkg,
                                                subtitle = if (appLabelsByPkg.containsKey(pkg)) pkg else null
                                            ) {
                                                SmallSettingsPill(
                                                    label = "Unhide",
                                                    onClick = { viewModel.toggleHidden(pkg) }
                                                )
                                            }
                                        }
                                    }
                                }

                                SettingsGroup(title = "Startup") {
                                    SettingsToggleRow(
                                        title = "Launch on boot",
                                        subtitle = "Open automatically when headset starts",
                                        checked = prefs.launchOnBoot,
                                        onCheckedChange = viewModel::setLaunchOnBoot
                                    )
                                }

                                SettingsGroup(title = "Power alerts") {
                                    SettingsToggleRow(
                                        title = "Charger disconnect alert",
                                        subtitle = "Notify when a power bank or cable stops charging (works in VR)",
                                        checked = prefs.powerDisconnectAlert,
                                        onCheckedChange = { enabled ->
                                            viewModel.setPowerDisconnectAlert(enabled)
                                            if (enabled && !permissions.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                    )
                                    if (prefs.powerDisconnectAlert) {
                                        if (!permissions.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            SettingsHairline()
                                            SettingsRow(
                                                title = "Notification permission",
                                                subtitle = "Required to display VR notification banners"
                                            ) {
                                                SmallSettingsPill(
                                                    label = "Allow",
                                                    primary = true,
                                                    onClick = {
                                                        runTestAfterNotifGrant = false
                                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                )
                                            }
                                        }
                                        SettingsHairline()
                                        SettingsToggleRow(
                                            title = "Play chime while awake",
                                            subtitle = "Soft descending chime when power drops while wearing headset",
                                            checked = prefs.powerDisconnectSound,
                                            onCheckedChange = viewModel::setPowerDisconnectSound
                                        )
                                        SettingsHairline()
                                        SettingsRow(
                                            title = "Test alert",
                                            subtitle = "Preview the notification and chime right now"
                                        ) {
                                            SmallSettingsPill(
                                                label = "Test",
                                                onClick = {
                                                    if (!permissions.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                        runTestAfterNotifGrant = true
                                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    } else {
                                                        viewModel.testPowerDisconnectAlert()
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            SettingsSection.SIDELOADING -> {
                                SettingsGroup(title = "Catalog mirror") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (mirrorConfig.isConfigured) HorizonColors.StatusGreen
                                                    else HorizonColors.StatusAmber
                                                )
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = if (mirrorConfig.isConfigured) {
                                                    mirrorConfig.baseUri.removePrefix("https://").trimEnd('/')
                                                } else {
                                                    "No mirror configured"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = g.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (mirrorConfig.isConfigured) {
                                                    "Synced ${FormatUtils.formatTimestamp(mirrorConfig.lastSyncedEpochMs)}"
                                                } else {
                                                    "Sync from Telegram or import JSON"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.textMuted
                                            )
                                        }
                                        SmallSettingsPill(
                                            label = "Sync",
                                            primary = true,
                                            onClick = { viewModel.syncFromTelegram(forceMetaDownload = false) }
                                        )
                                    }
                                    SettingsHairline()
                                    SettingsRow(
                                        title = "Manual config",
                                        subtitle = "Paste public mirror JSON directly"
                                    ) {
                                        SmallSettingsPill(
                                            label = "Import JSON",
                                            onClick = { showPasteJsonDialog = true }
                                        )
                                    }
                                    SettingsHairline()
                                    SettingsToggleRow(
                                        title = "Auto-sync on launch",
                                        subtitle = "Check Telegram for mirror updates on start",
                                        checked = prefs.autoFetchTelegramOnStart,
                                        onCheckedChange = viewModel::setAutoFetchTelegramOnStart
                                    )
                                }

                                SettingsGroup(title = "Permissions") {
                                    SettingsRow(
                                        title = "All files access",
                                        subtitle = "Required to place OBB data directly"
                                    ) {
                                        if (permissions.allFilesAccess) {
                                            StatusDotLabel("Granted", HorizonColors.StatusGreen)
                                        } else {
                                            SmallSettingsPill(
                                                label = "Grant",
                                                primary = true,
                                                onClick = { viewModel.openAllFilesAccessSettings() }
                                            )
                                        }
                                    }
                                    SettingsHairline()
                                    SettingsRow(
                                        title = "Install unknown apps",
                                        subtitle = "Required to finish game installations"
                                    ) {
                                        if (permissions.installUnknownApps) {
                                            StatusDotLabel("Granted", HorizonColors.StatusGreen)
                                        } else {
                                            SmallSettingsPill(
                                                label = "Grant",
                                                primary = true,
                                                onClick = { viewModel.openInstallUnknownAppsSettings() }
                                            )
                                        }
                                    }
                                }

                                // Collapsible advanced mirror settings
                                val chevronRotation by animateFloatAsState(
                                    targetValue = if (showAdvancedMirror) 180f else 0f,
                                    animationSpec = tween(180),
                                    label = "advChevron"
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(shape = RoundedCornerShape(20.dp), strong = false)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showAdvancedMirror = !showAdvancedMirror }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Advanced",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = g.textPrimary
                                        )
                                        Icon(
                                            Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = g.textSecondary,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .rotate(chevronRotation)
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = showAdvancedMirror,
                                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                        exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            SettingsHairline(horizontalPadding = 0.dp)
                                            Spacer(Modifier.height(2.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                OutlinedTextField(
                                                    value = channelInput,
                                                    onValueChange = { channelInput = it },
                                                    label = { Text("Channel") },
                                                    prefix = { Text("@") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = apiKeyInput,
                                                    onValueChange = { apiKeyInput = it },
                                                    label = { Text("API key") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                                                    trailingIcon = {
                                                        IconButton(onClick = { showSecret = !showSecret }) {
                                                            Icon(
                                                                if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                                contentDescription = "Toggle visibility"
                                                            )
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1.8f)
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                OutlinedTextField(
                                                    value = clientIdInput,
                                                    onValueChange = { clientIdInput = it },
                                                    label = { Text("Client ID (optional)") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = buildSecretInput,
                                                    onValueChange = { buildSecretInput = it },
                                                    label = { Text("Build secret (optional)") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                SmallSettingsPill(
                                                    label = "Force reload catalog",
                                                    onClick = {
                                                        if (mirrorConfig.isConfigured) {
                                                            viewModel.refreshCatalogOnly(forceDownload = true)
                                                        }
                                                    }
                                                )
                                                SmallSettingsPill(
                                                    label = "Save",
                                                    primary = true,
                                                    onClick = {
                                                        viewModel.updateMirrorSettings(
                                                            channelInput,
                                                            apiKeyInput,
                                                            clientIdInput,
                                                            buildSecretInput
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(26.dp))
                    }
                }
            }
        }
    }

    // Animated floating frosted Paste JSON overlay (matches Rename / Create Group modals)
    AnimatedVisibility(
        visible = showPasteJsonDialog,
        enter = fadeIn(tween(180)) + scaleIn(
            initialScale = 0.90f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f)
    ) {
        PasteServerJsonOverlay(
            onDismiss = { showPasteJsonDialog = false },
            onImport = { raw ->
                showPasteJsonDialog = false
                viewModel.importPublicJson(raw)
            }
        )
    }
}

@Composable
private fun SidebarNavItem(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    val bg by animateColorAsState(
        targetValue = if (selected) g.activePillBg else Color.Transparent,
        animationSpec = tween(160),
        label = "navBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) g.activePillFg else g.textSecondary,
        animationSpec = tween(160),
        label = "navFg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    val g = LocalGlassTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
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
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    trailing: @Composable () -> Unit
) {
    val g = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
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
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = g.textMuted
                )
            }
        }
        trailing()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val g = LocalGlassTokens.current
    SettingsRow(title = title, subtitle = subtitle) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = HorizonColors.MetaBlue,
                uncheckedThumbColor = g.textSecondary,
                uncheckedTrackColor = g.baseFrost,
                uncheckedBorderColor = g.specularMid
            )
        )
    }
}

@Composable
private fun SettingsHairline(horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp) {
    val g = LocalGlassTokens.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = horizontalPadding),
        thickness = 0.75.dp,
        color = g.specularMid.copy(alpha = 0.7f)
    )
}

@Composable
private fun <T> SegmentedChoiceBar(
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val g = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .height(36.dp)
            .liquidGlass(shape = CircleShape, strong = false)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (label, value) ->
            val isSelected = selected == value
            val bg by animateColorAsState(
                targetValue = if (isSelected) g.activePillBg else Color.Transparent,
                animationSpec = tween(150),
                label = "segBg"
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) g.activePillFg else g.textSecondary,
                animationSpec = tween(150),
                label = "segFg"
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SettingsChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    val bg by animateColorAsState(
        targetValue = if (selected) g.activePillBg else g.baseFrost,
        animationSpec = tween(150),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) g.activePillFg else g.textSecondary,
        animationSpec = tween(150),
        label = "chipFg"
    )
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, if (selected) Color.Transparent else g.specularMid, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg
        )
    }
}

@Composable
private fun SmallSettingsPill(
    label: String,
    primary: Boolean = false,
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

@Composable
private fun StatusDotLabel(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = color
        )
    }
}

@Composable
internal fun PasteServerJsonOverlay(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    val g = LocalGlassTokens.current
    var raw by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth(0.76f)
                .clip(RoundedCornerShape(28.dp))
                .background(g.modalFrost)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(g.specularTop, g.specularMid, g.specularBottom)),
                    shape = RoundedCornerShape(28.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Paste server JSON",
                style = MaterialTheme.typography.titleLarge,
                color = g.textPrimary
            )
            OutlinedTextField(
                value = raw,
                onValueChange = { raw = it },
                placeholder = { Text("{\"baseUri\": \"https://...\", \"password\": \"...\"}", color = g.textMuted) },
                minLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizonGlassButton(onClick = onDismiss, modifier = Modifier.height(44.dp)) {
                    Text("Cancel", color = g.textSecondary)
                }
                Spacer(Modifier.width(10.dp))
                SpatialPrimaryPill(
                    label = "Import & sync",
                    onClick = { onImport(raw) },
                    enabled = raw.isNotBlank(),
                    pillHeight = 44.dp
                )
            }
        }
    }
}
