package com.ignitrondev.auralis.feature.player

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.auralis.core.designsystem.component.GlassChip
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassSlider
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.component.GlassSwitch
import com.ignitrondev.auralis.core.designsystem.component.OrbitersAtmosphere
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class EqPreset(val bands: List<Float>) {
    Custom(listOf(0.55f, 0.42f, 0.72f, 0.58f, 0.48f, 0.64f, 0.80f)),
    BassBoost(listOf(0.88f, 0.78f, 0.58f, 0.50f, 0.50f, 0.54f, 0.56f)),
    Vocal(listOf(0.42f, 0.46f, 0.64f, 0.78f, 0.74f, 0.58f, 0.50f)),
    Clear(listOf(0.48f, 0.50f, 0.54f, 0.62f, 0.70f, 0.78f, 0.84f)),
    Flat(listOf(0.50f, 0.50f, 0.50f, 0.50f, 0.50f, 0.50f, 0.50f)),
}

data class EqualizerState(
    val enabled: Boolean = true,
    val preset: EqPreset = EqPreset.Custom,
    val bands: List<Float> = EqPreset.Custom.bands,
    val preamp: Float = 0.75f,
    val bassBoost: Float = 0.60f,
)

object EqualizerSettingsStore {

    private const val PREFS_NAME = "orbiters_equalizer"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PRESET = "preset"
    private const val KEY_BANDS = "bands"
    private const val KEY_PREAMP = "preamp"
    private const val KEY_BASS = "bass_boost"

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val presetName = prefs.getString(KEY_PRESET, EqPreset.Custom.name)
        val preset = EqPreset.entries.firstOrNull { it.name == presetName } ?: EqPreset.Custom
        val rawBands = prefs.getString(KEY_BANDS, null)
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull()?.coerceIn(0f, 1f) }
            ?.takeIf { it.size == 7 }
            ?: preset.bands
        _state.value = EqualizerState(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            preset = preset,
            bands = rawBands,
            preamp = prefs.getFloat(KEY_PREAMP, 0.75f).coerceIn(0f, 1f),
            bassBoost = prefs.getFloat(KEY_BASS, 0.60f).coerceIn(0f, 1f),
        )
        loaded = true
    }

    fun update(context: Context, transform: (EqualizerState) -> EqualizerState) {
        load(context)
        val next = transform(_state.value)
        _state.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putString(KEY_PRESET, next.preset.name)
            .putString(KEY_BANDS, next.bands.joinToString(","))
            .putFloat(KEY_PREAMP, next.preamp)
            .putFloat(KEY_BASS, next.bassBoost)
            .apply()
    }
}

private val BandLabels = listOf("60", "150", "400", "1K", "2.4K", "6K", "12K")

@Composable
internal fun EqualizerSheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(context) { EqualizerSettingsStore.load(context) }
    val eq by EqualizerSettingsStore.state.collectAsStateWithLifecycle()
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(modifier = Modifier.fillMaxSize()) {
            OrbitersAtmosphere(intensity = 1.15f)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.screenGutter, vertical = spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.lg),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    GlassIconButton(
                        icon = AuralisIcons.Back,
                        contentDescription = stringResource(R.string.feature_player_collapse),
                        onClick = onDismiss,
                        style = GlassStyle.Floating,
                    )
                    Text(
                        text = stringResource(R.string.feature_player_equalizer),
                        style = AuralisTheme.typography.sectionTitle,
                        color = colors.contentPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    GlassSwitch(
                        checked = eq.enabled,
                        onCheckedChange = { checked ->
                            EqualizerSettingsStore.update(context) { it.copy(enabled = checked) }
                        },
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    items(EqPreset.entries) { preset ->
                        val label = when (preset) {
                            EqPreset.Custom -> stringResource(R.string.feature_player_eq_custom)
                            EqPreset.BassBoost -> stringResource(R.string.feature_player_eq_bass_boost)
                            EqPreset.Vocal -> stringResource(R.string.feature_player_eq_vocal)
                            EqPreset.Clear -> stringResource(R.string.feature_player_eq_clear)
                            EqPreset.Flat -> stringResource(R.string.feature_player_eq_flat)
                        }
                        GlassChip(
                            label = label,
                            selected = eq.preset == preset,
                            onClick = {
                                EqualizerSettingsStore.update(context) {
                                    it.copy(preset = preset, bands = preset.bands)
                                }
                            },
                        )
                    }
                }

                EqualizerCurvePanel(
                    bands = eq.bands,
                    enabled = eq.enabled,
                    onBandChange = { index, value ->
                        EqualizerSettingsStore.update(context) { current ->
                            val updated = current.bands.toMutableList()
                            if (index in updated.indices) updated[index] = value.coerceIn(0f, 1f)
                            current.copy(preset = EqPreset.Custom, bands = updated)
                        }
                    },
                )

                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AuralisTheme.shapes.extraLarge,
                    style = GlassStyle.Adaptive,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        val db = (eq.preamp - 0.5f) * 12f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.feature_player_eq_preamp),
                                style = AuralisTheme.typography.itemTitle,
                                color = colors.contentPrimary,
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f dB", db),
                                style = AuralisTheme.typography.label,
                                color = colors.contentSecondary,
                            )
                        }
                        GlassSlider(
                            value = eq.preamp,
                            onValueChange = { v -> EqualizerSettingsStore.update(context) { it.copy(preamp = v) } },
                            onValueChangeFinished = {},
                        )
                    }
                }

                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AuralisTheme.shapes.extraLarge,
                    style = GlassStyle.Adaptive,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.feature_player_eq_bass_boost),
                                style = AuralisTheme.typography.itemTitle,
                                color = colors.contentPrimary,
                            )
                            Text(
                                text = "${(eq.bassBoost * 100f).roundToInt()}%",
                                style = AuralisTheme.typography.label,
                                color = colors.contentSecondary,
                            )
                        }
                        GlassSlider(
                            value = eq.bassBoost,
                            onValueChange = { v -> EqualizerSettingsStore.update(context) { it.copy(bassBoost = v) } },
                            onValueChangeFinished = {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerCurvePanel(
    bands: List<Float>,
    enabled: Boolean,
    onBandChange: (Int, Float) -> Unit,
) {
    val adaptive = AuralisTheme.adaptive
    val colors = AuralisTheme.colors
    var activeBand by remember { mutableIntStateOf(-1) }

    Column(verticalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.sm)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .pointerInput(bands, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val padX = 16.dp.toPx()
                        val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                        val padY = 18.dp.toPx()
                        val usableH = (size.height - padY * 2).coerceAtLeast(1f)
                        val idx = (((offset.x - padX) / usableW) * (bands.size - 1))
                            .roundToInt()
                            .coerceIn(0, bands.lastIndex)
                        val v = (1f - (offset.y - padY) / usableH).coerceIn(0f, 1f)
                        onBandChange(idx, v)
                    }
                }
                .pointerInput(bands, enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            val padX = 16.dp.toPx()
                            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                            var best = 0
                            var bestDist = Float.MAX_VALUE
                            for (i in bands.indices) {
                                val x = padX + usableW * i / (bands.size - 1)
                                val d = abs(offset.x - x)
                                if (d < bestDist) {
                                    bestDist = d
                                    best = i
                                }
                            }
                            activeBand = best
                        },
                        onDragEnd = { activeBand = -1 },
                        onDragCancel = { activeBand = -1 },
                        onDrag = { change, _ ->
                            val idx = activeBand
                            if (idx in bands.indices) {
                                val padY = 18.dp.toPx()
                                val usableH = (size.height - padY * 2).coerceAtLeast(1f)
                                val v = (1f - (change.position.y - padY) / usableH).coerceIn(0f, 1f)
                                onBandChange(idx, v)
                            }
                        },
                    )
                },
        ) {
            val padX = 16.dp.toPx()
            val padY = 18.dp.toPx()
            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
            val usableH = (size.height - padY * 2).coerceAtLeast(1f)
            val points = bands.mapIndexed { i, value ->
                val x = padX + usableW * i / (bands.size - 1).coerceAtLeast(1)
                val y = padY + (1f - value.coerceIn(0f, 1f)) * usableH
                Offset(x, y)
            }

            for (pt in points) {
                drawLine(
                    color = colors.borderSubtle.copy(alpha = 0.55f),
                    start = Offset(pt.x, padY),
                    end = Offset(pt.x, size.height - padY),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            if (points.size >= 2) {
                val curve = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val midX = (p0.x + p1.x) * 0.5f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(curve)
                    lineTo(points.last().x, size.height - padY)
                    lineTo(points.first().x, size.height - padY)
                    close()
                }
                val alphaFactor = if (enabled) 1f else 0.35f
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            adaptive.vibrant.copy(alpha = 0.36f * alphaFactor),
                            Color.Transparent,
                        ),
                        startY = padY,
                        endY = size.height - padY,
                    ),
                )
                drawPath(
                    path = curve,
                    color = adaptive.vibrant.copy(alpha = 0.38f * alphaFactor),
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = curve,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            adaptive.vibrant.copy(alpha = alphaFactor),
                            adaptive.glassHighlight.copy(alpha = alphaFactor),
                            adaptive.vibrant.copy(alpha = alphaFactor),
                        ),
                    ),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            val nodeRadius = 5.5.dp.toPx()
            val glowRadius = 15.dp.toPx()
            for (pt in points) {
                if (enabled) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(adaptive.vibrant.copy(alpha = 0.65f), Color.Transparent),
                            center = pt,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = pt,
                    )
                }
                drawCircle(
                    color = if (enabled) colors.contentPrimary else colors.contentTertiary,
                    radius = nodeRadius,
                    center = pt,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BandLabels.forEach { label ->
                Text(
                    text = label,
                    style = AuralisTheme.typography.labelSmall,
                    color = colors.contentSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
