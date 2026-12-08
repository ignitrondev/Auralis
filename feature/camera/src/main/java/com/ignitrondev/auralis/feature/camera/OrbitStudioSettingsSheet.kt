package com.ignitrondev.auralis.feature.camera

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ignitrondev.auralis.core.designsystem.component.GlassButton
import com.ignitrondev.auralis.core.designsystem.component.GlassChip
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassSegmentedControl
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.component.GlassSwitch
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun OrbitStudioSettingsSheet(
    settings: OrbitStudioSettings,
    onUpdate: ((OrbitStudioSettings) -> OrbitStudioSettings) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.58f)
                    .padding(horizontal = spacing.sm, vertical = spacing.sm)
                    .navigationBarsPadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = AuralisTheme.shapes.extraLarge,
                style = GlassStyle.Adaptive,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = spacing.xl, vertical = spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(AuralisTheme.shapes.capsule)
                            .background(colors.borderSubtle),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.feature_camera_settings_title),
                            style = AuralisTheme.typography.sectionTitle,
                            color = colors.contentPrimary,
                        )
                        GlassIconButton(
                            icon = AuralisIcons.Close,
                            contentDescription = stringResource(R.string.feature_camera_close),
                            onClick = onDismiss,
                            size = 38.dp,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        SettingsSectionHeader(text = stringResource(R.string.feature_camera_settings_section_theme))

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            items(OrbitVisualPreset.entries) { preset ->
                                GlassChip(
                                    label = orbitPresetLabel(preset),
                                    selected = settings.activePreset == preset,
                                    onClick = { onUpdate { preset.applyTo(it) } },
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.feature_camera_setting_color_palette),
                            style = AuralisTheme.typography.label,
                            color = colors.contentPrimary,
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            items(OrbitColorTheme.entries) { theme ->
                                ColorThemeChip(
                                    label = orbitColorThemeLabel(theme),
                                    swatch = theme.swatchColor,
                                    selected = settings.colorTheme == theme,
                                    onClick = { onUpdate { it.copy(colorTheme = theme) } },
                                )
                            }
                        }

                        SettingsSectionHeader(text = stringResource(R.string.feature_camera_settings_section_background))

                        GlassSegmentedControl(
                            options = OrbitBackgroundMode.entries,
                            selected = settings.backgroundMode,
                            labelOf = { mode ->
                                when (mode) {
                                    OrbitBackgroundMode.Original -> stringResource(R.string.feature_camera_bg_original)
                                    OrbitBackgroundMode.Adaptive -> stringResource(R.string.feature_camera_bg_adaptive)
                                    OrbitBackgroundMode.Artwork -> stringResource(R.string.feature_camera_bg_artwork)
                                    OrbitBackgroundMode.Hybrid -> stringResource(R.string.feature_camera_bg_hybrid)
                                }
                            },
                            onSelect = { mode -> onUpdate { it.copy(backgroundMode = mode) } },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_background_blur),
                            valueLabel = "${(settings.backgroundBlur * 100f).roundToInt()}%",
                            value = settings.backgroundBlur,
                            valueRange = OrbitStudioSettings.MIN_BACKGROUND_BLUR..OrbitStudioSettings.MAX_BACKGROUND_BLUR,
                            onValueChange = { v -> onUpdate { it.copy(backgroundBlur = v) } },
                        )

                        SettingsSectionHeader(text = stringResource(R.string.feature_camera_settings_section_cards))

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_card_size),
                            valueLabel = "${(settings.cardSizeScale * 100f).roundToInt()}%",
                            value = settings.cardSizeScale,
                            valueRange = OrbitStudioSettings.MIN_CARD_SIZE_SCALE..OrbitStudioSettings.MAX_CARD_SIZE_SCALE,
                            onValueChange = { v -> onUpdate { it.copy(cardSizeScale = v) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_card_count),
                            valueLabel = settings.cardCount.toString(),
                            value = settings.cardCount.toFloat(),
                            valueRange = OrbitStudioSettings.MIN_CARD_COUNT.toFloat()..OrbitStudioSettings.MAX_CARD_COUNT.toFloat(),
                            steps = OrbitStudioSettings.MAX_CARD_COUNT - OrbitStudioSettings.MIN_CARD_COUNT - 1,
                            onValueChange = { v -> onUpdate { it.copy(cardCount = v.roundToInt()) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_card_spacing),
                            valueLabel = "${(settings.cardSpacing * 100f).roundToInt()}%",
                            value = settings.cardSpacing,
                            valueRange = OrbitStudioSettings.MIN_CARD_SPACING..OrbitStudioSettings.MAX_CARD_SPACING,
                            onValueChange = { v -> onUpdate { it.copy(cardSpacing = v) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_orbit_radius),
                            valueLabel = "${(settings.orbitRadiusScale * 100f).roundToInt()}%",
                            value = settings.orbitRadiusScale,
                            valueRange = OrbitStudioSettings.MIN_ORBIT_RADIUS_SCALE..OrbitStudioSettings.MAX_ORBIT_RADIUS_SCALE,
                            onValueChange = { v -> onUpdate { it.copy(orbitRadiusScale = v) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_offset_x),
                            valueLabel = formatSignedPercent(settings.offsetX),
                            value = settings.offsetX,
                            valueRange = OrbitStudioSettings.MIN_OFFSET_X..OrbitStudioSettings.MAX_OFFSET_X,
                            onValueChange = { v -> onUpdate { it.copy(offsetX = v) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_offset_y),
                            valueLabel = formatSignedPercent(settings.offsetY),
                            value = settings.offsetY,
                            valueRange = OrbitStudioSettings.MIN_OFFSET_Y..OrbitStudioSettings.MAX_OFFSET_Y,
                            onValueChange = { v -> onUpdate { it.copy(offsetY = v) } },
                        )

                        SettingsSectionHeader(text = stringResource(R.string.feature_camera_settings_section_motion))

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_tilt_3d),
                            valueLabel = "${(settings.tilt3dScale * 100f).roundToInt()}%",
                            value = settings.tilt3dScale,
                            valueRange = OrbitStudioSettings.MIN_TILT_3D..OrbitStudioSettings.MAX_TILT_3D,
                            onValueChange = { v -> onUpdate { it.copy(tilt3dScale = v) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_perspective),
                            valueLabel = "${(settings.perspectiveDepth * 100f).roundToInt()}%",
                            value = settings.perspectiveDepth,
                            valueRange = OrbitStudioSettings.MIN_PERSPECTIVE_DEPTH..OrbitStudioSettings.MAX_PERSPECTIVE_DEPTH,
                            onValueChange = { v -> onUpdate { it.copy(perspectiveDepth = v) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_rotation_speed),
                            valueLabel = String.format(Locale.US, "%.1f×", settings.rotationSpeed),
                            value = settings.rotationSpeed,
                            valueRange = OrbitStudioSettings.MIN_ROTATION_SPEED..OrbitStudioSettings.MAX_ROTATION_SPEED,
                            onValueChange = { v -> onUpdate { it.copy(rotationSpeed = v) } },
                        )

                        SettingsSliderRow(
                            label = stringResource(R.string.feature_camera_setting_glass_intensity),
                            valueLabel = "${(settings.glassIntensity * 100f).roundToInt()}%",
                            value = settings.glassIntensity,
                            valueRange = OrbitStudioSettings.MIN_GLASS_INTENSITY..OrbitStudioSettings.MAX_GLASS_INTENSITY,
                            onValueChange = { v -> onUpdate { it.copy(glassIntensity = v) } },
                        )

                        SettingsSectionHeader(text = stringResource(R.string.feature_camera_settings_section_toggles))

                        SettingsToggleRow(
                            label = stringResource(R.string.feature_camera_toggle_subject_masking),
                            checked = settings.subjectMaskingEnabled,
                            onCheckedChange = { enabled -> onUpdate { it.copy(subjectMaskingEnabled = enabled) } },
                        )

                        SettingsToggleRow(
                            label = stringResource(R.string.feature_camera_toggle_orbital_ring),
                            checked = settings.orbitalRingEnabled,
                            onCheckedChange = { enabled -> onUpdate { it.copy(orbitalRingEnabled = enabled) } },
                        )

                        SettingsToggleRow(
                            label = stringResource(R.string.feature_camera_toggle_auto_rotation),
                            checked = settings.autoRotationEnabled,
                            onCheckedChange = { enabled -> onUpdate { it.copy(autoRotationEnabled = enabled) } },
                        )

                        SettingsToggleRow(
                            label = stringResource(R.string.feature_camera_toggle_palette_lock),
                            checked = settings.paletteLocked,
                            onCheckedChange = { enabled -> onUpdate { it.copy(paletteLocked = enabled) } },
                        )

                        SettingsToggleRow(
                            label = stringResource(R.string.feature_camera_toggle_watermark),
                            checked = settings.watermarkEnabled,
                            onCheckedChange = { enabled -> onUpdate { it.copy(watermarkEnabled = enabled) } },
                        )

                        Spacer(modifier = Modifier.height(spacing.xs))

                        GlassButton(
                            text = stringResource(R.string.feature_camera_settings_reset),
                            icon = AuralisIcons.Retry,
                            onClick = onReset,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(spacing.sm))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = AuralisTheme.typography.labelSmall,
        color = AuralisTheme.colors.contentSecondary,
        modifier = Modifier.padding(top = AuralisTheme.spacing.xs),
    )
}

@Composable
private fun SettingsSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    steps: Int = 0,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = AuralisTheme.typography.label,
                color = colors.contentPrimary,
            )
            Text(
                text = valueLabel,
                style = AuralisTheme.typography.labelSmall,
                color = colors.contentSecondary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = colors.contentPrimary,
                activeTrackColor = adaptive.vibrant,
                inactiveTrackColor = colors.borderSubtle,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = AuralisTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = AuralisTheme.typography.body,
            color = AuralisTheme.colors.contentPrimary,
            modifier = Modifier.weight(1f),
        )
        GlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

private fun formatSignedPercent(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct%" else "$pct%"
}

@Composable
internal fun orbitPresetLabel(preset: OrbitVisualPreset): String = stringResource(
    when (preset) {
        OrbitVisualPreset.LiquidGlass -> R.string.feature_camera_preset_liquid_glass
        OrbitVisualPreset.CosmicNeon -> R.string.feature_camera_preset_cosmic_neon
        OrbitVisualPreset.Editorial -> R.string.feature_camera_preset_editorial
        OrbitVisualPreset.FrostedFilm -> R.string.feature_camera_preset_frosted_film
        OrbitVisualPreset.AlbumPoster -> R.string.feature_camera_preset_album_poster
    },
)

@Composable
private fun orbitColorThemeLabel(theme: OrbitColorTheme): String = stringResource(
    when (theme) {
        OrbitColorTheme.AutoAlbum -> R.string.feature_camera_theme_auto
        OrbitColorTheme.PhotoMatch -> R.string.feature_camera_theme_photo
        OrbitColorTheme.CosmicViolet -> R.string.feature_camera_theme_violet
        OrbitColorTheme.NeonMint -> R.string.feature_camera_theme_mint
        OrbitColorTheme.SunsetAmber -> R.string.feature_camera_theme_sunset
        OrbitColorTheme.IceSilver -> R.string.feature_camera_theme_silver
        OrbitColorTheme.ObsidianMono -> R.string.feature_camera_theme_mono
    },
)

@Composable
private fun ColorThemeChip(
    label: String,
    swatch: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val spacing = AuralisTheme.spacing
    Row(
        modifier = Modifier
            .clip(AuralisTheme.shapes.capsule)
            .background(
                if (selected) {
                    adaptive.vibrant.copy(alpha = 0.36f)
                } else {
                    adaptive.dominant.copy(alpha = 0.22f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) adaptive.glassHighlight.copy(alpha = 0.80f) else adaptive.glassHighlight.copy(alpha = 0.26f),
                shape = AuralisTheme.shapes.capsule,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.md, vertical = spacing.xs + spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs + spacing.xxs),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(swatch)
                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
        )
        Text(
            text = label,
            style = AuralisTheme.typography.labelSmall,
            color = if (selected) colors.contentPrimary else colors.contentSecondary,
        )
    }
}
