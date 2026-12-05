package app.entitled.launcher.data.launcher

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import app.entitled.launcher.data.catalog.CatalogRepository
import app.entitled.launcher.data.model.AppType
import app.entitled.launcher.data.model.InstalledApp
import app.entitled.launcher.data.model.MetaMetadataEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class LauncherRepository(
    private val context: Context,
    private val metaMetadata: MetaMetadataRepository,
    private val catalogRepository: CatalogRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val enriching = AtomicBoolean(false)

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps.asStateFlow()

    private val _isInitialLoading = MutableStateFlow(true)
    val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

    private val _isRefreshingArtwork = MutableStateFlow(false)
    val isRefreshingArtwork: StateFlow<Boolean> = _isRefreshingArtwork.asStateFlow()

    init {
        // When catalog finishes syncing, enrich installed apps with official catalog titles & thumbnails
        scope.launch {
            catalogRepository.games.collect { catalogList ->
                if (catalogList.isEmpty()) return@collect
                _installedApps.update { current ->
                    if (current.isEmpty()) return@update current
                    current.map { item ->
                        val cachedMeta = metaMetadata.getCachedForPackage(item.packageName)
                        val catalogName = catalogRepository.findGameNameForPackage(item.packageName)
                        val catalogThumb = item.localThumbPath ?: catalogRepository.findThumbnailForPackage(item.packageName)
                        val betterLabel = cachedMeta?.name?.takeIf { it.isNotBlank() }
                            ?: catalogName?.takeIf { it.isNotBlank() }
                            ?: item.label
                        if (betterLabel != item.label || catalogThumb != item.localThumbPath) {
                            item.copy(label = betterLabel, localThumbPath = catalogThumb)
                        } else {
                            item
                        }
                    }
                }
            }
        }
    }

    suspend fun refreshInstalledApps() = withContext(Dispatchers.IO) {
        if (_installedApps.value.isEmpty()) {
            _isInitialLoading.value = true
        }
        val pm = context.packageManager
        val selfPkg = context.packageName
        val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)

        val apps = packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            if (!appInfo.enabled) return@mapNotNull null
            if (pkgInfo.packageName == selfPkg) return@mapNotNull null
            if (QuestPlatform.excludedSystemPackages.contains(pkgInfo.packageName)) return@mapNotNull null
            if (pkgInfo.packageName.startsWith("com.meta.shell.env.")) return@mapNotNull null

            val appType = QuestPlatform.classifyApp(context, appInfo)
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

            val hasLaunchIntent = pm.getLaunchIntentForPackage(pkgInfo.packageName) != null ||
                pm.getLeanbackLaunchIntentForPackage(pkgInfo.packageName) != null ||
                appType == AppType.VR ||
                appType == AppType.PANEL

            if (!hasLaunchIntent) return@mapNotNull null

            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }

            val installerPkg = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkgInfo.packageName).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstallerPackageName(pkgInfo.packageName)
                }
            }.getOrNull()

            val source = when {
                isSystem -> app.entitled.launcher.data.model.AppSource.SYSTEM
                installerPkg == "com.oculus.ocms" -> app.entitled.launcher.data.model.AppSource.META_STORE
                installerPkg == context.packageName -> app.entitled.launcher.data.model.AppSource.ENTITLED
                installerPkg != null && (installerPkg == "quest.side.vr" || installerPkg.contains("sidequest", ignoreCase = true)) ->
                    app.entitled.launcher.data.model.AppSource.SIDEQUEST
                else -> app.entitled.launcher.data.model.AppSource.SIDELOADED
            }

            val isSideloaded = source == app.entitled.launcher.data.model.AppSource.SIDELOADED ||
                source == app.entitled.launcher.data.model.AppSource.SIDEQUEST ||
                source == app.entitled.launcher.data.model.AppSource.ENTITLED

            val rawLabel = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(pkgInfo.packageName)

            // Apply disk-cached MetaMetadata & catalog title immediately so banners/names NEVER jump!
            val cachedMeta = metaMetadata.getCachedForPackage(pkgInfo.packageName)
            val catalogName = catalogRepository.findGameNameForPackage(pkgInfo.packageName)
            val banner = cachedMeta?.landscape ?: cachedMeta?.hero ?: cachedMeta?.square
            val icon = cachedMeta?.icon ?: cachedMeta?.square
            val finalLabel = cachedMeta?.name?.takeIf { it.isNotBlank() }
                ?: catalogName?.takeIf { it.isNotBlank() }
                ?: humanizeRawLabel(rawLabel)

            InstalledApp(
                packageName = pkgInfo.packageName,
                label = finalLabel,
                versionName = pkgInfo.versionName.orEmpty(),
                versionCode = versionCode,
                type = appType,
                source = source,
                isSystemApp = isSystem,
                isSideloaded = isSideloaded,
                firstInstallTime = pkgInfo.firstInstallTime,
                lastUpdateTime = pkgInfo.lastUpdateTime,
                metaBannerUrl = banner,
                metaIconUrl = icon,
                localThumbPath = catalogRepository.findThumbnailForPackage(pkgInfo.packageName)
            )
        }.sortedWith(compareBy<InstalledApp>({ it.type != AppType.VR }, { it.label.lowercase() }))

        _installedApps.value = apps
        _isInitialLoading.value = false

        // Batch-fetch only uncached MetaMetadata in ONE smooth pass (zero per-app jumping!)
        val uncached = apps.filter {
            it.metaBannerUrl == null &&
                it.metaIconUrl == null &&
                (!it.isSystemApp || it.type == AppType.VR || it.type == AppType.PANEL)
        }
        if (uncached.isNotEmpty()) {
            enrichBatchAsync(uncached)
        }
    }

    private fun enrichBatchAsync(candidates: List<InstalledApp>) {
        if (!enriching.compareAndSet(false, true)) return
        scope.launch {
            _isRefreshingArtwork.value = true
            try {
                val results: Map<String, MetaMetadataEntry> = coroutineScope {
                    candidates.map { app ->
                        async {
                            val entry = metaMetadata.getForPackage(app.packageName)
                            if (entry != null) app.packageName to entry else null
                        }
                    }.awaitAll().filterNotNull().toMap()
                }

                if (results.isNotEmpty()) {
                    _installedApps.update { current ->
                        current.map { item ->
                            val entry = results[item.packageName] ?: return@map item
                            val banner = entry.landscape ?: entry.hero ?: entry.square
                            val icon = entry.icon ?: entry.square
                            item.copy(
                                label = entry.name?.takeIf { it.isNotBlank() } ?: item.label,
                                metaBannerUrl = banner ?: item.metaBannerUrl,
                                metaIconUrl = icon ?: item.metaIconUrl
                            )
                        }
                    }
                }
            } finally {
                _isRefreshingArtwork.value = false
                enriching.set(false)
            }
        }
    }

    private fun humanizeRawLabel(raw: String): String {
        val trimmed = raw.trim()
        // Convert raw Unity/Android snake_case identifiers like "neko_atsume_purrfect" into readable titles
        if (trimmed.contains('_') && !trimmed.contains(' ') && !trimmed.contains('.')) {
            return trimmed
                .split('_')
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                }
        }
        return trimmed
    }
}
