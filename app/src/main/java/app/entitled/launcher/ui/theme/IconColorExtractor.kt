package app.entitled.launcher.ui.theme

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Extracts a smooth, vibrant two-tone gradient from an app's launcher icon so
 * 2D Android apps look like cohesive full-bleed Horizon OS tiles rather than plain boxes.
 */
object IconColorExtractor {
    private val cache = ConcurrentHashMap<String, Pair<Color, Color>>()

    private val fallbackPalettes = listOf(
        Color(0xFF2855A8) to Color(0xFF192B5C),
        Color(0xFF5340B8) to Color(0xFF2B2063),
        Color(0xFF147D8B) to Color(0xFF0E3E52),
        Color(0xFF277C5B) to Color(0xFF134234),
        Color(0xFF9E4474) to Color(0xFF4B1E3C),
        Color(0xFF2C638F) to Color(0xFF183450)
    )

    fun gradientFor(packageName: String, drawable: Drawable?): Pair<Color, Color> {
        cache[packageName]?.let { return it }
        val extracted = runCatching {
            val bmp = drawable?.toBitmap(width = 24, height = 24, config = Bitmap.Config.ARGB_8888)
                ?: return@runCatching null
            computeGradient(bmp)
        }.getOrNull()

        val result = extracted ?: fallbackPalettes[abs(packageName.hashCode()) % fallbackPalettes.size]
        cache[packageName] = result
        return result
    }

    private fun computeGradient(bitmap: Bitmap): Pair<Color, Color>? {
        val hsv = FloatArray(3)
        // Bucket hues into 18 bins (20 deg each) weighted by saturation so icons like Chrome/Gmail pick vibrant hues
        val binScore = FloatArray(18)
        val binR = FloatArray(18)
        val binG = FloatArray(18)
        val binB = FloatArray(18)
        val binWeight = FloatArray(18)

        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val alpha = AndroidColor.alpha(px)
                if (alpha < 180) continue
                val r = AndroidColor.red(px)
                val g = AndroidColor.green(px)
                val b = AndroidColor.blue(px)
                AndroidColor.RGBToHSV(r, g, b, hsv)

                // Ignore near-white and near-black backgrounds
                val sat = hsv[1]
                val value = hsv[2]
                if (sat < 0.22f || value < 0.18f) continue

                val bin = ((hsv[0] / 20f).toInt()).coerceIn(0, 17)
                val weight = sat * sat * (0.4f + 0.6f * value)
                binScore[bin] += weight
                binR[bin] += r * weight
                binG[bin] += g * weight
                binB[bin] += b * weight
                binWeight[bin] += weight
            }
        }

        var bestBin = -1
        var bestScore = 0f
        for (i in 0 until 18) {
            if (binScore[i] > bestScore) {
                bestScore = binScore[i]
                bestBin = i
            }
        }
        if (bestBin < 0 || binWeight[bestBin] <= 0.01f) return null

        val avgR = (binR[bestBin] / binWeight[bestBin]).toInt().coerceIn(0, 255)
        val avgG = (binG[bestBin] / binWeight[bestBin]).toInt().coerceIn(0, 255)
        val avgB = (binB[bestBin] / binWeight[bestBin]).toInt().coerceIn(0, 255)

        AndroidColor.RGBToHSV(avgR, avgG, avgB, hsv)
        val hue = hsv[0]
        val baseSat = hsv[1].coerceIn(0.38f, 0.72f)

        val topColor = Color.hsv(
            hue = (hue + 6f) % 360f,
            saturation = (baseSat * 0.88f).coerceIn(0.30f, 0.68f),
            value = 0.68f
        )
        val bottomColor = Color.hsv(
            hue = (hue - 10f + 360f) % 360f,
            saturation = (baseSat * 1.05f).coerceIn(0.42f, 0.78f),
            value = 0.34f
        )
        return topColor to bottomColor
    }
}
