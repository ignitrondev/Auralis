package com.ignitrondev.auralis.feature.camera

import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class OrbitCardRenderer {

    private val camera = Camera()
    private val cardMatrix = Matrix()
    private val maskMatrix = Matrix()
    private val clipPath = Path()
    private val cardRect = RectF()
    private val artworkRect = RectF()
    private val artworkSrcRect = Rect()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(214, 20, 20, 24)
        style = Paint.Style.FILL
    }

    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 255, 255, 255)
        style = Paint.Style.STROKE
    }

    private val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(255, 42, 42, 48)
        style = Paint.Style.FILL
    }

    private val artworkPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 215, 215, 222)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    private val watermarkBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 14, 14, 18)
        style = Paint.Style.FILL
    }

    private val watermarkBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 255, 255, 255)
        style = Paint.Style.STROKE
    }

    private val watermarkTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val watermarkSubtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(195, 218, 222, 232)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    private val watermarkRect = RectF()

    private val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun drawOrbitScene(
        canvas: Canvas,
        cards: List<OrbitCardSpec>,
        artworks: Map<String, Bitmap>,
        placements: List<OrbitCardPlacement>,
        subjectMask: Bitmap?,
        foregroundCutout: Bitmap? = null,
        logoDrawable: Drawable? = null,
        sourceLabel: String? = null,
    ) {
        if (cards.isNotEmpty() && placements.isNotEmpty()) {
            val baseCardWidth = (min(canvas.width, canvas.height) * 0.215f).coerceIn(112f, 340f)
            val baseCardHeight = baseCardWidth * 1.24f

            val behind = placements.filter { it.isBehindSubject }
            val inFront = placements.filterNot { it.isBehindSubject }

            if (behind.isNotEmpty()) {
                if (foregroundCutout != null && !foregroundCutout.isRecycled) {
                    for (placement in behind) {
                        val card = cards.getOrNull(placement.index) ?: continue
                        drawCard(canvas, card, artworks[card.trackId], placement, baseCardWidth, baseCardHeight)
                    }
                    drawCenterCropBitmap(canvas, foregroundCutout, cutoutPaint)
                } else {
                    val layer = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
                    for (placement in behind) {
                        val card = cards.getOrNull(placement.index) ?: continue
                        drawCard(canvas, card, artworks[card.trackId], placement, baseCardWidth, baseCardHeight)
                    }
                    if (subjectMask != null && !subjectMask.isRecycled) {
                        drawCenterCropBitmap(canvas, subjectMask, maskPaint)
                    }
                    canvas.restoreToCount(layer)
                }
            }

            for (placement in inFront) {
                val card = cards.getOrNull(placement.index) ?: continue
                drawCard(canvas, card, artworks[card.trackId], placement, baseCardWidth, baseCardHeight)
            }
        }

        if (logoDrawable != null) {
            drawOrbitersWatermark(canvas, logoDrawable, sourceLabel)
        }
    }

    private fun drawOrbitersWatermark(
        canvas: Canvas,
        logoDrawable: Drawable,
        sourceLabel: String?,
    ) {
        val minDim = min(canvas.width, canvas.height).toFloat()
        if (minDim <= 0f) return

        val iconSize = (minDim * 0.068f).coerceIn(28f, 96f)
        val padH = iconSize * 0.42f
        val padV = iconSize * 0.26f
        val gap = iconSize * 0.28f

        watermarkTitlePaint.textSize = iconSize * 0.50f
        watermarkSubtitlePaint.textSize = iconSize * 0.34f

        val brandText = "Orbiters"
        val maxTextW = minDim * 0.48f
        val subText = sourceLabel?.takeIf { it.isNotBlank() }?.let {
            TextUtils.ellipsize(it, watermarkSubtitlePaint, maxTextW, TextUtils.TruncateAt.END).toString()
        }
        val brandW = watermarkTitlePaint.measureText(brandText)
        val subW = subText?.let { watermarkSubtitlePaint.measureText(it) } ?: 0f
        val textBlockW = max(brandW, subW)

        val pillW = padH + iconSize + gap + textBlockW + padH * 1.15f
        val pillH = iconSize + padV * 2f
        val margin = minDim * 0.045f

        val left = margin
        val bottom = canvas.height - margin
        val top = bottom - pillH
        val radius = pillH * 0.5f

        watermarkRect.set(left, top, left + pillW, bottom)
        canvas.drawRoundRect(watermarkRect, radius, radius, watermarkBgPaint)

        watermarkBorderPaint.strokeWidth = max(1.5f, iconSize * 0.03f)
        canvas.drawRoundRect(watermarkRect, radius, radius, watermarkBorderPaint)

        val iconLeft = (left + padH).roundToInt()
        val iconTop = (top + padV).roundToInt()
        logoDrawable.setBounds(iconLeft, iconTop, iconLeft + iconSize.roundToInt(), iconTop + iconSize.roundToInt())
        logoDrawable.draw(canvas)

        val textX = left + padH + iconSize + gap
        if (subText != null) {
            val titleY = top + pillH * 0.46f + watermarkTitlePaint.textSize * 0.22f
            val subY = titleY + watermarkSubtitlePaint.textSize * 1.18f
            canvas.drawText(brandText, textX, titleY, watermarkTitlePaint)
            canvas.drawText(subText, textX, subY, watermarkSubtitlePaint)
        } else {
            val titleY = top + pillH * 0.5f + watermarkTitlePaint.textSize * 0.34f
            canvas.drawText(brandText, textX, titleY, watermarkTitlePaint)
        }
    }

    private fun drawCenterCropBitmap(canvas: Canvas, bitmap: Bitmap, paint: Paint) {
        val viewW = canvas.width.toFloat()
        val viewH = canvas.height.toFloat()
        val bmpW = bitmap.width.toFloat()
        val bmpH = bitmap.height.toFloat()
        if (bmpW <= 0f || bmpH <= 0f) return

        val scale = max(viewW / bmpW, viewH / bmpH)
        val dx = (viewW - bmpW * scale) * 0.5f
        val dy = (viewH - bmpH * scale) * 0.5f

        maskMatrix.reset()
        maskMatrix.setScale(scale, scale)
        maskMatrix.postTranslate(dx, dy)
        canvas.drawBitmap(bitmap, maskMatrix, paint)
    }

    private fun drawCard(
        canvas: Canvas,
        card: OrbitCardSpec,
        artwork: Bitmap?,
        placement: OrbitCardPlacement,
        baseWidth: Float,
        baseHeight: Float,
    ) {
        val width = baseWidth * placement.scale
        val height = baseHeight * placement.scale
        val halfW = width * 0.5f
        val halfH = height * 0.5f
        val cornerRadius = width * 0.14f
        val padding = width * 0.08f
        val alphaInt = (placement.alpha * 255f).toInt().coerceIn(0, 255)

        canvas.save()

        camera.save()
        camera.setLocation(0f, 0f, -12f)
        camera.rotateY(placement.rotationYDeg)
        camera.rotateZ(placement.rotationZDeg)
        camera.getMatrix(cardMatrix)
        camera.restore()

        cardMatrix.postTranslate(placement.centerX, placement.centerY)
        canvas.concat(cardMatrix)

        cardRect.set(-halfW, -halfH, halfW, halfH)

        shadowPaint.alpha = (110 * placement.alpha).toInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(0f, height * 0.035f)
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, shadowPaint)
        canvas.restore()

        surfacePaint.alpha = (214 * placement.alpha).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, surfacePaint)

        highlightPaint.shader = LinearGradient(
            -halfW,
            -halfH,
            halfW,
            halfH,
            Color.argb((42 * placement.alpha).toInt(), 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, highlightPaint)

        val artSize = width - padding * 2f
        val artCorner = cornerRadius * 0.65f
        artworkRect.set(-halfW + padding, -halfH + padding, halfW - padding, -halfH + padding + artSize)

        if (artwork != null && !artwork.isRecycled) {
            clipPath.reset()
            clipPath.addRoundRect(artworkRect, artCorner, artCorner, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            val srcSize = min(artwork.width, artwork.height)
            val srcLeft = (artwork.width - srcSize) / 2
            val srcTop = (artwork.height - srcSize) / 2
            artworkSrcRect.set(srcLeft, srcTop, srcLeft + srcSize, srcTop + srcSize)
            artworkPaint.alpha = alphaInt
            canvas.drawBitmap(artwork, artworkSrcRect, artworkRect, artworkPaint)
            canvas.restore()
        } else {
            placeholderPaint.alpha = alphaInt
            canvas.drawRoundRect(artworkRect, artCorner, artCorner, placeholderPaint)
        }

        val textMaxWidth = (width - padding * 2f).coerceAtLeast(16f)
        titlePaint.textSize = (width * 0.105f).coerceAtLeast(12f)
        titlePaint.alpha = alphaInt
        artistPaint.textSize = (width * 0.082f).coerceAtLeast(10f)
        artistPaint.alpha = (205 * placement.alpha).toInt().coerceIn(0, 255)

        val titleText = TextUtils.ellipsize(card.title, titlePaint, textMaxWidth, TextUtils.TruncateAt.END).toString()
        val artistText = TextUtils.ellipsize(card.artist, artistPaint, textMaxWidth, TextUtils.TruncateAt.END).toString()

        val titleBaseline = artworkRect.bottom + titlePaint.textSize * 1.18f
        val artistBaseline = titleBaseline + artistPaint.textSize * 1.25f

        canvas.drawText(titleText, -halfW + padding, titleBaseline, titlePaint)
        if (artistText.isNotBlank()) {
            canvas.drawText(artistText, -halfW + padding, artistBaseline, artistPaint)
        }

        borderPaint.strokeWidth = max(1.5f, width * 0.012f)
        borderPaint.alpha = (95 * placement.alpha).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)

        canvas.restore()
    }
}
