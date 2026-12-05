package app.entitled.launcher.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.entitled.launcher.data.launcher.PlaytimeTracker
import app.entitled.launcher.data.model.AppSource
import app.entitled.launcher.data.model.AppType
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.DownloadTaskState
import app.entitled.launcher.data.model.InstalledApp
import app.entitled.launcher.data.model.LibrarySort
import app.entitled.launcher.ui.LibraryFilter
import app.entitled.launcher.ui.MainViewModel
import app.entitled.launcher.ui.NavTab
import app.entitled.launcher.ui.components.FloatingStatusPill
import app.entitled.launcher.ui.components.GlassShimmerGrid
import app.entitled.launcher.ui.components.SpatialHoverCard
import app.entitled.launcher.ui.theme.AppIconCache
import app.entitled.launcher.ui.theme.AppVisualAssets
import app.entitled.launcher.ui.theme.GlassBadgePill
import app.entitled.launcher.ui.theme.GlassContainer
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.HorizonGlassButton
import app.entitled.launcher.ui.theme.HorizonPrimaryButton
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.liquidGlass
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LauncherScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val activity = context as? Activity
    val g = LocalGlassTokens.current

    val installedApps by viewModel.installedApps.collectAsState()
    val isInitialLoading by viewModel.isInitialLoadingApps.collectAsState()
    val isRefreshingArtwork by viewModel.isRefreshingArtwork.collectAsState()
    val catalogGames by viewModel.catalogGames.collectAsState()
    val downloadTasks by viewModel.downloadTasks.collectAsState()
    val prefs by viewModel.launcherPrefs.collectAsState()
    val activeFilter by viewModel.libraryFilter.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val editMode by viewModel.editMode.collectAsState()
    val playtimeByPkg by viewModel.playtimeByPkg.collectAsState()
    val lastPlayedByPkg by viewModel.lastPlayedByPkg.collectAsState()

    var showAddWebsiteDialog by remember { mutableStateOf(false) }
    var bulkSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkGroupDialog by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }

    if (!editMode && bulkSelected.isNotEmpty()) {
        bulkSelected = emptySet()
    }

    val allAppsWithWeb = remember(installedApps, prefs.webShortcuts, prefs.customLabels) {
        val base = installedApps.map { app ->
            val custom = prefs.customLabels[app.packageName]
            if (!custom.isNullOrBlank()) app.copy(label = custom) else app
        }
        val webItems = prefs.webShortcuts.map { w ->
            InstalledApp(
                packageName = w.id,
                label = prefs.customLabels[w.id] ?: w.title,
                versionName = "",
                versionCode = 0L,
                type = AppType.WEB,
                source = AppSource.WEB,
                isSystemApp = false,
                isSideloaded = false,
                firstInstallTime = 0L,
                lastUpdateTime = 0L,
                webUrl = w.url
            )
        }
        base + webItems
    }

    val catalogLatestByPkg = remember(catalogGames) {
        catalogGames
            .groupBy { it.packageName }
            .mapValues { (_, releases) -> releases.maxByOrNull { it.versionCode } }
    }

    val activeTaskByPkg = remember(downloadTasks) {
        val activeStatuses = setOf(
            DownloadStatus.QUEUED,
            DownloadStatus.LISTING,
            DownloadStatus.DOWNLOADING,
            DownloadStatus.EXTRACTING,
            DownloadStatus.PAUSED,
            DownloadStatus.READY_TO_INSTALL,
            DownloadStatus.INSTALLING
        )
        downloadTasks
            .filter { it.status in activeStatuses }
            .associateBy { it.game.packageName }
    }

    val visibleApps = remember(allAppsWithWeb, prefs, searchQuery, activeFilter, catalogLatestByPkg) {
        val q = searchQuery.trim().lowercase()
        allAppsWithWeb.filter { app ->
            if (!prefs.showSystemApps && app.isSystemApp && app.type == AppType.SYSTEM) return@filter false
            if (prefs.hiddenPackages.contains(app.packageName)) return@filter false

            val matchesFilter = when (val f = activeFilter) {
                LibraryFilter.All -> true
                LibraryFilter.Games -> app.type == AppType.VR
                LibraryFilter.Favorites -> prefs.favoritePackages.contains(app.packageName)
                LibraryFilter.Sideloaded -> app.isSideloaded
                LibraryFilter.Apps -> app.type != AppType.VR
                is LibraryFilter.Group -> {
                    val grp = prefs.groups.firstOrNull { it.id == f.groupId }
                    grp?.packages?.contains(app.packageName) == true
                }
            }
            if (!matchesFilter) return@filter false

            if (q.isEmpty()) true
            else app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
        }.sortedWith(
            compareByDescending<InstalledApp> { prefs.favoritePackages.contains(it.packageName) }
                .thenBy { it.type != AppType.VR }
                .thenBy { it.label.lowercase() }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
    ) {
        when {
            isInitialLoading -> {
                GlassShimmerGrid(
                    columns = prefs.gridColumns,
                    spacingDp = prefs.cardSpacingDp,
                    statusLabel = "Loading library...",
                    aspectRatio = if (prefs.useLandscapeBanners) 16f / 9.2f else 1f
                )
            }
            visibleApps.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    GlassContainer(shape = RoundedCornerShape(28.dp), strong = true) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp)
                        ) {
                            Text("Nothing in this category", style = MaterialTheme.typography.titleLarge, color = g.textPrimary)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Tap the Library pill above to switch categories, or open Catalog to install games.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.textSecondary
                            )
                            Spacer(Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (activeFilter != LibraryFilter.All) {
                                    HorizonGlassButton(onClick = { viewModel.setLibraryFilter(LibraryFilter.All) }) {
                                        Text("Show All", color = g.textPrimary)
                                    }
                                }
                                HorizonPrimaryButton(onClick = { viewModel.selectTab(NavTab.CATALOG) }) {
                                    Text("Open Catalog")
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val gameCount = remember(visibleApps) { visibleApps.count { it.type == AppType.VR } }
                val appCount = remember(visibleApps) { visibleApps.count { it.type != AppType.VR } }
                val summaryText = remember(gameCount, appCount) {
                    buildList {
                        if (gameCount > 0) add("$gameCount ${if (gameCount == 1) "game" else "games"}")
                        if (appCount > 0) add("$appCount ${if (appCount == 1) "app" else "apps"}")
                    }.joinToString(" · ")
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Slim library utility strip: item summary left, expandable frosted sort pill right
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.labelMedium,
                            color = g.textMuted,
                            modifier = Modifier.padding(start = 4.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedVisibility(
                                visible = sortExpanded,
                                enter = expandHorizontally(tween(180)) + fadeIn(tween(150)),
                                exit = shrinkHorizontally(tween(150)) + fadeOut(tween(100))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .liquidGlass(shape = CircleShape, strong = false)
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LibrarySort.entries.forEach { sort ->
                                        val selected = prefs.librarySort == sort
                                        val pillBg by animateColorAsState(
                                            targetValue = if (selected) g.activePillBg else Color.Transparent,
                                            animationSpec = tween(140),
                                            label = "libSortBg"
                                        )
                                        val pillFg by animateColorAsState(
                                            targetValue = if (selected) g.activePillFg else g.textSecondary,
                                            animationSpec = tween(140),
                                            label = "libSortFg"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .height(28.dp)
                                                .clip(CircleShape)
                                                .background(pillBg)
                                                .clickable {
                                                    viewModel.setLibrarySort(sort)
                                                    sortExpanded = false
                                                }
                                                .padding(horizontal = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = sort.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = pillFg
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .liquidGlass(shape = CircleShape, strong = sortExpanded)
                                    .clickable { sortExpanded = !sortExpanded }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "Sort",
                                    tint = if (sortExpanded) g.textPrimary else g.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = prefs.librarySort.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (sortExpanded) g.textPrimary else g.textSecondary
                                )
                            }
                        }
                    }

                    // Each Library category + sort renders as its own clean view (fresh scroll at 0 + crisp crossfade)
                    AnimatedContent(
                        targetState = Pair(activeFilter, prefs.librarySort),
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) },
                        label = "libraryCategoryTab",
                        modifier = Modifier.weight(1f)
                    ) { (tabFilter, activeSort) ->
                        val tabApps = remember(
                            allAppsWithWeb,
                            prefs,
                            searchQuery,
                            tabFilter,
                            activeSort,
                            playtimeByPkg,
                            lastPlayedByPkg,
                            catalogLatestByPkg,
                            activeTaskByPkg
                        ) {
                            val q = searchQuery.trim().lowercase()
                            val filtered = allAppsWithWeb.filter { app ->
                                if (!prefs.showSystemApps && app.isSystemApp && app.type == AppType.SYSTEM) return@filter false
                                if (prefs.hiddenPackages.contains(app.packageName)) return@filter false
                                val ok = when (tabFilter) {
                                    LibraryFilter.All -> true
                                    LibraryFilter.Games -> app.type == AppType.VR
                                    LibraryFilter.Favorites -> prefs.favoritePackages.contains(app.packageName)
                                    LibraryFilter.Sideloaded -> app.isSideloaded
                                    LibraryFilter.Apps -> app.type != AppType.VR
                                    is LibraryFilter.Group -> {
                                        val grp = prefs.groups.firstOrNull { it.id == tabFilter.groupId }
                                        grp?.packages?.contains(app.packageName) == true
                                    }
                                }
                                if (!ok) return@filter false
                                if (q.isEmpty()) true
                                else app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
                            }
                            when (activeSort) {
                                LibrarySort.NAME_ASC -> filtered.sortedWith(
                                    compareByDescending<InstalledApp> { prefs.favoritePackages.contains(it.packageName) }
                                        .thenBy { it.label.lowercase() }
                                )
                                LibrarySort.RECENTLY_PLAYED -> filtered.sortedWith(
                                    compareByDescending<InstalledApp> {
                                        lastPlayedByPkg[it.packageName] ?: 0L
                                    }.thenByDescending {
                                        maxOf(it.firstInstallTime, it.lastUpdateTime)
                                    }.thenBy { it.label.lowercase() }
                                )
                                LibrarySort.MOST_PLAYED -> filtered.sortedWith(
                                    compareByDescending<InstalledApp> {
                                        playtimeByPkg[it.packageName] ?: 0L
                                    }.thenBy { it.label.lowercase() }
                                )
                                LibrarySort.RECENTLY_INSTALLED -> filtered.sortedWith(
                                    compareByDescending<InstalledApp> {
                                        maxOf(it.firstInstallTime, it.lastUpdateTime)
                                    }.thenBy { it.label.lowercase() }
                                )
                                LibrarySort.UPDATES_FIRST -> filtered.sortedWith(
                                    compareByDescending<InstalledApp> {
                                        activeTaskByPkg.containsKey(it.packageName)
                                    }.thenByDescending {
                                        val latest = catalogLatestByPkg[it.packageName]
                                        latest != null && latest.versionCode > it.versionCode
                                    }.thenBy { it.label.lowercase() }
                                )
                            }
                        }

                    val vrGames = remember(tabApps) { tabApps.filter { it.type == AppType.VR } }
                    val regularApps = remember(tabApps) { tabApps.filter { it.type != AppType.VR } }
                    val tabGridState = rememberLazyGridState()

                    if (vrGames.isEmpty() && regularApps.isNotEmpty()) {
                        // Phone / visionOS style compact app icon grid
                        LazyVerticalGrid(
                            state = tabGridState,
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 12.dp, bottom = if (editMode) 96.dp else 36.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(regularApps, key = { it.packageName }) { app ->
                                val isStarred = prefs.favoritePackages.contains(app.packageName)
                                val isSelectedInEdit = bulkSelected.contains(app.packageName)
                                SpatialAppIconTile(
                                    app = app,
                                    isStarred = isStarred,
                                    editMode = editMode,
                                    selectedInEdit = isSelectedInEdit,
                                    onClick = {
                                        if (editMode) {
                                            bulkSelected = if (isSelectedInEdit) {
                                                bulkSelected - app.packageName
                                            } else {
                                                bulkSelected + app.packageName
                                            }
                                        } else if (activity != null) {
                                            viewModel.launchInstalledApp(activity, app)
                                        }
                                    },
                                    onOpenMenu = { viewModel.openAppSheet(app) },
                                    onHoverChange = { hovered -> viewModel.setHoveredLibraryApp(app, hovered) }
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            state = tabGridState,
                            columns = GridCells.Fixed(prefs.gridColumns),
                            verticalArrangement = Arrangement.spacedBy(prefs.cardSpacingDp.dp),
                            horizontalArrangement = Arrangement.spacedBy(prefs.cardSpacingDp.dp),
                            contentPadding = PaddingValues(top = 6.dp, bottom = if (editMode) 96.dp else 32.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(vrGames, key = { it.packageName }) { app ->
                                val latestCatalog = catalogLatestByPkg[app.packageName]
                                val hasUpdate = latestCatalog != null && latestCatalog.versionCode > app.versionCode
                                val isStarred = prefs.favoritePackages.contains(app.packageName)
                                val isSelectedInEdit = bulkSelected.contains(app.packageName)
                                val playtimeText = PlaytimeTracker.formatPlaytime(playtimeByPkg[app.packageName] ?: 0L)

                                LauncherSpatialTile(
                                    app = app,
                                    isStarred = isStarred,
                                    hasUpdate = hasUpdate,
                                    activeTask = activeTaskByPkg[app.packageName],
                                    playtimeText = playtimeText,
                                    landscapeMode = prefs.useLandscapeBanners,
                                    showLabelAlways = prefs.showLabelsAlways,
                                    showSourceBadges = prefs.showSourceBadges,
                                    editMode = editMode,
                                    selectedInEdit = isSelectedInEdit,
                                    onClick = {
                                        if (editMode) {
                                            bulkSelected = if (isSelectedInEdit) {
                                                bulkSelected - app.packageName
                                            } else {
                                                bulkSelected + app.packageName
                                            }
                                        } else if (activity != null) {
                                            viewModel.launchInstalledApp(activity, app)
                                        }
                                    },
                                    onOpenMenu = { viewModel.openAppSheet(app) },
                                    onHoverChange = { hovered -> viewModel.setHoveredLibraryApp(app, hovered) }
                                )
                            }

                            if (regularApps.isNotEmpty()) {
                                item(key = "hdr_apps", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        text = "Apps",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = g.textSecondary,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp)
                                    )
                                }
                                item(key = "apps_icon_shelf", span = { GridItemSpan(maxLineSpan) }) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(20.dp)
                                    ) {
                                        regularApps.forEach { app ->
                                            val isStarred = prefs.favoritePackages.contains(app.packageName)
                                            val isSelectedInEdit = bulkSelected.contains(app.packageName)
                                            SpatialAppIconTile(
                                                app = app,
                                                isStarred = isStarred,
                                                editMode = editMode,
                                                selectedInEdit = isSelectedInEdit,
                                                onClick = {
                                                    if (editMode) {
                                                        bulkSelected = if (isSelectedInEdit) {
                                                            bulkSelected - app.packageName
                                                        } else {
                                                            bulkSelected + app.packageName
                                                        }
                                                    } else if (activity != null) {
                                                        viewModel.launchInstalledApp(activity, app)
                                                    }
                                                },
                                                onOpenMenu = { viewModel.openAppSheet(app) },
                                                onHoverChange = { hovered -> viewModel.setHoveredLibraryApp(app, hovered) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // Subtle floating indicator while MetaMetadata batch-hydrates in the background
        AnimatedVisibility(
            visible = isRefreshingArtwork && !isInitialLoading,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 20.dp)
        ) {
            FloatingStatusPill(text = "Updating banners...")
        }

        // Floating Bottom Edit Mode Action Bar
        if (editMode) {
            GlassContainer(
                shape = CircleShape,
                strong = true,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (bulkSelected.isEmpty()) "Tap apps to select" else "${bulkSelected.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = g.textPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    if (bulkSelected.isNotEmpty() && prefs.groups.isNotEmpty()) {
                        HorizonGlassButton(onClick = { showBulkGroupDialog = true }) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = HorizonColors.StatusIndigo, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to Group", color = g.textPrimary)
                        }
                    }
                    if (bulkSelected.isNotEmpty()) {
                        HorizonGlassButton(
                            onClick = {
                                viewModel.hidePackages(bulkSelected)
                                bulkSelected = emptySet()
                            }
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = g.textSecondary, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hide", color = g.textPrimary)
                        }
                    }
                    HorizonGlassButton(onClick = { showAddWebsiteDialog = true }) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = HorizonColors.MetaBlueBright, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Website", color = g.textPrimary)
                    }
                    HorizonPrimaryButton(onClick = { viewModel.setEditMode(false) }) {
                        Text("Done")
                    }
                }
            }
        }
    }

    if (showAddWebsiteDialog) {
        AddWebsiteDialog(
            onDismiss = { showAddWebsiteDialog = false },
            onAdd = { title, url ->
                viewModel.addWebShortcut(title, url)
                showAddWebsiteDialog = false
            }
        )
    }

    if (showBulkGroupDialog) {
        AlertDialog(
            onDismissRequest = { showBulkGroupDialog = false },
            containerColor = g.modalFrost,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Add ${bulkSelected.size} apps to group", color = g.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    prefs.groups.forEach { grp ->
                        HorizonGlassButton(
                            onClick = {
                                viewModel.addPackagesToGroup(grp.id, bulkSelected)
                                bulkSelected = emptySet()
                                showBulkGroupDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = HorizonColors.StatusIndigo, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(grp.name, color = g.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBulkGroupDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpatialAppIconTile(
    app: InstalledApp,
    isStarred: Boolean,
    editMode: Boolean,
    selectedInEdit: Boolean,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    onHoverChange: (Boolean) -> Unit
) {
    val g = LocalGlassTokens.current
    val context = LocalContext.current
    var hovered by remember { mutableStateOf(false) }
    val currentOnOpenMenu by rememberUpdatedState(onOpenMenu)
    val currentOnHoverChange by rememberUpdatedState(onHoverChange)

    var visualAssets by remember(app.packageName) {
        mutableStateOf<AppVisualAssets?>(AppIconCache.peek(app.packageName))
    }
    LaunchedEffect(app.packageName) {
        if (visualAssets == null) {
            visualAssets = AppIconCache.load(context, app.packageName, app.type == AppType.WEB)
        }
    }

    val scaleState = animateFloatAsState(
        targetValue = if (hovered) 1.09f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "appIconScale"
    )
    val hoverAlphaState = animateFloatAsState(
        targetValue = if (hovered) 1f else 0f,
        animationSpec = tween(140),
        label = "appIconHoverAlpha"
    )
    val dimAlphaState = animateFloatAsState(
        targetValue = if (editMode && !selectedInEdit) 0.48f else 1f,
        animationSpec = tween(160),
        label = "appIconDim"
    )

    val squircle = RoundedCornerShape(22.dp)
    val grad = visualAssets?.gradient ?: (Color(0xFF2855A8) to Color(0xFF192B5C))
    val borderColor = when {
        selectedInEdit -> HorizonColors.MetaBlueBright
        hovered -> Color.White.copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.24f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(100.dp)
            .graphicsLayer { alpha = dimAlphaState.value }
            .pointerInput(app.packageName) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> {
                                hovered = true
                                currentOnHoverChange(true)
                            }
                            PointerEventType.Exit -> {
                                hovered = false
                                currentOnHoverChange(false)
                            }
                            PointerEventType.Press -> {
                                if (event.buttons.isSecondaryPressed) {
                                    currentOnOpenMenu()
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onOpenMenu
            )
    ) {
        Box(
            modifier = Modifier
                .size(82.dp)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = 6.dp,
                        shape = squircle,
                        ambientColor = Color.Black.copy(alpha = 0.45f),
                        spotColor = Color.Black.copy(alpha = 0.45f)
                    )
                    .clip(squircle)
                    .background(Brush.linearGradient(listOf(grad.first, grad.second)))
                    .border(if (selectedInEdit || hovered) 1.5.dp else 0.9.dp, borderColor, squircle),
                contentAlignment = Alignment.Center
            ) {
                val bmp = visualAssets?.iconBitmap
                when {
                    !app.metaIconUrl.isNullOrBlank() -> {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(app.metaIconUrl)
                                .size(256, 256)
                                .crossfade(true)
                                .build(),
                            contentDescription = app.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    bmp != null -> {
                        Image(
                            bitmap = bmp,
                            contentDescription = app.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(15.dp))
                        )
                    }
                    app.type == AppType.WEB -> {
                        Icon(
                            Icons.Rounded.Language,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    else -> {
                        Text(
                            text = app.label.take(2).uppercase(),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            if (selectedInEdit) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(HorizonColors.MetaBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                }
            } else if (!editMode && hovered) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .graphicsLayer { alpha = hoverAlphaState.value }
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .clickable(onClick = onOpenMenu),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        contentDescription = "Manage",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isStarred) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(HorizonColors.StatusAmber)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = app.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (hovered) FontWeight.SemiBold else FontWeight.Medium,
                color = if (hovered) g.textPrimary else g.textSecondary,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun LauncherSpatialTile(
    app: InstalledApp,
    isStarred: Boolean,
    hasUpdate: Boolean,
    activeTask: DownloadTaskState?,
    playtimeText: String,
    landscapeMode: Boolean,
    showLabelAlways: Boolean,
    showSourceBadges: Boolean,
    editMode: Boolean,
    selectedInEdit: Boolean,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    onHoverChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val artworkModel: Any? = remember(app.metaBannerUrl, app.localThumbPath, app.metaIconUrl, landscapeMode) {
        when {
            landscapeMode && !app.metaBannerUrl.isNullOrBlank() -> app.metaBannerUrl
            !app.localThumbPath.isNullOrBlank() && File(app.localThumbPath).exists() -> File(app.localThumbPath)
            !app.metaIconUrl.isNullOrBlank() -> app.metaIconUrl
            !app.metaBannerUrl.isNullOrBlank() -> app.metaBannerUrl
            else -> null
        }
    }

    // Load icon + dominant color OFF the main thread so scrolling and launch NEVER stutter!
    var visualAssets by remember(app.packageName) {
        mutableStateOf<AppVisualAssets?>(AppIconCache.peek(app.packageName))
    }
    LaunchedEffect(app.packageName, artworkModel) {
        if (artworkModel == null && visualAssets == null) {
            visualAssets = AppIconCache.load(context, app.packageName, app.type == AppType.WEB)
        }
    }

    SpatialHoverCard(
        label = app.label,
        aspectRatio = if (landscapeMode) 16f / 9.2f else 1f,
        showLabelAlways = showLabelAlways || artworkModel == null,
        isStarred = isStarred,
        accentBorder = when {
            selectedInEdit -> HorizonColors.MetaBlueBright
            activeTask != null && (activeTask.status == DownloadStatus.READY_TO_INSTALL || activeTask.status == DownloadStatus.INSTALLING) ->
                if (activeTask.signatureConflict) HorizonColors.StatusRose else HorizonColors.StatusGreen
            activeTask != null && activeTask.status == DownloadStatus.EXTRACTING -> HorizonColors.StatusIndigo
            activeTask != null -> HorizonColors.MetaBlueBright
            else -> null
        },
        selectedDim = editMode && !selectedInEdit,
        onClick = onClick,
        onLongClick = onOpenMenu,
        onSecondaryClick = onOpenMenu,
        onHoverChange = onHoverChange,
        modifier = modifier,
        persistentOverlay = {
            val pct = activeTask?.let { (it.progress.coerceIn(0f, 1f) * 100).toInt() } ?: 0
            when {
                activeTask != null -> {
                    val (label, bg, fg) = when (activeTask.status) {
                        DownloadStatus.DOWNLOADING -> Triple("$pct%", HorizonColors.MetaBlue, Color.White)
                        DownloadStatus.EXTRACTING -> Triple("Extracting $pct%", HorizonColors.StatusIndigo, Color.White)
                        DownloadStatus.LISTING -> Triple("Preparing…", HorizonColors.MetaBlue, Color.White)
                        DownloadStatus.QUEUED -> Triple("Queued", Color.Black.copy(alpha = 0.68f), Color.White)
                        DownloadStatus.PAUSED -> Triple("Paused $pct%", Color.Black.copy(alpha = 0.68f), Color.White)
                        DownloadStatus.READY_TO_INSTALL, DownloadStatus.INSTALLING ->
                            if (activeTask.signatureConflict) {
                                Triple("Needs action", HorizonColors.StatusRose, Color.White)
                            } else {
                                Triple("Needs action", HorizonColors.StatusGreen, Color(0xFF04200C))
                            }
                        else -> Triple("", Color.Transparent, Color.Transparent)
                    }
                    if (label.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            GlassBadgePill(label, bg, fg, Color.Transparent)
                        }
                    }
                }
                hasUpdate -> {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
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
            }
            val persistentSourceTag = if (showSourceBadges && !editMode) {
                when (app.source) {
                    AppSource.SIDEQUEST -> "SideQuest"
                    AppSource.ENTITLED -> "Entitled"
                    AppSource.SIDELOADED -> "Sideload"
                    else -> null
                }
            } else {
                null
            }
            if (persistentSourceTag != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    GlassBadgePill(
                        text = persistentSourceTag,
                        bg = Color.Black.copy(alpha = 0.56f),
                        fg = Color.White.copy(alpha = 0.90f),
                        borderColor = Color.White.copy(alpha = 0.24f)
                    )
                }
            }
            if (activeTask != null && activeTask.status in setOf(
                    DownloadStatus.DOWNLOADING,
                    DownloadStatus.EXTRACTING,
                    DownloadStatus.LISTING,
                    DownloadStatus.PAUSED
                )
            ) {
                val barColor = when (activeTask.status) {
                    DownloadStatus.EXTRACTING -> HorizonColors.StatusIndigo
                    DownloadStatus.PAUSED -> Color.White.copy(alpha = 0.65f)
                    else -> HorizonColors.MetaBlueBright
                }
                if (activeTask.status == DownloadStatus.LISTING) {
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
                        progress = { activeTask.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp),
                        color = barColor,
                        trackColor = Color.Black.copy(alpha = 0.45f)
                    )
                }
            }
            if (selectedInEdit) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(HorizonColors.MetaBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        },
        hoverOverlay = { hoverAlpha ->
            if (!editMode && hoverAlpha > 0.02f) {
                // Top-left: playtime only (when no Update / active download badge)
                if (playtimeText.isNotEmpty() && !hasUpdate && activeTask == null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .alpha(hoverAlpha)
                    ) {
                        GlassBadgePill(
                            text = playtimeText,
                            bg = Color.Black.copy(alpha = 0.58f),
                            fg = Color.White
                        )
                    }
                }
                // Bottom-right: always the ONE consistent spot for source badges (fades in on hover if not already shown)
                val alreadyHasPersistentSource = showSourceBadges && app.source in setOf(
                    AppSource.SIDELOADED,
                    AppSource.SIDEQUEST,
                    AppSource.ENTITLED
                )
                if (!alreadyHasPersistentSource) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .alpha(hoverAlpha)
                    ) {
                        GlassBadgePill(
                            text = app.source.displayName,
                            bg = Color.Black.copy(alpha = 0.58f),
                            fg = Color.White.copy(alpha = 0.92f),
                            borderColor = Color.White.copy(alpha = 0.24f)
                        )
                    }
                }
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
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF161D2C))
                )
            } else {
                val assets = visualAssets
                val gradient = assets?.gradient ?: (Color(0xFF23304A) to Color(0xFF151C2C))
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(gradient.first, gradient.second))),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = assets?.iconBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = app.label,
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        } else if (app.type == AppType.WEB) {
                            Icon(Icons.Rounded.Language, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                        } else {
                            Text(
                                text = app.label.take(2).uppercase(),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun AddWebsiteDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    val g = LocalGlassTokens.current
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = g.modalFrost,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Add Website Shortcut", color = g.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Name (e.g. YouTube, Netflix)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL (e.g. youtube.com)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            HorizonPrimaryButton(onClick = { onAdd(title, url) }, enabled = title.isNotBlank() && url.isNotBlank()) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = g.textSecondary) }
        }
    )
}
