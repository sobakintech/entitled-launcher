package app.entitled.launcher.ui.screens

import android.app.Activity
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import app.entitled.launcher.data.model.AppType
import app.entitled.launcher.data.model.CatalogGame
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.InstalledApp
import app.entitled.launcher.ui.FormatUtils
import app.entitled.launcher.ui.MainViewModel
import app.entitled.launcher.ui.components.SpatialHoverCard
import app.entitled.launcher.ui.theme.AppIconCache
import app.entitled.launcher.ui.theme.AppVisualAssets
import app.entitled.launcher.ui.theme.GlassBadgePill
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.LocalGlassTokens
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

/**
 * True global search across both Installed apps/games (Library) and the vrSrc Catalog.
 */
@Composable
fun GlobalSearchScreen(viewModel: MainViewModel) {
    val g = LocalGlassTokens.current
    val context = LocalContext.current
    val activity = context as? Activity

    val query by viewModel.searchQuery.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()
    val catalogGames by viewModel.catalogGames.collectAsState()
    val downloadTasks by viewModel.downloadTasks.collectAsState()
    val prefs by viewModel.launcherPrefs.collectAsState()

    val q = query.trim().lowercase()

    val installedByPkg = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val tasksByHash = remember(downloadTasks) { downloadTasks.associateBy { it.game.releaseHash } }
    val catalogLatestByPkg = remember(catalogGames) {
        catalogGames.groupBy { it.packageName }.mapValues { (_, r) -> r.maxByOrNull { it.versionCode } }
    }

    val matchingInstalled = remember(installedApps, prefs, q) {
        if (q.isEmpty()) emptyList()
        else installedApps.map { app ->
            val custom = prefs.customLabels[app.packageName]
            if (!custom.isNullOrBlank()) app.copy(label = custom) else app
        }.filter { app ->
            !prefs.hiddenPackages.contains(app.packageName) &&
                (app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q))
        }.sortedWith(
            compareByDescending<InstalledApp> { prefs.favoritePackages.contains(it.packageName) }
                .thenBy { !it.label.lowercase().startsWith(q) }
                .thenBy { it.label.lowercase() }
        )
    }

    val matchingCatalog = remember(catalogGames, q) {
        if (q.isEmpty()) emptyList()
        else catalogGames.filter { game ->
            game.gameName.lowercase().contains(q) ||
                game.releaseName.lowercase().contains(q) ||
                game.packageName.lowercase().contains(q)
        }.sortedWith(
            compareBy<CatalogGame> { !it.gameName.lowercase().startsWith(q) }
                .thenBy { it.gameName.lowercase() }
        ).take(80)
    }

    if (matchingInstalled.isEmpty() && matchingCatalog.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No results for \"$query\"",
                style = MaterialTheme.typography.titleMedium,
                color = g.textMuted
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(prefs.gridColumns),
        verticalArrangement = Arrangement.spacedBy(prefs.cardSpacingDp.dp),
        horizontalArrangement = Arrangement.spacedBy(prefs.cardSpacingDp.dp),
        contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 6.dp, bottom = 32.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (matchingInstalled.isNotEmpty()) {
            item(key = "sec_inst", span = { GridItemSpan(maxLineSpan) }) {
                SearchSectionLabel("Installed", matchingInstalled.size)
            }
            items(matchingInstalled, key = { "inst_${it.packageName}" }) { app ->
                val latest = catalogLatestByPkg[app.packageName]
                val hasUpdate = latest != null && latest.versionCode > app.versionCode
                GlobalInstalledCard(
                    app = app,
                    isStarred = prefs.favoritePackages.contains(app.packageName),
                    hasUpdate = hasUpdate,
                    onClick = { if (activity != null) viewModel.launchInstalledApp(activity, app) },
                    onOpenMenu = { viewModel.openAppSheet(app) },
                    onHoverChange = { hovered -> viewModel.setHoveredLibraryApp(app, hovered) }
                )
            }
        }

        if (matchingCatalog.isNotEmpty()) {
            item(key = "sec_cat", span = { GridItemSpan(maxLineSpan) }) {
                Spacer(Modifier.height(if (matchingInstalled.isNotEmpty()) 8.dp else 0.dp))
                SearchSectionLabel("Catalog", matchingCatalog.size)
            }
            items(matchingCatalog, key = { "cat_${it.releaseHash}" }) { game ->
                val inst = installedByPkg[game.packageName]
                val task = tasksByHash[game.releaseHash]
                val thumbFile = remember(game.thumbnailPath) {
                    game.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                }
                val hasUpdate = inst != null && game.versionCode > inst.versionCode

                SpatialHoverCard(
                    label = game.gameName,
                    aspectRatio = 16f / 9.2f,
                    showLabelAlways = true,
                    accentBorder = when {
                        task != null && task.status == DownloadStatus.READY_TO_INSTALL -> HorizonColors.StatusGreen
                        hasUpdate -> HorizonColors.StatusAmber
                        else -> null
                    },
                    onClick = { viewModel.openCatalogSheet(game) },
                    onLongClick = { viewModel.openCatalogSheet(game) },
                    onSecondaryClick = { viewModel.openCatalogSheet(game) },
                    onHoverChange = { hovered -> viewModel.setHoveredCatalogGame(game, hovered) },
                    persistentOverlay = {
                        when {
                            hasUpdate -> Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                                GlassBadgePill("UPDATE", HorizonColors.StatusAmber, Color(0xFF1F1600))
                            }
                            inst != null -> Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                                GlassBadgePill("INSTALLED", HorizonColors.StatusGreen.copy(alpha = 0.90f), Color(0xFF04200C))
                            }
                        }
                    },
                    hoverOverlay = { hoverAlpha ->
                        if (hoverAlpha > 0.02f) {
                            Box(Modifier.align(Alignment.TopStart).padding(10.dp).alpha(hoverAlpha)) {
                                GlassBadgePill(FormatUtils.formatSizeMb(game.sizeMb), Color.Black.copy(alpha = 0.62f), Color.White)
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
                                modifier = Modifier.fillMaxSize().background(Color(0xFF161D2C))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.linearGradient(listOf(Color(0xFF283A5E), Color(0xFF171E30)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(game.gameName.take(2).uppercase(), fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = 0.35f))
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SearchSectionLabel(title: String, count: Int) {
    val g = LocalGlassTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = g.textPrimary
        )
    }
}

@Composable
private fun GlobalInstalledCard(
    app: InstalledApp,
    isStarred: Boolean,
    hasUpdate: Boolean,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    onHoverChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val artworkModel: Any? = remember(app.metaBannerUrl, app.localThumbPath, app.metaIconUrl) {
        when {
            !app.metaBannerUrl.isNullOrBlank() -> app.metaBannerUrl
            !app.localThumbPath.isNullOrBlank() && File(app.localThumbPath).exists() -> File(app.localThumbPath)
            !app.metaIconUrl.isNullOrBlank() -> app.metaIconUrl
            else -> null
        }
    }
    var visualAssets by remember(app.packageName) { mutableStateOf<AppVisualAssets?>(AppIconCache.peek(app.packageName)) }
    LaunchedEffect(app.packageName, artworkModel) {
        if (artworkModel == null && visualAssets == null) {
            visualAssets = AppIconCache.load(context, app.packageName, app.type == AppType.WEB)
        }
    }

    SpatialHoverCard(
        label = app.label,
        aspectRatio = 16f / 9.2f,
        showLabelAlways = true,
        isStarred = isStarred,
        accentBorder = if (hasUpdate) HorizonColors.StatusAmber else null,
        onClick = onClick,
        onLongClick = onOpenMenu,
        onSecondaryClick = onOpenMenu,
        onHoverChange = onHoverChange,
        persistentOverlay = {
            if (hasUpdate) {
                Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                    GlassBadgePill("UPDATE", HorizonColors.StatusAmber, Color(0xFF1F1600), Color.Transparent)
                }
            }
        },
        hoverOverlay = { hoverAlpha ->
            if (hoverAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .alpha(hoverAlpha)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .clickable(onClick = onOpenMenu),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "Options", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        },
        artwork = {
            if (artworkModel != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(artworkModel)
                        .size(512, 300)
                        .crossfade(180)
                        .build(),
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(Color(0xFF161D2C))
                )
            } else {
                val gradient = visualAssets?.gradient ?: (Color(0xFF23304A) to Color(0xFF151C2C))
                Box(
                    modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(gradient.first, gradient.second))),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(92.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = visualAssets?.iconBitmap
                        if (bmp != null) {
                            Image(bitmap = bmp, contentDescription = app.label, modifier = Modifier.size(66.dp).clip(RoundedCornerShape(16.dp)))
                        } else if (app.type == AppType.WEB) {
                            Icon(Icons.Rounded.Language, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                        }
                    }
                }
            }
        }
    )
}
