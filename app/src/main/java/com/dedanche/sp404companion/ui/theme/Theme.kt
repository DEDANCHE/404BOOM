package com.dedanche.sp404companion.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SpExtendedColors(
    val isLight: Boolean,
    val ledActive: Color,
    val ledWarning: Color,
    val onLedWarning: Color,
    val oledBg: Color,
    val oledFg: Color,
    val padIdleTop: Color,
    val padIdleBottom: Color,
    val padAssignedTop: Color,
    val padAssignedBottom: Color,
    val padEmptyText: Color,
    val padLockedBorder: Color,
    val padSelectedBorder: Color,
    val padActiveBorder: Color,
    val sliceMarker: Color
)

private val DefaultExtendedColors = SpExtendedColors(
    isLight = false,
    ledActive = SpGreen,
    ledWarning = SpAmber,
    onLedWarning = Color.Black,
    oledBg = SpWaveformBg,
    oledFg = SpWaveform,
    padIdleTop = SpPadTop,
    padIdleBottom = SpPadIdle,
    padAssignedTop = Color(0xFF2F3539),
    padAssignedBottom = Color(0xFF1E2225),
    padEmptyText = SpMuted.copy(alpha = 0.65f),
    padLockedBorder = SpAmber,
    padSelectedBorder = SpOrange,
    padActiveBorder = SpGreen,
    sliceMarker = SpSliceMarker
)

val LocalSpColors = compositionLocalOf { DefaultExtendedColors }

val MaterialTheme.spColors: SpExtendedColors
    @Composable
    get() = LocalSpColors.current

private val DarkColorScheme = darkColorScheme(
    primary = SpOrange,
    secondary = SpAmber,
    tertiary = SpWaveform,
    background = SpBlack,
    surface = SpSurface,
    surfaceVariant = SpSurfaceVariant,
    onPrimary = Color.Black,
    onSecondary = Color.Black,
    onTertiary = SpOnTertiary,
    primaryContainer = SpPadActive,
    onPrimaryContainer = SpText,
    secondaryContainer = SpSurfaceVariant,
    onSecondaryContainer = SpText,
    tertiaryContainer = SpTertiaryContainer,
    onTertiaryContainer = SpWaveform,
    onBackground = SpText,
    onSurface = SpText,
    onSurfaceVariant = SpMuted,
    outline = SpOutline,
    outlineVariant = SpOutline.copy(alpha = 0.5f),
    surfaceTint = SpOrange,
    surfaceDim = SpKeyFace,
    surfaceBright = SpSurfaceVariant,
    surfaceContainerLowest = SpWaveformBg,
    surfaceContainerLow = SpKeyFace,
    surfaceContainer = SpSurface,
    surfaceContainerHigh = SpSurfaceVariant,
    surfaceContainerHighest = SpSurfaceHighest,
    error = SpError,
    onError = SpOnError,
    errorContainer = SpErrorContainer,
    onErrorContainer = SpOnErrorContainer,
    inverseSurface = SpText,
    inverseOnSurface = SpKeyFace,
    inversePrimary = Color(0xFF8B5000)
)

enum class HardwareSkin(val displayName: String, val subtitle: String, val isLight: Boolean = false) {
    SP404_MKII("SP-404MKII", "Slate & Amber OLED"),
    SP303_DR_SAMPLE("SP-303", "Dr. Sample Silver & Crimson"),
    SP404SX_GOLD("SP-404SX Gold", "Anniversary Gold & Obsidian"),
    SP202_CLASSIC("SP-202", "90s Charcoal & Green LED"),
    TOKYO_NEON("Tokyo Neon", "Cyber Cyan, Violet & Pink"),
    RETRO_MPC("Retro MPC", "90s Studio Beige & Blue", isLight = true),
    ALL_BLACK_STEALTH("Stealth Black", "Matte Midnight Monochrome")
}

data class HardwareSkinState(
    val current: HardwareSkin = HardwareSkin.SP404_MKII,
    val updateSkin: (HardwareSkin) -> Unit = {}
)

val LocalHardwareSkin = compositionLocalOf { HardwareSkinState() }

private fun skinColorScheme(skin: HardwareSkin): ColorScheme = when (skin) {
    HardwareSkin.SP404_MKII -> DarkColorScheme
    HardwareSkin.SP303_DR_SAMPLE -> DarkColorScheme.copy(
        primary = Sp303Crimson,
        secondary = Sp303Secondary,
        background = Sp303Silver,
        surface = Sp303Surface,
        surfaceVariant = Sp303SurfaceVariant,
        surfaceDim = Color(0xFF23272A),
        surfaceBright = Color(0xFF636B70),
        surfaceContainerLowest = Color(0xFF181B1E),
        surfaceContainerLow = Color(0xFF23272A),
        surfaceContainer = Sp303Surface,
        surfaceContainerHigh = Sp303SurfaceVariant,
        surfaceContainerHighest = Color(0xFF636B70),
        primaryContainer = Sp303Red,
        onPrimary = Color.Black,
        onSecondary = Color.Black,
        onPrimaryContainer = Color.White,
        secondaryContainer = Sp303SurfaceVariant,
        onSecondaryContainer = Color(0xFFF4F5F6),
        onBackground = Color(0xFFF4F5F6),
        onSurface = Color(0xFFF4F5F6),
        onSurfaceVariant = Color(0xFFD5D9DC),
        outline = Color(0xFF8C9499),
        outlineVariant = Color(0xFF8C9499).copy(alpha = 0.5f),
        surfaceTint = Sp303Crimson
    )
    HardwareSkin.SP404SX_GOLD -> DarkColorScheme.copy(
        primary = SpSxGold,
        secondary = SpSxGoldBright,
        background = SpSxBlack,
        surface = SpSxSurface,
        surfaceVariant = SpSxSurfaceVariant,
        surfaceDim = Color(0xFF141517),
        surfaceBright = Color(0xFF43474A),
        surfaceContainerLowest = Color(0xFF0E0F10),
        surfaceContainerLow = Color(0xFF161719),
        surfaceContainer = SpSxSurface,
        surfaceContainerHigh = SpSxSurfaceVariant,
        surfaceContainerHighest = Color(0xFF45494D),
        primaryContainer = SpSxGoldDark,
        onPrimary = Color.Black,
        onSecondary = Color.Black,
        onPrimaryContainer = Color(0xFFFFF8E1),
        secondaryContainer = SpSxSurfaceVariant,
        onSecondaryContainer = Color(0xFFF5F2E6),
        outline = Color(0xFF7B7666),
        outlineVariant = Color(0xFF7B7666).copy(alpha = 0.5f),
        surfaceTint = SpSxGold
    )
    HardwareSkin.SP202_CLASSIC -> DarkColorScheme.copy(
        primary = Sp202Green,
        secondary = Sp202GreenBright,
        background = Sp202Charcoal,
        surface = Sp202Surface,
        surfaceVariant = Sp202SurfaceVariant,
        surfaceDim = Color(0xFF171A1D),
        surfaceBright = Color(0xFF485058),
        surfaceContainerLowest = Color(0xFF0B0E10),
        surfaceContainerLow = Color(0xFF181B1E),
        surfaceContainer = Sp202Surface,
        surfaceContainerHigh = Sp202SurfaceVariant,
        surfaceContainerHighest = Color(0xFF4A525A),
        primaryContainer = Sp202GreenDim,
        onPrimary = Color.Black,
        onSecondary = Color.Black,
        onPrimaryContainer = Color(0xFFE8F5E9),
        secondaryContainer = Sp202SurfaceVariant,
        onSecondaryContainer = Color(0xFFECF3EE),
        outline = Color(0xFF6B7973),
        outlineVariant = Color(0xFF6B7973).copy(alpha = 0.5f),
        surfaceTint = Sp202Green
    )
    HardwareSkin.TOKYO_NEON -> DarkColorScheme.copy(
        primary = TokyoNeonCyan,
        secondary = TokyoNeonPink,
        tertiary = TokyoNeonTertiary,
        background = TokyoNeonViolet,
        surface = TokyoNeonSurface,
        surfaceVariant = TokyoNeonSurfaceVariant,
        surfaceDim = Color(0xFF0E081A),
        surfaceBright = Color(0xFF453173),
        surfaceContainerLowest = Color(0xFF080512),
        surfaceContainerLow = Color(0xFF170F2B),
        surfaceContainer = TokyoNeonSurface,
        surfaceContainerHigh = TokyoNeonSurfaceVariant,
        surfaceContainerHighest = Color(0xFF453173),
        primaryContainer = TokyoNeonPrimaryContainer,
        onPrimary = Color.Black,
        onSecondary = Color.Black,
        onPrimaryContainer = Color.White,
        secondaryContainer = TokyoNeonSurfaceVariant,
        onSecondaryContainer = Color(0xFFF6F2FF),
        onBackground = Color(0xFFF5F3FF),
        onSurface = Color(0xFFF5F3FF),
        onSurfaceVariant = Color(0xFFC5BBE3),
        outline = Color(0xFF7B6AA8),
        outlineVariant = Color(0xFF7B6AA8).copy(alpha = 0.5f),
        surfaceTint = TokyoNeonCyan
    )
    HardwareSkin.RETRO_MPC -> lightColorScheme(
        primary = MpcBluePrimary,
        secondary = MpcPadRed,
        tertiary = Color(0xFF1B5E5B),
        background = MpcBeigeBackground,
        surface = MpcBeigeSurface,
        surfaceVariant = MpcBeigeSurfaceVariant,
        onPrimary = Color.White,
        onSecondary = Color.White,
        onTertiary = Color.White,
        primaryContainer = MpcBlueContainer,
        onPrimaryContainer = MpcOnBlueContainer,
        secondaryContainer = Color(0xFFE8BFBE),
        onSecondaryContainer = Color(0xFF4A0F0E),
        tertiaryContainer = Color(0xFFC3DFDD),
        onTertiaryContainer = Color(0xFF0E3230),
        onBackground = MpcOnBeige,
        onSurface = MpcOnBeige,
        onSurfaceVariant = MpcMutedBeige,
        outline = MpcOutlineBeige,
        outlineVariant = Color(0xFF939698),
        surfaceTint = MpcBluePrimary,
        surfaceDim = MpcBeigeSurfaceVariant,
        surfaceBright = Color(0xFFEAE6DE),
        surfaceContainerLowest = Color(0xFFEAE6DE),
        surfaceContainerLow = MpcBeigeSurfaceLow,
        surfaceContainer = MpcBeigeSurface,
        surfaceContainerHigh = MpcBeigeSurfaceVariant,
        surfaceContainerHighest = MpcBeigeSurfaceHighest,
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        inverseSurface = Color(0xFF232629),
        inverseOnSurface = Color(0xFFF4F1EA),
        inversePrimary = Color(0xFF9AC5EB)
    )
    HardwareSkin.ALL_BLACK_STEALTH -> DarkColorScheme.copy(
        primary = StealthAccent,
        secondary = StealthSecondary,
        background = StealthBlackBg,
        surface = StealthBlackSurface,
        surfaceVariant = StealthBlackSurfaceVariant,
        surfaceDim = Color(0xFF070809),
        surfaceBright = Color(0xFF34383F),
        surfaceContainerLowest = Color(0xFF060708),
        surfaceContainerLow = Color(0xFF121417),
        surfaceContainer = StealthBlackSurface,
        surfaceContainerHigh = StealthBlackSurfaceVariant,
        surfaceContainerHighest = Color(0xFF34383F),
        primaryContainer = StealthPrimaryContainer,
        onPrimary = Color.Black,
        onSecondary = Color.Black,
        onPrimaryContainer = StealthAccent,
        secondaryContainer = StealthBlackSurfaceVariant,
        onSecondaryContainer = StealthAccent,
        outline = Color(0xFF60666F),
        outlineVariant = Color(0xFF60666F).copy(alpha = 0.5f),
        surfaceTint = StealthAccent
    )
}

private fun skinExtendedColors(skin: HardwareSkin, scheme: ColorScheme): SpExtendedColors = when (skin) {
    HardwareSkin.RETRO_MPC -> SpExtendedColors(
        isLight = true,
        ledActive = Color(0xFF1D7A43),
        ledWarning = Color(0xFFD97706),
        onLedWarning = Color.White,
        oledBg = Color(0xFF182226),
        oledFg = Color(0xFFCAE9E5),
        padIdleTop = Color(0xFFB6B2A8),
        padIdleBottom = Color(0xFF9E9A90),
        padAssignedTop = Color(0xFFD6D2C9),
        padAssignedBottom = Color(0xFFBEB9AF),
        padEmptyText = MpcMutedBeige.copy(alpha = 0.72f),
        padLockedBorder = MpcPadRed,
        padSelectedBorder = MpcBluePrimary,
        padActiveBorder = Color(0xFF1D7A43),
        sliceMarker = Color(0xFFC25900)
    )
    HardwareSkin.TOKYO_NEON -> DefaultExtendedColors.copy(
        ledActive = Sp202Green,
        oledBg = Color(0xFF070410),
        oledFg = TokyoNeonCyan,
        padIdleTop = Color(0xFF281C42),
        padIdleBottom = Color(0xFF160F26),
        padAssignedTop = Color(0xFF372759),
        padAssignedBottom = Color(0xFF21163A),
        padLockedBorder = TokyoNeonPink,
        padSelectedBorder = TokyoNeonCyan,
        padActiveBorder = Sp202Green,
        sliceMarker = TokyoNeonCyan
    )
    HardwareSkin.SP202_CLASSIC -> DefaultExtendedColors.copy(
        ledActive = Sp202Green,
        oledBg = Color(0xFF0A140F),
        oledFg = Sp202GreenBright,
        padSelectedBorder = Sp202Green,
        padLockedBorder = SpAmber,
        padActiveBorder = Sp202GreenBright
    )
    HardwareSkin.SP303_DR_SAMPLE -> DefaultExtendedColors.copy(
        padSelectedBorder = Sp303Crimson,
        padLockedBorder = SpAmber,
        padActiveBorder = SpGreen
    )
    HardwareSkin.SP404SX_GOLD -> DefaultExtendedColors.copy(
        padSelectedBorder = SpSxGold,
        padLockedBorder = SpSxGoldBright,
        padActiveBorder = SpGreen
    )
    HardwareSkin.ALL_BLACK_STEALTH -> DefaultExtendedColors.copy(
        padIdleTop = Color(0xFF1D1F23),
        padIdleBottom = Color(0xFF111215),
        padAssignedTop = Color(0xFF2A2D33),
        padAssignedBottom = Color(0xFF191B1F),
        padSelectedBorder = StealthAccent,
        padLockedBorder = SpAmber,
        padActiveBorder = SpGreen
    )
    HardwareSkin.SP404_MKII -> DefaultExtendedColors.copy(
        padSelectedBorder = scheme.primary,
        padLockedBorder = scheme.secondary,
        padActiveBorder = SpGreen
    )
}

@Composable
fun SP404CompanionTheme(
    skin: HardwareSkin = LocalHardwareSkin.current.current,
    content: @Composable () -> Unit
) {
    val scheme = skinColorScheme(skin)
    val extended = skinExtendedColors(skin, scheme)
    CompositionLocalProvider(LocalSpColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(4.dp),
                small = RoundedCornerShape(8.dp),
                medium = RoundedCornerShape(12.dp),
                large = RoundedCornerShape(16.dp),
                extraLarge = RoundedCornerShape(28.dp)
            ),
            content = content
        )
    }
}
