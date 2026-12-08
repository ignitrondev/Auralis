package com.ignitrondev.auralis.feature.camera

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OrbitStudioSettings(
    val cardSizeScale: Float = 1.0f,
    val cardCount: Int = 5,
    val cardSpacing: Float = 1.0f,
    val orbitRadiusScale: Float = 1.0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val tilt3dScale: Float = 1.0f,
    val perspectiveDepth: Float = 1.0f,
    val rotationSpeed: Float = 1.0f,
    val glassIntensity: Float = 1.0f,
    val backgroundBlur: Float = 0.65f,
    val backgroundMode: OrbitBackgroundMode = OrbitBackgroundMode.Original,
    val subjectMaskingEnabled: Boolean = true,
    val orbitalRingEnabled: Boolean = true,
    val autoRotationEnabled: Boolean = true,
    val paletteLocked: Boolean = false,
    val watermarkEnabled: Boolean = true,
    val colorTheme: OrbitColorTheme = OrbitColorTheme.AutoAlbum,
    val activePreset: OrbitVisualPreset? = OrbitVisualPreset.LiquidGlass,
) {
    fun clamped(): OrbitStudioSettings = copy(
        cardSizeScale = cardSizeScale.coerceIn(MIN_CARD_SIZE_SCALE, MAX_CARD_SIZE_SCALE),
        cardCount = cardCount.coerceIn(MIN_CARD_COUNT, MAX_CARD_COUNT),
        cardSpacing = cardSpacing.coerceIn(MIN_CARD_SPACING, MAX_CARD_SPACING),
        orbitRadiusScale = orbitRadiusScale.coerceIn(MIN_ORBIT_RADIUS_SCALE, MAX_ORBIT_RADIUS_SCALE),
        offsetX = offsetX.coerceIn(MIN_OFFSET_X, MAX_OFFSET_X),
        offsetY = offsetY.coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y),
        tilt3dScale = tilt3dScale.coerceIn(MIN_TILT_3D, MAX_TILT_3D),
        perspectiveDepth = perspectiveDepth.coerceIn(MIN_PERSPECTIVE_DEPTH, MAX_PERSPECTIVE_DEPTH),
        rotationSpeed = rotationSpeed.coerceIn(MIN_ROTATION_SPEED, MAX_ROTATION_SPEED),
        glassIntensity = glassIntensity.coerceIn(MIN_GLASS_INTENSITY, MAX_GLASS_INTENSITY),
        backgroundBlur = backgroundBlur.coerceIn(MIN_BACKGROUND_BLUR, MAX_BACKGROUND_BLUR),
    )

    companion object {
        const val MIN_CARD_SIZE_SCALE = 0.60f
        const val MAX_CARD_SIZE_SCALE = 1.50f
        const val MIN_CARD_COUNT = 3
        const val MAX_CARD_COUNT = 8
        const val MIN_CARD_SPACING = 0.55f
        const val MAX_CARD_SPACING = 1.45f
        const val MIN_ORBIT_RADIUS_SCALE = 0.65f
        const val MAX_ORBIT_RADIUS_SCALE = 1.45f
        const val MIN_OFFSET_X = -0.35f
        const val MAX_OFFSET_X = 0.35f
        const val MIN_OFFSET_Y = -0.30f
        const val MAX_OFFSET_Y = 0.30f
        const val MIN_TILT_3D = 0f
        const val MAX_TILT_3D = 1.80f
        const val MIN_PERSPECTIVE_DEPTH = 0f
        const val MAX_PERSPECTIVE_DEPTH = 1.60f
        const val MIN_ROTATION_SPEED = 0f
        const val MAX_ROTATION_SPEED = 2.50f
        const val MIN_GLASS_INTENSITY = 0f
        const val MAX_GLASS_INTENSITY = 1.50f
        const val MIN_BACKGROUND_BLUR = 0f
        const val MAX_BACKGROUND_BLUR = 1.0f
    }
}

object OrbitStudioSettingsStore {

    private const val PREFS_NAME = "orbit_studio_settings"
    private const val KEY_CARD_SIZE_SCALE = "card_size_scale"
    private const val KEY_CARD_COUNT = "card_count"
    private const val KEY_CARD_SPACING = "card_spacing"
    private const val KEY_ORBIT_RADIUS_SCALE = "orbit_radius_scale"
    private const val KEY_OFFSET_X = "offset_x"
    private const val KEY_OFFSET_Y = "offset_y"
    private const val KEY_TILT_3D_SCALE = "tilt_3d_scale"
    private const val KEY_PERSPECTIVE_DEPTH = "perspective_depth"
    private const val KEY_ROTATION_SPEED = "rotation_speed"
    private const val KEY_GLASS_INTENSITY = "glass_intensity"
    private const val KEY_BACKGROUND_BLUR = "background_blur"
    private const val KEY_BACKGROUND_MODE = "background_mode"
    private const val KEY_SUBJECT_MASKING = "subject_masking"
    private const val KEY_ORBITAL_RING = "orbital_ring"
    private const val KEY_AUTO_ROTATION = "auto_rotation"
    private const val KEY_PALETTE_LOCKED = "palette_locked"
    private const val KEY_WATERMARK = "watermark"
    private const val KEY_COLOR_THEME = "color_theme"
    private const val KEY_ACTIVE_PRESET = "active_preset"

    private val _state = MutableStateFlow(OrbitStudioSettings())
    val state: StateFlow<OrbitStudioSettings> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaults = OrbitStudioSettings()
        val modeName = prefs.getString(KEY_BACKGROUND_MODE, defaults.backgroundMode.name)
        val parsedMode = OrbitBackgroundMode.entries.firstOrNull { it.name == modeName } ?: defaults.backgroundMode
        val colorThemeName = prefs.getString(KEY_COLOR_THEME, defaults.colorTheme.name)
        val parsedColorTheme = OrbitColorTheme.entries.firstOrNull { it.name == colorThemeName } ?: defaults.colorTheme
        val presetName = prefs.getString(KEY_ACTIVE_PRESET, defaults.activePreset?.name)
        val parsedPreset = if (presetName.isNullOrBlank()) null else OrbitVisualPreset.entries.firstOrNull { it.name == presetName }
        _state.value = OrbitStudioSettings(
            cardSizeScale = prefs.getFloat(KEY_CARD_SIZE_SCALE, defaults.cardSizeScale),
            cardCount = prefs.getInt(KEY_CARD_COUNT, defaults.cardCount),
            cardSpacing = prefs.getFloat(KEY_CARD_SPACING, defaults.cardSpacing),
            orbitRadiusScale = prefs.getFloat(KEY_ORBIT_RADIUS_SCALE, defaults.orbitRadiusScale),
            offsetX = prefs.getFloat(KEY_OFFSET_X, defaults.offsetX),
            offsetY = prefs.getFloat(KEY_OFFSET_Y, defaults.offsetY),
            tilt3dScale = prefs.getFloat(KEY_TILT_3D_SCALE, defaults.tilt3dScale),
            perspectiveDepth = prefs.getFloat(KEY_PERSPECTIVE_DEPTH, defaults.perspectiveDepth),
            rotationSpeed = prefs.getFloat(KEY_ROTATION_SPEED, defaults.rotationSpeed),
            glassIntensity = prefs.getFloat(KEY_GLASS_INTENSITY, defaults.glassIntensity),
            backgroundBlur = prefs.getFloat(KEY_BACKGROUND_BLUR, defaults.backgroundBlur),
            backgroundMode = parsedMode,
            subjectMaskingEnabled = prefs.getBoolean(KEY_SUBJECT_MASKING, defaults.subjectMaskingEnabled),
            orbitalRingEnabled = prefs.getBoolean(KEY_ORBITAL_RING, defaults.orbitalRingEnabled),
            autoRotationEnabled = prefs.getBoolean(KEY_AUTO_ROTATION, defaults.autoRotationEnabled),
            paletteLocked = prefs.getBoolean(KEY_PALETTE_LOCKED, defaults.paletteLocked),
            watermarkEnabled = prefs.getBoolean(KEY_WATERMARK, defaults.watermarkEnabled),
            colorTheme = parsedColorTheme,
            activePreset = parsedPreset,
        ).clamped()
        loaded = true
    }

    fun update(context: Context, transform: (OrbitStudioSettings) -> OrbitStudioSettings) {
        load(context)
        val next = transform(_state.value).clamped()
        _state.value = next
        persist(context, next)
    }

    fun reset(context: Context) {
        val defaults = OrbitStudioSettings()
        _state.value = defaults
        loaded = true
        persist(context, defaults)
    }

    private fun persist(context: Context, value: OrbitStudioSettings) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_CARD_SIZE_SCALE, value.cardSizeScale)
            .putInt(KEY_CARD_COUNT, value.cardCount)
            .putFloat(KEY_CARD_SPACING, value.cardSpacing)
            .putFloat(KEY_ORBIT_RADIUS_SCALE, value.orbitRadiusScale)
            .putFloat(KEY_OFFSET_X, value.offsetX)
            .putFloat(KEY_OFFSET_Y, value.offsetY)
            .putFloat(KEY_TILT_3D_SCALE, value.tilt3dScale)
            .putFloat(KEY_PERSPECTIVE_DEPTH, value.perspectiveDepth)
            .putFloat(KEY_ROTATION_SPEED, value.rotationSpeed)
            .putFloat(KEY_GLASS_INTENSITY, value.glassIntensity)
            .putFloat(KEY_BACKGROUND_BLUR, value.backgroundBlur)
            .putString(KEY_BACKGROUND_MODE, value.backgroundMode.name)
            .putBoolean(KEY_SUBJECT_MASKING, value.subjectMaskingEnabled)
            .putBoolean(KEY_ORBITAL_RING, value.orbitalRingEnabled)
            .putBoolean(KEY_AUTO_ROTATION, value.autoRotationEnabled)
            .putBoolean(KEY_PALETTE_LOCKED, value.paletteLocked)
            .putBoolean(KEY_WATERMARK, value.watermarkEnabled)
            .putString(KEY_COLOR_THEME, value.colorTheme.name)
            .putString(KEY_ACTIVE_PRESET, value.activePreset?.name ?: "")
            .apply()
    }
}
