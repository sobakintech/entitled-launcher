package app.entitled.launcher.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class AppVisualAssets(
    val iconBitmap: ImageBitmap?,
    val gradient: Pair<Color, Color>
)

/**
 * Off-main-thread cache for Android app icon bitmaps and extracted dominant gradients.
 * Prevents main-thread PackageManager / Bitmap jank when opening Library on Quest 2.
 */
object AppIconCache {
    private val cache = ConcurrentHashMap<String, AppVisualAssets>()

    fun peek(packageName: String): AppVisualAssets? = cache[packageName]

    suspend fun load(context: Context, packageName: String, isWeb: Boolean): AppVisualAssets {
        cache[packageName]?.let { return it }
        return withContext(Dispatchers.IO) {
            cache[packageName]?.let { return@withContext it }
            val drawable: Drawable? = if (isWeb) null else runCatching {
                context.packageManager.getApplicationIcon(packageName)
            }.getOrNull()

            val bitmap: ImageBitmap? = runCatching {
                drawable?.toBitmap(width = 144, height = 144, config = Bitmap.Config.ARGB_8888)?.asImageBitmap()
            }.getOrNull()

            val gradient = IconColorExtractor.gradientFor(packageName, drawable)
            AppVisualAssets(iconBitmap = bitmap, gradient = gradient).also {
                cache[packageName] = it
            }
        }
    }
}
