package com.ignitrondev.auralis.feature.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SegmentationResult(
    val mask: Bitmap,
    val subjectBounds: OrbitSubjectBounds?,
)

class LiveSelfieSegmenter {

    private val segmenter: Segmenter? = try {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
                .build(),
        )
    } catch (_: Throwable) {
        null
    }

    private val busy = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)

    @OptIn(ExperimentalGetImage::class)
    fun analyze(
        imageProxy: ImageProxy,
        mirrorHorizontally: Boolean,
        callbackExecutor: Executor,
        onResult: (SegmentationResult) -> Unit,
    ) {
        val client = segmenter
        val mediaImage = imageProxy.image
        if (client == null || closed.get() || mediaImage == null || !busy.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        try {
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees
            val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)

            client.process(inputImage)
                .addOnSuccessListener(callbackExecutor) { mask ->
                    if (!closed.get()) {
                        val result = buildSegmentationResult(
                            segmentationMask = mask,
                            rotationDegrees = 0,
                            mirrorHorizontally = mirrorHorizontally,
                        )
                        if (result != null) {
                            onResult(result)
                        }
                    }
                }
                .addOnCompleteListener(callbackExecutor) {
                    busy.set(false)
                    try {
                        imageProxy.close()
                    } catch (_: Throwable) {
                    }
                }
        } catch (_: Throwable) {
            busy.set(false)
            try {
                imageProxy.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                segmenter?.close()
            } catch (_: Throwable) {
            }
        }
    }
}

object SingleImageSelfieSegmenter {

    private const val MAX_SEGMENTATION_DIMENSION = 512

    suspend fun segment(bitmap: Bitmap): SegmentationResult? {
        val segmenter = try {
            Segmentation.getClient(
                SelfieSegmenterOptions.Builder()
                    .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                    .build(),
            )
        } catch (_: Throwable) {
            return null
        }
        return try {
            val scaled = scalePreservingAspectRatio(bitmap, MAX_SEGMENTATION_DIMENSION)
            val mask = suspendCancellableCoroutine<SegmentationMask?> { continuation ->
                try {
                    segmenter.process(InputImage.fromBitmap(scaled, 0))
                        .addOnSuccessListener { result ->
                            if (continuation.isActive) continuation.resume(result)
                        }
                        .addOnFailureListener {
                            if (continuation.isActive) continuation.resume(null)
                        }
                } catch (_: Throwable) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
            mask?.let { buildSegmentationResult(it, rotationDegrees = 0, mirrorHorizontally = false) }
        } catch (_: Throwable) {
            null
        } finally {
            try {
                segmenter.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun scalePreservingAspectRatio(source: Bitmap, maxDim: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxDim || largest <= 0) return source
        val scale = maxDim.toFloat() / largest
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }
}

internal fun buildSegmentationResult(
    segmentationMask: SegmentationMask,
    rotationDegrees: Int,
    mirrorHorizontally: Boolean,
): SegmentationResult? = try {
    val width = segmentationMask.width
    val height = segmentationMask.height
    if (width <= 0 || height <= 0) {
        null
    } else {
        val buffer = segmentationMask.buffer
        buffer.rewind()
        val pixelCount = width * height
        if (buffer.remaining() < pixelCount * 4) {
            null
        } else {
            val pixels = IntArray(pixelCount)
            var minX = width
            var maxX = -1
            var minY = height
            var maxY = -1
            var foregroundCount = 0

            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    val confidence = buffer.float
                    val feathered = ((confidence - 0.35f) / 0.20f).coerceIn(0f, 1f)
                    val alpha = (feathered * 255f).toInt()
                    pixels[rowOffset + x] = Color.argb(alpha, 0, 0, 0)
                    if (confidence >= 0.50f) {
                        foregroundCount++
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }

            val rawBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            rawBitmap.setPixels(pixels, 0, width, 0, 0, width, height)

            val orientedBitmap = if (rotationDegrees != 0 || mirrorHorizontally) {
                val matrix = Matrix()
                if (rotationDegrees != 0) {
                    matrix.postRotate(rotationDegrees.toFloat())
                }
                if (mirrorHorizontally) {
                    matrix.postScale(-1f, 1f)
                }
                Bitmap.createBitmap(rawBitmap, 0, 0, width, height, matrix, true)
            } else {
                rawBitmap
            }

            val minForegroundPixels = (pixelCount * 0.02f).toInt()
            val bounds = if (foregroundCount >= minForegroundPixels && maxX > minX && maxY > minY) {
                val normLeft = minX.toFloat() / width
                val normRight = maxX.toFloat() / width
                val normTop = minY.toFloat() / height
                val normBottom = maxY.toFloat() / height
                val finalLeft = if (mirrorHorizontally) 1f - normRight else normLeft
                val finalRight = if (mirrorHorizontally) 1f - normLeft else normRight
                OrbitSubjectBounds(
                    centerX = (finalLeft + finalRight) * 0.5f,
                    centerY = (normTop + normBottom) * 0.5f,
                    width = max(0.1f, min(1f, finalRight - finalLeft)),
                    height = max(0.1f, min(1f, normBottom - normTop)),
                )
            } else {
                null
            }

            SegmentationResult(mask = orientedBitmap, subjectBounds = bounds)
        }
    }
} catch (_: Throwable) {
    null
}
