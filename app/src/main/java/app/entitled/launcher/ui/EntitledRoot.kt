package app.entitled.launcher.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.entitled.launcher.data.launcher.PlaytimeTracker
import app.entitled.launcher.data.model.AppGroup
import app.entitled.launcher.data.model.AppType
import app.entitled.launcher.data.model.CatalogSyncState
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.network.SelfUpdateState
import app.entitled.launcher.ui.screens.AmbientStatusStrip
import app.entitled.launcher.ui.screens.AppManagementOverlay
import app.entitled.launcher.ui.screens.CatalogGameDetailOverlay
import app.entitled.launcher.ui.screens.CatalogScreen
import app.entitled.launcher.ui.screens.CreateGroupOverlay
import app.entitled.launcher.ui.screens.DownloadsScreen
import app.entitled.launcher.ui.screens.GlobalSearchScreen
import app.entitled.launcher.ui.screens.InstallAssistantOverlay
import app.entitled.launcher.ui.screens.LauncherScreen
import app.entitled.launcher.ui.screens.OnboardingModal
import app.entitled.launcher.ui.screens.SettingsModal
import app.entitled.launcher.ui.screens.SystemStatusModal
import app.entitled.launcher.ui.theme.DarkGlassTokens
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.LightGlassTokens
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.SpatialWallpaperCanvas
import app.entitled.launcher.ui.theme.liquidGlass
import app.entitled.launcher.ui.theme.optionalBlur

@Composable
fun EntitledRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val activity = context as? Activity

    val selectedTab by viewModel.selectedTab.collectAsState()
    val libraryFilter by viewModel.libraryFilter.collectAsState()
    val catalogFilter by viewModel.catalogFilter.collectAsState()
    val catalogSort by viewModel.catalogSort.collectAsState()
    val downloadTasks by viewModel.downloadTasks.collectAsState()
    val syncState by viewModel.catalogSyncState.collectAsState()
    val catalogGames by viewModel.catalogGames.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()
    val prefs by viewModel.launcherPrefs.collectAsState()
    val showSettings by viewModel.showSettingsModal.collectAsState()
    val showSystemStatus by viewModel.showSystemStatusModal.collectAsState()
    val telemetry by viewModel.deviceTelemetry.collectAsState()
    val selectedAppSheet by viewModel.selectedAppSheet.collectAsState()
    val selectedCatalogSheet by viewModel.selectedCatalogSheet.collectAsState()
    val installAssistantTaskId by viewModel.installAssistantTaskId.collectAsState()
    val demoDownloadTasks by viewModel.demoDownloadTasks.collectAsState()
    val showCreateGroup by viewModel.showCreateGroupDialog.collectAsState()
    val searchExpanded by viewModel.searchExpanded.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val editMode by viewModel.editMode.collectAsState()
    val playtimeByPkg by viewModel.playtimeByPkg.collectAsState()
    val storage by viewModel.storage.collectAsState()
    val selfUpdateState by viewModel.selfUpdateState.collectAsState()
    val hasAppUpdate = selfUpdateState is SelfUpdateState.Available || selfUpdateState is SelfUpdateState.Downloading

    val snackbarHostState = remember { SnackbarHostState() }
    val glassTokens = if (prefs.darkGlass) DarkGlassTokens else LightGlassTokens
    var statusStripBottomPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val activeDownloadCount = remember(downloadTasks) {
        downloadTasks.count {
            it.status in setOf(
                DownloadStatus.QUEUED,
                DownloadStatus.LISTING,
                DownloadStatus.DOWNLOADING,
                DownloadStatus.EXTRACTING,
                DownloadStatus.READY_TO_INSTALL
            )
        }
    }

    val catalogLatestByPkg = remember(catalogGames) {
        catalogGames
            .groupBy { it.packageName }
            .mapValues { (_, releases) -> releases.maxByOrNull { it.versionCode } }
    }

    val installedByPkg = remember(installedApps) {
        installedApps.associateBy { it.packageName }
    }

    val tasksByHash = remember(downloadTasks) {
        downloadTasks.associateBy { it.game.releaseHash }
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

    val installAssistantTask = remember(installAssistantTaskId, downloadTasks, demoDownloadTasks) {
        installAssistantTaskId?.let { id ->
            downloadTasks.firstOrNull { it.id == id } ?: demoDownloadTasks.firstOrNull { it.id == id }
        }
    }

    val showOnboarding = !prefs.hasCompletedOnboarding
    val hasFullModal = showOnboarding || showSettings || selectedAppSheet != null || selectedCatalogSheet != null || showCreateGroup || installAssistantTask != null
    val wallpaperBlur by animateDpAsState(if (hasFullModal) 22.dp else 0.dp, tween(240), label = "wpBlur")
    val contentBlur by animateDpAsState(if (hasFullModal) 16.dp else 0.dp, tween(240), label = "contentBlur")

    val modalEnter = fadeIn(tween(200)) + scaleIn(
        initialScale = 0.90f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    )
    val modalExit = fadeOut(tween(150)) + scaleOut(targetScale = 0.94f)

    CompositionLocalProvider(LocalGlassTokens provides glassTokens) {
        Box(modifier = Modifier.fillMaxSize()) {
            SpatialWallpaperCanvas(
                style = prefs.wallpaperStyle,
                modifier = Modifier.optionalBlur(wallpaperBlur)
            )

            Scaffold(
                containerColor = Color.Transparent,
                modifier = Modifier.optionalBlur(contentBlur),
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = glassTokens.modalFrost,
                            contentColor = glassTokens.textPrimary,
                            shape = CircleShape
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(innerPadding)
                ) {
                    AmbientStatusStrip(
                        telemetry = telemetry,
                        active = showSystemStatus,
                        onClick = viewModel::toggleSystemStatusModal,
                        modifier = Modifier.onGloballyPositioned { coords ->
                            statusStripBottomPx = coords.positionInRoot().y + coords.size.height
                        }
                    )

                    SplitSpatialTopBar(
                        selectedTab = selectedTab,
                        libraryFilter = libraryFilter,
                        catalogFilter = catalogFilter,
                        catalogSort = catalogSort,
                        groups = prefs.groups,
                        favoritesCount = prefs.favoritePackages.size,
                        totalCatalogCount = catalogGames.size,
                        activeDownloadCount = activeDownloadCount,
                        hasAppUpdate = hasAppUpdate,
                        isSyncing = syncState is CatalogSyncState.Syncing,
                        searchExpanded = searchExpanded,
                        searchQuery = searchQuery,
                        editMode = editMode,
                        onSelectTab = viewModel::selectTab,
                        onSelectLibraryFilter = viewModel::setLibraryFilter,
                        onCreateGroup = { viewModel.setShowCreateGroupDialog(true) },
                        onSelectCatalogFilter = viewModel::setCatalogFilter,
                        onSelectCatalogSort = viewModel::setCatalogSort,
                        onToggleSearch = viewModel::toggleSearch,
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onToggleEditMode = { viewModel.setEditMode(!editMode) },
                        onQuickSync = { viewModel.syncFromTelegram(forceMetaDownload = false) },
                        onOpenSettings = viewModel::openSettingsModal
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        val contentKey: Any = if (searchExpanded && searchQuery.isNotBlank()) "search" else selectedTab
                        AnimatedContent(
                            targetState = contentKey,
                            transitionSpec = {
                                (fadeIn(tween(200)) + scaleIn(initialScale = 0.985f, animationSpec = tween(200))) togetherWith
                                    fadeOut(tween(140))
                            },
                            label = "mainTabContent"
                        ) { target ->
                            when (target) {
                                "search" -> GlobalSearchScreen(viewModel = viewModel)
                                NavTab.LAUNCHER -> LauncherScreen(viewModel = viewModel)
                                NavTab.CATALOG -> CatalogScreen(viewModel = viewModel)
                                NavTab.DOWNLOADS -> DownloadsScreen(viewModel = viewModel)
                            }
                        }
                    }
                }
            }

            // Floating Frosted Settings Modal
            AnimatedVisibility(visible = showSettings, enter = modalEnter, exit = modalExit) {
                SettingsModal(
                    viewModel = viewModel,
                    onDismiss = viewModel::closeSettingsModal
                )
            }

            // Top-right anchored Headset Telemetry Dropdown (drops directly beneath the status pill)
            val dropdownEnter = fadeIn(tween(150)) + scaleIn(
                initialScale = 0.94f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            val dropdownExit = fadeOut(tween(120)) + scaleOut(
                targetScale = 0.95f,
                transformOrigin = TransformOrigin(1f, 0f)
            )
            AnimatedVisibility(visible = showSystemStatus, enter = dropdownEnter, exit = dropdownExit) {
                val anchorTopDp = with(density) { statusStripBottomPx.toDp() }
                SystemStatusModal(
                    telemetry = telemetry,
                    storage = storage,
                    anchorTop = anchorTopDp,
                    onRefreshPing = viewModel::refreshNetworkPing,
                    onCopyIp = { ip -> viewModel.showMessage("Copied $ip") },
                    onDismiss = viewModel::closeSystemStatusModal
                )
            }

            // Floating Frosted App Management Sheet (•••, long-press, or Quest B button)
            AnimatedVisibility(visible = selectedAppSheet != null, enter = modalEnter, exit = modalExit) {
                selectedAppSheet?.let { app ->
                    val latestCat = catalogLatestByPkg[app.packageName]
                    val hasUpdate = latestCat != null && latestCat.versionCode > app.versionCode
                    val displayApp = prefs.customLabels[app.packageName]?.takeIf { it.isNotBlank() }
                        ?.let { app.copy(label = it) } ?: app

                    AppManagementOverlay(
                        app = displayApp,
                        isFavorite = prefs.favoritePackages.contains(app.packageName),
                        groups = prefs.groups,
                        catalogUpdate = if (hasUpdate) latestCat else null,
                        activeTask = activeTaskByPkg[app.packageName],
                        playtimeText = PlaytimeTracker.formatPlaytime(playtimeByPkg[app.packageName] ?: 0L),
                        onDismiss = viewModel::closeAppSheet,
                        onUpdate = { game ->
                            viewModel.closeAppSheet()
                            viewModel.enqueueDownload(game)
                            viewModel.selectTab(NavTab.DOWNLOADS)
                        },
                        onOpenDownloads = {
                            viewModel.closeAppSheet()
                            viewModel.selectTab(NavTab.DOWNLOADS)
                        },
                        onFinishInstall = { taskId ->
                            viewModel.closeAppSheet()
                            viewModel.openInstallAssistant(taskId)
                        },
                        onRename = { newName -> viewModel.setCustomLabel(app.packageName, newName) },
                        onToggleFavorite = { viewModel.toggleFavorite(app.packageName) },
                        onToggleGroup = { grpId -> viewModel.togglePackageInGroup(grpId, app.packageName) },
                        onCreateGroup = {
                            viewModel.closeAppSheet()
                            viewModel.setShowCreateGroupDialog(true)
                        },
                        onHide = {
                            viewModel.toggleHidden(app.packageName)
                            viewModel.closeAppSheet()
                        },
                        onAppInfo = {
                            viewModel.closeAppSheet()
                            viewModel.openAppInfo(app.packageName)
                        },
                        onUninstall = {
                            viewModel.closeAppSheet()
                            if (app.type == AppType.WEB) viewModel.removeWebShortcut(app.packageName)
                            else viewModel.uninstallPackage(app.packageName)
                        }
                    )
                }
            }

            // Floating Frosted Catalog Game Detail Sheet
            AnimatedVisibility(visible = selectedCatalogSheet != null, enter = modalEnter, exit = modalExit) {
                selectedCatalogSheet?.let { game ->
                    val installed = installedByPkg[game.packageName]
                    val task = tasksByHash[game.releaseHash]
                    val note = remember(game.releaseHash) { viewModel.readGameNote(game) }
                    CatalogGameDetailOverlay(
                        game = game,
                        installed = installed,
                        task = task,
                        note = note,
                        availableStorageBytes = storage.availableBytes,
                        onDismiss = viewModel::closeCatalogSheet,
                        onDownload = {
                            viewModel.closeCatalogSheet()
                            viewModel.enqueueDownload(game)
                            viewModel.selectTab(NavTab.DOWNLOADS)
                        },
                        onOpenDownloads = {
                            viewModel.closeCatalogSheet()
                            viewModel.selectTab(NavTab.DOWNLOADS)
                        },
                        onFinishInstall = { taskId ->
                            viewModel.closeCatalogSheet()
                            viewModel.openInstallAssistant(taskId)
                        }
                    )
                }
            }

            // Create Group Frosted Modal
            AnimatedVisibility(visible = showCreateGroup, enter = modalEnter, exit = modalExit) {
                CreateGroupOverlay(
                    onDismiss = { viewModel.setShowCreateGroupDialog(false) },
                    onCreate = { name ->
                        viewModel.createGroup(name)
                        viewModel.setShowCreateGroupDialog(false)
                    }
                )
            }

            // Guided Finish / Install Assistant Frosted Modal (handles signature conflicts + PackageInstaller callbacks)
            AnimatedVisibility(visible = installAssistantTask != null, enter = modalEnter, exit = modalExit) {
                installAssistantTask?.let { task ->
                    InstallAssistantOverlay(
                        task = task,
                        onDismiss = viewModel::closeInstallAssistant,
                        onUninstallExisting = { viewModel.uninstallPackage(task.game.packageName) },
                        onInstallNow = { viewModel.installDownload(task.id) }
                    )
                }
            }

            // First-launch guided onboarding modal
            AnimatedVisibility(visible = showOnboarding, enter = modalEnter, exit = modalExit) {
                OnboardingModal(
                    viewModel = viewModel,
                    onFinish = viewModel::completeOnboarding
                )
            }
        }
    }
}

/**
 * Clean dual-capsule spatial header:
 * - Left capsule: Pure Launcher tabs (All • Games • Apps • Starred • Custom Groups • +) — single row!
 * - Separate blue-tinted glass capsule beside it: Sideloading hub (Catalog • Downloads)
 *   with Catalog's filter/sort sub-bar flowing out seamlessly underneath when Catalog is active.
 * - Far right: Search, Edit/Sync, and Settings circular glass orbs.
 */
@Composable
private fun SplitSpatialTopBar(
    selectedTab: NavTab,
    libraryFilter: LibraryFilter,
    catalogFilter: CatalogFilter,
    catalogSort: CatalogSort,
    groups: List<AppGroup>,
    favoritesCount: Int,
    totalCatalogCount: Int,
    activeDownloadCount: Int,
    hasAppUpdate: Boolean,
    isSyncing: Boolean,
    searchExpanded: Boolean,
    searchQuery: String,
    editMode: Boolean,
    onSelectTab: (NavTab) -> Unit,
    onSelectLibraryFilter: (LibraryFilter) -> Unit,
    onCreateGroup: () -> Unit,
    onSelectCatalogFilter: (CatalogFilter) -> Unit,
    onSelectCatalogSort: (CatalogSort) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleEditMode: () -> Unit,
    onQuickSync: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val g = LocalGlassTokens.current
    val focusRequester = remember { FocusRequester() }
    val inLauncher = selectedTab == NavTab.LAUNCHER
    val inCatalog = selectedTab == NavTab.CATALOG
    val inDownloads = selectedTab == NavTab.DOWNLOADS

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 32.dp, end = 32.dp, top = 6.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (searchExpanded) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .liquidGlass(shape = CircleShape, strong = true)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = g.textSecondary, modifier = Modifier.size(20.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search installed apps & VR catalog...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.textMuted
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {}),
                            textStyle = TextStyle(color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            cursorBrush = SolidColor(HorizonColors.MetaBlue),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                        )
                    }
                    Box(
                        modifier = Modifier.size(30.dp).clip(CircleShape).clickable { onToggleSearch() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = g.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                // 1. Launcher Capsule (All • Games • Apps • Starred • Groups • +)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .liquidGlass(shape = CircleShape, strong = false)
                        .padding(4.dp)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LauncherSegmentPill(
                        label = "All",
                        selected = inLauncher && libraryFilter == LibraryFilter.All,
                        onClick = { onSelectLibraryFilter(LibraryFilter.All) }
                    )
                    LauncherSegmentPill(
                        label = "Games",
                        selected = inLauncher && libraryFilter == LibraryFilter.Games,
                        onClick = { onSelectLibraryFilter(LibraryFilter.Games) }
                    )
                    LauncherSegmentPill(
                        label = "Apps",
                        selected = inLauncher && libraryFilter == LibraryFilter.Apps,
                        onClick = { onSelectLibraryFilter(LibraryFilter.Apps) }
                    )
                    if (favoritesCount > 0) {
                        LauncherSegmentPill(
                            label = "★ Starred",
                            selected = inLauncher && libraryFilter == LibraryFilter.Favorites,
                            onClick = { onSelectLibraryFilter(LibraryFilter.Favorites) }
                        )
                    }
                    LauncherSegmentPill(
                        label = "Sideloaded",
                        selected = inLauncher && libraryFilter == LibraryFilter.Sideloaded,
                        onClick = { onSelectLibraryFilter(LibraryFilter.Sideloaded) }
                    )
                    groups.forEach { grp ->
                        LauncherSegmentPill(
                            label = grp.name,
                            selected = inLauncher && libraryFilter is LibraryFilter.Group && libraryFilter.groupId == grp.id,
                            onClick = { onSelectLibraryFilter(LibraryFilter.Group(grp.id, grp.name)) }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onCreateGroup),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "New group", tint = g.textSecondary, modifier = Modifier.size(19.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (inLauncher && editMode) g.activePillBg else Color.Transparent)
                            .clickable {
                                if (!inLauncher) onSelectTab(NavTab.LAUNCHER)
                                onToggleEditMode()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (inLauncher && editMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = "Edit mode",
                            tint = if (inLauncher && editMode) g.activePillFg else g.textSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                // 2. Visually Separate Sideloading Capsule (Catalog • Downloads) with subtle Horizon-blue glass tint
                Row(
                    modifier = Modifier
                        .height(50.dp)
                        .liquidGlass(
                            shape = CircleShape,
                            strong = inCatalog || inDownloads,
                            tint = HorizonColors.MetaBlue
                        )
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SideloadCapsuleTab(
                        icon = Icons.Rounded.Explore,
                        label = "Catalog",
                        selected = inCatalog,
                        isLoading = isSyncing,
                        onClick = { onSelectTab(NavTab.CATALOG) }
                    )
                    SideloadCapsuleTab(
                        icon = Icons.Rounded.Download,
                        label = "Downloads",
                        selected = inDownloads,
                        badgeCount = activeDownloadCount,
                        onClick = { onSelectTab(NavTab.DOWNLOADS) }
                    )
                }
            }

            // 3. Steady utility glass orbs (never add/remove buttons when switching tabs!)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularGlassOrb(
                    icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = "Search",
                    active = searchExpanded,
                    onClick = onToggleSearch
                )

                Box {
                    CircularGlassOrb(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        onClick = onOpenSettings
                    )
                    if (hasAppUpdate) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(HorizonColors.MetaBlueBright)
                        )
                    }
                }
            }
        }

        // Clean Catalog Filter & Sort sub-bar (only visible while browsing Catalog)
        AnimatedVisibility(
            visible = inCatalog && !searchExpanded,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .liquidGlass(shape = CircleShape, strong = false, tint = HorizonColors.MetaBlue)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SubBarPill("All ($totalCatalogCount)", catalogFilter == CatalogFilter.ALL) {
                            onSelectCatalogFilter(CatalogFilter.ALL)
                        }
                        SubBarPill("Updates", catalogFilter == CatalogFilter.UPDATES) {
                            onSelectCatalogFilter(CatalogFilter.UPDATES)
                        }
                        SubBarPill("Installed", catalogFilter == CatalogFilter.INSTALLED) {
                            onSelectCatalogFilter(CatalogFilter.INSTALLED)
                        }
                        SubBarPill("Under 2 GB", catalogFilter == CatalogFilter.UNDER_2GB) {
                            onSelectCatalogFilter(CatalogFilter.UNDER_2GB)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(g.textMuted.copy(alpha = 0.35f))
                        )
                        Spacer(Modifier.width(8.dp))
                        CatalogSort.entries.forEach { sort ->
                            SubBarPill(sort.label, catalogSort == sort) {
                                onSelectCatalogSort(sort)
                            }
                        }
                    }

                    // Subtle inline Sync action tucked neatly at the right end of Catalog's sub-bar
                    Row(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isSyncing, onClick = onQuickSync)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = g.textPrimary)
                        } else {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Sync", tint = g.textSecondary, modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = if (isSyncing) "Syncing" else "Sync",
                            style = MaterialTheme.typography.labelMedium,
                            color = g.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "pillScale")
    val bg by animateColorAsState(if (selected) g.activePillBg else Color.Transparent, tween(180), label = "pillBg")
    val fg by animateColorAsState(if (selected) g.activePillFg else g.textSecondary, tween(180), label = "pillFg")

    Box(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(42.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun SideloadCapsuleTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int = 0,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "slScale")
    val bgColor by animateColorAsState(if (selected) HorizonColors.MetaBlue else Color.Transparent, tween(180), label = "slBg")
    val fgColor by animateColorAsState(if (selected) Color.White else g.textPrimary.copy(alpha = 0.85f), tween(180), label = "slFg")

    Row(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(42.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = if (selected) Color.White else HorizonColors.MetaBlueBright
            )
        } else {
            Icon(icon, contentDescription = label, tint = fgColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1
        )
        if (badgeCount > 0 && !isLoading) {
            Spacer(Modifier.width(7.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else HorizonColors.MetaBlue),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    style = TextStyle(
                        color = if (selected) HorizonColors.MetaBlue else Color.White,
                        fontSize = 11.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    )
                )
            }
        }
    }
}

@Composable
private fun SubBarPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    val bg by animateColorAsState(if (selected) g.activePillBg else Color.Transparent, tween(160), label = "subBg")
    val fg by animateColorAsState(if (selected) g.activePillFg else g.textSecondary, tween(160), label = "subFg")
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun CircularGlassOrb(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    activeColor: Color? = null,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    val g = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "orbScale")
    val mod = if (active) {
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(50.dp)
            .clip(CircleShape)
            .background(activeColor ?: g.activePillBg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    } else {
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(50.dp)
            .liquidGlass(shape = CircleShape, strong = false)
            .clickable(interactionSource = interaction, indication = null, enabled = !isLoading, onClick = onClick)
    }

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = HorizonColors.MetaBlueBright)
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    active && activeColor != null -> Color.White
                    active -> g.activePillFg
                    else -> g.textPrimary
                },
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
