package app.entitled.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.entitled.launcher.data.model.CatalogGame
import app.entitled.launcher.data.model.CatalogSyncState
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.DownloadTaskState
import app.entitled.launcher.data.model.InstalledApp
import app.entitled.launcher.ui.CatalogFilter
import app.entitled.launcher.ui.CatalogSort
import app.entitled.launcher.ui.FormatUtils
import app.entitled.launcher.ui.MainViewModel
import app.entitled.launcher.ui.components.GlassShimmerGrid
import app.entitled.launcher.ui.components.SpatialHoverCard
import app.entitled.launcher.ui.theme.GlassBadgePill
import app.entitled.launcher.ui.theme.GlassContainer
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.HorizonGlassButton
import app.entitled.launcher.ui.theme.HorizonPrimaryButton
import app.entitled.launcher.ui.theme.LocalGlassTokens
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

@Composable
fun CatalogScreen(viewModel: MainViewModel) {
    val g = LocalGlassTokens.current
    val games by viewModel.catalogGames.collectAsState()
    val syncState by viewModel.catalogSyncState.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()
    val downloadTasks by viewModel.downloadTasks.collectAsState()
    val mirrorConfig by viewModel.mirrorConfig.collectAsState()
    val prefs by viewModel.launcherPrefs.collectAsState()
    val filter by viewModel.catalogFilter.collectAsState()
    val sort by viewModel.catalogSort.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(filter, sort) {
        gridState.scrollToItem(0)
    }

    val installedByPkg = remember(installedApps) {
        installedApps.associateBy { it.packageName }
    }
    val tasksByHash = remember(downloadTasks) {
        downloadTasks.associateBy { it.game.releaseHash }
    }

    val filteredGames = remember(games, query, filter, sort, installedByPkg) {
        val q = query.trim().lowercase()
        val matching = games.filter { game ->
            val inst = installedByPkg[game.packageName]
            val passFilter = when (filter) {
                CatalogFilter.ALL -> true
                CatalogFilter.UPDATES -> inst != null && game.versionCode > inst.versionCode
                CatalogFilter.INSTALLED -> inst != null
                CatalogFilter.UNDER_2GB -> game.sizeMb in 1.0..2048.0
            }
            if (!passFilter) return@filter false
            if (q.isEmpty()) true
            else game.gameName.lowercase().contains(q) ||
                game.releaseName.lowercase().contains(q) ||
                game.packageName.lowercase().contains(q)
        }

        when (sort) {
            CatalogSort.NAME_ASC -> matching.sortedBy { it.gameName.lowercase() }
            CatalogSort.LAST_UPDATED_DESC -> matching.sortedByDescending { it.lastUpdated }
            CatalogSort.SIZE_ASC -> matching.sortedBy { it.sizeMb }
            CatalogSort.SIZE_DESC -> matching.sortedByDescending { it.sizeMb }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
    ) {
        when (val state = syncState) {
            is CatalogSyncState.Syncing -> {
                if (games.isNotEmpty()) {
                    GlassContainer(
                        shape = RoundedCornerShape(20.dp),
                        tint = HorizonColors.MetaBlue,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                            Text(state.stage, style = MaterialTheme.typography.labelMedium, color = g.textPrimary)
                            Spacer(Modifier.height(6.dp))
                            if (state.progress >= 0f) {
                                LinearProgressIndicator(
                                    progress = { state.progress },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                    color = HorizonColors.MetaBlueBright,
                                    trackColor = Color.White.copy(alpha = 0.16f)
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                    color = HorizonColors.MetaBlueBright,
                                    trackColor = Color.White.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }
                }
            }
            is CatalogSyncState.Error -> {
                GlassContainer(
                    shape = RoundedCornerShape(20.dp),
                    tint = HorizonColors.StatusRose,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = HorizonColors.StatusRose)
                        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = g.textPrimary, modifier = Modifier.weight(1f))
                        HorizonGlassButton(onClick = { viewModel.openSettingsModal() }) {
                            Text("Settings", color = g.textPrimary)
                        }
                    }
                }
            }
            CatalogSyncState.Idle -> Unit
        }

        when {
            games.isEmpty() && syncState is CatalogSyncState.Syncing -> {
                val syncing = syncState as CatalogSyncState.Syncing
                GlassShimmerGrid(
                    columns = prefs.gridColumns,
                    spacingDp = prefs.cardSpacingDp,
                    statusLabel = syncing.stage
                )
            }
            games.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    GlassContainer(shape = RoundedCornerShape(28.dp), strong = true) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp)
                        ) {
                            Text("Sync VR Catalog", style = MaterialTheme.typography.titleLarge, color = g.textPrimary)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Pulls the latest public mirror JSON from @${mirrorConfig.telegramChannel} and loads meta.7z.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.textSecondary
                            )
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HorizonPrimaryButton(onClick = { viewModel.syncFromTelegram(forceMetaDownload = true) }) {
                                    Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sync from Telegram")
                                }
                                HorizonGlassButton(onClick = { viewModel.openSettingsModal() }) {
                                    Text("Settings", color = g.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(prefs.gridColumns),
                    verticalArrangement = Arrangement.spacedBy(prefs.cardSpacingDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(prefs.cardSpacingDp.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredGames, key = { it.releaseHash }) { game ->
                        val installed = installedByPkg[game.packageName]
                        val task = tasksByHash[game.releaseHash]
                        CatalogSpatialCard(
                            game = game,
                            installed = installed,
                            task = task,
                            showLabelAlways = prefs.showLabelsAlways,
                            onClick = { viewModel.openCatalogSheet(game) },
                            onHoverChange = { hovered -> viewModel.setHoveredCatalogGame(game, hovered) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSpatialCard(
    game: CatalogGame,
    installed: InstalledApp?,
    task: DownloadTaskState?,
    showLabelAlways: Boolean,
    onClick: () -> Unit,
    onHoverChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val thumbFile = remember(game.thumbnailPath) {
        game.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    }
    val hasUpdate = installed != null && game.versionCode > installed.versionCode
    val isInstalled = installed != null

    SpatialHoverCard(
        label = game.gameName,
        aspectRatio = 16f / 9.2f,
        showLabelAlways = showLabelAlways,
        accentBorder = when {
            task != null && (task.status == DownloadStatus.READY_TO_INSTALL || task.status == DownloadStatus.INSTALLING) ->
                if (task.signatureConflict) HorizonColors.StatusRose else HorizonColors.StatusGreen
            task != null && task.status == DownloadStatus.EXTRACTING -> HorizonColors.StatusIndigo
            task != null && task.status in setOf(
                DownloadStatus.DOWNLOADING,
                DownloadStatus.LISTING,
                DownloadStatus.QUEUED,
                DownloadStatus.PAUSED
            ) -> HorizonColors.MetaBlueBright
            else -> null
        },
        onClick = onClick,
        onLongClick = onClick,
        onSecondaryClick = onClick,
        onHoverChange = onHoverChange,
        persistentOverlay = {
            val pct = task?.let { (it.progress.coerceIn(0f, 1f) * 100).toInt() } ?: 0
            val activeBadge: Triple<String, Color, Color>? = when {
                task != null && task.status == DownloadStatus.DOWNLOADING ->
                    Triple("$pct%", HorizonColors.MetaBlue, Color.White)
                task != null && task.status == DownloadStatus.EXTRACTING ->
                    Triple("Extracting $pct%", HorizonColors.StatusIndigo, Color.White)
                task != null && task.status == DownloadStatus.LISTING ->
                    Triple("Preparing…", HorizonColors.MetaBlue, Color.White)
                task != null && task.status == DownloadStatus.QUEUED ->
                    Triple("Queued", Color.Black.copy(alpha = 0.68f), Color.White)
                task != null && task.status == DownloadStatus.PAUSED ->
                    Triple("Paused $pct%", Color.Black.copy(alpha = 0.68f), Color.White)
                task != null && (task.status == DownloadStatus.READY_TO_INSTALL || task.status == DownloadStatus.INSTALLING) ->
                    if (task.signatureConflict) {
                        Triple("Needs action", HorizonColors.StatusRose, Color.White)
                    } else {
                        Triple("Needs action", HorizonColors.StatusGreen, Color(0xFF04200C))
                    }
                else -> null
            }
            when {
                activeBadge != null -> {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    ) {
                        GlassBadgePill(activeBadge.first, activeBadge.second, activeBadge.third, Color.Transparent)
                    }
                }
                hasUpdate -> {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(HorizonColors.StatusAmber)
                        )
                        Text(
                            text = "Update",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
                isInstalled -> {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    ) {
                        GlassBadgePill(
                            text = "Installed",
                            bg = Color.Black.copy(alpha = 0.56f),
                            fg = Color.White.copy(alpha = 0.90f),
                            borderColor = Color.White.copy(alpha = 0.24f)
                        )
                    }
                }
            }
            if (task != null && task.status in setOf(
                    DownloadStatus.DOWNLOADING,
                    DownloadStatus.EXTRACTING,
                    DownloadStatus.LISTING,
                    DownloadStatus.PAUSED
                )
            ) {
                val barColor = when (task.status) {
                    DownloadStatus.EXTRACTING -> HorizonColors.StatusIndigo
                    DownloadStatus.PAUSED -> Color.White.copy(alpha = 0.65f)
                    else -> HorizonColors.MetaBlueBright
                }
                if (task.status == DownloadStatus.LISTING) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp),
                        color = barColor,
                        trackColor = Color.Black.copy(alpha = 0.45f)
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { task.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp),
                        color = barColor,
                        trackColor = Color.Black.copy(alpha = 0.45f)
                    )
                }
            }
        },
        hoverOverlay = { hoverAlpha ->
            if (hoverAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .alpha(hoverAlpha)
                ) {
                    GlassBadgePill(
                        text = FormatUtils.formatSizeMb(game.sizeMb),
                        bg = Color.Black.copy(alpha = 0.62f),
                        fg = Color.White
                    )
                }
            }
        },
        artwork = {
            if (thumbFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(thumbFile)
                        .size(512, 300)
                        .crossfade(180)
                        .build(),
                    contentDescription = game.gameName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF161D2C))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF283A5E), Color(0xFF171E30))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = game.gameName.take(2).uppercase(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White.copy(alpha = 0.35f)
                    )
                }
            }
        }
    )
}
