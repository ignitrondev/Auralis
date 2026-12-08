package com.ignitrondev.auralis.core.designsystem.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ignitrondev.auralis.core.designsystem.theme.AuralisColors
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersColorScheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow

private val LocalInsideGlass = staticCompositionLocalOf { false }

enum class GlassStyle {
    Standard,
    Floating,
    Clear,
    Thin,
    Thick,
    Frosted,
    Adaptive,
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = AuralisTheme.shapes.large,
    style: GlassStyle = GlassStyle.Standard,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val appearance = AuralisTheme.appearance
    val backdrop = LocalGlassBackdrop.current
    val nested = LocalInsideGlass.current
    val useFloatingBorder = style == GlassStyle.Floating || style == GlassStyle.Clear || style == GlassStyle.Thick || style == GlassStyle.Adaptive

    val material = when {
        nested -> {
            val nestedTint = remember(colors, adaptive) {
                adaptive.dominant.copy(alpha = 0.24f).compositeOver(colors.surfaceGlassFallback.copy(alpha = 0.65f))
            }
            Modifier
                .clip(shape)
                .background(nestedTint)
        }
        appearance.reducedTransparency -> {
            val solidTint = remember(colors, adaptive) {
                adaptive.muted.copy(alpha = 0.45f).compositeOver(colors.surfaceSolid)
            }
            Modifier
                .clip(shape)
                .background(solidTint)
        }
        backdrop != null -> {
            val intensity = appearance.glassIntensity.coerceIn(0.4f, 1.3f)
            val tint = remember(colors, adaptive, style, intensity) {
                glassTint(colors, adaptive, style, intensity)
            }
            val shadow = remember(colors, adaptive) {
                Shadow(color = adaptive.background.copy(alpha = 0.55f).compositeOver(colors.shadow))
            }
            val highlight = remember(colors, adaptive, style) {
                glassHighlight(colors, adaptive, style)
            }
            val blurRadius = glassBlurRadius(style) * intensity
            val lensHeight = glassLensHeight(style) * intensity
            val lensAmount = glassLensAmount(style) * intensity
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        blur(blurRadius.toPx())
                        lens(
                            refractionHeight = lensHeight.toPx(),
                            refractionAmount = lensAmount.toPx(),
                        )
                    },
                    highlight = { highlight },
                    shadow = { shadow },
                    onDrawSurface = { drawRect(tint) },
                )
                .clip(shape)
        }
        else -> {
            val fallbackTint = remember(colors, adaptive, style) {
                val alpha = when (style) {
                    GlassStyle.Thin, GlassStyle.Clear -> 0.22f
                    GlassStyle.Frosted -> 0.34f
                    else -> 0.28f
                }
                adaptive.dominant.copy(alpha = alpha).compositeOver(colors.surfaceGlassFallback)
            }
            Modifier
                .clip(shape)
                .background(fallbackTint)
        }
    }

    val borderBrush = remember(colors, adaptive, style, nested, appearance.reducedTransparency) {
        when {
            appearance.reducedTransparency -> Brush.linearGradient(
                listOf(adaptive.glassHighlight.copy(alpha = 0.22f), colors.borderSubtle),
            )
            nested -> Brush.linearGradient(
                colors = listOf(
                    adaptive.glassHighlight.copy(alpha = 0.34f),
                    adaptive.vibrant.copy(alpha = 0.16f),
                    adaptive.glassHighlight.copy(alpha = 0.22f),
                ),
            )
            useFloatingBorder -> Brush.linearGradient(
                colors = listOf(
                    adaptive.glassHighlight.copy(alpha = 0.58f),
                    adaptive.vibrant.copy(alpha = 0.26f),
                    adaptive.glassHighlight.copy(alpha = 0.36f),
                ),
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    adaptive.glassHighlight.copy(alpha = 0.38f),
                    adaptive.dominant.copy(alpha = 0.22f),
                    adaptive.glassHighlight.copy(alpha = 0.24f),
                ),
            )
        }
    }

    Box(
        modifier = modifier
            .then(material)
            .border(
                width = 1.dp,
                brush = borderBrush,
                shape = shape,
            ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colors.contentPrimary,
            LocalInsideGlass provides true,
        ) {
            content()
        }
    }
}

private fun glassBlurRadius(style: GlassStyle): Dp = when (style) {
    GlassStyle.Floating, GlassStyle.Clear -> FloatingBlurRadius
    GlassStyle.Thin -> ThinBlurRadius
    GlassStyle.Thick -> ThickBlurRadius
    GlassStyle.Adaptive -> AdaptiveBlurRadius
    GlassStyle.Frosted -> FrostedBlurRadius
    GlassStyle.Standard -> GlassBlurRadius
}

private fun glassLensHeight(style: GlassStyle): Dp = when (style) {
    GlassStyle.Clear -> 12.dp
    GlassStyle.Thin -> 10.dp
    GlassStyle.Thick, GlassStyle.Adaptive -> 18.dp
    GlassStyle.Frosted -> 14.dp
    GlassStyle.Floating, GlassStyle.Standard -> GlassLensHeight
}

private fun glassLensAmount(style: GlassStyle): Dp = when (style) {
    GlassStyle.Clear -> 24.dp
    GlassStyle.Thin -> 18.dp
    GlassStyle.Thick, GlassStyle.Adaptive -> 36.dp
    GlassStyle.Frosted -> 24.dp
    GlassStyle.Floating, GlassStyle.Standard -> GlassLensAmount
}

private fun glassTint(
    colors: AuralisColors,
    adaptive: OrbitersColorScheme,
    style: GlassStyle,
    intensity: Float,
): Color {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return adaptive.dominant.copy(alpha = 0.26f).compositeOver(colors.surfaceGlassFallback)
    }
    val baseDark = adaptive.background.copy(alpha = 0.44f)
    return when (style) {
        GlassStyle.Clear -> adaptive.vibrant.copy(alpha = (0.14f * intensity).coerceIn(0.06f, 0.24f))
            .compositeOver(adaptive.background.copy(alpha = 0.28f))
        GlassStyle.Thin -> adaptive.dominant.copy(alpha = (0.20f * intensity).coerceIn(0.10f, 0.32f))
            .compositeOver(adaptive.background.copy(alpha = 0.34f))
        GlassStyle.Thick -> adaptive.dominant.copy(alpha = (0.26f * intensity).coerceIn(0.14f, 0.38f))
            .compositeOver(baseDark)
        GlassStyle.Adaptive -> adaptive.dominant.copy(alpha = (0.28f * intensity).coerceIn(0.14f, 0.40f))
            .compositeOver(adaptive.vibrant.copy(alpha = (0.10f * intensity).coerceIn(0.04f, 0.18f)))
            .compositeOver(baseDark)
        GlassStyle.Frosted -> adaptive.muted.copy(alpha = (0.40f * intensity).coerceIn(0.22f, 0.56f))
            .compositeOver(adaptive.background.copy(alpha = 0.62f))
        GlassStyle.Floating -> adaptive.dominant.copy(alpha = (0.24f * intensity).coerceIn(0.12f, 0.36f))
            .compositeOver(adaptive.background.copy(alpha = 0.38f))
        GlassStyle.Standard -> adaptive.dominant.copy(alpha = (0.22f * intensity).coerceIn(0.12f, 0.34f))
            .compositeOver(baseDark)
    }
}

private fun glassHighlight(
    colors: AuralisColors,
    adaptive: OrbitersColorScheme,
    style: GlassStyle,
): Highlight = when (style) {
    GlassStyle.Floating, GlassStyle.Clear, GlassStyle.Thick, GlassStyle.Adaptive -> edgeLightHighlight(adaptive.glassHighlight)
    GlassStyle.Thin, GlassStyle.Standard, GlassStyle.Frosted -> Highlight(
        width = 1.dp,
        alpha = 0.48f,
        style = HighlightStyle.Default(
            color = adaptive.glassHighlight.copy(alpha = 1f),
            angle = EdgeLightAngle,
            falloff = EdgeLightFalloff,
        ),
    )
}

private fun edgeLightHighlight(edgeColor: Color) = Highlight(
    width = 1.5.dp,
    alpha = edgeColor.alpha,
    style = HighlightStyle.Default(color = edgeColor.copy(alpha = 1f), angle = EdgeLightAngle, falloff = EdgeLightFalloff),
)

private val FlatRim = Highlight(style = HighlightStyle.Plain())

private val GlassBlurRadius = 12.dp
private val FloatingBlurRadius = 1.dp
private val ThinBlurRadius = 4.dp
private val ThickBlurRadius = 2.dp
private val AdaptiveBlurRadius = 6.dp
private val FrostedBlurRadius = 16.dp
private const val EdgeLightAngle = 45f
private const val EdgeLightFalloff = 1f
private val GlassLensHeight = 16.dp
private val GlassLensAmount = 32.dp

@Composable
internal fun GlassIndicator(
    alpha: () -> Float,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = AuralisTheme.shapes.capsule,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val appearance = AuralisTheme.appearance
    val backdrop = LocalGlassBackdrop.current
    val indicatorGlow = remember(adaptive) {
        Brush.linearGradient(
            colors = listOf(
                adaptive.vibrant.copy(alpha = 0.52f),
                adaptive.dominant.copy(alpha = 0.38f),
            ),
        )
    }
    val indicatorRim = remember(adaptive) {
        Brush.linearGradient(
            colors = listOf(
                adaptive.glassHighlight.copy(alpha = 0.72f),
                adaptive.vibrant.copy(alpha = 0.28f),
            ),
        )
    }
    if (backdrop == null || appearance.reducedTransparency) {
        Box(
            modifier
                .graphicsLayer { this.alpha = alpha() }
                .clip(shape)
                .background(indicatorGlow)
                .border(1.dp, indicatorRim, shape),
        )
        return
    }
    val indicatorHighlight = remember(adaptive) { edgeLightHighlight(adaptive.glassHighlight) }
    val indicatorTint = remember(colors, adaptive) {
        adaptive.vibrant.copy(alpha = 0.34f).compositeOver(colors.selection)
    }
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    blur(IndicatorBlurRadius.toPx())
                    lens(
                        refractionHeight = IndicatorLensHeight.toPx(),
                        refractionAmount = IndicatorLensAmount.toPx(),
                    )
                },
                highlight = { indicatorHighlight },
                shadow = null,
                layerBlock = { this.alpha = alpha() },
                onDrawSurface = { drawRect(indicatorTint) },
            )
            .border(1.dp, indicatorRim, shape),
    )
}

private val IndicatorBlurRadius = 3.dp
private val IndicatorLensHeight = 10.dp
private val IndicatorLensAmount = 20.dp
