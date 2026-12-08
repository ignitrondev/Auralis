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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
        logoDrawable: Drawable? = null,
        sourceLabel: String? = null,
    ): Bitmap {
        val output = photo.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val placements = OrbitLayoutEngine.computePlacements(
            count = cards.size,
            phaseRadians = phaseRadians,
            viewportWidth = output.width.toFloat(),
            viewportHeight = output.height.toFloat(),
            subjectBounds = subjectBounds,
        )
        val cutout = foregroundCutout ?: createForegroundCutout(photo, subjectMask)
        OrbitCardRenderer().drawOrbitScene(
            canvas = canvas,
            cards = cards,
            artworks = artworks,
            placements = placements,
            subjectMask = subjectMask,
            foregroundCutout = cutout,
            logoDrawable = logoDrawable,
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
