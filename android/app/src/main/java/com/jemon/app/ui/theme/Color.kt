package com.jemon.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal val JemonDarkColors = darkColorScheme(
    primary = Color(0xFFFFB68A),
    onPrimary = Color(0xFF552100),
    primaryContainer = Color(0xFF7A3208),
    onPrimaryContainer = Color(0xFFFFDBC7),
    background = Color(0xFF0E0E10),
    onBackground = Color(0xFFECEAE6),
    surface = Color(0xFF16161A),
    onSurface = Color(0xFFECEAE6),
    surfaceVariant = Color(0xFF26262B),
    onSurfaceVariant = Color(0xFFA8A39C),
    surfaceContainer = Color(0xFF1E1E22),
    surfaceContainerHigh = Color(0xFF26262B),
    outline = Color(0xFF3A3A3F),
    outlineVariant = Color(0xFF2A2A2F),
    error = Color(0xFFFF8A7A),
    onError = Color(0xFF1F0700),
    errorContainer = Color(0xFF5A1A10),
    onErrorContainer = Color(0xFFFFDAD3),
)

internal val JemonLightColors = lightColorScheme(
    primary = Color(0xFF9A4A1B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBC7),
    onPrimaryContainer = Color(0xFF371000),
    background = Color(0xFFFBFAF8),
    onBackground = Color(0xFF1A1A1C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1A1C),
    surfaceVariant = Color(0xFFE9E6E1),
    onSurfaceVariant = Color(0xFF5A554F),
    surfaceContainer = Color(0xFFF1EFEB),
    surfaceContainerHigh = Color(0xFFE9E6E1),
    outline = Color(0xFFC8C4BE),
    outlineVariant = Color(0xFFE0DCD6),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD3),
    onErrorContainer = Color(0xFF410001),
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
    indexing = Color(0xFFC9A227),
    ready = Color(0xFF7BD389),
    failed = Color(0xFFFF8A7A),
)

internal val JemonLightStatusColors = StatusColors(
    uploading = Color(0xFF9A4A1B),
    indexing = Color(0xFF8A6F00),
    ready = Color(0xFF1F7A3A),
    failed = Color(0xFFB3261E),
)
