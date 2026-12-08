package com.ignitrondev.auralis.feature.camera

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class OrbitSubjectBounds(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
)

data class OrbitViewportTransform(
    val scale: Float,
    val dx: Float,
    val dy: Float,
)

data class OrbitPhotoFraming(
    val zoom: Float = 1f,
    val panFractionX: Float = 0f,
    val panFractionY: Float = 0f,
) {
    val isDefault: Boolean
        get() = zoom <= 1.001f && kotlin.math.abs(panFractionX) < 0.001f && kotlin.math.abs(panFractionY) < 0.001f
}

data class OrbitRingGeometry(
    val centerX: Float,
    val centerY: Float,
    val radiusX: Float,
    val radiusY: Float,
    val shoulderLift: Float,
    val baseCardWidth: Float,
)

data class OrbitCardSpec(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
)

data class OrbitCardPlacement(
    val index: Int,
    val centerX: Float,
    val centerY: Float,
    val scale: Float,
    val rotationYDeg: Float,
    val rotationZDeg: Float,
    val angleRadians: Float,
    val alpha: Float,
    val depth: Float,
    val isBehindSubject: Boolean,
    val occlusionWeight: Float,
)

object OrbitLayoutEngine {

    const val ULTRA_WIDE_THRESHOLD = 0.95f
    const val DEFAULT_ORBIT_SPEED_RAD_PER_SEC = 0.42f
    const val DEPTH_TRANSITION_HALF_WIDTH = 0.10f
    const val CARD_ASPECT_RATIO = 1.24f
    private const val PERSPECTIVE_FOCAL = 2.6f
    private const val PERSPECTIVE_DEPTH_SPAN = 0.72f
    private const val PERSPECTIVE_BASE_SCALE = 0.90f

    fun computeBaseCardWidth(
        viewportWidth: Float,
        viewportHeight: Float,
        subjectBounds: OrbitSubjectBounds? = null,
        settings: OrbitStudioSettings = OrbitStudioSettings(),
    ): Float {
        val minDim = min(viewportWidth, viewportHeight)
        if (minDim <= 0f) return 144f
        val subjectFactor = if (subjectBounds != null) {
            (0.88f + subjectBounds.width * 0.28f).coerceIn(0.94f, 1.12f)
        } else {
            1.0f
        }
        val baseUnscaled = (minDim * 0.288f * subjectFactor)
            .coerceIn(max(120f, minDim * 0.26f), max(120f, minDim * 0.33f))
        val scaled = baseUnscaled * settings.cardSizeScale
        val minAllowed = max(96f, minDim * 0.16f)
        val maxAllowed = max(minAllowed, minDim * 0.46f)
        return scaled.coerceIn(minAllowed, maxAllowed)
    }

    fun centerCropTransform(
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        framing: OrbitPhotoFraming = OrbitPhotoFraming(),
    ): OrbitViewportTransform {
        if (sourceWidth <= 0 || sourceHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return OrbitViewportTransform(scale = 1f, dx = 0f, dy = 0f)
        }
        val srcW = sourceWidth.toFloat()
        val srcH = sourceHeight.toFloat()
        val zoom = framing.zoom.coerceIn(1f, 3f)
        val scale = max(viewportWidth / srcW, viewportHeight / srcH) * zoom
        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val maxPanX = ((scaledW - viewportWidth) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((scaledH - viewportHeight) * 0.5f).coerceAtLeast(0f)
        val dx = (viewportWidth - scaledW) * 0.5f + framing.panFractionX.coerceIn(-1f, 1f) * maxPanX
        val dy = (viewportHeight - scaledH) * 0.5f + framing.panFractionY.coerceIn(-1f, 1f) * maxPanY
        return OrbitViewportTransform(scale = scale, dx = dx, dy = dy)
    }

    fun applyPanDelta(
        framing: OrbitPhotoFraming,
        dragX: Float,
        dragY: Float,
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
    ): OrbitPhotoFraming {
        if (sourceWidth <= 0 || sourceHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return framing
        }
        val srcW = sourceWidth.toFloat()
        val srcH = sourceHeight.toFloat()
        val zoom = framing.zoom.coerceIn(1f, 3f)
        val scale = max(viewportWidth / srcW, viewportHeight / srcH) * zoom
        val maxPanX = ((srcW * scale - viewportWidth) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((srcH * scale - viewportHeight) * 0.5f).coerceAtLeast(0f)
        val nextX = if (maxPanX > 0.5f) {
            (framing.panFractionX + dragX / maxPanX).coerceIn(-1f, 1f)
        } else {
            0f
        }
        val nextY = if (maxPanY > 0.5f) {
            (framing.panFractionY + dragY / maxPanY).coerceIn(-1f, 1f)
        } else {
            0f
        }
        return framing.copy(panFractionX = nextX, panFractionY = nextY)
    }

    fun computeRingGeometry(
        viewportWidth: Float,
        viewportHeight: Float,
        subjectBounds: OrbitSubjectBounds? = null,
        settings: OrbitStudioSettings = OrbitStudioSettings(),
    ): OrbitRingGeometry {
        val minDim = min(viewportWidth, viewportHeight)
        val bounds = subjectBounds ?: OrbitSubjectBounds(
            centerX = 0.5f,
            centerY = 0.56f,
            width = 0.52f,
            height = 0.56f,
        )
        val baseCardWidth = computeBaseCardWidth(viewportWidth, viewportHeight, subjectBounds, settings)
        val baseCardHeight = baseCardWidth * CARD_ASPECT_RATIO

        val edgePadX = baseCardWidth * 0.44f
        val centerMarginX = (edgePadX + baseCardWidth * 0.45f).coerceAtMost(viewportWidth * 0.34f)
        val baseCenterX = (bounds.centerX * viewportWidth)
            .coerceIn(centerMarginX, (viewportWidth - centerMarginX).coerceAtLeast(centerMarginX))
        val centerX = (baseCenterX + settings.offsetX * viewportWidth)
            .coerceIn(viewportWidth * 0.12f, viewportWidth * 0.88f)

        val topMarginY = max(viewportHeight * 0.24f, baseCardHeight * 0.72f)
        val bottomMarginY = min(viewportHeight * 0.78f, viewportHeight - baseCardHeight * 0.72f)
        val baseCenterY = ((bounds.centerY + bounds.height * 0.04f) * viewportHeight)
            .coerceIn(min(topMarginY, bottomMarginY), max(topMarginY, bottomMarginY))
        val centerY = (baseCenterY + settings.offsetY * viewportHeight)
            .coerceIn(viewportHeight * 0.14f, viewportHeight * 0.86f)

        val availableX = min(baseCenterX - edgePadX * 0.65f, viewportWidth - edgePadX * 0.65f - baseCenterX)
            .coerceAtLeast(minDim * 0.24f)
        val maxBaseRadiusX = min(viewportWidth * 0.45f, availableX)
        val minBaseRadiusX = max(minDim * 0.31f, baseCardWidth * 1.04f).coerceAtMost(maxBaseRadiusX)
        val desiredBaseRadiusX = max(bounds.width * viewportWidth * 0.72f, baseCardWidth * 1.18f)
        val baseRadiusX = desiredBaseRadiusX.coerceIn(minBaseRadiusX, maxBaseRadiusX)
        val radiusX = (baseRadiusX * settings.orbitRadiusScale)
            .coerceIn(minDim * 0.18f, viewportWidth * 0.52f)

        val maxBaseRadiusY = min(viewportHeight * 0.18f, baseCardHeight * 0.54f)
        val minBaseRadiusY = max(minDim * 0.095f, baseCardHeight * 0.28f).coerceAtMost(maxBaseRadiusY)
        val baseRadiusY = (bounds.height * viewportHeight * 0.20f).coerceIn(minBaseRadiusY, maxBaseRadiusY)
        val tiltPitchFactor = 0.45f + 0.55f * settings.tilt3dScale
        val radiusY = (baseRadiusY * settings.orbitRadiusScale * tiltPitchFactor)
            .coerceIn(minDim * 0.04f, viewportHeight * 0.28f)

        val baseShoulderLift = (bounds.height * viewportHeight * 0.052f)
            .coerceIn(minDim * 0.018f, viewportHeight * 0.052f)
        val shoulderLift = (baseShoulderLift * tiltPitchFactor).coerceIn(0f, viewportHeight * 0.09f)

        return OrbitRingGeometry(
            centerX = centerX,
            centerY = centerY,
            radiusX = radiusX,
            radiusY = radiusY,
            shoulderLift = shoulderLift,
            baseCardWidth = baseCardWidth,
        )
    }

    fun computePlacements(
        count: Int,
        phaseRadians: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        subjectBounds: OrbitSubjectBounds? = null,
        settings: OrbitStudioSettings = OrbitStudioSettings(),
    ): List<OrbitCardPlacement> {
        if (count <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) return emptyList()

        val ring = computeRingGeometry(viewportWidth, viewportHeight, subjectBounds, settings)
        val baseStep = (2.0 * PI / count).toFloat()
        val halfSpan = (count - 1) * 0.5f
        val depthSpan = (PERSPECTIVE_DEPTH_SPAN * settings.perspectiveDepth).coerceIn(0f, 1.15f)

        return List(count) { index ->
            val angle = phaseRadians + (index - halfSpan) * baseStep * settings.cardSpacing
            val cosA = cos(angle.toDouble()).toFloat()
            val sinA = sin(angle.toDouble()).toFloat()
            val depth = sinA
            val normalizedDepth = (depth + 1f) * 0.5f

            val x = ring.centerX + cosA * ring.radiusX
            val y = ring.centerY + sinA * ring.radiusY - (1f - normalizedDepth) * ring.shoulderLift
            val perspective = PERSPECTIVE_FOCAL / (PERSPECTIVE_FOCAL - depth * depthSpan)
            val scale = (PERSPECTIVE_BASE_SCALE * perspective).coerceIn(0.58f, 1.38f)
            val rotationY = -cosA * 28f * settings.tilt3dScale
            val rotationZ = cosA * 6.0f * settings.tilt3dScale
            val alpha = lerp(0.84f, 1.0f, normalizedDepth)
            val occlusionWeight = computeOcclusionWeight(depth)

            OrbitCardPlacement(
                index = index,
                centerX = x,
                centerY = y,
                scale = scale,
                rotationYDeg = rotationY,
                rotationZDeg = rotationZ,
                angleRadians = angle,
                alpha = alpha,
                depth = depth,
                isBehindSubject = depth < 0f,
                occlusionWeight = occlusionWeight,
            )
        }.sortedBy { it.depth }
    }

    fun computeOcclusionWeight(depth: Float): Float {
        val half = DEPTH_TRANSITION_HALF_WIDTH
        if (depth <= -half) return 1f
        if (depth >= half) return 0f
        val t = (depth + half) / (2f * half)
        val smooth = t * t * (3f - 2f * t)
        return (1f - smooth).coerceIn(0f, 1f)
    }

    fun mapBoundsToViewport(
        bounds: OrbitSubjectBounds?,
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        framing: OrbitPhotoFraming = OrbitPhotoFraming(),
    ): OrbitSubjectBounds? {
        if (bounds == null) return null
        if (sourceWidth <= 0 || sourceHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return bounds
        }
        val transform = centerCropTransform(sourceWidth, sourceHeight, viewportWidth, viewportHeight, framing)
        val srcW = sourceWidth.toFloat()
        val srcH = sourceHeight.toFloat()

        val mappedCenterX = ((bounds.centerX * srcW * transform.scale) + transform.dx) / viewportWidth
        val mappedCenterY = ((bounds.centerY * srcH * transform.scale) + transform.dy) / viewportHeight
        val mappedWidth = (bounds.width * srcW * transform.scale) / viewportWidth
        val mappedHeight = (bounds.height * srcH * transform.scale) / viewportHeight

        return OrbitSubjectBounds(
            centerX = mappedCenterX.coerceIn(0f, 1f),
            centerY = mappedCenterY.coerceIn(0f, 1f),
            width = mappedWidth.coerceIn(0.08f, 1f),
            height = mappedHeight.coerceIn(0.08f, 1f),
        )
    }

    fun formatUltrawideLabel(minZoomRatio: Float): String? {
        if (minZoomRatio >= ULTRA_WIDE_THRESHOLD || minZoomRatio <= 0f) return null
        val rounded = (minZoomRatio * 10f).roundToInt() / 10f
        return String.format(Locale.US, "%.1f×", rounded)
    }

    fun smoothBounds(
        previous: OrbitSubjectBounds?,
        current: OrbitSubjectBounds?,
        factor: Float = 0.2f,
    ): OrbitSubjectBounds? {
        if (current == null) return previous
        if (previous == null) return current
        val t = factor.coerceIn(0.05f, 1f)
        return OrbitSubjectBounds(
            centerX = lerp(previous.centerX, current.centerX, t),
            centerY = lerp(previous.centerY, current.centerY, t),
            width = lerp(previous.width, current.width, t),
            height = lerp(previous.height, current.height, t),
        )
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * min(1f, max(0f, fraction))
}
