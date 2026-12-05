package app.entitled.launcher.data.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import app.entitled.launcher.data.model.AppType
import java.util.UUID

/**
 * Horizon OS / Meta Quest detection, app classification, and v202+ launching.
 * Adapted from Lightning Launcher's Horizon OS findings.
 */
object QuestPlatform {
    val excludedSystemPackages: Set<String> = setOf(
        "android",
        "com.oculus.panelapp.library",
        "com.oculus.panelapp.devicepairing",
        "com.oculus.panelapp.settings",
        "com.oculus.panelapp.kiosk",
        "com.oculus.cvp",
        "com.oculus.vrshell",
        "com.oculus.vrshell.desktop",
        "com.oculus.shellenv",
        "com.oculus.integrity",
        "com.oculus.systemux",
        "com.oculus.systemactivities",
        "com.oculus.systempermissions",
        "com.oculus.systemsearch",
        "com.oculus.systemresource",
        "com.oculus.extrapermissions",
        "com.oculus.mobile_mrc_setup",
        "com.oculus.os.chargecontrol",
        "com.oculus.os.clearactivity",
        "com.oculus.os.voidactivity",
        "com.oculus.os.qrcodereader",
        "com.oculus.AccountsCenter.pwa",
        "com.oculus.accountscenter",
        "com.oculus.identitymanage",
        "com.oculus.identitymanagement.service",
        "com.oculus.voidactivity",
        "com.oculus.xrstreamingclient",
        "com.oculus.vrprivacycheckup",
        "com.oculus.avatareditor",
        "com.oculus.firsttimenux",
        "com.oculus.guidebook",
        "com.oculus.horizonmediaplayer",
        "com.oculus.guardiansetup",
        "com.oculus.globalsearch",
        "com.oculus.pclinkservice.server",
        "com.meta.pclinkservice.server",
        "com.meta.handseducationmodule",
        "com.meta.AccountsCenter.pwa",
        "com.meta.surfacetypingnux",
        "com.meta.spatial.samples.startersample",
        "com.android.healthconnect.controller",
        "com.android.metacam",
        "com.google.android.inputmethod.latin"
    )

    @SuppressLint("PrivateApi")
    fun getSystemProperty(key: String, default: String = ""): String = try {
        val cls = Class.forName("android.os.SystemProperties")
        val method = cls.getMethod("get", String::class.java, String::class.java)
        (method.invoke(null, key, default) as? String) ?: default
    } catch (_: Exception) {
        default
    }

    fun getVrOsVersion(): Int = getSystemProperty("ro.vros.build.version", "-1").toIntOrNull() ?: -1

    fun isQuest(): Boolean {
        val brand = Build.BRAND.lowercase()
        val manufacturer = Build.MANUFACTURER.lowercase()
        val device = Build.DEVICE.lowercase()
        return brand.contains("oculus") ||
            brand.contains("meta") ||
            manufacturer.contains("oculus") ||
            manufacturer.contains("meta") ||
            device in setOf("hollywood", "seacliff", "eureka", "panther", "monterey") ||
            getVrOsVersion() > 0
    }

    /** Meta & Quest utility/media/launcher apps that belong in Apps rather than Games. */
    private val knownNonGamePackages: Set<String> = setOf(
        "com.oculus.browser",
        "com.oculus.tv",
        "com.oculus.explore",
        "com.oculus.store",
        "com.oculus.socialplatform",
        "com.oculus.systemutilities",
        "com.oculus.metacam",
        "com.oculus.gallery",
        "com.oculus.helpcenter",
        "com.oculus.fitnesstracker",
        "com.oculus.cinema",
        "com.oculus.media",
        "com.meta.horizon.browser",
        "com.threethan.launcher",
        "com.threethan.launcher.metastore",
        "com.threethan.launcher.playstore",
        "side.quest.installer",
        "com.sidequest.vr"
    )

    fun isNonGameUtility(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return knownNonGamePackages.contains(lower) ||
            lower.startsWith("com.oculus.") ||
            lower.startsWith("com.meta.horizon.") ||
            lower.startsWith("com.android.") ||
            lower.startsWith("com.google.android.") ||
            lower.contains("launcher") ||
            lower.contains("browser") ||
            lower.contains("filemanager") ||
            lower.contains("settings")
    }

    fun classifyApp(context: Context, appInfo: ApplicationInfo): AppType {
        val pm = context.packageManager
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

        if (isPanelApp(pm, appInfo)) return AppType.PANEL
        if (isNonGameUtility(appInfo.packageName)) return if (isSystem) AppType.SYSTEM else AppType.ANDROID_2D
        if (isVrApp(pm, appInfo)) return AppType.VR
        if (isSystem) return AppType.SYSTEM
        return AppType.ANDROID_2D
    }

    private fun isPanelApp(pm: PackageManager, app: ApplicationInfo): Boolean {
        val panelIntent = Intent("com.oculus.vrshell.SHELL_MAIN").setPackage(app.packageName)
        if (pm.resolveService(panelIntent, 0) != null) return true
        return app.metaData?.containsKey("com.oculus.pwa.START_URL") == true
    }

    private fun isVrApp(pm: PackageManager, app: ApplicationInfo): Boolean {
        if (app.packageName == "com.android.settings") return false
        val meta = app.metaData
        if (meta != null && (
                meta.containsKey("com.oculus.ossplash") ||
                meta.containsKey("com.samsung.android.vr.application.mode") ||
                meta.containsKey("com.oculus.intent.category.VR")
            )
        ) {
            return true
        }
        val vrIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory("com.oculus.intent.category.VR")
            setPackage(app.packageName)
        }
        return pm.resolveActivity(vrIntent, 0) != null
    }

    fun launchApp(activity: Activity, packageName: String, appType: AppType, webUrl: String? = null): Result<Unit> = runCatching {
        if (appType == AppType.WEB && !webUrl.isNullOrBlank()) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(webIntent)
            return@runCatching
        }
        val pm = activity.packageManager
        val vrOs = getVrOsVersion()

        if (isQuest() && appType == AppType.PANEL) {
            val shell = pm.getLaunchIntentForPackage("com.oculus.vrshell")
                ?: error("Quest vrshell not found")
            shell.data = Uri.parse(packageName)
            shell.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(shell)
            return@runCatching
        }

        if (isQuest() && vrOs >= 202) {
            // Horizon OS v202+ broadcast launch method (Quest v2.0.4+ / v210)
            val intent = Intent("com.oculus.vrshell.intent.action.LAUNCH").apply {
                component = ComponentName(
                    "com.oculus.vrshell",
                    "com.oculus.vrshell.ShellControlBroadcastReceiver"
                )
                flags = Intent.FLAG_EXCLUDE_STOPPED_PACKAGES
                putExtra("intent_pkg", "com.oculus.panelapp.library")
                putExtra("launchId", UUID.randomUUID().toString())
                putExtra("intent_data", packageName)
                putExtra("uri", "null")
                putExtra("timestamp", System.currentTimeMillis())
            }
            activity.sendBroadcast(intent)
            return@runCatching
        }

        if (isQuest() && vrOs >= 71) {
            val intent = Intent("com.oculus.vrshell.intent.action.LAUNCH").apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                data = Uri.parse("apk://$packageName")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
                setPackage("com.oculus.vrshell")
                component = ComponentName("com.oculus.vrshell", "com.oculus.vrshell.MainActivity")
            }
            activity.startActivity(intent)
            return@runCatching
        }

        val launchIntent = pm.getLaunchIntentForPackage(packageName)
            ?: pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: error("No launchable activity for $packageName")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(launchIntent)
    }
}
