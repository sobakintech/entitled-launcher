package app.entitled.launcher.ui

import android.app.Activity
import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.entitled.launcher.EntitledApp
import app.entitled.launcher.data.install.StorageSummary
import app.entitled.launcher.data.launcher.QuestPlatform
import app.entitled.launcher.data.model.CatalogGame
import app.entitled.launcher.data.model.CatalogSyncState
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.DownloadTaskState
import app.entitled.launcher.data.model.InstalledApp
import app.entitled.launcher.data.model.LauncherPreferences
import app.entitled.launcher.data.model.LibrarySort
import app.entitled.launcher.data.model.MirrorConfig
import app.entitled.launcher.data.model.WallpaperStyle
import app.entitled.launcher.data.network.AppReleaseInfo
import app.entitled.launcher.data.network.SelfUpdateState
import app.entitled.launcher.data.system.DeviceTelemetry
import app.entitled.launcher.service.PowerAlertReceiver
import app.entitled.launcher.service.PowerMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NavTab {
    LAUNCHER,
    CATALOG,
    DOWNLOADS
}

sealed interface LibraryFilter {
    data object All : LibraryFilter
    data object Games : LibraryFilter
    data object Favorites : LibraryFilter
    data object Sideloaded : LibraryFilter
    data object Apps : LibraryFilter
    data class Group(val groupId: String, val groupName: String) : LibraryFilter
}

enum class CatalogSort(val label: String) {
    NAME_ASC("A–Z"),
    LAST_UPDATED_DESC("Newest"),
    SIZE_ASC("Smallest"),
    SIZE_DESC("Largest")
}

enum class CatalogFilter(val label: String) {
    ALL("All"),
    UPDATES("Updates"),
    INSTALLED("Installed"),
    UNDER_2GB("Under 2 GB")
}

data class PermissionStatus(
    val allFilesAccess: Boolean = false,
    val installUnknownApps: Boolean = false,
    val usageStatsAccess: Boolean = false,
    val notificationsGranted: Boolean = true
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as EntitledApp

    val mirrorConfig: StateFlow<MirrorConfig> = app.prefsStore.mirrorConfig
    val launcherPrefs: StateFlow<LauncherPreferences> = app.prefsStore.launcherPrefs
    val catalogGames: StateFlow<List<CatalogGame>> = app.catalogRepository.games
    val catalogSyncState: StateFlow<CatalogSyncState> = app.catalogRepository.syncState
    val downloadTasks: StateFlow<List<DownloadTaskState>> = app.downloadManager.tasks
    val installedApps: StateFlow<List<InstalledApp>> = app.launcherRepository.installedApps
    val isInitialLoadingApps: StateFlow<Boolean> = app.launcherRepository.isInitialLoading
    val isRefreshingArtwork: StateFlow<Boolean> = app.launcherRepository.isRefreshingArtwork

    private val _selectedTab = MutableStateFlow(NavTab.LAUNCHER)
    val selectedTab: StateFlow<NavTab> = _selectedTab.asStateFlow()

    private val _libraryFilter = MutableStateFlow<LibraryFilter>(LibraryFilter.All)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _catalogFilter = MutableStateFlow(CatalogFilter.ALL)
    val catalogFilter: StateFlow<CatalogFilter> = _catalogFilter.asStateFlow()

    private val _catalogSort = MutableStateFlow(CatalogSort.NAME_ASC)
    val catalogSort: StateFlow<CatalogSort> = _catalogSort.asStateFlow()

    private val _showSettingsModal = MutableStateFlow(false)
    val showSettingsModal: StateFlow<Boolean> = _showSettingsModal.asStateFlow()

    private val _showSystemStatusModal = MutableStateFlow(false)
    val showSystemStatusModal: StateFlow<Boolean> = _showSystemStatusModal.asStateFlow()

    val deviceTelemetry: StateFlow<DeviceTelemetry> = app.deviceMonitor.telemetry

    private val _selectedAppSheet = MutableStateFlow<InstalledApp?>(null)
    val selectedAppSheet: StateFlow<InstalledApp?> = _selectedAppSheet.asStateFlow()

    private val _selectedCatalogSheet = MutableStateFlow<CatalogGame?>(null)
    val selectedCatalogSheet: StateFlow<CatalogGame?> = _selectedCatalogSheet.asStateFlow()

    private val _installAssistantTaskId = MutableStateFlow<String?>(null)
    val installAssistantTaskId: StateFlow<String?> = _installAssistantTaskId.asStateFlow()

    private val _demoDownloadsEnabled = MutableStateFlow(false)
    val demoDownloadsEnabled: StateFlow<Boolean> = _demoDownloadsEnabled.asStateFlow()

    private val _demoDownloadTasks = MutableStateFlow<List<DownloadTaskState>>(emptyList())
    val demoDownloadTasks: StateFlow<List<DownloadTaskState>> = _demoDownloadTasks.asStateFlow()

    private val _showCreateGroupDialog = MutableStateFlow(false)
    val showCreateGroupDialog: StateFlow<Boolean> = _showCreateGroupDialog.asStateFlow()

    private var hoveredLibraryApp: InstalledApp? = null
    private var hoveredCatalogGame: CatalogGame? = null

    private val _openBubblePopover = MutableStateFlow<NavTab?>(null)
    val openBubblePopover: StateFlow<NavTab?> = _openBubblePopover.asStateFlow()

    private val _searchExpanded = MutableStateFlow(false)
    val searchExpanded: StateFlow<Boolean> = _searchExpanded.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _editMode = MutableStateFlow(false)
    val editMode: StateFlow<Boolean> = _editMode.asStateFlow()

    private val _playtimeByPkg = MutableStateFlow<Map<String, Long>>(emptyMap())
    val playtimeByPkg: StateFlow<Map<String, Long>> = _playtimeByPkg.asStateFlow()

    private val _lastPlayedByPkg = MutableStateFlow<Map<String, Long>>(emptyMap())
    val lastPlayedByPkg: StateFlow<Map<String, Long>> = _lastPlayedByPkg.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionStatus())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _storage = MutableStateFlow(StorageSummary(0L, 0L))
    val storage: StateFlow<StorageSummary> = _storage.asStateFlow()

    val selfUpdateState: StateFlow<SelfUpdateState> = app.appUpdater.state

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    @Volatile
    private var lastSystemRefreshMs: Long = 0L

    init {
        refreshInstalledApps()
        refreshSystemState(force = true)
        autoBootstrapIfNeeded()
        checkForAppUpdate(silent = true)
    }

    fun selectTab(tab: NavTab) {
        _openBubblePopover.value = null
        _selectedTab.value = tab
        _editMode.value = false
        if (tab == NavTab.DOWNLOADS) refreshSystemState()
    }

    fun dismissBubblePopover() {
        _openBubblePopover.value = null
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _selectedTab.value = NavTab.LAUNCHER
        _libraryFilter.value = filter
        _openBubblePopover.value = null
    }

    fun setCatalogFilter(filter: CatalogFilter) {
        _catalogFilter.value = filter
    }

    fun setCatalogSort(sort: CatalogSort) {
        _catalogSort.value = sort
    }

    fun openAppSheet(app: InstalledApp) {
        _openBubblePopover.value = null
        _selectedAppSheet.value = app
    }

    fun closeAppSheet() {
        _selectedAppSheet.value = null
    }

    fun openCatalogSheet(game: CatalogGame) {
        _openBubblePopover.value = null
        _selectedCatalogSheet.value = game
    }

    fun closeCatalogSheet() {
        _selectedCatalogSheet.value = null
    }

    fun openInstallAssistant(taskId: String) {
        if (!taskId.startsWith("demo_")) {
            app.downloadManager.refreshSignatureStatus(taskId)
        }
        _installAssistantTaskId.value = taskId
    }

    fun closeInstallAssistant() {
        _installAssistantTaskId.value = null
    }

    fun toggleDemoDownloads() {
        val next = !_demoDownloadsEnabled.value
        _demoDownloadsEnabled.value = next
        _demoDownloadTasks.value = if (next) buildDemoDownloadTasks() else emptyList()
    }

    private fun buildDemoDownloadTasks(): List<DownloadTaskState> {
        val withThumb = catalogGames.value.filter { !it.thumbnailPath.isNullOrBlank() }
        val pool = if (withThumb.size >= 8) withThumb.shuffled().take(8) else catalogGames.value.take(8)
        fun pick(index: Int, fallbackName: String, fallbackPkg: String, sizeMb: Double): CatalogGame {
            return pool.getOrNull(index) ?: CatalogGame(
                gameName = fallbackName,
                releaseName = "$fallbackName v1.0",
                packageName = fallbackPkg,
                versionCode = 100L,
                lastUpdated = "2026-05-01",
                sizeMb = sizeMb,
                releaseHash = "demo_hash_$index"
            )
        }
        return listOf(
            DownloadTaskState(
                id = "demo_ready_clean",
                game = pick(0, "Beat Saber", "com.beatgames.beatsaber", 1840.0),
                status = DownloadStatus.READY_TO_INSTALL,
                progress = 1f,
                obbFilesPlaced = 1,
                statusDetail = "Ready to finish"
            ),
            DownloadTaskState(
                id = "demo_ready_conflict",
                game = pick(1, "Cook-Out", "com.resolutiongames.cookout", 2150.0),
                status = DownloadStatus.READY_TO_INSTALL,
                progress = 1f,
                signatureConflict = true,
                errorMessage = "Installed copy has a different signature (e.g. Meta Store). Uninstall it first, then tap Finish.",
                statusDetail = "Signature mismatch — uninstall current version first"
            ),
            DownloadTaskState(
                id = "demo_downloading",
                game = pick(2, "BONELAB", "com.StressLevelZero.BONELAB", 7420.0),
                status = DownloadStatus.DOWNLOADING,
                progress = 0.64f,
                downloadedBytes = 1_648_000_000L,
                totalBytes = 2_575_000_000L,
                speedBytesPerSec = 29_800_000L,
                etaSeconds = 31L,
                currentPart = 2,
                totalParts = 3,
                statusDetail = "Part 2/3 — release.7z.002"
            ),
            DownloadTaskState(
                id = "demo_extracting",
                game = pick(3, "SUPERHOT VR", "com.superhot.superhotvr", 1980.0),
                status = DownloadStatus.EXTRACTING,
                progress = 0.42f,
                statusDetail = "Extracting (42%)..."
            ),
            DownloadTaskState(
                id = "demo_paused",
                game = pick(4, "Pistol Whip", "com.cloudheadgames.pistolwhip", 2640.0),
                status = DownloadStatus.PAUSED,
                progress = 0.35f,
                statusDetail = "Paused — tap Resume to continue"
            ),
            DownloadTaskState(
                id = "demo_queued",
                game = pick(5, "Walkabout Mini Golf", "com.MightyCoconut.WalkaboutMiniGolf", 3120.0),
                status = DownloadStatus.QUEUED,
                statusDetail = "Queued for download"
            ),
            DownloadTaskState(
                id = "demo_completed",
                game = pick(6, "Job Simulator", "com.OwlchemyLabs.JobSimulator", 1420.0),
                status = DownloadStatus.COMPLETED,
                progress = 1f,
                statusDetail = "Installed"
            ),
            DownloadTaskState(
                id = "demo_failed",
                game = pick(7, "Blade & Sorcery: Nomad", "com.Warpfrog.BladeAndSorcery", 5180.0),
                status = DownloadStatus.FAILED,
                errorMessage = "Connection reset by peer",
                statusDetail = "Connection reset by peer"
            )
        )
    }

    fun setShowCreateGroupDialog(show: Boolean) {
        if (show) _openBubblePopover.value = null
        _showCreateGroupDialog.value = show
    }

    fun setHoveredLibraryApp(app: InstalledApp?, hovered: Boolean) {
        if (hovered) {
            hoveredLibraryApp = app
        } else if (hoveredLibraryApp?.packageName == app?.packageName) {
            hoveredLibraryApp = null
        }
    }

    fun setHoveredCatalogGame(game: CatalogGame?, hovered: Boolean) {
        if (hovered) {
            hoveredCatalogGame = game
        } else if (hoveredCatalogGame?.releaseHash == game?.releaseHash) {
            hoveredCatalogGame = null
        }
    }

    /**
     * Quest controller B button:
     * - Dismisses any open overlay / popover / search / edit mode first
     * - Otherwise opens the Game Management / Game Info sheet for the currently hovered card!
     */
    fun handleControllerBButton(): Boolean {
        if (_openBubblePopover.value != null) {
            _openBubblePopover.value = null
            return true
        }
        if (_showCreateGroupDialog.value) {
            _showCreateGroupDialog.value = false
            return true
        }
        if (_installAssistantTaskId.value != null) {
            _installAssistantTaskId.value = null
            return true
        }
        if (_selectedAppSheet.value != null) {
            _selectedAppSheet.value = null
            return true
        }
        if (_selectedCatalogSheet.value != null) {
            _selectedCatalogSheet.value = null
            return true
        }
        if (_showSettingsModal.value) {
            _showSettingsModal.value = false
            return true
        }
        if (_showSystemStatusModal.value) {
            closeSystemStatusModal()
            return true
        }
        if (_searchExpanded.value) {
            toggleSearch()
            return true
        }
        if (_editMode.value) {
            _editMode.value = false
            return true
        }
        if (_selectedTab.value == NavTab.LAUNCHER && hoveredLibraryApp != null) {
            _selectedAppSheet.value = hoveredLibraryApp
            return true
        }
        if (_selectedTab.value == NavTab.CATALOG && hoveredCatalogGame != null) {
            _selectedCatalogSheet.value = hoveredCatalogGame
            return true
        }
        return false
    }

    fun handleBackOrControllerB(): Boolean = handleControllerBButton()

    fun openSettingsModal() {
        _openBubblePopover.value = null
        refreshSystemState(force = true)
        _showSettingsModal.value = true
    }

    fun closeSettingsModal() {
        _showSettingsModal.value = false
    }

    fun toggleSystemStatusModal() {
        if (_showSystemStatusModal.value) {
            closeSystemStatusModal()
        } else {
            openSystemStatusModal()
        }
    }

    fun openSystemStatusModal() {
        _openBubblePopover.value = null
        refreshSystemState(force = true)
        app.deviceMonitor.setHighFrequency(true)
        _showSystemStatusModal.value = true
    }

    fun closeSystemStatusModal() {
        _showSystemStatusModal.value = false
        app.deviceMonitor.setHighFrequency(false)
    }

    fun startTelemetry() {
        app.deviceMonitor.startMonitoring()
    }

    fun stopTelemetry() {
        app.deviceMonitor.stopMonitoring()
    }

    fun refreshNetworkPing() {
        app.deviceMonitor.refreshPing()
    }

    fun showMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun toggleSearch() {
        val next = !_searchExpanded.value
        _searchExpanded.value = next
        if (!next) _searchQuery.value = ""
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setEditMode(enabled: Boolean) {
        _editMode.value = enabled
    }

    fun refreshSystemState(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastSystemRefreshMs < 5_000L) return
        lastSystemRefreshMs = now
        viewModelScope.launch(Dispatchers.IO) {
            val perms = readPermissions()
            val stor = app.appInstaller.getStorageSummary()
            val usage = app.playtimeTracker.loadUsageSnapshot()
            _permissions.value = perms
            _storage.value = stor
            _playtimeByPkg.value = usage.playtimeByPkg
            _lastPlayedByPkg.value = usage.lastPlayedByPkg
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            app.launcherRepository.refreshInstalledApps()
        }
    }

    fun refreshPlaytime() {
        viewModelScope.launch {
            val snap = app.playtimeTracker.loadUsageSnapshot()
            _playtimeByPkg.value = snap.playtimeByPkg
            _lastPlayedByPkg.value = snap.lastPlayedByPkg
        }
    }

    fun onPackageChanged(packageName: String?, removed: Boolean = false) {
        if (!packageName.isNullOrBlank()) {
            if (removed) {
                app.downloadManager.onPackageRemoved(packageName)
            } else {
                app.downloadManager.onPackageInstalled(packageName)
            }
        }
        refreshInstalledApps()
        refreshSystemState()
    }

    private fun autoBootstrapIfNeeded() {
        viewModelScope.launch {
            val prefs = launcherPrefs.value
            val config = mirrorConfig.value
            val hasGames = catalogGames.value.isNotEmpty()
            if (prefs.autoFetchTelegramOnStart && (!config.isConfigured || !hasGames)) {
                app.catalogRepository.syncFromTelegramAndRefresh(forceMetaDownload = false)
            }
        }
    }

    fun syncFromTelegram(forceMetaDownload: Boolean = false) {
        viewModelScope.launch {
            val res = app.catalogRepository.syncFromTelegramAndRefresh(forceMetaDownload)
            res.onSuccess { count ->
                _messages.tryEmit("Synced $count games")
                refreshInstalledApps()
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Sync failed")
            }
        }
    }

    fun refreshCatalogOnly(forceDownload: Boolean = false) {
        viewModelScope.launch {
            val res = app.catalogRepository.refreshCatalog(forceDownload)
            res.onSuccess { count ->
                _messages.tryEmit("Catalog updated: $count games")
                refreshInstalledApps()
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Catalog refresh failed")
            }
        }
    }

    fun importPublicJson(rawJson: String) {
        val parsed = app.telegramFetcher.parseManualJson(rawJson)
        parsed.onSuccess { payload ->
            app.prefsStore.updateMirrorConfig {
                it.copy(
                    baseUri = payload.baseUri,
                    passwordBase64 = payload.password,
                    metaEtag = "",
                    metaLastModified = ""
                )
            }
            _messages.tryEmit("Public JSON saved — syncing...")
            refreshCatalogOnly(forceDownload = true)
        }.onFailure { err ->
            _messages.tryEmit(err.message ?: "Invalid JSON")
        }
    }

    fun updateMirrorSettings(
        telegramChannel: String,
        apiKey: String,
        clientId: String,
        buildSecret: String
    ) {
        app.prefsStore.updateMirrorConfig {
            it.copy(
                telegramChannel = telegramChannel.trim().removePrefix("@").ifBlank { "the_vrSrc" },
                apiKey = apiKey.trim(),
                clientId = clientId.trim(),
                buildSecret = buildSecret.trim()
            )
        }
        app.mirrorHttp.invalidateDynamicKey()
        _messages.tryEmit("Mirror settings saved")
    }

    fun enqueueDownload(game: CatalogGame) {
        app.downloadManager.enqueue(game)
        _messages.tryEmit("Queued ${game.gameName}")
    }

    fun pauseDownload(taskId: String) {
        if (taskId.startsWith("demo_")) {
            _demoDownloadTasks.value = _demoDownloadTasks.value.map {
                if (it.id == taskId) it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, etaSeconds = -1L, statusDetail = "Paused — tap Resume to continue") else it
            }
            return
        }
        app.downloadManager.pause(taskId)
    }

    fun resumeDownload(taskId: String) {
        if (taskId.startsWith("demo_")) {
            _demoDownloadTasks.value = _demoDownloadTasks.value.map {
                if (it.id == taskId) it.copy(status = DownloadStatus.DOWNLOADING, speedBytesPerSec = 24_500_000L, etaSeconds = 48L, statusDetail = "Part 1/2 — release.7z.001") else it
            }
            return
        }
        app.downloadManager.resume(taskId)
    }

    fun cancelDownload(taskId: String) {
        if (taskId.startsWith("demo_")) {
            _demoDownloadTasks.value = _demoDownloadTasks.value.filterNot { it.id == taskId }
            return
        }
        app.downloadManager.cancel(taskId)
    }

    fun removeDownload(taskId: String) {
        if (taskId.startsWith("demo_")) {
            _demoDownloadTasks.value = _demoDownloadTasks.value.filterNot { it.id == taskId }
            return
        }
        app.downloadManager.removeTask(taskId)
    }

    fun installDownload(taskId: String) {
        if (taskId.startsWith("demo_")) {
            _demoDownloadTasks.value = _demoDownloadTasks.value.map {
                if (it.id == taskId) it.copy(status = DownloadStatus.COMPLETED, signatureConflict = false, progress = 1f, statusDetail = "Installed") else it
            }
            closeInstallAssistant()
            return
        }
        if (!app.appInstaller.canInstallUnknownApps()) {
            _messages.tryEmit("Grant 'Install Unknown Apps' first")
            app.appInstaller.openInstallUnknownAppsSettings()
            return
        }
        app.downloadManager.triggerInstall(taskId)
    }

    fun readGameNote(game: CatalogGame): String? = app.catalogRepository.readGameNote(game)

    fun launchInstalledApp(activity: Activity, installedApp: InstalledApp) {
        QuestPlatform.launchApp(activity, installedApp.packageName, installedApp.type, installedApp.webUrl)
            .onFailure { err ->
                _messages.tryEmit("Cannot launch ${installedApp.label}: ${err.message}")
            }
    }

    fun uninstallPackage(packageName: String) = app.appInstaller.requestUninstall(packageName)
    fun openAppInfo(packageName: String) = app.appInstaller.openAppInfo(packageName)

    fun openAllFilesAccessSettings() = app.appInstaller.openAllFilesAccessSettings()
    fun openInstallUnknownAppsSettings() = app.appInstaller.openInstallUnknownAppsSettings()
    fun openUsageStatsSettings() = app.playtimeTracker.openUsageStatsSettings()

    fun toggleFavorite(packageName: String) = app.prefsStore.toggleFavorite(packageName)
    fun toggleHidden(packageName: String) = app.prefsStore.toggleHidden(packageName)
    fun hidePackages(packages: Set<String>) = app.prefsStore.hidePackages(packages)
    fun createGroup(name: String) = app.prefsStore.createGroup(name)
    fun deleteGroup(groupId: String) {
        app.prefsStore.deleteGroup(groupId)
        val cur = _libraryFilter.value
        if (cur is LibraryFilter.Group && cur.groupId == groupId) {
            _libraryFilter.value = LibraryFilter.All
        }
    }
    fun togglePackageInGroup(groupId: String, packageName: String) =
        app.prefsStore.togglePackageInGroup(groupId, packageName)
    fun addPackagesToGroup(groupId: String, packages: Set<String>) =
        app.prefsStore.setPackagesInGroup(groupId, packages)
    fun setCustomLabel(packageName: String, label: String?) =
        app.prefsStore.setCustomLabel(packageName, label)
    fun addWebShortcut(title: String, url: String) {
        app.prefsStore.addWebShortcut(title, url)
        _messages.tryEmit("Added website shortcut")
    }
    fun removeWebShortcut(id: String) = app.prefsStore.removeWebShortcut(id)

    fun updateGridColumns(cols: Int) =
        app.prefsStore.updateLauncherPrefs { it.copy(gridColumns = cols.coerceIn(3, 6)) }

    fun updateCardSpacing(dp: Int) =
        app.prefsStore.updateLauncherPrefs { it.copy(cardSpacingDp = dp.coerceIn(10, 32)) }

    fun setWallpaperStyle(style: WallpaperStyle) {
        val suggestedDark = style != WallpaperStyle.GLACIER_FROST
        app.prefsStore.updateLauncherPrefs {
            it.copy(wallpaperStyle = style, darkGlass = suggestedDark)
        }
    }

    fun setDarkGlass(dark: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(darkGlass = dark) }

    fun setShowLabelsAlways(always: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(showLabelsAlways = always) }

    fun setShowSourceBadges(show: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(showSourceBadges = show) }

    fun setLibrarySort(sort: LibrarySort) =
        app.prefsStore.updateLauncherPrefs { it.copy(librarySort = sort) }

    fun setShowSystemApps(show: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(showSystemApps = show) }

    fun setUseLandscapeBanners(enabled: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(useLandscapeBanners = enabled) }

    fun setDeleteArchiveAfterExtract(enabled: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(deleteArchiveAfterExtract = enabled) }

    fun setAutoFetchTelegramOnStart(enabled: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(autoFetchTelegramOnStart = enabled) }

    fun setLaunchOnBoot(enabled: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(launchOnBoot = enabled) }

    fun setPowerDisconnectAlert(enabled: Boolean) {
        app.prefsStore.updateLauncherPrefs { it.copy(powerDisconnectAlert = enabled) }
        PowerMonitorService.syncState(app, enabled)
    }

    fun setPowerDisconnectSound(enabled: Boolean) =
        app.prefsStore.updateLauncherPrefs { it.copy(powerDisconnectSound = enabled) }

    fun testPowerDisconnectAlert() {
        val playSound = launcherPrefs.value.powerDisconnectSound
        PowerAlertReceiver.postDisconnectAlert(
            context = app,
            playChime = playSound,
            isTest = true
        )
    }

    fun completeOnboarding() =
        app.prefsStore.updateLauncherPrefs { it.copy(hasCompletedOnboarding = true) }

    fun shouldForcePermissionRefresh(): Boolean =
        _showSettingsModal.value || !launcherPrefs.value.hasCompletedOnboarding

    fun checkForAppUpdate(silent: Boolean = false) {
        val current = app.appUpdater.state.value
        if (current is SelfUpdateState.Checking || current is SelfUpdateState.Downloading || current is SelfUpdateState.Installing) {
            return
        }
        if (!silent) {
            app.appUpdater.setState(SelfUpdateState.Checking)
        }
        viewModelScope.launch {
            app.appUpdater.checkLatestRelease()
                .onSuccess { release ->
                    app.appUpdater.setState(
                        when {
                            release != null -> SelfUpdateState.Available(release)
                            !silent -> SelfUpdateState.UpToDate
                            else -> SelfUpdateState.Idle
                        }
                    )
                }
                .onFailure { err ->
                    if (!silent) {
                        app.appUpdater.setState(SelfUpdateState.Error(err.message ?: "Update check failed"))
                    }
                }
        }
    }

    fun installSelfUpdate() {
        val release: AppReleaseInfo = when (val s = app.appUpdater.state.value) {
            is SelfUpdateState.Available -> s.release
            else -> return
        }
        if (!app.appInstaller.canInstallUnknownApps()) {
            _messages.tryEmit("Grant 'Install unknown apps' first")
            app.appInstaller.openInstallUnknownAppsSettings()
            return
        }
        app.appUpdater.setState(SelfUpdateState.Downloading(release, 0f))
        viewModelScope.launch {
            app.appUpdater.downloadReleaseApk(release) { progress ->
                app.appUpdater.setState(SelfUpdateState.Downloading(release, progress))
            }.onSuccess { apkFile ->
                app.appUpdater.setState(SelfUpdateState.Installing(release))
                val res = app.appInstaller.installViaPackageInstaller(apkFile, "self_update", app.packageName)
                res.onFailure {
                    app.appInstaller.launchApkInstallerFallback(apkFile)
                        .onFailure { err ->
                            app.appUpdater.setState(SelfUpdateState.Error(err.message ?: "Could not start installer"))
                        }
                }
            }.onFailure { err ->
                app.appUpdater.setState(SelfUpdateState.Error(err.message ?: "Download failed"))
            }
        }
    }

    private fun readPermissions(): PermissionStatus = PermissionStatus(
        allFilesAccess = app.appInstaller.hasAllFilesAccess(),
        installUnknownApps = app.appInstaller.canInstallUnknownApps(),
        usageStatsAccess = app.playtimeTracker.hasUsageStatsPermission(),
        notificationsGranted = PowerAlertReceiver.hasNotificationPermission(app)
    )
}
