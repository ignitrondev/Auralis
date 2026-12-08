package com.ignitrondev.auralis.feature.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.util.LruCache
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class MattingBackend(val label: String) {
    ModNetGpu("MODNET-GPU"),
    ModNetCpu("MODNET-CPU"),
    MlKit("MLKIT"),
}

internal data class ModNetLetterbox(
    val contentWidth: Int,
    val contentHeight: Int,
    val padLeft: Int,
    val padTop: Int,
)

object ModNetMattingEngine {

    const val INPUT_SIZE = 512
    private const val MODEL_ASSET_NAME = "modnet.tflite"

    private val mutex = Mutex()
    private val cache = LruCache<String, SegmentationResult>(4)

    @Volatile
    private var compiledModel: CompiledModel? = null

    @Volatile
    private var inputBuffers: List<TensorBuffer>? = null

    @Volatile
    private var outputBuffers: List<TensorBuffer>? = null

    @Volatile
    private var activeBackend: MattingBackend? = null

    @Volatile
    private var initializationFailed = false

    suspend fun matte(
        context: Context,
        bitmap: Bitmap,
        cacheKey: String? = null,
    ): SegmentationResult? {
        if (cacheKey != null) {
            cache.get(cacheKey)?.let { cached ->
                if (!cached.mask.isRecycled && (cached.decontaminatedCutout == null || !cached.decontaminatedCutout.isRecycled)) {
                    return cached
                }
            }
        }

        val result = runInference(
            context = context,
            bitmap = bitmap,
            computeCutout = true,
        )

        if (result != null && cacheKey != null) {
            cache.put(cacheKey, result)
        }
        return result
    }

    suspend fun matteLive(
        context: Context,
        bitmap: Bitmap,
    ): SegmentationResult? = runInference(
        context = context,
        bitmap = bitmap,
        computeCutout = false,
    )

    private suspend fun runInference(
        context: Context,
        bitmap: Bitmap,
        computeCutout: Boolean,
    ): SegmentationResult? = mutex.withLock {
        if (!ensureInitialized(context.applicationContext)) return@withLock null
        val model = compiledModel ?: return@withLock null
        val inBufs = inputBuffers ?: return@withLock null
        val outBufs = outputBuffers ?: return@withLock null
        val backend = activeBackend ?: return@withLock null

        val runtime = Runtime.getRuntime()
        val memBeforeKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024L
        val startMs = SystemClock.elapsedRealtime()

        val letterbox = computeLetterbox(bitmap.width, bitmap.height, INPUT_SIZE)
        val inputNchw = prepareInputTensor(bitmap, letterbox)

        val rawAlpha = try {
            inBufs[0].writeFloat(inputNchw)
            model.run(inBufs, outBufs)
            outBufs[0].readFloat()
        } catch (_: Throwable) {
            if (backend == MattingBackend.ModNetGpu && fallbackToCpu(context.applicationContext)) {
                try {
                    val cpuModel = compiledModel ?: return@withLock null
                    val cpuIn = inputBuffers ?: return@withLock null
                    val cpuOut = outputBuffers ?: return@withLock null
                    cpuIn[0].writeFloat(inputNchw)
                    cpuModel.run(cpuIn, cpuOut)
                    cpuOut[0].readFloat()
                } catch (_: Throwable) {
                    return@withLock null
                }
            } else {
                return@withLock null
            }
        }

        if (rawAlpha.size < INPUT_SIZE * INPUT_SIZE) return@withLock null

        val unpaddedAlpha = unletterboxAlpha(rawAlpha, letterbox, INPUT_SIZE)
        val matteW = letterbox.contentWidth
        val matteH = letterbox.contentHeight
        val pixelCount = matteW * matteH
        val maskPixels = IntArray(pixelCount)

        var minX = matteW
        var maxX = -1
        var minY = matteH
        var maxY = -1
        var foregroundCount = 0

        for (y in 0 until matteH) {
            val row = y * matteW
            for (x in 0 until matteW) {
                val a = refineSoftAlpha(unpaddedAlpha[row + x])
                unpaddedAlpha[row + x] = a
                val alphaInt = (a * 255f).roundToInt().coerceIn(0, 255)
                maskPixels[row + x] = Color.argb(alphaInt, 255, 255, 255)
                if (a >= 0.35f) {
                    foregroundCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val maskBitmap = Bitmap.createBitmap(matteW, matteH, Bitmap.Config.ARGB_8888)
        maskBitmap.setPixels(maskPixels, 0, matteW, 0, 0, matteW, matteH)

        val cutout = if (computeCutout) {
            ForegroundDecontaminator.createDecontaminatedCutout(
                photo = bitmap,
                alphaMatte = unpaddedAlpha,
                matteWidth = matteW,
                matteHeight = matteH,
            )
        } else {
            null
        }

        val minForegroundPixels = (pixelCount * 0.012f).toInt()
        val bounds = if (foregroundCount >= minForegroundPixels && maxX > minX && maxY > minY) {
            val normLeft = minX.toFloat() / matteW
            val normRight = maxX.toFloat() / matteW
            val normTop = minY.toFloat() / matteH
            val normBottom = maxY.toFloat() / matteH
            OrbitSubjectBounds(
                centerX = (normLeft + normRight) * 0.5f,
                centerY = (normTop + normBottom) * 0.5f,
                width = max(0.1f, min(1f, normRight - normLeft)),
                height = max(0.1f, min(1f, normBottom - normTop)),
            )
        } else {
            null
        }

        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        val memAfterKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024L

        SegmentationResult(
            mask = maskBitmap,
            subjectBounds = bounds,
            sourceWidth = matteW,
            sourceHeight = matteH,
            foregroundCoverage = foregroundCount.toFloat() / pixelCount.coerceAtLeast(1),
            decontaminatedCutout = cutout,
            backend = activeBackend ?: backend,
            inferenceTimeMs = elapsedMs,
            memoryDeltaKb = (memAfterKb - memBeforeKb).coerceAtLeast(0L),
        )
    }

    internal fun computeLetterbox(sourceWidth: Int, sourceHeight: Int, targetSize: Int): ModNetLetterbox {
        val safeW = sourceWidth.coerceAtLeast(1)
        val safeH = sourceHeight.coerceAtLeast(1)
        val scale = min(targetSize.toFloat() / safeW, targetSize.toFloat() / safeH)
        val contentW = (safeW * scale).roundToInt().coerceIn(1, targetSize)
        val contentH = (safeH * scale).roundToInt().coerceIn(1, targetSize)
        val padLeft = (targetSize - contentW) / 2
        val padTop = (targetSize - contentH) / 2
        return ModNetLetterbox(
            contentWidth = contentW,
            contentHeight = contentH,
            padLeft = padLeft,
            padTop = padTop,
        )
    }

    internal fun unletterboxAlpha(
        rawAlpha: FloatArray,
        letterbox: ModNetLetterbox,
        targetSize: Int,
    ): FloatArray {
        val out = FloatArray(letterbox.contentWidth * letterbox.contentHeight)
        for (y in 0 until letterbox.contentHeight) {
            val srcRow = (letterbox.padTop + y) * targetSize + letterbox.padLeft
            val dstRow = y * letterbox.contentWidth
            System.arraycopy(rawAlpha, srcRow, out, dstRow, letterbox.contentWidth)
        }
        return out
    }

    internal fun refineSoftAlpha(raw: Float): Float {
        val clamped = raw.coerceIn(0f, 1f)
        return when {
            clamped <= 0.02f -> 0f
            clamped >= 0.985f -> 1f
            else -> clamped
        }
    }

    private fun prepareInputTensor(source: Bitmap, letterbox: ModNetLetterbox): FloatArray {
        val square = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(square)
        canvas.drawColor(Color.rgb(128, 128, 128))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val dst = Rect(
            letterbox.padLeft,
            letterbox.padTop,
            letterbox.padLeft + letterbox.contentWidth,
            letterbox.padTop + letterbox.contentHeight,
        )
        canvas.drawBitmap(source, null, dst, paint)

        val planeSize = INPUT_SIZE * INPUT_SIZE
        val pixels = IntArray(planeSize)
        square.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        val nchw = FloatArray(3 * planeSize)
        val rOffset = 0
        val gOffset = planeSize
        val bOffset = planeSize * 2

        for (i in 0 until planeSize) {
            val px = pixels[i]
            nchw[rOffset + i] = (((px ushr 16) and 0xFF) / 127.5f) - 1f
            nchw[gOffset + i] = (((px ushr 8) and 0xFF) / 127.5f) - 1f
            nchw[bOffset + i] = ((px and 0xFF) / 127.5f) - 1f
        }
        return nchw
    }

    private fun ensureInitialized(appContext: Context): Boolean {
        if (compiledModel != null) return true
        if (initializationFailed) return false
        if (tryCreateModel(appContext, Accelerator.GPU, MattingBackend.ModNetGpu)) return true
        if (tryCreateModel(appContext, Accelerator.CPU, MattingBackend.ModNetCpu)) return true
        initializationFailed = true
        return false
    }

    private fun fallbackToCpu(appContext: Context): Boolean {
        closeInternal()
        return tryCreateModel(appContext, Accelerator.CPU, MattingBackend.ModNetCpu)
    }

    private fun tryCreateModel(
        appContext: Context,
        accelerator: Accelerator,
        backend: MattingBackend,
    ): Boolean = try {
        val options = CompiledModel.Options(accelerator)
        val model = CompiledModel.create(appContext.assets, MODEL_ASSET_NAME, options, null)
        val inBufs = model.createInputBuffers()
        val outBufs = model.createOutputBuffers()
        compiledModel = model
        inputBuffers = inBufs
        outputBuffers = outBufs
        activeBackend = backend
        true
    } catch (_: Throwable) {
        false
    }

    private fun closeInternal() {
        try {
            inputBuffers?.forEach { it.close() }
            outputBuffers?.forEach { it.close() }
            compiledModel?.close()
        } catch (_: Throwable) {
        }
        inputBuffers = null
        outputBuffers = null
        compiledModel = null
        activeBackend = null
    }
}
