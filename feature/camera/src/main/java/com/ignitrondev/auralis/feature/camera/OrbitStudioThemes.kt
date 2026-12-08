package com.ignitrondev.auralis.feature.camera

import androidx.compose.ui.graphics.Color
import com.ignitrondev.auralis.core.designsystem.theme.NeutralOrbitersColorScheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersColorScheme

enum class OrbitColorTheme(val swatchColor: Color) {
    AutoAlbum(Color(0xFFB388FF)),
    PhotoMatch(Color(0xFF80DEEA)),
    CosmicViolet(Color(0xFF9C6BFF)),
    NeonMint(Color(0xFF4FFFB0)),
    SunsetAmber(Color(0xFFFF8A5B)),
    IceSilver(Color(0xFFB8D4F5)),
    ObsidianMono(Color(0xFFD0D4DC));

    fun resolveScheme(
        albumScheme: OrbitersColorScheme,
        photoScheme: OrbitersColorScheme?,
    ): OrbitersColorScheme = when (this) {
        AutoAlbum -> albumScheme
        PhotoMatch -> photoScheme ?: albumScheme
        CosmicViolet -> CosmicVioletScheme
        NeonMint -> NeonMintScheme
        SunsetAmber -> SunsetAmberScheme
        IceSilver -> IceSilverScheme
        ObsidianMono -> NeutralOrbitersColorScheme
    }
}

enum class OrbitVisualPreset {
    LiquidGlass,
    CosmicNeon,
    Editorial,
    FrostedFilm,
    AlbumPoster;

    fun applyTo(current: OrbitStudioSettings): OrbitStudioSettings = when (this) {
        LiquidGlass -> current.copy(
            cardSizeScale = 1.0f,
            cardSpacing = 1.0f,
            orbitRadiusScale = 1.0f,
            tilt3dScale = 1.0f,
            perspectiveDepth = 1.0f,
            glassIntensity = 1.0f,
            backgroundBlur = 0.65f,
            backgroundMode = OrbitBackgroundMode.Original,
            orbitalRingEnabled = true,
            activePreset = this,
        )
        CosmicNeon -> current.copy(
            cardSizeScale = 1.06f,
            cardSpacing = 1.0f,
            orbitRadiusScale = 1.08f,
            tilt3dScale = 1.22f,
            perspectiveDepth = 1.25f,
            glassIntensity = 1.40f,
            backgroundBlur = 0.72f,
            backgroundMode = OrbitBackgroundMode.Adaptive,
            orbitalRingEnabled = true,
            activePreset = this,
        )
        Editorial -> current.copy(
            cardSizeScale = 0.90f,
            cardSpacing = 1.08f,
            orbitRadiusScale = 1.12f,
            tilt3dScale = 0.70f,
            perspectiveDepth = 0.85f,
            glassIntensity = 0.75f,
            backgroundBlur = 0.42f,
            backgroundMode = OrbitBackgroundMode.Original,
            orbitalRingEnabled = false,
            activePreset = this,
        )
        FrostedFilm -> current.copy(
            cardSizeScale = 0.96f,
            cardSpacing = 1.02f,
            orbitRadiusScale = 1.15f,
            tilt3dScale = 1.10f,
            perspectiveDepth = 1.15f,
            glassIntensity = 1.15f,
            backgroundBlur = 0.82f,
            backgroundMode = OrbitBackgroundMode.Hybrid,
            orbitalRingEnabled = true,
            activePreset = this,
        )
        AlbumPoster -> current.copy(
            cardSizeScale = 1.18f,
            cardSpacing = 0.96f,
            orbitRadiusScale = 1.02f,
            tilt3dScale = 0.95f,
            perspectiveDepth = 1.30f,
            glassIntensity = 1.22f,
            backgroundBlur = 0.70f,
            backgroundMode = OrbitBackgroundMode.Artwork,
            orbitalRingEnabled = true,
            activePreset = this,
        )
    }.clamped()
}

private val CosmicVioletScheme = OrbitersColorScheme(
    dominant = Color(0xFF4B2E83),
    vibrant = Color(0xFF9C6BFF),
    muted = Color(0xFF231838),
    secondary = Color(0xFF28587B),
    background = Color(0xFF0A0712),
    glassTint = Color(0x269C6BFF),
    glassHighlight = Color(0xD4E3D4FF),
    primaryText = Color.White,
    secondaryText = Color(0xB8FFFFFF),
)

private val NeonMintScheme = OrbitersColorScheme(
    dominant = Color(0xFF14594A),
    vibrant = Color(0xFF4FFFB0),
    muted = Color(0xFF122B26),
    secondary = Color(0xFF1D4F68),
    background = Color(0xFF06100E),
    glassTint = Color(0x244FFFB0),
    glassHighlight = Color(0xD0CEFFEA),
    primaryText = Color.White,
    secondaryText = Color(0xB8FFFFFF),
)

private val SunsetAmberScheme = OrbitersColorScheme(
    dominant = Color(0xFF6E2E26),
    vibrant = Color(0xFFFF8A5B),
    muted = Color(0xFF331B18),
    secondary = Color(0xFF5C2A52),
    background = Color(0xFF120908),
    glassTint = Color(0x26FF8A5B),
    glassHighlight = Color(0xD4FFE0D0),
    primaryText = Color.White,
    secondaryText = Color(0xB8FFFFFF),
)

private val IceSilverScheme = OrbitersColorScheme(
    dominant = Color(0xFF284366),
    vibrant = Color(0xFF8EC5FC),
    muted = Color(0xFF182433),
    secondary = Color(0xFF3B4E6B),
    background = Color(0xFF080C12),
    glassTint = Color(0x248EC5FC),
    glassHighlight = Color(0xDCEDF6FF),
    primaryText = Color.White,
    secondaryText = Color(0xB8FFFFFF),
)
