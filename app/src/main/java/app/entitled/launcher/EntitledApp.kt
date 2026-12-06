package app.entitled.launcher

import android.app.Application
import app.entitled.launcher.data.catalog.CatalogRepository
import app.entitled.launcher.data.catalog.SevenZipExtractor
import app.entitled.launcher.data.download.GameDownloader
import app.entitled.launcher.data.install.AppInstaller
import app.entitled.launcher.data.launcher.LauncherRepository
import app.entitled.launcher.data.launcher.MetaMetadataRepository
import app.entitled.launcher.data.launcher.PlaytimeTracker
import app.entitled.launcher.data.network.AppUpdater
import app.entitled.launcher.data.network.MirrorHttpClient
import app.entitled.launcher.data.network.TelegramConfigFetcher
import app.entitled.launcher.data.storage.PreferencesStore
import app.entitled.launcher.data.system.DeviceMonitor
import app.entitled.launcher.service.DownloadManager
import app.entitled.launcher.service.DownloadService
import app.entitled.launcher.service.PowerAlertReceiver
import app.entitled.launcher.service.PowerMonitorService
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

class EntitledApp : Application(), ImageLoaderFactory {
    lateinit var prefsStore: PreferencesStore
        private set
    lateinit var mirrorHttp: MirrorHttpClient
        private set
    lateinit var telegramFetcher: TelegramConfigFetcher
        private set
    lateinit var sevenZipExtractor: SevenZipExtractor
        private set
    lateinit var catalogRepository: CatalogRepository
        private set
    lateinit var gameDownloader: GameDownloader
        private set
    lateinit var appInstaller: AppInstaller
        private set
    lateinit var downloadManager: DownloadManager
        private set
    lateinit var metaMetadataRepository: MetaMetadataRepository
        private set
    lateinit var launcherRepository: LauncherRepository
        private set
    lateinit var playtimeTracker: PlaytimeTracker
        private set
    lateinit var appUpdater: AppUpdater
        private set
    lateinit var deviceMonitor: DeviceMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        DownloadService.createNotificationChannel(this)
        PowerAlertReceiver.createNotificationChannel(this)
        PowerMonitorService.createServiceChannel(this)

        prefsStore = PreferencesStore(this)
        mirrorHttp = MirrorHttpClient(prefsStore)
        telegramFetcher = TelegramConfigFetcher(mirrorHttp.httpClient)
        sevenZipExtractor = SevenZipExtractor()
        catalogRepository = CatalogRepository(
            context = this,
            prefsStore = prefsStore,
            mirrorHttp = mirrorHttp,
            telegramFetcher = telegramFetcher,
            extractor = sevenZipExtractor
        )
        gameDownloader = GameDownloader(mirrorHttp)
        appInstaller = AppInstaller(this)
        downloadManager = DownloadManager(
            context = this,
            prefsStore = prefsStore,
            downloader = gameDownloader,
            extractor = sevenZipExtractor,
            installer = appInstaller
        )
        metaMetadataRepository = MetaMetadataRepository(this, mirrorHttp.httpClient)
        launcherRepository = LauncherRepository(this, metaMetadataRepository, catalogRepository)
        playtimeTracker = PlaytimeTracker(this)
        appUpdater = AppUpdater(this, mirrorHttp.httpClient)
        deviceMonitor = DeviceMonitor(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }
}
