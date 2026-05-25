package com.jemon.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * Brand seeds:
 *   - Primary light: rgb(154, 74, 27)  = #9A4A1B  (terracotta)
 *   - Primary dark:  rgb(255, 182, 138) = #FFB68A (warm peach)
 *
 * Both sit on the same hue (~20°). The rest of the palette is hand-tuned
 * around that hue: secondary stays warm (taupe/sand), tertiary swings to a
 * desaturated sage so there's one cool counterpoint, and surfaces carry a
 * subtle warm undertone instead of being pure neutral. M3's surfaceContainer
 * ramp is fully populated so elevated components tint correctly.
 */

// ─── Dark ─────────────────────────────────────────────────────────────────
internal val JemonDarkColors = darkColorScheme(
    primary = Color(0xFFFFB68A),
    onPrimary = Color(0xFF552100),
    primaryContainer = Color(0xFF7A3208),
    onPrimaryContainer = Color(0xFFFFDBC7),
    inversePrimary = Color(0xFF9A4A1B),

    secondary = Color(0xFFE7BFA8),
    onSecondary = Color(0xFF432B1E),
    secondaryContainer = Color(0xFF5C4131),
    onSecondaryContainer = Color(0xFFFFDBC7),

    tertiary = Color(0xFFB9C9B0),
    onTertiary = Color(0xFF243426),
    tertiaryContainer = Color(0xFF3B4B3B),
    onTertiaryContainer = Color(0xFFD5E5CB),

    background = Color(0xFF15100E),
    onBackground = Color(0xFFEEE3DC),
    surface = Color(0xFF15100E),
    onSurface = Color(0xFFEEE3DC),
    surfaceVariant = Color(0xFF524339),
    onSurfaceVariant = Color(0xFFD7C3B7),
    surfaceTint = Color(0xFFFFB68A),

    surfaceContainerLowest = Color(0xFF0E0A08),
    surfaceContainerLow = Color(0xFF1D1714),
    surfaceContainer = Color(0xFF221B17),
    surfaceContainerHigh = Color(0xFF2D2520),
    surfaceContainerHighest = Color(0xFF38302A),

    outline = Color(0xFFA08B81),
    outlineVariant = Color(0xFF524339),

    inverseSurface = Color(0xFFEEE3DC),
    inverseOnSurface = Color(0xFF382F2A),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    scrim = Color(0xFF000000),
)

// ─── Light ────────────────────────────────────────────────────────────────
internal val JemonLightColors = lightColorScheme(
    primary = Color(0xFF9A4A1B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBC7),
    onPrimaryContainer = Color(0xFF371000),
    inversePrimary = Color(0xFFFFB68A),

    secondary = Color(0xFF74594C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCD),
    onSecondaryContainer = Color(0xFF2B170D),

    tertiary = Color(0xFF5B6358),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDFE8D7),
    onTertiaryContainer = Color(0xFF181E16),

    background = Color(0xFFFFFBF8),
    onBackground = Color(0xFF1F140E),
    surface = Color(0xFFFFFBF8),
    onSurface = Color(0xFF1F140E),
    surfaceVariant = Color(0xFFF4DED2),
    onSurfaceVariant = Color(0xFF524339),
    surfaceTint = Color(0xFF9A4A1B),

    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1E8),
    surfaceContainer = Color(0xFFFBE8DC),
    surfaceContainerHigh = Color(0xFFF5E0D3),
    surfaceContainerHighest = Color(0xFFEED7C9),

    outline = Color(0xFF85736B),
    outlineVariant = Color(0xFFD7C3B7),

    inverseSurface = Color(0xFF382F2A),
    inverseOnSurface = Color(0xFFFCEEE5),

    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    scrim = Color(0xFF000000),
)

/**
 * Status-specific colors. Not part of Material 3's ColorScheme — fetched
 * via the [JemonStatusColors] composition local instead.
 */
data class StatusColors(
    val uploading: Color,
    val indexing: Color,
    val ready: Color,
    val failed: Color,
)

internal val JemonDarkStatusColors = StatusColors(
    uploading = Color(0xFFFFB68A),
    indexing = Color(0xFFE2C36B),
    ready = Color(0xFF9DDDA8),
    failed = Color(0xFFFFB4AB),
)

internal val JemonLightStatusColors = StatusColors(
    uploading = Color(0xFF9A4A1B),
    indexing = Color(0xFF8A6F00),
    ready = Color(0xFF1F7A3A),
    failed = Color(0xFFBA1A1A),
)
