package com.ignitrondev.auralis.feature.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.SystemClock
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.ByteOrder
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SegmentationResult(
    val mask: Bitmap,
    val subjectBounds: OrbitSubjectBounds?,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val foregroundCoverage: Float = 0f,
    val decontaminatedCutout: Bitmap? = null,
    val backend: MattingBackend = MattingBackend.MlKit,
    val inferenceTimeMs: Long = 0L,
    val memoryDeltaKb: Long = 0L,
)

class LiveSelfieSegmenter(
    private val context: Context? = null,
) {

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
    private val lastAnalyzedMs = AtomicLong(0L)

    @OptIn(ExperimentalGetImage::class)
    fun analyze(
        imageProxy: ImageProxy,
        mirrorHorizontally: Boolean,
        callbackExecutor: Executor,
        onResult: (SegmentationResult) -> Unit,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (closed.get() || now - lastAnalyzedMs.get() < MIN_LIVE_INTERVAL_MS || !busy.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        lastAnalyzedMs.set(now)

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val rawBitmap = try {
            imageProxy.toBitmap()
        } catch (_: Throwable) {
            null
        } finally {
            try {
                imageProxy.close()
            } catch (_: Throwable) {
            }
        }

        if (rawBitmap == null || closed.get()) {
            rawBitmap?.recycle()
            busy.set(false)
            return
        }

        val orientedBitmap = try {
            orientLiveFrame(rawBitmap, rotationDegrees, mirrorHorizontally)
        } catch (_: Throwable) {
            rawBitmap.recycle()
            busy.set(false)
            return
        }
        if (orientedBitmap !== rawBitmap) {
            rawBitmap.recycle()
        }

        val appContext = context
        if (appContext != null) {
            val modNetResult = try {
                runBlocking { ModNetMattingEngine.matteLive(appContext, orientedBitmap) }
            } catch (_: Throwable) {
                null
            }
            if (modNetResult != null) {
                orientedBitmap.recycle()
                busy.set(false)
                if (!closed.get()) {
                    onResult(modNetResult)
                }
                return
            }
        }

        val client = segmenter
        if (client == null || closed.get()) {
            orientedBitmap.recycle()
            busy.set(false)
            return
        }

        try {
            val inputImage = InputImage.fromBitmap(orientedBitmap, 0)
            client.process(inputImage)
                .addOnSuccessListener(callbackExecutor) { mask ->
                    if (!closed.get()) {
                        val result = buildSegmentationResult(
                            segmentationMask = mask,
                            rotationDegrees = 0,
                            mirrorHorizontally = false,
                            smoothEdges = false,
                        )
                        if (result != null) {
                            onResult(result)
                        }
                    }
                }
                .addOnCompleteListener(callbackExecutor) {
                    orientedBitmap.recycle()
                    busy.set(false)
                }
        } catch (_: Throwable) {
            orientedBitmap.recycle()
            busy.set(false)
        }
    }

    private fun orientLiveFrame(
        source: Bitmap,
        rotationDegrees: Int,
        mirrorHorizontally: Boolean,
    ): Bitmap {
        if (rotationDegrees == 0 && !mirrorHorizontally) return source
        val matrix = Matrix()
        if (rotationDegrees != 0) {
            matrix.postRotate(rotationDegrees.toFloat())
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                segmenter?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private companion object {
        const val MIN_LIVE_INTERVAL_MS = 280L
    }
}

object SingleImageSelfieSegmenter {

    private const val MAX_SEGMENTATION_DIMENSION = 512
    private val cache = LruCache<String, SegmentationResult>(4)

    suspend fun segment(
        bitmap: Bitmap,
        cacheKey: String? = null,
        context: Context? = null,
    ): SegmentationResult? {
        if (context != null) {
            val modNetResult = ModNetMattingEngine.matte(context, bitmap, cacheKey)
            if (modNetResult != null) return modNetResult
        }
        if (cacheKey != null) {
            cache.get(cacheKey)?.let { cached ->
                if (!cached.mask.isRecycled) return cached
            }
        }
        val startMs = SystemClock.elapsedRealtime()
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
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            val built = mask?.let {
                buildSegmentationResult(
                    segmentationMask = it,
                    rotationDegrees = 0,
                    mirrorHorizontally = false,
                    smoothEdges = true,
                )?.copy(
                    backend = MattingBackend.MlKit,
                    inferenceTimeMs = elapsedMs,
                )
            }
            if (built != null && cacheKey != null) {
                cache.put(cacheKey, built)
            }
            built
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
    smoothEdges: Boolean,
): SegmentationResult? = try {
    val width = segmentationMask.width
    val height = segmentationMask.height
    if (width <= 0 || height <= 0) {
        null
    } else {
        val buffer = segmentationMask.buffer
        buffer.order(ByteOrder.nativeOrder())
        buffer.rewind()
        val pixelCount = width * height
        if (buffer.remaining() < pixelCount * 4) {
            null
        } else {
            val confidences = FloatArray(pixelCount)
            for (i in 0 until pixelCount) {
                confidences[i] = buffer.float
            }

            val refined = if (smoothEdges) smoothConfidenceMask(confidences, width, height) else confidences
            val pixels = IntArray(pixelCount)
            var minX = width
            var maxX = -1
            var minY = height
            var maxY = -1
            var foregroundCount = 0

            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    val c = refined[rowOffset + x]
                    val alpha = (smoothstep(0.34f, 0.64f, c) * 255f).roundToInt().coerceIn(0, 255)
                    pixels[rowOffset + x] = Color.argb(alpha, 255, 255, 255)
                    if (c >= 0.50f) {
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

            val minForegroundPixels = (pixelCount * 0.015f).toInt()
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

            SegmentationResult(
                mask = orientedBitmap,
                subjectBounds = bounds,
                sourceWidth = orientedBitmap.width,
                sourceHeight = orientedBitmap.height,
                foregroundCoverage = foregroundCount.toFloat() / pixelCount.coerceAtLeast(1),
            )
        }
    }
} catch (_: Throwable) {
    null
}

private fun smoothConfidenceMask(input: FloatArray, width: Int, height: Int): FloatArray {
    if (width < 3 || height < 3) return input
    val output = FloatArray(input.size)
    for (y in 0 until height) {
        val yPrev = max(0, y - 1) * width
        val yCurr = y * width
        val yNext = min(height - 1, y + 1) * width
        for (x in 0 until width) {
            val xPrev = max(0, x - 1)
            val xNext = min(width - 1, x + 1)
            val center = input[yCurr + x]
            if (center <= 0.04f || center >= 0.96f) {
                output[yCurr + x] = center
            } else {
                val sum =
                    input[yPrev + xPrev] + input[yPrev + x] * 2f + input[yPrev + xNext] +
                        input[yCurr + xPrev] * 2f + center * 4f + input[yCurr + xNext] * 2f +
                        input[yNext + xPrev] + input[yNext + x] * 2f + input[yNext + xNext]
                output[yCurr + x] = sum / 16f
            }
        }
    }
    return output
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
