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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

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

    private val ringPath = Path()
    private val ringHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val ringGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val ringCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    fun drawOrbitScene(
        canvas: Canvas,
        cards: List<OrbitCardSpec>,
        artworks: Map<String, Bitmap>,
        placements: List<OrbitCardPlacement>,
        subjectMask: Bitmap?,
        sourcePhoto: Bitmap? = null,
        foregroundCutout: Bitmap? = null,
        blurredBackground: Bitmap? = null,
        blurredForeground: Bitmap? = null,
        backgroundMode: OrbitBackgroundMode = OrbitBackgroundMode.Original,
        adaptiveScheme: OrbitersColorScheme = NeutralOrbitersColorScheme,
        artworkBackdrop: Bitmap? = null,
        ringGeometry: OrbitRingGeometry? = null,
        settings: OrbitStudioSettings = OrbitStudioSettings(),
        photoFraming: OrbitPhotoFraming = OrbitPhotoFraming(),
        isLivePreview: Boolean = false,
        logoDrawable: Drawable? = null,
        sourceLabel: String? = null,
    ) {
        val effectiveMask = if (settings.subjectMaskingEnabled) subjectMask else null
        val effectiveCutout = if (settings.subjectMaskingEnabled) foregroundCutout else null
        val effectiveRing = if (settings.orbitalRingEnabled) ringGeometry else null

        if (sourcePhoto != null && !sourcePhoto.isRecycled && backgroundMode == OrbitBackgroundMode.Original) {
            drawCenterCropBitmap(canvas, sourcePhoto, cutoutPaint, photoFraming)
        }

        if (backgroundMode != OrbitBackgroundMode.Original) {
            if (isLivePreview && effectiveCutout == null) {
                if (effectiveMask != null && !effectiveMask.isRecycled) {
                    val bgLayer = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
                    drawStylizedBackground(
                        canvas = canvas,
                        mode = backgroundMode,
                        scheme = adaptiveScheme,
                        blurredPhoto = blurredBackground,
                        artworkBackdrop = artworkBackdrop,
                        photoFraming = photoFraming,
                        isLiveOverlay = true,
                    )
                    maskPaint.alpha = 255
                    drawCenterCropBitmap(canvas, effectiveMask, maskPaint, photoFraming)
                    canvas.restoreToCount(bgLayer)
                } else if (backgroundMode == OrbitBackgroundMode.Hybrid) {
                    drawStylizedBackground(
                        canvas = canvas,
                        mode = OrbitBackgroundMode.Hybrid,
                        scheme = adaptiveScheme,
                        blurredPhoto = blurredBackground,
                        artworkBackdrop = artworkBackdrop,
                        photoFraming = photoFraming,
                        isLiveOverlay = true,
                    )
                }
            } else if (!isLivePreview) {
                drawStylizedBackground(
                    canvas = canvas,
                    mode = backgroundMode,
                    scheme = adaptiveScheme,
                    blurredPhoto = blurredBackground,
                    artworkBackdrop = artworkBackdrop,
                    photoFraming = photoFraming,
                    isLiveOverlay = false,
                )
            }
        }

        val usingArtworkBackdrop = backgroundMode == OrbitBackgroundMode.Artwork && artworkBackdrop != null && !artworkBackdrop.isRecycled
        val activeBgBackdrop = if (usingArtworkBackdrop) artworkBackdrop else blurredBackground
        val activeBgFraming = if (usingArtworkBackdrop) OrbitPhotoFraming() else photoFraming
        val activeFgBackdrop = blurredForeground ?: activeBgBackdrop
        val activeFgFraming = if (blurredForeground != null) photoFraming else activeBgFraming
        val hasCards = cards.isNotEmpty() && placements.isNotEmpty()
        val hasRing = effectiveRing != null && hasCards

        if (hasCards) {
            val baseCardWidth = ringGeometry?.baseCardWidth
                ?: OrbitLayoutEngine.computeBaseCardWidth(
                    viewportWidth = canvas.width.toFloat(),
                    viewportHeight = canvas.height.toFloat(),
                    settings = settings,
                )
            val baseCardHeight = baseCardWidth * OrbitLayoutEngine.CARD_ASPECT_RATIO

            val fullyBehind = placements.filter { it.occlusionWeight >= 0.999f }
            val transitioning = placements.filter { it.occlusionWeight in 0.001f..0.999f }
            val fullyInFront = placements.filter { it.occlusionWeight <= 0.001f }

            if (fullyBehind.isNotEmpty() || hasRing) {
                if (effectiveCutout != null && !effectiveCutout.isRecycled) {
                    if (effectiveRing != null) {
                        drawOrbitRingArc(canvas, effectiveRing, adaptiveScheme, isFront = false, glassIntensity = settings.glassIntensity)
                    }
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
                            backdropFraming = activeBgFraming,
                            adaptiveScheme = adaptiveScheme,
                            glassIntensity = settings.glassIntensity,
                        )
                    }
                    drawCenterCropBitmap(canvas, effectiveCutout, cutoutPaint, photoFraming)
                } else {
                    val layer = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
                    if (effectiveRing != null) {
                        drawOrbitRingArc(canvas, effectiveRing, adaptiveScheme, isFront = false, glassIntensity = settings.glassIntensity)
                    }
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
                            backdropFraming = activeBgFraming,
                            adaptiveScheme = adaptiveScheme,
                            glassIntensity = settings.glassIntensity,
                        )
                    }
                    if (effectiveMask != null && !effectiveMask.isRecycled) {
                        maskPaint.alpha = 255
                        drawCenterCropBitmap(canvas, effectiveMask, maskPaint, photoFraming)
                    }
                    canvas.restoreToCount(layer)
                }
            } else if (effectiveCutout != null && !effectiveCutout.isRecycled && backgroundMode != OrbitBackgroundMode.Original) {
                drawCenterCropBitmap(canvas, effectiveCutout, cutoutPaint, photoFraming)
            }

            for (placement in transitioning) {
                val card = cards.getOrNull(placement.index) ?: continue
                val backdropForCard = if (placement.isBehindSubject) activeBgBackdrop else activeFgBackdrop
                val framingForCard = if (placement.isBehindSubject) activeBgFraming else activeFgFraming
                if (effectiveMask != null && !effectiveMask.isRecycled) {
                    val layer = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
                    drawCard(
                        canvas = canvas,
                        card = card,
                        artwork = artworks[card.trackId],
                        placement = placement,
                        baseWidth = baseCardWidth,
                        baseHeight = baseCardHeight,
                        blurredBackdrop = backdropForCard,
                        backdropFraming = framingForCard,
                        adaptiveScheme = adaptiveScheme,
                        glassIntensity = settings.glassIntensity,
                    )
                    maskPaint.alpha = (placement.occlusionWeight * 255f).roundToInt().coerceIn(0, 255)
                    drawCenterCropBitmap(canvas, effectiveMask, maskPaint, photoFraming)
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
                        backdropFraming = framingForCard,
                        adaptiveScheme = adaptiveScheme,
                        glassIntensity = settings.glassIntensity,
                    )
                }
            }

            if (effectiveRing != null) {
                drawOrbitRingArc(canvas, effectiveRing, adaptiveScheme, isFront = true, glassIntensity = settings.glassIntensity)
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
                    backdropFraming = activeFgFraming,
                    adaptiveScheme = adaptiveScheme,
                    glassIntensity = settings.glassIntensity,
                )
            }
        } else if (effectiveCutout != null && !effectiveCutout.isRecycled && backgroundMode != OrbitBackgroundMode.Original) {
            drawCenterCropBitmap(canvas, effectiveCutout, cutoutPaint, photoFraming)
        }

        if (logoDrawable != null && settings.watermarkEnabled) {
            drawOrbitersWatermark(canvas, logoDrawable, sourceLabel)
        }
    }

    fun drawStylizedBackground(
        canvas: Canvas,
        mode: OrbitBackgroundMode,
        scheme: OrbitersColorScheme,
        blurredPhoto: Bitmap?,
        artworkBackdrop: Bitmap?,
        photoFraming: OrbitPhotoFraming = OrbitPhotoFraming(),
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
                    drawStylizedBackground(canvas, OrbitBackgroundMode.Adaptive, scheme, blurredPhoto, null, photoFraming, isLiveOverlay)
                }
            }
            OrbitBackgroundMode.Hybrid -> {
                if (!isLiveOverlay && blurredPhoto != null && !blurredPhoto.isRecycled) {
                    backdropPaint.alpha = 255
                    drawCenterCropBitmap(canvas, blurredPhoto, backdropPaint, photoFraming)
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

    private fun drawOrbitRingArc(
        canvas: Canvas,
        ring: OrbitRingGeometry,
        scheme: OrbitersColorScheme,
        isFront: Boolean,
        glassIntensity: Float = 1.0f,
    ) {
        val minDim = min(canvas.width, canvas.height).toFloat()
        if (minDim <= 0f) return
        val boost = (0.55f + 0.45f * glassIntensity).coerceIn(0.35f, 1.35f)

        val startAngle = if (isFront) 0.0 else PI
        val endAngle = if (isFront) PI else PI * 2.0
        val steps = 48

        ringPath.reset()
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            val angle = startAngle + (endAngle - startAngle) * t
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val normalizedDepth = (sinA + 1f) * 0.5f
            val x = ring.centerX + cosA * ring.radiusX
            val y = ring.centerY + sinA * ring.radiusY - (1f - normalizedDepth) * ring.shoulderLift
            if (i == 0) {
                ringPath.moveTo(x, y)
            } else {
                ringPath.lineTo(x, y)
            }
        }

        val leftX = ring.centerX - ring.radiusX
        val rightX = ring.centerX + ring.radiusX
        val haloAlpha = ((if (isFront) 0.26f else 0.14f) * boost).coerceIn(0f, 0.45f)
        val glowAlpha = ((if (isFront) 0.50f else 0.26f) * boost).coerceIn(0f, 0.72f)
        val coreAlpha = ((if (isFront) 0.90f else 0.50f) * boost).coerceIn(0f, 1f)

        ringHaloPaint.strokeWidth = max(14f, minDim * if (isFront) 0.028f else 0.020f)
        ringHaloPaint.shader = LinearGradient(
            leftX,
            ring.centerY,
            rightX,
            ring.centerY,
            intArrayOf(
                scheme.dominant.copy(alpha = haloAlpha).toArgb(),
                scheme.vibrant.copy(alpha = haloAlpha * 1.15f).toArgb(),
                scheme.secondary.copy(alpha = haloAlpha).toArgb(),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ringPath, ringHaloPaint)

        ringGlowPaint.strokeWidth = max(6f, minDim * if (isFront) 0.012f else 0.0085f)
        ringGlowPaint.shader = LinearGradient(
            leftX,
            ring.centerY,
            rightX,
            ring.centerY,
            intArrayOf(
                scheme.vibrant.copy(alpha = glowAlpha).toArgb(),
                scheme.glassHighlight.copy(alpha = glowAlpha * 1.08f).toArgb(),
                scheme.secondary.copy(alpha = glowAlpha).toArgb(),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(ringPath, ringGlowPaint)

        ringCorePaint.strokeWidth = max(2.2f, minDim * if (isFront) 0.0046f else 0.0030f)
        ringCorePaint.color = scheme.glassHighlight.copy(alpha = coreAlpha).toArgb()
        canvas.drawPath(ringPath, ringCorePaint)
    }

    private fun drawCenterCropBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        paint: Paint,
        framing: OrbitPhotoFraming = OrbitPhotoFraming(),
    ) {
        val transform = OrbitLayoutEngine.centerCropTransform(
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            viewportWidth = canvas.width.toFloat(),
            viewportHeight = canvas.height.toFloat(),
            framing = framing,
        )
        maskMatrix.reset()
        maskMatrix.setScale(transform.scale, transform.scale)
        maskMatrix.postTranslate(transform.dx, transform.dy)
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
        backdropFraming: OrbitPhotoFraming = OrbitPhotoFraming(),
        adaptiveScheme: OrbitersColorScheme,
        glassIntensity: Float = 1.0f,
    ) {
        val intensity = glassIntensity.coerceIn(0f, 1.5f)
        val refractionScale = 1f + (REFRACTION_SCALE - 1f) * intensity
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

        shadowPaint.alpha = (95 * placement.alpha).toInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(0f, height * 0.032f)
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, shadowPaint)
        canvas.restore()

        cardClipPath.reset()
        cardClipPath.addRoundRect(cardRect, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(cardClipPath)

        if (blurredBackdrop != null && !blurredBackdrop.isRecycled && cardMatrix.invert(inverseCardMatrix)) {
            val transform = OrbitLayoutEngine.centerCropTransform(
                sourceWidth = blurredBackdrop.width,
                sourceHeight = blurredBackdrop.height,
                viewportWidth = canvas.width.toFloat(),
                viewportHeight = canvas.height.toFloat(),
                framing = backdropFraming,
            )

            backdropMatrix.reset()
            backdropMatrix.setScale(transform.scale, transform.scale)
            backdropMatrix.postTranslate(transform.dx, transform.dy)
            backdropMatrix.postConcat(inverseCardMatrix)
            backdropMatrix.postScale(refractionScale, refractionScale, 0f, 0f)

            backdropPaint.alpha = alphaInt
            canvas.drawBitmap(blurredBackdrop, backdropMatrix, backdropPaint)

            glassTintPaint.shader = LinearGradient(
                -halfW,
                -halfH,
                halfW,
                halfH,
                intArrayOf(
                    adaptiveScheme.dominant.copy(alpha = (0.26f * intensity * placement.alpha).coerceIn(0f, 0.85f)).toArgb(),
                    adaptiveScheme.glassTint.copy(alpha = (0.20f * intensity * placement.alpha).coerceIn(0f, 0.80f)).toArgb(),
                    adaptiveScheme.secondary.copy(alpha = (0.30f * intensity * placement.alpha).coerceIn(0f, 0.85f)).toArgb(),
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, glassTintPaint)
        } else {
            val baseSurfaceAlpha = (0.22f + 0.24f * intensity).coerceIn(0.14f, 0.72f)
            fallbackSurfacePaint.shader = LinearGradient(
                -halfW,
                -halfH,
                halfW,
                halfH,
                intArrayOf(
                    adaptiveScheme.dominant.copy(alpha = (baseSurfaceAlpha * placement.alpha).coerceIn(0f, 1f)).toArgb(),
                    adaptiveScheme.glassTint.copy(alpha = (baseSurfaceAlpha * 0.76f * placement.alpha).coerceIn(0f, 1f)).toArgb(),
                    adaptiveScheme.secondary.copy(alpha = (baseSurfaceAlpha * 1.08f * placement.alpha).coerceIn(0f, 1f)).toArgb(),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, fallbackSurfacePaint)
        }

        causticPaint.shader = RadialGradient(
            -halfW * 0.45f,
            -halfH * 0.55f,
            width * 0.95f,
            adaptiveScheme.glassHighlight.copy(alpha = (0.34f * intensity * placement.alpha).coerceIn(0f, 0.65f)).toArgb(),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, causticPaint)

        textScrimPaint.shader = LinearGradient(
            0f,
            halfH * 0.25f,
            0f,
            halfH,
            Color.TRANSPARENT,
            adaptiveScheme.background.copy(alpha = (0.52f * placement.alpha).coerceIn(0f, 1f)).toArgb(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, textScrimPaint)

        highlightPaint.shader = LinearGradient(
            -halfW,
            -halfH,
            halfW,
            halfH,
            intArrayOf(
                adaptiveScheme.glassHighlight.copy(alpha = (0.30f * intensity * placement.alpha).coerceIn(0f, 0.65f)).toArgb(),
                Color.TRANSPARENT,
                adaptiveScheme.vibrant.copy(alpha = (0.16f * intensity * placement.alpha).coerceIn(0f, 0.45f)).toArgb(),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, highlightPaint)
        canvas.restore()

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

        val borderBoost = (0.35f + 0.65f * intensity).coerceIn(0.25f, 1.35f)
        innerRimPaint.strokeWidth = max(1.0f, width * 0.008f)
        innerRimPaint.shader = LinearGradient(
            halfW,
            -halfH,
            -halfW,
            halfH,
            adaptiveScheme.vibrant.copy(alpha = (0.42f * borderBoost * placement.alpha).coerceIn(0f, 0.85f)).toArgb(),
            adaptiveScheme.secondary.copy(alpha = (0.26f * borderBoost * placement.alpha).coerceIn(0f, 0.70f)).toArgb(),
            Shader.TileMode.CLAMP,
        )
        val inset = max(1.5f, width * 0.012f)
        cardRect.inset(inset, inset)
        canvas.drawRoundRect(cardRect, (cornerRadius - inset).coerceAtLeast(4f), (cornerRadius - inset).coerceAtLeast(4f), innerRimPaint)
        cardRect.set(-halfW, -halfH, halfW, halfH)

        borderPaint.strokeWidth = max(1.6f, width * 0.014f)
        borderPaint.shader = LinearGradient(
            -halfW,
            -halfH,
            halfW,
            halfH,
            intArrayOf(
                adaptiveScheme.glassHighlight.copy(alpha = (0.86f * borderBoost * placement.alpha).coerceIn(0f, 1f)).toArgb(),
                adaptiveScheme.vibrant.copy(alpha = (0.34f * borderBoost * placement.alpha).coerceIn(0f, 0.85f)).toArgb(),
                adaptiveScheme.glassHighlight.copy(alpha = (0.52f * borderBoost * placement.alpha).coerceIn(0f, 0.90f)).toArgb(),
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)

        canvas.restore()
    }

    private companion object {
        const val REFRACTION_SCALE = 1.09f
    }
}
