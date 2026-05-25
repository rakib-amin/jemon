package com.jemon.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun JemonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    typography: Typography = JemonTypography,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) JemonDarkColors else JemonLightColors
    val statusColors = if (darkTheme) JemonDarkStatusColors else JemonLightStatusColors

    CompositionLocalProvider(
        LocalSpacing provides Spacing(),
        LocalMotion provides Motion(),
        LocalStatusColors provides statusColors,
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = typography,
            shapes = JemonShapes,
            content = content,
        )
    }
}

/** Convenience accessor: `JemonTheme.spacing.md`. */
object JemonTheme {
    val spacing: Spacing
        @Composable
        get() = LocalSpacing.current

    val motion: Motion
        @Composable
        get() = LocalMotion.current

    val statusColors: StatusColors
        @Composable
        get() = LocalStatusColors.current
}
