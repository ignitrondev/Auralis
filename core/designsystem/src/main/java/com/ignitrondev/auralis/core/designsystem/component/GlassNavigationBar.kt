package com.ignitrondev.auralis.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ignitrondev.auralis.core.designsystem.motion.pressScale
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val BarHeight = 66.dp
private val BarMaxWidth = 480.dp
private val BarInnerPadding = 7.dp
private val ItemIconSize = 22.dp
private val BadgeSize = 8.dp
private val BadgeOffset = 2.dp
private const val LEADING_STIFFNESS = 500f
private const val TRAILING_STIFFNESS = 185f
private const val SPRING_DAMPING = 0.66f
private const val BUBBLE_DAMPING = 0.56f
private const val BUBBLE_STIFFNESS = 340f

val LocalBottomChromePadding = compositionLocalOf { 0.dp }

@Composable
fun GlassNavigationBar(
    modifier: Modifier = Modifier,
    selectedIndex: Int = 0,
    itemCount: Int = 0,
    onSelectIndex: ((Int) -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val motion = AuralisTheme.motion
    val appearance = AuralisTheme.appearance
    val reducedMotion = motion.reducedMotion || appearance.reducedMotion
    val scope = rememberCoroutineScope()

    val clampedCount = itemCount.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, clampedCount - 1)
    val startEdge = remember { Animatable(safeIndex.toFloat()) }
    val endEdge = remember { Animatable((safeIndex + 1).toFloat()) }
    val bubbleInflate = remember { Animatable(0f) }
    var previousIndex by remember { mutableIntStateOf(safeIndex) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(safeIndex, reducedMotion) {
        if (dragging) return@LaunchedEffect
        val targetStart = safeIndex.toFloat()
        val targetEnd = (safeIndex + 1).toFloat()
        if (reducedMotion) {
            startEdge.snapTo(targetStart)
            endEdge.snapTo(targetEnd)
            bubbleInflate.snapTo(0f)
        } else {
            val movingRight = safeIndex >= previousIndex
            val leadSpec = spring<Float>(dampingRatio = SPRING_DAMPING, stiffness = LEADING_STIFFNESS)
            val trailSpec = spring<Float>(dampingRatio = SPRING_DAMPING, stiffness = TRAILING_STIFFNESS)
            if (safeIndex != previousIndex) {
                launch {
                    bubbleInflate.animateTo(0.85f, spring(dampingRatio = 0.72f, stiffness = 620f))
                    bubbleInflate.animateTo(0f, spring(dampingRatio = BUBBLE_DAMPING, stiffness = BUBBLE_STIFFNESS))
                }
            }
            if (movingRight) {
                launch { endEdge.animateTo(targetEnd, leadSpec) }
                launch { startEdge.animateTo(targetStart, trailSpec) }
            } else {
                launch { startEdge.animateTo(targetStart, leadSpec) }
                launch { endEdge.animateTo(targetEnd, trailSpec) }
            }
        }
        previousIndex = safeIndex
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = spacing.lg)
            .padding(bottom = spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.widthIn(max = BarMaxWidth).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(
                modifier = Modifier.weight(1f).height(BarHeight),
                shape = AuralisTheme.shapes.capsule,
                style = GlassStyle.Adaptive,
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(BarInnerPadding)
                        .then(
                            if (itemCount > 1 && onSelectIndex != null) {
                                Modifier.pointerInput(itemCount, onSelectIndex, reducedMotion) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset ->
                                            dragging = true
                                            val slotW = (size.width.toFloat() / itemCount).coerceAtLeast(1f)
                                            val pos = ((offset.x / slotW) - 0.5f).coerceIn(0f, (itemCount - 1).toFloat())
                                            scope.launch {
                                                launch {
                                                    if (reducedMotion) {
                                                        bubbleInflate.snapTo(0f)
                                                    } else {
                                                        bubbleInflate.animateTo(
                                                            1f,
                                                            spring(dampingRatio = BUBBLE_DAMPING, stiffness = 460f),
                                                        )
                                                    }
                                                }
                                                launch { startEdge.animateTo(pos, spring(dampingRatio = 0.75f, stiffness = 680f)) }
                                                launch { endEdge.animateTo(pos + 1f, spring(dampingRatio = 0.75f, stiffness = 680f)) }
                                            }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            val slotW = (size.width.toFloat() / itemCount).coerceAtLeast(1f)
                                            val pos = ((change.position.x / slotW) - 0.5f).coerceIn(0f, (itemCount - 1).toFloat())
                                            val stretch = (dragAmount / slotW * 1.9f).coerceIn(-0.55f, 0.55f)
                                            val s = (pos + min(0f, stretch)).coerceIn(0f, (itemCount - 1).toFloat())
                                            val e = (pos + 1f + max(0f, stretch)).coerceIn(1f, itemCount.toFloat())
                                            scope.launch {
                                                startEdge.snapTo(s)
                                                endEdge.snapTo(e)
                                            }
                                        },
                                        onDragEnd = {
                                            val mid = (startEdge.value + endEdge.value) * 0.5f
                                            val target = (mid - 0.5f).roundToInt().coerceIn(0, itemCount - 1)
                                            dragging = false
                                            previousIndex = target
                                            onSelectIndex(target)
                                            scope.launch {
                                                val settleSpec = spring<Float>(dampingRatio = BUBBLE_DAMPING, stiffness = BUBBLE_STIFFNESS)
                                                launch { bubbleInflate.animateTo(0f, settleSpec) }
                                                launch { startEdge.animateTo(target.toFloat(), settleSpec) }
                                                launch { endEdge.animateTo((target + 1).toFloat(), settleSpec) }
                                            }
                                        },
                                        onDragCancel = {
                                            dragging = false
                                            scope.launch {
                                                val settleSpec = spring<Float>(dampingRatio = BUBBLE_DAMPING, stiffness = BUBBLE_STIFFNESS)
                                                launch { bubbleInflate.animateTo(0f, settleSpec) }
                                                launch { startEdge.animateTo(safeIndex.toFloat(), settleSpec) }
                                                launch { endEdge.animateTo((safeIndex + 1).toFloat(), settleSpec) }
                                            }
                                        },
                                    )
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (itemCount > 0) {
                        val density = LocalDensity.current
                        val totalWidthPx = with(density) { maxWidth.toPx() }
                        val slotWidthPx = totalWidthPx / itemCount
                        val rawLeft = min(startEdge.value, endEdge.value)
                        val rawRight = max(startEdge.value, endEdge.value)
                        val pillLeftPx = (rawLeft * slotWidthPx).coerceIn(0f, totalWidthPx)
                        val pillWidthPx = ((rawRight - rawLeft) * slotWidthPx).coerceIn(slotWidthPx * 0.85f, totalWidthPx)
                        val stretchAmount = (abs(rawRight - rawLeft) - 1f).coerceIn(0f, 1.6f)
                        val inflate = bubbleInflate.value.coerceIn(0f, 1.35f)
                        val bubbleScaleX = 1f + inflate * 0.06f + stretchAmount * 0.06f
                        val bubbleScaleY = (1f + inflate * 0.17f - stretchAmount * 0.05f).coerceIn(0.92f, 1.20f)
                        val pillWidthDp = with(density) { pillWidthPx.toDp() }

                        SlidingLiquidGlassPill(
                            stretchAmount = stretchAmount,
                            inflateAmount = inflate,
                            modifier = Modifier
                                .offset { IntOffset(pillLeftPx.roundToInt(), 0) }
                                .width(pillWidthDp)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = bubbleScaleX
                                    scaleY = bubbleScaleY
                                },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content,
                    )
                }
            }
            trailingAction?.invoke()
        }
    }
}

@Composable
private fun SlidingLiquidGlassPill(
    stretchAmount: Float,
    inflateAmount: Float,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val appearance = AuralisTheme.appearance
    val backdrop = LocalGlassBackdrop.current
    val shape = AuralisTheme.shapes.capsule
    val energy = max(stretchAmount, inflateAmount).coerceIn(0f, 1.5f)
    val rimBoost = (1f + energy * 0.62f).coerceIn(1f, 1.75f)
    val fringeAlpha = (0.34f + energy * 0.40f).coerceIn(0.30f, 0.86f)
    val cyanFringe = Color(0xFF7BE8FF).copy(alpha = fringeAlpha)
    val magentaFringe = Color(0xFFFF7AE5).copy(alpha = fringeAlpha)

    val bubbleOpticalFinish = Modifier.drawWithContent {
        drawContent()
        val cr = CornerRadius(size.height * 0.5f, size.height * 0.5f)
        val stroke = (1.15.dp.toPx() * rimBoost).coerceAtMost(2.4.dp.toPx())
        val shift = (0.9.dp.toPx() * rimBoost).coerceAtMost(2.0.dp.toPx())

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = (0.28f + energy * 0.18f).coerceAtMost(0.52f)),
                    adaptive.glassHighlight.copy(alpha = 0.08f),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.5f, size.height * 0.12f),
                radius = max(size.width, size.height) * 0.62f,
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = cr,
        )

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    adaptive.vibrant.copy(alpha = (0.16f + energy * 0.14f).coerceAtMost(0.36f)),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.5f, size.height * 0.95f),
                radius = max(size.width, size.height) * 0.55f,
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = cr,
        )

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(cyanFringe, Color.Transparent, Color.Transparent),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
            topLeft = Offset(-shift * 0.45f, -shift * 0.35f),
            size = Size(size.width + shift * 0.45f, size.height + shift * 0.35f),
            cornerRadius = cr,
            style = Stroke(width = stroke),
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.Transparent, magentaFringe),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
            topLeft = Offset(0f, 0f),
            size = Size(size.width + shift * 0.40f, size.height + shift * 0.30f),
            cornerRadius = cr,
            style = Stroke(width = stroke),
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    adaptive.glassHighlight.copy(alpha = (0.74f * rimBoost).coerceAtMost(0.98f)),
                    adaptive.vibrant.copy(alpha = 0.24f),
                    adaptive.glassHighlight.copy(alpha = 0.42f),
                ),
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = cr,
            style = Stroke(width = 1.1.dp.toPx()),
        )
    }

    if (backdrop == null || appearance.reducedTransparency) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            adaptive.vibrant.copy(alpha = 0.46f),
                            adaptive.dominant.copy(alpha = 0.38f),
                        ),
                    ),
                )
                .then(bubbleOpticalFinish),
        )
        return
    }

    val intensity = appearance.glassIntensity.coerceIn(0.4f, 1.3f)
    val pillTint = remember(colors, adaptive, intensity, energy) {
        adaptive.vibrant.copy(alpha = ((0.26f + energy * 0.08f) * intensity).coerceIn(0.14f, 0.46f))
            .compositeOver(adaptive.dominant.copy(alpha = 0.20f))
    }
    val highlight = remember(adaptive) {
        Highlight(
            width = 1.6.dp,
            alpha = 0.78f,
            style = HighlightStyle.Default(
                color = adaptive.glassHighlight.copy(alpha = 1f),
                angle = 45f,
                falloff = 1f,
            ),
        )
    }

    Box(
        modifier = modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    blur(((3.0f + energy * 1.4f).dp * intensity).toPx())
                    lens(
                        refractionHeight = ((14f + energy * 8f).dp * intensity).toPx(),
                        refractionAmount = ((30f + energy * 16f).dp * intensity).toPx(),
                    )
                },
                highlight = { highlight },
                shadow = null,
                onDrawSurface = { drawRect(pillTint) },
            )
            .clip(shape)
            .then(bubbleOpticalFinish),
    )
}

@Composable
private fun glassNavigationBarHeight(): Dp = BarHeight + AuralisTheme.spacing.md

@Composable
fun glassNavigationBarPadding(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + glassNavigationBarHeight()

@Composable
fun RowScope.GlassNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val motion = AuralisTheme.motion
    val shape = AuralisTheme.shapes.capsule
    val interactionSource = remember { MutableInteractionSource() }
    val activeAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motion.fade(),
        label = "navItemActive",
    )
    val contentColor = if (selected) colors.contentPrimary else colors.contentSecondary

    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .pressScale(interactionSource),
    ) {
        Column(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = ripple(color = adaptive.glassHighlight),
                    role = Role.Tab,
                    onClick = onClick,
                )
                .then(if (badge != null) Modifier.semantics { stateDescription = badge } else Modifier)
                .padding(horizontal = AuralisTheme.spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(ItemIconSize),
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = BadgeOffset, y = -BadgeOffset)
                            .size(BadgeSize)
                            .background(adaptive.glassHighlight, CircleShape),
                    )
                }
            }
            Text(
                text = label,
                style = AuralisTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .width(12.dp)
                    .height(2.5.dp)
                    .graphicsLayer { alpha = activeAlpha }
                    .clip(RoundedCornerShape(2.dp))
                    .background(adaptive.glassHighlight),
            )
        }
    }
}

