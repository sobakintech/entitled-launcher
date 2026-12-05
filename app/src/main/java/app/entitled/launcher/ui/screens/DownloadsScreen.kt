package app.entitled.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.entitled.launcher.BuildConfig
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.DownloadTaskState
import app.entitled.launcher.ui.FormatUtils
import app.entitled.launcher.ui.MainViewModel
import app.entitled.launcher.ui.theme.GlassContainer
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.HorizonGlassButton
import app.entitled.launcher.ui.theme.HorizonPrimaryButton
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.liquidGlass
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

@Composable
fun DownloadsScreen(viewModel: MainViewModel) {
    val g = LocalGlassTokens.current
    val realTasks by viewModel.downloadTasks.collectAsState()
    val demoEnabled by viewModel.demoDownloadsEnabled.collectAsState()
    val demoTasks by viewModel.demoDownloadTasks.collectAsState()
    val tasks = if (demoEnabled) demoTasks else realTasks
    val permissions by viewModel.permissions.collectAsState()
    val storage by viewModel.storage.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    val filteredTasks = remember(tasks, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) tasks
        else tasks.filter { it.game.gameName.lowercase().contains(q) }
    }

    val readyToInstallTasks = remember(filteredTasks) {
        filteredTasks.filter {
            it.status == DownloadStatus.READY_TO_INSTALL || it.status == DownloadStatus.INSTALLING
        }
    }
    val inProgressTasks = remember(filteredTasks) {
        filteredTasks.filter {
            it.status in setOf(
                DownloadStatus.DOWNLOADING,
                DownloadStatus.EXTRACTING,
                DownloadStatus.LISTING,
                DownloadStatus.QUEUED,
                DownloadStatus.PAUSED
            )
        }
    }
    val finishedTasks = remember(filteredTasks) {
        filteredTasks.filter {
            it.status in setOf(DownloadStatus.COMPLETED, DownloadStatus.FAILED, DownloadStatus.CANCELLED)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
    ) {
        // Slim storage strip
        val usedRatio = if (storage.totalBytes > 0L) {
            ((storage.totalBytes - storage.availableBytes).toFloat() / storage.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${FormatUtils.formatBytes(storage.availableBytes)} free of ${FormatUtils.formatBytes(storage.totalBytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = g.textSecondary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (BuildConfig.DEBUG) {
                    Text(
                        text = if (demoEnabled) "Exit preview" else "Preview full",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (demoEnabled) Color.White else g.textSecondary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (demoEnabled) HorizonColors.MetaBlue else g.baseFrost)
                            .border(0.75.dp, if (demoEnabled) Color.Transparent else g.specularMid, CircleShape)
                            .clickable { viewModel.toggleDemoDownloads() }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                LinearProgressIndicator(
                    progress = { usedRatio },
                    modifier = Modifier
                        .width(200.dp)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = if (usedRatio > 0.88f) HorizonColors.StatusAmber else HorizonColors.MetaBlueBright,
                    trackColor = g.textMuted.copy(alpha = 0.22f)
                )
            }
        }

        if (!permissions.allFilesAccess || !permissions.installUnknownApps) {
            Spacer(Modifier.height(10.dp))
            GlassContainer(
                shape = RoundedCornerShape(20.dp),
                tint = HorizonColors.StatusAmber,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = HorizonColors.StatusAmber)
                    Text(
                        text = "Grant All Files Access (OBBs) & Install Unknown Apps (APKs) to install games.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (!permissions.allFilesAccess) {
                        HorizonGlassButton(onClick = { viewModel.openAllFilesAccessSettings() }) {
                            Text("All Files", color = g.textPrimary)
                        }
                    }
                    if (!permissions.installUnknownApps) {
                        HorizonGlassButton(onClick = { viewModel.openInstallUnknownAppsSettings() }) {
                            Text("Unknown Apps", color = g.textPrimary)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (filteredTasks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No active downloads",
                    style = MaterialTheme.typography.titleMedium,
                    color = g.textMuted
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (readyToInstallTasks.isNotEmpty()) {
                    item(key = "hdr_ready") {
                        DownloadSectionHeader(
                            title = "Ready to install",
                            count = readyToInstallTasks.size,
                            icon = Icons.Rounded.SystemUpdateAlt,
                            accent = HorizonColors.StatusAmber
                        )
                    }
                    items(readyToInstallTasks, key = { it.id }) { task ->
                        DownloadTaskGlassCard(
                            task = task,
                            onPause = { viewModel.pauseDownload(task.id) },
                            onResume = { viewModel.resumeDownload(task.id) },
                            onCancel = { viewModel.cancelDownload(task.id) },
                            onRemove = { viewModel.removeDownload(task.id) },
                            onFinish = { viewModel.openInstallAssistant(task.id) }
                        )
                    }
                }

                if (inProgressTasks.isNotEmpty()) {
                    item(key = "hdr_active") {
                        Spacer(Modifier.height(if (readyToInstallTasks.isNotEmpty()) 8.dp else 0.dp))
                        DownloadSectionHeader(
                            title = "In progress",
                            count = inProgressTasks.size,
                            icon = Icons.Rounded.Download,
                            accent = HorizonColors.MetaBlueBright
                        )
                    }
                    items(inProgressTasks, key = { it.id }) { task ->
                        DownloadTaskGlassCard(
                            task = task,
                            onPause = { viewModel.pauseDownload(task.id) },
                            onResume = { viewModel.resumeDownload(task.id) },
                            onCancel = { viewModel.cancelDownload(task.id) },
                            onRemove = { viewModel.removeDownload(task.id) },
                            onFinish = { viewModel.openInstallAssistant(task.id) }
                        )
                    }
                }

                if (finishedTasks.isNotEmpty()) {
                    item(key = "hdr_done") {
                        Spacer(Modifier.height(if (readyToInstallTasks.isNotEmpty() || inProgressTasks.isNotEmpty()) 8.dp else 0.dp))
                        DownloadSectionHeader(
                            title = "Done",
                            count = finishedTasks.size,
                            icon = Icons.Rounded.CheckCircle,
                            accent = HorizonColors.StatusGreen,
                            onClearAll = {
                                finishedTasks.forEach { viewModel.removeDownload(it.id) }
                            }
                        )
                    }
                    items(finishedTasks, key = { it.id }) { task ->
                        DownloadTaskGlassCard(
                            task = task,
                            onPause = { viewModel.pauseDownload(task.id) },
                            onResume = { viewModel.resumeDownload(task.id) },
                            onCancel = { viewModel.cancelDownload(task.id) },
                            onRemove = { viewModel.removeDownload(task.id) },
                            onFinish = { viewModel.openInstallAssistant(task.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadSectionHeader(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClearAll: (() -> Unit)? = null
) {
    val g = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "$title ($count)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = g.textPrimary
            )
        }
        if (onClearAll != null) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .liquidGlass(shape = CircleShape, strong = false)
                    .clickable(onClick = onClearAll)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = g.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Clear all",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = g.textPrimary
                )
            }
        }
    }
}

@Composable
private fun DownloadTaskGlassCard(
    task: DownloadTaskState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onFinish: () -> Unit
) {
    val g = LocalGlassTokens.current
    val context = LocalContext.current
    val thumbFile = remember(task.game.thumbnailPath) {
        task.game.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    }

    val cardTint = when {
        task.status == DownloadStatus.FAILED -> HorizonColors.StatusRose
        task.signatureConflict -> HorizonColors.StatusAmber
        else -> null
    }

    val subtitleText = when (task.status) {
        DownloadStatus.READY_TO_INSTALL -> when {
            task.signatureConflict -> "Signature mismatch — uninstall current version first"
            task.obbFilesPlaced > 0 -> "${FormatUtils.formatSizeMb(task.game.sizeMb)} · ${task.obbFilesPlaced} OBB placed"
            else -> FormatUtils.formatSizeMb(task.game.sizeMb)
        }
        DownloadStatus.INSTALLING -> "Waiting for Horizon OS confirmation…"
        DownloadStatus.COMPLETED -> FormatUtils.formatSizeMb(task.game.sizeMb)
        else -> task.statusDetail
    }

    GlassContainer(
        shape = RoundedCornerShape(22.dp),
        tint = cardTint,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(0.75.dp, g.specularMid, RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(thumbFile)
                            .size(320, 190)
                            .crossfade(true)
                            .build(),
                        contentDescription = task.game.gameName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = task.game.gameName.take(2).uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = HorizonColors.MetaBlueBright
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(task.game.gameName, style = MaterialTheme.typography.titleMedium, color = g.textPrimary)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelMedium,
                    color = when {
                        task.status == DownloadStatus.FAILED -> HorizonColors.StatusRose
                        task.signatureConflict -> HorizonColors.StatusAmber
                        else -> g.textSecondary
                    }
                )

                if (task.status in setOf(
                        DownloadStatus.DOWNLOADING,
                        DownloadStatus.EXTRACTING,
                        DownloadStatus.LISTING,
                        DownloadStatus.PAUSED
                    )
                ) {
                    Spacer(Modifier.height(8.dp))
                    if (task.status == DownloadStatus.LISTING) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = HorizonColors.MetaBlueBright,
                            trackColor = g.textMuted.copy(alpha = 0.22f)
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { task.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = if (task.status == DownloadStatus.EXTRACTING) HorizonColors.StatusIndigo else HorizonColors.MetaBlueBright,
                            trackColor = g.textMuted.copy(alpha = 0.22f)
                        )
                    }
                    if (task.status == DownloadStatus.DOWNLOADING && task.totalBytes > 0L) {
                        Spacer(Modifier.height(5.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${FormatUtils.formatBytes(task.downloadedBytes)} / ${FormatUtils.formatBytes(task.totalBytes)} (${(task.progress * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = g.textSecondary
                            )
                            val metaRight = buildString {
                                val spd = FormatUtils.formatSpeed(task.speedBytesPerSec)
                                val eta = FormatUtils.formatEta(task.etaSeconds)
                                if (spd.isNotEmpty()) append(spd)
                                if (eta.isNotEmpty()) {
                                    if (isNotEmpty()) append(" • ETA ")
                                    append(eta)
                                }
                            }
                            Text(metaRight, style = MaterialTheme.typography.labelSmall, color = HorizonColors.MetaBlueBright)
                        }
                    }
                }

                if (task.hasInstallTxt) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "Includes install.txt (extra post-install steps may apply).",
                        style = MaterialTheme.typography.labelSmall,
                        color = HorizonColors.StatusAmber
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (task.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.LISTING -> {
                        SmallGlassIconOrb(Icons.Rounded.Pause, "Pause", g.textPrimary, onPause)
                        SmallGlassIconOrb(Icons.Rounded.Cancel, "Cancel", HorizonColors.StatusRose, onCancel)
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                        HorizonPrimaryButton(onClick = onResume) {
                            Icon(
                                if (task.status == DownloadStatus.FAILED) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (task.status == DownloadStatus.FAILED) "Retry" else "Resume")
                        }
                        SmallGlassIconOrb(Icons.Rounded.DeleteOutline, "Remove", g.textSecondary, onCancel)
                    }
                    DownloadStatus.READY_TO_INSTALL, DownloadStatus.INSTALLING -> {
                        SpatialPrimaryPill(
                            label = "Finish",
                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                            onClick = onFinish
                        )
                        SmallGlassIconOrb(Icons.Rounded.DeleteOutline, "Remove", g.textSecondary, onRemove)
                    }
                    DownloadStatus.COMPLETED -> {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Done", tint = HorizonColors.StatusGreen, modifier = Modifier.size(22.dp))
                        SmallGlassIconOrb(Icons.Rounded.DeleteOutline, "Clear", g.textSecondary, onRemove)
                    }
                    DownloadStatus.QUEUED -> {
                        SmallGlassIconOrb(Icons.Rounded.Cancel, "Cancel", HorizonColors.StatusRose, onCancel)
                    }
                    DownloadStatus.EXTRACTING -> Unit
                    DownloadStatus.CANCELLED -> {
                        SmallGlassIconOrb(Icons.Rounded.DeleteOutline, "Clear", g.textSecondary, onRemove)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallGlassIconOrb(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .liquidGlass(shape = CircleShape, strong = false)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(19.dp))
    }
}
