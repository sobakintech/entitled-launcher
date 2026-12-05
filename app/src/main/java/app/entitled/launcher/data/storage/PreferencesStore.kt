package app.entitled.launcher.data.storage

import android.content.Context
import app.entitled.launcher.BuildConfig
import app.entitled.launcher.data.model.AppGroup
import app.entitled.launcher.data.model.LauncherPreferences
import app.entitled.launcher.data.model.MirrorConfig
import app.entitled.launcher.data.model.WebShortcut
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class PreferencesStore(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val configFile = File(context.filesDir, "mirror_config.json")
    private val prefsFile = File(context.filesDir, "launcher_prefs.json")
    private val installIdFile = File(context.filesDir, "install_id.txt")

    private val _mirrorConfig = MutableStateFlow(loadMirrorConfig())
    val mirrorConfig: StateFlow<MirrorConfig> = _mirrorConfig.asStateFlow()

    private val _launcherPrefs = MutableStateFlow(loadLauncherPrefs())
    val launcherPrefs: StateFlow<LauncherPreferences> = _launcherPrefs.asStateFlow()

    val installId: String by lazy {
        if (installIdFile.exists()) {
            val existing = installIdFile.readText().trim()
            if (existing.length >= 16) return@lazy existing
        }
        val fresh = UUID.randomUUID().toString().replace("-", "")
        runCatching { installIdFile.writeText(fresh) }
        fresh
    }

    private fun loadMirrorConfig(): MirrorConfig {
        val loaded = if (configFile.exists()) {
            runCatching { json.decodeFromString<MirrorConfig>(configFile.readText()) }.getOrNull()
        } else {
            null
        } ?: MirrorConfig()

        return loaded.copy(
            apiKey = loaded.apiKey.ifBlank { BuildConfig.DEFAULT_API_KEY },
            clientId = loaded.clientId.ifBlank { BuildConfig.DEFAULT_CLIENT_ID },
            buildSecret = loaded.buildSecret.ifBlank { BuildConfig.DEFAULT_BUILD_SECRET }
        )
    }

    private fun loadLauncherPrefs(): LauncherPreferences {
        if (!prefsFile.exists()) return LauncherPreferences()
        return runCatching {
            json.decodeFromString<LauncherPreferences>(prefsFile.readText())
        }.getOrDefault(LauncherPreferences())
    }

    fun updateMirrorConfig(transform: (MirrorConfig) -> MirrorConfig) {
        _mirrorConfig.update { current ->
            val updated = transform(current)
            saveAtomically(configFile, json.encodeToString(MirrorConfig.serializer(), updated))
            updated
        }
    }

    fun updateLauncherPrefs(transform: (LauncherPreferences) -> LauncherPreferences) {
        _launcherPrefs.update { current ->
            val updated = transform(current)
            saveAtomically(prefsFile, json.encodeToString(LauncherPreferences.serializer(), updated))
            updated
        }
    }

    fun toggleFavorite(packageName: String) {
        updateLauncherPrefs { prefs ->
            val next = prefs.favoritePackages.toMutableSet()
            if (!next.add(packageName)) next.remove(packageName)
            prefs.copy(favoritePackages = next)
        }
    }

    fun toggleHidden(packageName: String) {
        updateLauncherPrefs { prefs ->
            val next = prefs.hiddenPackages.toMutableSet()
            if (!next.add(packageName)) next.remove(packageName)
            prefs.copy(hiddenPackages = next)
        }
    }

    fun createGroup(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        updateLauncherPrefs { prefs ->
            val id = UUID.randomUUID().toString().take(8)
            prefs.copy(groups = prefs.groups + AppGroup(id = id, name = clean))
        }
    }

    fun deleteGroup(groupId: String) {
        updateLauncherPrefs { prefs ->
            prefs.copy(groups = prefs.groups.filterNot { it.id == groupId })
        }
    }

    fun togglePackageInGroup(groupId: String, packageName: String) {
        updateLauncherPrefs { prefs ->
            prefs.copy(
                groups = prefs.groups.map { group ->
                    if (group.id != groupId) group
                    else {
                        val next = group.packages.toMutableSet()
                        if (!next.add(packageName)) next.remove(packageName)
                        group.copy(packages = next)
                    }
                }
            )
        }
    }

    fun setPackagesInGroup(groupId: String, packages: Set<String>) {
        updateLauncherPrefs { prefs ->
            prefs.copy(
                groups = prefs.groups.map { group ->
                    if (group.id != groupId) group
                    else group.copy(packages = group.packages + packages)
                }
            )
        }
    }

    fun hidePackages(packages: Set<String>) {
        updateLauncherPrefs { prefs ->
            prefs.copy(hiddenPackages = prefs.hiddenPackages + packages)
        }
    }

    fun setCustomLabel(packageName: String, label: String?) {
        updateLauncherPrefs { prefs ->
            val next = prefs.customLabels.toMutableMap()
            val clean = label?.trim().orEmpty()
            if (clean.isEmpty()) next.remove(packageName) else next[packageName] = clean
            prefs.copy(customLabels = next)
        }
    }

    fun addWebShortcut(title: String, url: String) {
        val cleanTitle = title.trim()
        val rawUrl = url.trim()
        if (cleanTitle.isEmpty() || rawUrl.isEmpty()) return
        val normalizedUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        val id = "web://${UUID.randomUUID().toString().take(8)}"
        updateLauncherPrefs { prefs ->
            prefs.copy(webShortcuts = prefs.webShortcuts + WebShortcut(id, cleanTitle, normalizedUrl))
        }
    }

    fun removeWebShortcut(id: String) {
        updateLauncherPrefs { prefs ->
            prefs.copy(
                webShortcuts = prefs.webShortcuts.filterNot { it.id == id },
                favoritePackages = prefs.favoritePackages - id,
                hiddenPackages = prefs.hiddenPackages - id
            )
        }
    }

    private fun saveAtomically(target: File, content: String) {
        runCatching {
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(content)
            if (!tmp.renameTo(target)) {
                target.writeText(content)
                tmp.delete()
            }
        }
    }
}
