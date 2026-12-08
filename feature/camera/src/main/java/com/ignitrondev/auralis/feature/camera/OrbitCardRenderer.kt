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
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import com.ignitrondev.auralis.core.designsystem.theme.NeutralOrbitersColorScheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersColorScheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class OrbitCardRenderer {

    private val camera = Camera()
    private val cardMatrix = Matrix()
    private val inverseCardMatrix = Matrix()
    private val backdropMatrix = Matrix()
    private val maskMatrix = Matrix()
    private val cardClipPath = Path()
    private val artworkClipPath = Path()
    private val cardRect = RectF()
    private val artworkRect = RectF()
    private val artworkSrcRect = Rect()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val glassTintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(148, 18, 18, 22)
        style = Paint.Style.FILL
    }

    private val fallbackSurfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(214, 20, 20, 24)
        style = Paint.Style.FILL
    }

    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
        color = Color.argb(208, 220, 220, 228)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    private val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val watermarkBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 14, 14, 18)
        style = Paint.Style.FILL
    }

    private val watermarkBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 255, 255, 255)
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

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun drawOrbitScene(
        canvas: Canvas,
        cards: List<OrbitCardSpec>,
        artworks: Map<String, Bitmap>,
        placements: List<OrbitCardPlacement>,
        subjectMask: Bitmap?,
        foregroundCutout: Bitmap? = null,
        blurredBackground: Bitmap? = null,
        blurredForeground: Bitmap? = null,
        backgroundMode: OrbitBackgroundMode = OrbitBackgroundMode.Original,
        adaptiveScheme: OrbitersColorScheme = NeutralOrbitersColorScheme,
        artworkBackdrop: Bitmap? = null,
        isLivePreview: Boolean = false,
        logoDrawable: Drawable? = null,
        sourceLabel: String? = null,
    ) {
        if (backgroundMode != OrbitBackgroundMode.Original) {
            if (isLivePreview && foregroundCutout == null) {
                val bgLayer = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
                drawStylizedBackground(
                    canvas = canvas,
                    mode = backgroundMode,
                    scheme = adaptiveScheme,
                    blurredPhoto = blurredBackground,
                    artworkBackdrop = artworkBackdrop,
                    isLiveOverlay = true,
                )
                if (subjectMask != null && !subjectMask.isRecycled) {
                    maskPaint.alpha = 255
                    drawCenterCropBitmap(canvas, subjectMask, maskPaint)
                }
                canvas.restoreToCount(bgLayer)
            } else if (!isLivePreview) {
                drawStylizedBackground(
                    canvas = canvas,
                    mode = backgroundMode,
                    scheme = adaptiveScheme,
                    blurredPhoto = blurredBackground,
                    artworkBackdrop = artworkBackdrop,
                    isLiveOverlay = false,
                )
            }
        }

        val activeBgBackdrop = when (backgroundMode) {
            OrbitBackgroundMode.Artwork -> artworkBackdrop ?: blurredBackground
            else -> blurredBackground
        }
        val activeFgBackdrop = blurredForeground ?: activeBgBackdrop

        if (cards.isNotEmpty() && placements.isNotEmpty()) {
            val baseCardWidth = (min(canvas.width, canvas.height) * 0.215f).coerceIn(112f, 340f)
            val baseCardHeight = baseCardWidth * 1.24f

            val fullyBehind = placements.filter { it.occlusionWeight >= 0.999f }
            val transitioning = placements.filter { it.occlusionWeight in 0.001f..0.999f }
            val fullyInFront = placements.filter { it.occlusionWeight <= 0.001f }

            if (fullyBehind.isNotEmpty()) {
                if (foregroundCutout != null && !foregroundCutout.isRecycled) {
                    for (placement in fullyBehind) {
                        val card = cards.getOrNull(placement.index) ?: continue
                        drawCard(
                            canvas = canvas,
                            card = card,
                            artwork = artworks[card.trackId],
                            placement = placement,
                            baseWidth = baseCardWidth,
                            baseHeight = baseCardHeight,
                            blurredBackdrop = activeBgBackdrop,
                            adaptiveScheme = adaptiveScheme,
                        )
                    }
                    drawCenterCropBitmap(canvas, foregroundCutout, cutoutPaint)
                } else {
                    val layer = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
                    for (placement in fullyBehind) {
                        val card = cards.getOrNull(placement.index) ?: continue
                        drawCard(
                            canvas = canvas,
                            card = card,
                            artwork = artworks[card.trackId],
                            placement = placement,
                            baseWidth = baseCardWidth,
                            baseHeight = baseCardHeight,
                            blurredBackdrop = activeBgBackdrop,
                            adaptiveScheme = adaptiveScheme,
                        )
                    }
                    if (subjectMask != null && !subjectMask.isRecycled) {
                        maskPaint.alpha = 255
                        drawCenterCropBitmap(canvas, subjectMask, maskPaint)
                    }
                    canvas.restoreToCount(layer)
                }
            } else if (foregroundCutout != null && !foregroundCutout.isRecycled && backgroundMode != OrbitBackgroundMode.Original) {
                drawCenterCropBitmap(canvas, foregroundCutout, cutoutPaint)
            }

            for (placement in transitioning) {
                val card = cards.getOrNull(placement.index) ?: continue
                val backdropForCard = if (placement.isBehindSubject) activeBgBackdrop else activeFgBackdrop
                if (subjectMask != null && !subjectMask.isRecycled) {
                    val layer = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
                    drawCard(
                        canvas = canvas,
                        card = card,
                        artwork = artworks[card.trackId],
                        placement = placement,
                        baseWidth = baseCardWidth,
                        baseHeight = baseCardHeight,
                        blurredBackdrop = backdropForCard,
                        adaptiveScheme = adaptiveScheme,
                    )
                    maskPaint.alpha = (placement.occlusionWeight * 255f).roundToInt().coerceIn(0, 255)
                    drawCenterCropBitmap(canvas, subjectMask, maskPaint)
                    canvas.restoreToCount(layer)
                } else {
                    drawCard(
                        canvas = canvas,
                        card = card,
                        artwork = artworks[card.trackId],
                        placement = placement,
                        baseWidth = baseCardWidth,
                        baseHeight = baseCardHeight,
                        blurredBackdrop = backdropForCard,
                        adaptiveScheme = adaptiveScheme,
                    )
                }
            }

            for (placement in fullyInFront) {
                val card = cards.getOrNull(placement.index) ?: continue
                drawCard(
                    canvas = canvas,
                    card = card,
                    artwork = artworks[card.trackId],
                    placement = placement,
                    baseWidth = baseCardWidth,
                    baseHeight = baseCardHeight,
                    blurredBackdrop = activeFgBackdrop,
                    adaptiveScheme = adaptiveScheme,
                )
            }
        } else if (foregroundCutout != null && !foregroundCutout.isRecycled && backgroundMode != OrbitBackgroundMode.Original) {
            drawCenterCropBitmap(canvas, foregroundCutout, cutoutPaint)
        }

        if (logoDrawable != null) {
            drawOrbitersWatermark(canvas, logoDrawable, sourceLabel)
        }
    }

    fun drawStylizedBackground(
        canvas: Canvas,
        mode: OrbitBackgroundMode,
        scheme: OrbitersColorScheme,
        blurredPhoto: Bitmap?,
        artworkBackdrop: Bitmap?,
        isLiveOverlay: Boolean,
    ) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = max(w, h) * 0.78f

        when (mode) {
            OrbitBackgroundMode.Original -> return
            OrbitBackgroundMode.Adaptive -> {
                backgroundPaint.shader = null
                backgroundPaint.color = scheme.background.toArgb()
                canvas.drawRect(0f, 0f, w, h, backgroundPaint)

                backgroundPaint.shader = RadialGradient(
                    w * 0.24f,
                    h * 0.22f,
                    radius,
                    scheme.dominant.copy(alpha = 0.68f).toArgb(),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, backgroundPaint)

                backgroundPaint.shader = RadialGradient(
                    w * 0.80f,
                    h * 0.42f,
                    radius * 0.85f,
                    scheme.vibrant.copy(alpha = 0.42f).toArgb(),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, backgroundPaint)

                backgroundPaint.shader = RadialGradient(
                    w * 0.48f,
                    h * 0.85f,
                    radius * 0.90f,
                    scheme.secondary.copy(alpha = 0.48f).toArgb(),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, backgroundPaint)
            }
            OrbitBackgroundMode.Artwork -> {
                if (artworkBackdrop != null && !artworkBackdrop.isRecycled) {
                    backdropPaint.alpha = 255
                    drawCenterCropBitmap(canvas, artworkBackdrop, backdropPaint)
                    backgroundPaint.shader = LinearGradient(
                        0f,
                        0f,
                        0f,
                        h,
                        Color.argb(90, 0, 0, 0),
                        Color.argb(165, 0, 0, 0),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, w, h, backgroundPaint)
                } else {
                    drawStylizedBackground(canvas, OrbitBackgroundMode.Adaptive, scheme, blurredPhoto, null, isLiveOverlay)
                }
            }
            OrbitBackgroundMode.Hybrid -> {
                if (!isLiveOverlay && blurredPhoto != null && !blurredPhoto.isRecycled) {
                    backdropPaint.alpha = 255
                    drawCenterCropBitmap(canvas, blurredPhoto, backdropPaint)
                }
                backgroundPaint.shader = LinearGradient(
                    0f,
                    0f,
                    w,
                    h,
                    scheme.dominant.copy(alpha = if (isLiveOverlay) 0.56f else 0.44f).toArgb(),
                    scheme.secondary.copy(alpha = if (isLiveOverlay) 0.64f else 0.52f).toArgb(),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, backgroundPaint)
            }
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
        blurredBackdrop: Bitmap?,
        adaptiveScheme: OrbitersColorScheme,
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

        if (blurredBackdrop != null && !blurredBackdrop.isRecycled && cardMatrix.invert(inverseCardMatrix)) {
            cardClipPath.reset()
            cardClipPath.addRoundRect(cardRect, cornerRadius, cornerRadius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(cardClipPath)

            val viewW = canvas.width.toFloat()
            val viewH = canvas.height.toFloat()
            val bmpW = blurredBackdrop.width.toFloat()
            val bmpH = blurredBackdrop.height.toFloat()
            val cropScale = max(viewW / bmpW, viewH / bmpH)
            val cropDx = (viewW - bmpW * cropScale) * 0.5f
            val cropDy = (viewH - bmpH * cropScale) * 0.5f

            backdropMatrix.reset()
            backdropMatrix.setScale(cropScale, cropScale)
            backdropMatrix.postTranslate(cropDx, cropDy)
            backdropMatrix.postConcat(inverseCardMatrix)
            backdropMatrix.postScale(REFRACTION_SCALE, REFRACTION_SCALE, 0f, 0f)

            backdropPaint.alpha = alphaInt
            canvas.drawBitmap(blurredBackdrop, backdropMatrix, backdropPaint)

            glassTintPaint.color = adaptiveScheme.muted.copy(alpha = (0.58f * placement.alpha).coerceIn(0f, 1f)).toArgb()
            canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, glassTintPaint)
            canvas.restore()
        } else {
            fallbackSurfacePaint.color = adaptiveScheme.muted.copy(alpha = (0.84f * placement.alpha).coerceIn(0f, 1f)).toArgb()
            canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, fallbackSurfacePaint)
        }

        highlightPaint.shader = LinearGradient(
            -halfW,
            -halfH,
            halfW,
            halfH,
            adaptiveScheme.glassHighlight.copy(alpha = (0.28f * placement.alpha).coerceIn(0f, 1f)).toArgb(),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, highlightPaint)

        val artSize = width - padding * 2f
        val artCorner = cornerRadius * 0.65f
        artworkRect.set(-halfW + padding, -halfH + padding, halfW - padding, -halfH + padding + artSize)

        if (artwork != null && !artwork.isRecycled) {
            artworkClipPath.reset()
            artworkClipPath.addRoundRect(artworkRect, artCorner, artCorner, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(artworkClipPath)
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

        borderPaint.strokeWidth = max(1.5f, width * 0.013f)
        borderPaint.shader = LinearGradient(
            -halfW,
            -halfH,
            halfW,
            halfH,
            adaptiveScheme.glassHighlight.copy(alpha = (0.72f * placement.alpha).coerceIn(0f, 1f)).toArgb(),
            adaptiveScheme.glassHighlight.copy(alpha = (0.24f * placement.alpha).coerceIn(0f, 1f)).toArgb(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)

        canvas.restore()
    }

    private companion object {
        const val REFRACTION_SCALE = 1.06f
    }
}
