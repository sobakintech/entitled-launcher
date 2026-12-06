package app.entitled.launcher.data.model

import android.util.Base64
import kotlinx.serialization.Serializable

@Serializable
data class MirrorConfig(
    val baseUri: String = "",
    val passwordBase64: String = "",
    val telegramChannel: String = "the_vrSrc",
    val apiKey: String = "",
    val clientId: String = "",
    val buildSecret: String = "",
    val lastSyncedEpochMs: Long = 0L,
    val metaEtag: String = "",
    val metaLastModified: String = ""
) {
    val decodedPassword: String
        get() {
            if (passwordBase64.isBlank()) return ""
            return try {
                String(Base64.decode(passwordBase64.trim(), Base64.DEFAULT), Charsets.UTF_8)
            } catch (_: Exception) {
                passwordBase64
            }
        }

    val normalizedBaseUri: String
        get() {
            val trimmed = baseUri.trim()
            if (trimmed.isEmpty()) return ""
            val withScheme = if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                "https://$trimmed"
            } else {
                trimmed
            }
            return withScheme.trimEnd('/') + "/"
        }

    val isConfigured: Boolean
        get() = baseUri.isNotBlank() && passwordBase64.isNotBlank()
}

@Serializable
data class PublicJsonPayload(
    val baseUri: String = "",
    val password: String = ""
)

@Serializable
data class CatalogGame(
    val gameName: String,
    val releaseName: String,
    val packageName: String,
    val versionCode: Long,
    val lastUpdated: String,
    val sizeMb: Double,
    val releaseHash: String,
    val thumbnailPath: String? = null,
    val notePath: String? = null
) {
    val sizeBytesEstimate: Long
        get() = (sizeMb * 1024.0 * 1024.0).toLong()
}

enum class AppType {
    VR,
    PANEL,
    ANDROID_2D,
    WEB,
    SYSTEM
}

enum class AppSource(val displayName: String) {
    META_STORE("Meta Store"),
    ENTITLED("Entitled"),
    SIDEQUEST("SideQuest"),
    SIDELOADED("Sideloaded"),
    SYSTEM("System"),
    WEB("Web")
}

data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val type: AppType,
    val source: AppSource = AppSource.SIDELOADED,
    val isSystemApp: Boolean,
    val isSideloaded: Boolean,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val metaBannerUrl: String? = null,
    val metaIconUrl: String? = null,
    val localThumbPath: String? = null,
    val webUrl: String? = null
)

@Serializable
data class WebShortcut(
    val id: String,
    val title: String,
    val url: String
)

@Serializable
data class MetaMetadataEntry(
    val name: String? = null,
    val landscape: String? = null,
    val portrait: String? = null,
    val square: String? = null,
    val icon: String? = null,
    val hero: String? = null
)

@Serializable
data class AppGroup(
    val id: String,
    val name: String,
    val packages: Set<String> = emptySet()
)

@Serializable
enum class DockShortcutTarget(val displayName: String, val horizonLabels: List<String>) {
    OFF("Off", emptyList()),
    LIBRARY("Library", listOf("App Library", "Library", "Navigator")),
    HORIZON_FEED("Horizon Feed", listOf("Horizon Feed", "Feed", "Explore")),
    PEOPLE("People", listOf("People")),
    STORE("Store", listOf("Meta Horizon Store", "Store"))
}

@Serializable
enum class DockShortcutTrigger(val displayName: String) {
    DOUBLE_CLICK("Double-click"),
    SINGLE_CLICK("Single-click")
}

@Serializable
enum class WallpaperStyle(val displayName: String) {
    HORIZON_BLUE("Horizon"),
    GLACIER_FROST("Glacier"),
    AURORA_SILK("Aurora"),
    TWILIGHT_BLOOM("Twilight"),
    EMERALD_MIST("Emerald"),
    PURE_OBSIDIAN("Obsidian"),
    QUEST_TRANSLUCENT("Passthrough")
}

@Serializable
enum class LibrarySort(val label: String) {
    NAME_ASC("A–Z"),
    RECENTLY_PLAYED("Recent"),
    MOST_PLAYED("Most played"),
    RECENTLY_INSTALLED("Newest"),
    UPDATES_FIRST("Updates")
}

@Serializable
data class LauncherPreferences(
    val gridColumns: Int = 4,
    val cardSpacingDp: Int = 18,
    val showSystemApps: Boolean = true,
    val showLabelsAlways: Boolean = true,
    val showSourceBadges: Boolean = true,
    val librarySort: LibrarySort = LibrarySort.NAME_ASC,
    val darkGlass: Boolean = true,
    val wallpaperStyle: WallpaperStyle = WallpaperStyle.HORIZON_BLUE,
    val hiddenPackages: Set<String> = emptySet(),
    val favoritePackages: Set<String> = emptySet(),
    val customLabels: Map<String, String> = emptyMap(),
    val webShortcuts: List<WebShortcut> = emptyList(),
    val groups: List<AppGroup> = emptyList(),
    val deleteArchiveAfterExtract: Boolean = true,
    val autoFetchTelegramOnStart: Boolean = true,
    val useLandscapeBanners: Boolean = true,
    val dockShortcutTarget: DockShortcutTarget = DockShortcutTarget.OFF,
    val dockShortcutTrigger: DockShortcutTrigger = DockShortcutTrigger.DOUBLE_CLICK,
    val doubleClickWindowMs: Int = 550,
    val launchOnBoot: Boolean = false,
    val powerDisconnectAlert: Boolean = true,
    val powerDisconnectSound: Boolean = true,
    val hasCompletedOnboarding: Boolean = false
)

@Serializable
enum class DownloadStatus {
    QUEUED,
    LISTING,
    DOWNLOADING,
    PAUSED,
    EXTRACTING,
    READY_TO_INSTALL,
    INSTALLING,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
data class DownloadTaskState(
    val id: String,
    val game: CatalogGame,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val currentPart: Int = 0,
    val totalParts: Int = 0,
    val statusDetail: String = "Queued",
    val extractedApkPath: String? = null,
    val obbFilesPlaced: Int = 0,
    val hasInstallTxt: Boolean = false,
    val installTxtContent: String? = null,
    val signatureConflict: Boolean = false,
    val errorMessage: String? = null
)

sealed interface CatalogSyncState {
    data object Idle : CatalogSyncState
    data class Syncing(val stage: String, val progress: Float = -1f) : CatalogSyncState
    data class Error(val message: String) : CatalogSyncState
}
