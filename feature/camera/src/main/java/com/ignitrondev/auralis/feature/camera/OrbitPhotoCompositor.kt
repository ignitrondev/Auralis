package com.ignitrondev.auralis.feature.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageProxy
import com.ignitrondev.auralis.core.designsystem.theme.NeutralOrbitersColorScheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object OrbitPhotoCompositor {

    fun decodeAndOrient(imageProxy: ImageProxy, mirrorHorizontally: Boolean): Bitmap? {
        val raw = imageProxy.toBitmap()
        val rotation = imageProxy.imageInfo.rotationDegrees
        if (rotation == 0 && !mirrorHorizontally) return raw

        val matrix = Matrix()
        if (rotation != 0) {
            matrix.postRotate(rotation.toFloat())
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }

    fun createBlurredBackdrop(photo: Bitmap, blurAmount: Float = 0.65f): Bitmap {
        val clamped = blurAmount.coerceIn(0f, 1f)
        if (clamped <= 0.02f) return photo
        val maxDim = max(photo.width, photo.height).coerceAtLeast(1)
        val targetDim = 220f - clamped * 188f
        val tinyScale = (targetDim / maxDim).coerceAtMost(1f)
        val tinyW = (photo.width * tinyScale).roundToInt().coerceAtLeast(12)
        val tinyH = (photo.height * tinyScale).roundToInt().coerceAtLeast(12)
        val step1 = Bitmap.createScaledBitmap(photo, tinyW, tinyH, true)
        val midW = (tinyW * 3).coerceAtMost(photo.width)
        val midH = (tinyH * 3).coerceAtMost(photo.height)
        return Bitmap.createScaledBitmap(step1, midW, midH, true)
    }

    fun createForegroundCutout(photo: Bitmap, subjectMask: Bitmap?): Bitmap? {
        if (subjectMask == null || subjectMask.isRecycled) return null
        val cutout = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(cutout)
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(photo, 0f, 0f, photoPaint)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(
            subjectMask,
            null,
            RectF(0f, 0f, photo.width.toFloat(), photo.height.toFloat()),
            maskPaint,
        )
        return cutout
    }

    fun composite(
        photo: Bitmap,
        subjectMask: Bitmap?,
        cards: List<OrbitCardSpec>,
        artworks: Map<String, Bitmap>,
        phaseRadians: Float,
        subjectBounds: OrbitSubjectBounds?,
        foregroundCutout: Bitmap? = null,
        blurredBackdrop: Bitmap? = null,
        backgroundMode: OrbitBackgroundMode = OrbitBackgroundMode.Original,
        adaptiveScheme: OrbitersColorScheme = NeutralOrbitersColorScheme,
        artworkBackdrop: Bitmap? = null,
        settings: OrbitStudioSettings = OrbitStudioSettings(),
        logoDrawable: Drawable? = null,
        sourceLabel: String? = null,
    ): Bitmap {
        val output = photo.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val visibleCards = cards.take(settings.cardCount)
        val ringGeometry = OrbitLayoutEngine.computeRingGeometry(
            viewportWidth = output.width.toFloat(),
            viewportHeight = output.height.toFloat(),
            subjectBounds = subjectBounds,
            settings = settings,
        )
        val placements = OrbitLayoutEngine.computePlacements(
            count = visibleCards.size,
            phaseRadians = phaseRadians,
            viewportWidth = output.width.toFloat(),
            viewportHeight = output.height.toFloat(),
            subjectBounds = subjectBounds,
            settings = settings,
        )
        val cutout = if (settings.subjectMaskingEnabled) {
            foregroundCutout ?: createForegroundCutout(photo, subjectMask)
        } else {
            null
        }
        val blur = blurredBackdrop ?: createBlurredBackdrop(photo, settings.backgroundBlur)
        OrbitCardRenderer().drawOrbitScene(
            canvas = canvas,
            cards = visibleCards,
            artworks = artworks,
            placements = placements,
            subjectMask = if (settings.subjectMaskingEnabled) subjectMask else null,
            sourcePhoto = null,
            foregroundCutout = cutout,
            blurredBackground = blur,
            blurredForeground = blur,
            backgroundMode = backgroundMode,
            adaptiveScheme = adaptiveScheme,
            artworkBackdrop = artworkBackdrop,
            ringGeometry = ringGeometry,
            settings = settings,
            isLivePreview = false,
            logoDrawable = if (settings.watermarkEnabled) logoDrawable else null,
            sourceLabel = sourceLabel,
        )
        return output
    }

    suspend fun saveToGallery(context: Context, bitmap: Bitmap): Uri? = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "Orbiters_$timestamp.jpg"
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Orbiters")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val appDir = File(picturesDir, "Orbiters").apply { mkdirs() }
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, File(appDir, displayName).absolutePath)
            }
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                    throw IllegalStateException("Bitmap compression failed")
                }
            } ?: throw IllegalStateException("Could not open gallery output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publish = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publish, null, null)
            }
            uri
        } catch (_: Throwable) {
            resolver.delete(uri, null, null)
            null
        }
    }
}
