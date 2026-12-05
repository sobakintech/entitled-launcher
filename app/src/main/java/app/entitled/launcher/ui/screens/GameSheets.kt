package app.entitled.launcher.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.entitled.launcher.data.model.AppGroup
import app.entitled.launcher.data.model.AppType
import app.entitled.launcher.data.model.CatalogGame
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.DownloadTaskState
import app.entitled.launcher.data.model.InstalledApp
import app.entitled.launcher.ui.FormatUtils
import app.entitled.launcher.ui.theme.AppIconCache
import app.entitled.launcher.ui.theme.AppVisualAssets
import app.entitled.launcher.ui.theme.GlassContainer
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.HorizonFilterPill
import app.entitled.launcher.ui.theme.HorizonGlassButton
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.liquidGlass
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppManagementOverlay(
    app: InstalledApp,
    isFavorite: Boolean,
    groups: List<AppGroup>,
    catalogUpdate: CatalogGame?,
    activeTask: DownloadTaskState?,
    playtimeText: String,
    onDismiss: () -> Unit,
    onUpdate: (CatalogGame) -> Unit,
    onOpenDownloads: () -> Unit,
    onFinishInstall: (String) -> Unit,
    onRename: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleGroup: (String) -> Unit,
    onCreateGroup: () -> Unit,
    onHide: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    val g = LocalGlassTokens.current
    val context = LocalContext.current
    var showRenamePopup by remember(app.packageName) { mutableStateOf(false) }

    var visualAssets by remember(app.packageName) { mutableStateOf<AppVisualAssets?>(AppIconCache.peek(app.packageName)) }
    LaunchedEffect(app.packageName) {
        if (visualAssets == null) {
            visualAssets = AppIconCache.load(context, app.packageName, app.type == AppType.WEB)
        }
    }

    val artworkModel: Any? = remember(app.metaBannerUrl, app.localThumbPath, app.metaIconUrl) {
        when {
            !app.metaBannerUrl.isNullOrBlank() -> app.metaBannerUrl
            !app.localThumbPath.isNullOrBlank() && File(app.localThumbPath).exists() -> File(app.localThumbPath)
            !app.metaIconUrl.isNullOrBlank() -> app.metaIconUrl
            else -> null
        }
    }

    val shortVersion = remember(app.versionName) {
        val cleaned = app.versionName.substringBefore("-").trim()
        if (cleaned.length > 13) cleaned.take(13) + "…" else cleaned.ifBlank { "—" }
    }

    val sourceLabel = app.source.displayName

    SpatialModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 800.dp)
                .fillMaxWidth(0.86f)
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
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header: Title + Package Name left, crisp glass icon orbs right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.headlineMedium,
                        color = g.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.webUrl ?: app.packageName,
                        style = MaterialTheme.typography.labelMedium,
                        color = g.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SheetIconOrb(
                        icon = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isFavorite) "Unstar" else "Star",
                        tint = if (isFavorite) HorizonColors.StatusAmber else g.textSecondary,
                        highlight = isFavorite,
                        onClick = onToggleFavorite
                    )
                    SheetIconOrb(
                        icon = Icons.Rounded.Edit,
                        contentDescription = "Rename",
                        tint = g.textSecondary,
                        onClick = { showRenamePopup = true }
                    )
                    SheetIconOrb(
                        icon = Icons.Rounded.VisibilityOff,
                        contentDescription = "Hide",
                        tint = g.textSecondary,
                        onClick = onHide
                    )
                    if (app.type != AppType.WEB) {
                        SheetIconOrb(
                            icon = Icons.Rounded.Info,
                            contentDescription = "App Info",
                            tint = g.textSecondary,
                            onClick = onAppInfo
                        )
                    }
                    if (!app.isSystemApp) {
                        SheetIconOrb(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = if (app.type == AppType.WEB) "Remove" else "Uninstall",
                            tint = HorizonColors.StatusRose,
                            onClick = onUninstall
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    SheetIconOrb(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = g.textPrimary,
                        onClick = onDismiss
                    )
                }
            }

            // Main two-column body: cover left, clean spec glass bar + groups right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // Left: Clean rounded hero cover
                Box(
                    modifier = Modifier
                        .width(305.dp)
                        .aspectRatio(16f / 9.4f)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, g.specularTop.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                ) {
                    if (artworkModel != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(artworkModel)
                                .size(640, 380)
                                .crossfade(true)
                                .build(),
                            contentDescription = app.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val grad = visualAssets?.gradient ?: (Color(0xFF2855A8) to Color(0xFF192B5C))
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.linearGradient(listOf(grad.first, grad.second))),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(86.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                val bmp = visualAssets?.iconBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = app.label,
                                        modifier = Modifier.size(62.dp).clip(RoundedCornerShape(14.dp))
                                    )
                                } else if (app.type == AppType.WEB) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                                }
                            }
                        }
                    }
                }

                // Right: Structured monochrome glass specs, Groups organizer, and optional Update CTA (no redundant Launch!)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Clean monochrome frosted spec strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = RoundedCornerShape(18.dp), strong = false)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SpecColumn(label = "SOURCE", value = sourceLabel, modifier = Modifier.weight(1f))
                            SpecDivider()
                            SpecColumn(label = "VERSION", value = shortVersion, modifier = Modifier.weight(1f))
                            if (playtimeText.isNotEmpty()) {
                                SpecDivider()
                                SpecColumn(label = "PLAYTIME", value = playtimeText, modifier = Modifier.weight(1f))
                            }
                        }

                        // Groups organizer right inside the management panel
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = g.textMuted, modifier = Modifier.size(14.dp))
                                Text("Groups", style = MaterialTheme.typography.labelSmall, color = g.textMuted, letterSpacing = 0.6.sp)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                groups.forEach { group ->
                                    HorizonFilterPill(
                                        label = group.name,
                                        selected = group.packages.contains(app.packageName)
                                    ) { onToggleGroup(group.id) }
                                }
                                Row(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .liquidGlass(shape = CircleShape, strong = false)
                                        .clickable(onClick = onCreateGroup)
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "New group", tint = g.textSecondary, modifier = Modifier.size(15.dp))
                                    Text("New group", style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
                                }
                            }
                        }
                    }

                    val isTaskActive = activeTask != null && activeTask.status in setOf(
                        DownloadStatus.QUEUED,
                        DownloadStatus.LISTING,
                        DownloadStatus.DOWNLOADING,
                        DownloadStatus.EXTRACTING,
                        DownloadStatus.PAUSED,
                        DownloadStatus.READY_TO_INSTALL,
                        DownloadStatus.INSTALLING
                    )

                    when {
                        isTaskActive -> {
                            Spacer(Modifier.height(10.dp))
                            ActiveDownloadActionSlot(
                                task = activeTask!!,
                                onOpenDownloads = onOpenDownloads,
                                onFinishInstall = { onFinishInstall(activeTask.id) }
                            )
                        }
                        catalogUpdate != null -> {
                            val sizeTag = FormatUtils.formatSizeMb(catalogUpdate.sizeMb)
                            Spacer(Modifier.height(10.dp))
                            SpatialPrimaryPill(
                                label = if (sizeTag != "—") "Update · $sizeTag" else "Update",
                                icon = Icons.Rounded.SystemUpdateAlt,
                                onClick = { onUpdate(catalogUpdate) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = showRenamePopup,
        enter = fadeIn(tween(180)) + scaleIn(
            initialScale = 0.88f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f)
    ) {
        RenameAppOverlay(
            currentName = app.label,
            onDismiss = { showRenamePopup = false },
            onReset = {
                onRename("")
                showRenamePopup = false
            },
            onSave = { newName ->
                onRename(newName)
                showRenamePopup = false
            }
        )
    }
}

@Composable
private fun RenameAppOverlay(
    currentName: String,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onSave: (String) -> Unit
) {
    val g = LocalGlassTokens.current
    var name by remember(currentName) { mutableStateOf(currentName) }

    SpatialModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth(0.80f)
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
            Text("Rename app", style = MaterialTheme.typography.titleLarge, color = g.textPrimary)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Display name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizonGlassButton(onClick = onReset, modifier = Modifier.height(44.dp)) { Text("Reset", color = g.textSecondary) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    HorizonGlassButton(onClick = onDismiss, modifier = Modifier.height(44.dp)) { Text("Cancel", color = g.textSecondary) }
                    SpatialPrimaryPill(
                        label = "Save",
                        onClick = { onSave(name) },
                        enabled = name.isNotBlank(),
                        pillHeight = 44.dp
                    )
                }
            }
        }
    }
}

@Composable
fun CatalogGameDetailOverlay(
    game: CatalogGame,
    installed: InstalledApp?,
    task: DownloadTaskState?,
    note: String?,
    availableStorageBytes: Long,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onOpenDownloads: () -> Unit,
    onFinishInstall: (String) -> Unit
) {
    val g = LocalGlassTokens.current
    val context = LocalContext.current
    val thumbFile = remember(game.thumbnailPath) {
        game.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    }
    val hasUpdate = installed != null && game.versionCode > installed.versionCode
    val isActiveInQueue = task != null && task.status in setOf(
        DownloadStatus.QUEUED,
        DownloadStatus.LISTING,
        DownloadStatus.DOWNLOADING,
        DownloadStatus.EXTRACTING,
        DownloadStatus.PAUSED,
        DownloadStatus.READY_TO_INSTALL,
        DownloadStatus.INSTALLING
    )
    val neededBytes = game.sizeBytesEstimate * 2
    val lowSpace = availableStorageBytes > 0L && neededBytes > availableStorageBytes

    SpatialModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth(0.88f)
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
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header: Game Name + Package Name left, Close orb right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = game.gameName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = g.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = game.packageName,
                        style = MaterialTheme.typography.labelMedium,
                        color = g.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SheetIconOrb(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = g.textPrimary,
                    onClick = onDismiss
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // Left hero cover
                Box(
                    modifier = Modifier
                        .width(310.dp)
                        .aspectRatio(16f / 9.4f)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, g.specularTop.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .background(Color(0xFF1E2942)),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumbFile != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(thumbFile)
                                .size(640, 380)
                                .crossfade(true)
                                .build(),
                            contentDescription = game.gameName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = game.gameName.take(2).uppercase(),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White.copy(alpha = 0.35f)
                        )
                    }
                }

                // Right: Structured monochrome specs + notes + first-party primary pill CTA
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = RoundedCornerShape(18.dp), strong = false)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SpecColumn(label = "SIZE", value = FormatUtils.formatSizeMb(game.sizeMb), modifier = Modifier.weight(1f))
                            SpecDivider()
                            SpecColumn(
                                label = "UPDATED",
                                value = game.lastUpdated.substringBefore(" ").ifBlank { "—" },
                                modifier = Modifier.weight(1f)
                            )
                            if (installed != null) {
                                SpecDivider()
                                SpecColumn(
                                    label = "STATUS",
                                    value = if (hasUpdate) "Update" else "Installed",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (lowSpace) {
                            GlassContainer(
                                shape = RoundedCornerShape(14.dp),
                                tint = HorizonColors.StatusAmber,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = HorizonColors.StatusAmber, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "~${FormatUtils.formatBytes(neededBytes)} recommended (${FormatUtils.formatBytes(availableStorageBytes)} free).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HorizonColors.StatusAmber
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (isActiveInQueue) {
                        ActiveDownloadActionSlot(
                            task = task!!,
                            onOpenDownloads = onOpenDownloads,
                            onFinishInstall = { onFinishInstall(task.id) }
                        )
                    } else {
                        SpatialPrimaryPill(
                            label = when {
                                hasUpdate -> "Download update"
                                installed != null -> "Reinstall"
                                else -> "Download & install"
                            },
                            icon = if (hasUpdate) Icons.Rounded.SystemUpdateAlt else Icons.Rounded.Download,
                            onClick = onDownload,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (!note.isNullOrBlank()) {
                GlassContainer(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 120.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text("Release notes", style = MaterialTheme.typography.labelSmall, color = g.textMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(note, style = MaterialTheme.typography.bodyMedium, color = g.textPrimary)
                    }
                }
            }
        }
    }
}

/**
 * First-party Horizon OS / visionOS primary pill: luminous frosted white (or dark in Light Glass)
 * with subtle specular highlight and crisp high-contrast icon + label.
 */
@Composable
fun SpatialPrimaryPill(
    label: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    pillHeight: androidx.compose.ui.unit.Dp = 48.dp
) {
    val g = LocalGlassTokens.current
    val pillBrush = when {
        destructive -> Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFDC2626)))
        g.isDark -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE6ECF5)))
        else -> Brush.verticalGradient(listOf(Color(0xFF1E2636), Color(0xFF0F1522)))
    }
    val borderColor = when {
        destructive -> Color(0x66FCA5A5)
        g.isDark -> Color.White
        else -> Color.White.copy(alpha = 0.25f)
    }
    val fg = if (destructive) Color.White else g.activePillFg

    Row(
        modifier = modifier
            .height(pillHeight)
            .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f))
            .clip(CircleShape)
            .background(if (enabled) pillBrush else SolidColorBrush(Color.White.copy(alpha = 0.16f)))
            .border(
                width = 1.dp,
                color = borderColor,
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun SolidColorBrush(color: Color): Brush = Brush.verticalGradient(listOf(color, color))

@Composable
private fun SpecColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = g.textMuted,
            letterSpacing = 0.7.sp,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = g.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpecDivider() {
    val g = LocalGlassTokens.current
    Box(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .width(1.dp)
            .height(26.dp)
            .background(g.textMuted.copy(alpha = 0.24f))
    )
}

@Composable
private fun SheetIconOrb(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .liquidGlass(
                shape = CircleShape,
                strong = highlight,
                tint = if (highlight) tint else null
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun CreateGroupOverlay(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    val g = LocalGlassTokens.current
    var name by remember { mutableStateOf("") }

    SpatialModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth(0.75f)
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
            Text("New group", style = MaterialTheme.typography.titleLarge, color = g.textPrimary)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Group name (e.g. Rhythm, Co-op)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizonGlassButton(onClick = onDismiss, modifier = Modifier.height(44.dp)) { Text("Cancel", color = g.textSecondary) }
                Spacer(Modifier.width(10.dp))
                SpatialPrimaryPill(
                    label = "Create",
                    onClick = { onCreate(name) },
                    enabled = name.isNotBlank(),
                    pillHeight = 44.dp
                )
            }
        }
    }
}

@Composable
private fun ActiveDownloadActionSlot(
    task: DownloadTaskState,
    onOpenDownloads: () -> Unit,
    onFinishInstall: () -> Unit
) {
    val g = LocalGlassTokens.current
    if (task.status in setOf(DownloadStatus.READY_TO_INSTALL, DownloadStatus.INSTALLING, DownloadStatus.QUEUED, DownloadStatus.PAUSED)) {
        SpatialPrimaryPill(
            label = "View in downloads",
            icon = Icons.Rounded.Download,
            onClick = onOpenDownloads,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }

    val pct = (task.progress.coerceIn(0f, 1f) * 100).toInt()
    val statusText = when (task.status) {
        DownloadStatus.DOWNLOADING -> "Downloading · $pct%"
        DownloadStatus.EXTRACTING -> "Extracting · $pct%"
        DownloadStatus.LISTING -> "Preparing download…"
        else -> task.statusDetail
    }
    val rightText = when (task.status) {
        DownloadStatus.DOWNLOADING -> buildString {
            val spd = FormatUtils.formatSpeed(task.speedBytesPerSec)
            val eta = FormatUtils.formatEta(task.etaSeconds)
            if (spd.isNotEmpty()) append(spd)
            if (eta.isNotEmpty()) {
                if (isNotEmpty()) append(" · ")
                append(eta)
            }
        }.ifBlank { "Downloads" }
        else -> "Downloads"
    }
    val barColor = if (task.status == DownloadStatus.EXTRACTING) HorizonColors.StatusIndigo else HorizonColors.MetaBlueBright

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(18.dp), strong = false)
            .clickable(onClick = onOpenDownloads)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = g.textPrimary
            )
            Text(
                text = rightText,
                style = MaterialTheme.typography.labelSmall,
                color = if (task.status == DownloadStatus.DOWNLOADING) HorizonColors.MetaBlueBright else g.textMuted
            )
        }
        if (task.status == DownloadStatus.LISTING) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                color = barColor,
                trackColor = g.textMuted.copy(alpha = 0.22f)
            )
        } else {
            val animatedProgress by animateFloatAsState(
                targetValue = task.progress.coerceIn(0f, 1f),
                animationSpec = tween(220),
                label = "sheetDlProgress"
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                color = barColor,
                trackColor = g.textMuted.copy(alpha = 0.22f)
            )
        }
    }
}

@Composable
fun InstallAssistantOverlay(
    task: DownloadTaskState,
    onDismiss: () -> Unit,
    onUninstallExisting: () -> Unit,
    onInstallNow: () -> Unit
) {
    val g = LocalGlassTokens.current
    val isInstalling = task.status == DownloadStatus.INSTALLING
    val isDone = task.status == DownloadStatus.COMPLETED

    SpatialModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth(0.80f)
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isDone -> "Installed"
                            task.signatureConflict -> "Replace existing version"
                            isInstalling -> "Finishing setup…"
                            else -> "Finish setup"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = g.textPrimary
                    )
                    Text(
                        text = task.game.gameName,
                        style = MaterialTheme.typography.labelMedium,
                        color = g.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SheetIconOrb(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = g.textPrimary,
                    onClick = onDismiss
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    isDone -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = HorizonColors.StatusGreen, modifier = Modifier.size(20.dp))
                            Text("Ready to play in your library.", style = MaterialTheme.typography.bodyMedium, color = g.textPrimary)
                        }
                    }
                    task.signatureConflict -> {
                        Text(
                            text = "The installed version uses a different signature, so it can't be updated directly. Uninstall it first, then you'll be able to install the updated version.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.textPrimary
                        )
                        GlassContainer(
                            shape = RoundedCornerShape(16.dp),
                            tint = HorizonColors.StatusAmber,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = HorizonColors.StatusAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Uninstalling may delete local saves and game progress that aren't backed up.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HorizonColors.StatusAmber
                                )
                            }
                        }
                    }
                    isInstalling -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = g.textPrimary)
                            Text(
                                text = "Confirm the system install prompt to finish.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.textPrimary
                            )
                        }
                    }
                    else -> {
                        val obbInfo = if (task.obbFilesPlaced > 0) {
                            "${task.obbFilesPlaced} OBB file${if (task.obbFilesPlaced == 1) "" else "s"} already in place. "
                        } else {
                            ""
                        }
                        Text(
                            text = "${obbInfo}Tap Finish and confirm the system prompt to complete setup.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.textPrimary
                        )
                        if (!task.errorMessage.isNullOrBlank()) {
                            Text(
                                text = task.errorMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = HorizonColors.StatusRose
                            )
                        }
                    }
                }
            }

            // Action footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    isDone -> {
                        SpatialPrimaryPill(
                            label = "Done",
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    task.signatureConflict -> {
                        HorizonGlassButton(
                            onClick = onInstallNow,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(
                                text = "Try anyway",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = g.textPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        SpatialPrimaryPill(
                            label = "Uninstall",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = onUninstallExisting,
                            destructive = true,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        )
                    }
                    else -> {
                        SpatialPrimaryPill(
                            label = if (isInstalling) "Installing…" else "Finish",
                            icon = if (isInstalling) null else Icons.AutoMirrored.Rounded.ArrowForward,
                            onClick = onInstallNow,
                            enabled = !isInstalling,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpatialModalScrim(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.36f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
