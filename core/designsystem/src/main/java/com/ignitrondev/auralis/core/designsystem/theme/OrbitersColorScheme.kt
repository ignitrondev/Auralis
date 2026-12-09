package com.ignitrondev.auralis.core.designsystem.theme

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Immutable
data class OrbitersColorScheme(
    val dominant: Color,
    val vibrant: Color,
    val muted: Color,
    val secondary: Color,
    val background: Color,
    val glassTint: Color,
    val glassHighlight: Color,
    val primaryText: Color,
    val secondaryText: Color,
)

@Immutable
data class OrbitersAppearanceSettings(
    val adaptiveArtworkTheme: Boolean = true,
    val glassIntensity: Float = 1f,
    val backgroundAnimation: Boolean = false,
    val reducedTransparency: Boolean = false,
    val reducedMotion: Boolean = false,
)

val NeutralOrbitersColorScheme = OrbitersColorScheme(
    dominant = Color(0xFF242830),
    vibrant = Color(0xFF62DEFF),
    muted = Color(0xFF1A1D24),
    secondary = Color(0xFF323846),
    background = Color(0xFF0B0B0D),
    glassTint = Color.White.copy(alpha = 0.10f),
    glassHighlight = Color.White.copy(alpha = 0.72f),
    primaryText = Color.White,
    secondaryText = Color.White.copy(alpha = 0.72f),
)

val LocalOrbitersColorScheme = staticCompositionLocalOf { NeutralOrbitersColorScheme }
val LocalOrbitersAppearance = staticCompositionLocalOf { OrbitersAppearanceSettings() }

object OrbitersAppearanceStore {

    private const val PREFS_NAME = "orbiters_appearance"
    private const val KEY_ADAPTIVE = "adaptive_artwork_theme"
    private const val KEY_GLASS_INTENSITY = "glass_intensity"
    private const val KEY_BG_ANIMATION = "background_animation"
    private const val KEY_REDUCED_TRANSPARENCY = "reduced_transparency"
    private const val KEY_REDUCED_MOTION = "reduced_motion"

    private val _state = MutableStateFlow(OrbitersAppearanceSettings())
    val state: StateFlow<OrbitersAppearanceSettings> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _state.value = OrbitersAppearanceSettings(
            adaptiveArtworkTheme = prefs.getBoolean(KEY_ADAPTIVE, true),
            glassIntensity = prefs.getFloat(KEY_GLASS_INTENSITY, 1f).coerceIn(0.4f, 1.3f),
            backgroundAnimation = prefs.getBoolean(KEY_BG_ANIMATION, false),
            reducedTransparency = prefs.getBoolean(KEY_REDUCED_TRANSPARENCY, false),
            reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
        )
        loaded = true
    }

    fun update(context: Context, transform: (OrbitersAppearanceSettings) -> OrbitersAppearanceSettings) {
        load(context)
        val next = transform(_state.value)
        _state.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ADAPTIVE, next.adaptiveArtworkTheme)
            .putFloat(KEY_GLASS_INTENSITY, next.glassIntensity)
            .putBoolean(KEY_BG_ANIMATION, next.backgroundAnimation)
            .putBoolean(KEY_REDUCED_TRANSPARENCY, next.reducedTransparency)
            .putBoolean(KEY_REDUCED_MOTION, next.reducedMotion)
            .apply()
    }
}

object OrbitersPaletteExtractor {

    private const val SAMPLE_SIZE = 64
    private const val HUE_BUCKETS = 24
    private val cache = LruCache<String, OrbitersColorScheme>(32)

    suspend fun extractForUri(context: Context, artworkUri: String?): OrbitersColorScheme {
        if (artworkUri.isNullOrBlank()) return NeutralOrbitersColorScheme
        cache.get(artworkUri)?.let { return it }

        val bitmap = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(SAMPLE_SIZE)
                    .allowHardware(false)
                    .build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
            } catch (_: Throwable) {
                null
            }
        } ?: return NeutralOrbitersColorScheme

        val scheme = withContext(Dispatchers.Default) {
            extractFromBitmap(bitmap)
        }
        cache.put(artworkUri, scheme)
        return scheme
    }

    fun extractFromBitmap(bitmap: Bitmap): OrbitersColorScheme {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return NeutralOrbitersColorScheme
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return extractFromPixels(pixels)
    }

    fun extractFromPixels(pixels: IntArray): OrbitersColorScheme {
        if (pixels.isEmpty()) return NeutralOrbitersColorScheme

        val counts = IntArray(HUE_BUCKETS)
        val rSum = FloatArray(HUE_BUCKETS)
        val gSum = FloatArray(HUE_BUCKETS)
        val bSum = FloatArray(HUE_BUCKETS)
        val satSum = FloatArray(HUE_BUCKETS)
        val valSum = FloatArray(HUE_BUCKETS)
        val hsv = FloatArray(3)

        var totalR = 0f
        var totalG = 0f
        var totalB = 0f
        var validCount = 0
        var colorfulCount = 0

        for (pixel in pixels) {
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 128) continue
            val r = (pixel ushr 16) and 0xFF
            val g = (pixel ushr 8) and 0xFF
            val b = pixel and 0xFF
            totalR += r
            totalG += g
            totalB += b
            validCount++

            rgbToHsv(r, g, b, hsv)
            val s = hsv[1]
            val v = hsv[2]
            if (v < 0.12f || v > 0.96f) continue
            if (s >= 0.14f) colorfulCount++
            val bucket = ((hsv[0] / 360f) * HUE_BUCKETS).toInt().coerceIn(0, HUE_BUCKETS - 1)
            counts[bucket]++
            rSum[bucket] += r
            gSum[bucket] += g
            bSum[bucket] += b
            satSum[bucket] += s
            valSum[bucket] += v
        }

        if (validCount == 0 || colorfulCount.toFloat() / validCount < 0.03f) {
            return NeutralOrbitersColorScheme
        }

        var dominantBucket = -1
        var dominantScore = -1f
        var vibrantBucket = -1
        var vibrantScore = -1f

        for (i in 0 until HUE_BUCKETS) {
            val c = counts[i]
            if (c == 0) continue
            val avgS = satSum[i] / c
            val avgV = valSum[i] / c
            val domScore = c * (0.45f + avgS * 0.55f)
            if (domScore > dominantScore) {
                dominantScore = domScore
                dominantBucket = i
            }
            val vibScore = c * avgS * avgS * (0.3f + avgV * 0.7f)
            if (avgS >= 0.22f && vibScore > vibrantScore) {
                vibrantScore = vibScore
                vibrantBucket = i
            }
        }

        if (dominantBucket < 0) {
            val avgColor = Color(
                red = (totalR / validCount / 255f).coerceIn(0.08f, 0.35f),
                green = (totalG / validCount / 255f).coerceIn(0.08f, 0.35f),
                blue = (totalB / validCount / 255f).coerceIn(0.08f, 0.35f),
            )
            return NeutralOrbitersColorScheme.copy(
                dominant = avgColor,
                muted = avgColor.copy(alpha = 1f),
            )
        }

        var secondaryBucket = -1
        var secondaryScore = -1f
        for (i in 0 until HUE_BUCKETS) {
            val c = counts[i]
            if (c == 0 || i == dominantBucket) continue
            val dist = min(abs(i - dominantBucket), HUE_BUCKETS - abs(i - dominantBucket))
            if (dist < 3) continue
            val avgS = satSum[i] / c
            val score = c * (0.4f + avgS * 0.6f)
            if (score > secondaryScore) {
                secondaryScore = score
                secondaryBucket = i
            }
        }

        val domRaw = bucketColor(dominantBucket, counts, rSum, gSum, bSum)
        val vibRaw = if (vibrantBucket >= 0) bucketColor(vibrantBucket, counts, rSum, gSum, bSum) else domRaw
        val secRaw = if (secondaryBucket >= 0) bucketColor(secondaryBucket, counts, rSum, gSum, bSum) else domRaw

        val dominant = tuneHsv(domRaw, minS = 0.18f, maxS = 0.62f, minV = 0.24f, maxV = 0.44f)
        val vibrant = tuneHsv(vibRaw, minS = 0.34f, maxS = 0.76f, minV = 0.54f, maxV = 0.84f)
        val muted = tuneHsv(domRaw, minS = 0.10f, maxS = 0.36f, minV = 0.14f, maxV = 0.26f)
        val secondary = tuneHsv(secRaw, minS = 0.18f, maxS = 0.58f, minV = 0.20f, maxV = 0.42f)
        val background = tuneHsv(domRaw, minS = 0.12f, maxS = 0.36f, minV = 0.045f, maxV = 0.075f)
        val glassTint = vibrant.copy(alpha = 0.14f)
        val glassHighlight = tuneHsv(vibRaw, minS = 0.12f, maxS = 0.36f, minV = 0.82f, maxV = 0.96f).copy(alpha = 0.78f)

        return OrbitersColorScheme(
            dominant = dominant,
            vibrant = vibrant,
            muted = muted,
            secondary = secondary,
            background = background,
            glassTint = glassTint,
            glassHighlight = glassHighlight,
            primaryText = Color.White,
            secondaryText = Color.White.copy(alpha = 0.72f),
        )
    }

    private fun bucketColor(index: Int, counts: IntArray, rSum: FloatArray, gSum: FloatArray, bSum: FloatArray): Color {
        val c = counts[index].coerceAtLeast(1)
        return Color(
            red = (rSum[index] / c / 255f).coerceIn(0f, 1f),
            green = (gSum[index] / c / 255f).coerceIn(0f, 1f),
            blue = (bSum[index] / c / 255f).coerceIn(0f, 1f),
        )
    }

    private fun tuneHsv(color: Color, minS: Float, maxS: Float, minV: Float, maxV: Float): Color {
        val hsv = FloatArray(3)
        rgbToHsv(
            (color.red * 255f).toInt(),
            (color.green * 255f).toInt(),
            (color.blue * 255f).toInt(),
            hsv,
        )
        hsv[1] = hsv[1].coerceIn(minS, maxS)
        hsv[2] = hsv[2].coerceIn(minV, maxV)
        return hsvToColor(hsv[0], hsv[1], hsv[2])
    }

    private fun rgbToHsv(r: Int, g: Int, b: Int, out: FloatArray) {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxVal = max(rf, max(gf, bf))
        val minVal = min(rf, min(gf, bf))
        val delta = maxVal - minVal
        val hue = when {
            delta <= 0.0001f -> 0f
            maxVal == rf -> 60f * (((gf - bf) / delta) % 6f)
            maxVal == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }
        out[0] = if (hue < 0f) hue + 360f else hue
        out[1] = if (maxVal <= 0.0001f) 0f else delta / maxVal
        out[2] = maxVal
    }

    private fun hsvToColor(h: Float, s: Float, v: Float): Color {
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
        )
    }
}

@Composable
fun rememberAdaptiveOrbitersColorScheme(
    artworkUri: String?,
    enabled: Boolean,
    reducedMotion: Boolean,
): OrbitersColorScheme {
    val context = LocalContext.current
    var target by remember { mutableStateOf(NeutralOrbitersColorScheme) }

    LaunchedEffect(artworkUri, enabled) {
        target = if (!enabled || artworkUri.isNullOrBlank()) {
            NeutralOrbitersColorScheme
        } else {
            OrbitersPaletteExtractor.extractForUri(context, artworkUri)
        }
    }

    val spec = if (reducedMotion) snap<Color>() else tween<Color>(durationMillis = 950)
    val dominant by animateColorAsState(target.dominant, spec, label = "orbitersDominant")
    val vibrant by animateColorAsState(target.vibrant, spec, label = "orbitersVibrant")
    val muted by animateColorAsState(target.muted, spec, label = "orbitersMuted")
    val secondary by animateColorAsState(target.secondary, spec, label = "orbitersSecondary")
    val background by animateColorAsState(target.background, spec, label = "orbitersBackground")
    val glassTint by animateColorAsState(target.glassTint, spec, label = "orbitersGlassTint")
    val glassHighlight by animateColorAsState(target.glassHighlight, spec, label = "orbitersGlassHighlight")

    return OrbitersColorScheme(
        dominant = dominant,
        vibrant = vibrant,
        muted = muted,
        secondary = secondary,
        background = background,
        glassTint = glassTint,
        glassHighlight = glassHighlight,
        primaryText = target.primaryText,
        secondaryText = target.secondaryText,
    )
}
