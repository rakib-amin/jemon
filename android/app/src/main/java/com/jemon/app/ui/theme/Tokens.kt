package com.jemon.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing tokens used across the app. Composed values only — no magic dp at call sites. */
@Immutable
data class Spacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val xxl: Dp = 48.dp,
)

/** Motion tokens. Use these instead of literal millis or easings at call sites. */
@Immutable
data class Motion(
    val forwardPushMs: Int = 300,
    val backPopMs: Int = 220,
    val searchExpandMs: Int = 200,
    val rowStaggerBaseMs: Int = 180,
    val rowStaggerStepMs: Int = 24,
    val uploadCrossfadeMs: Int = 250,
    val chipAppearMs: Int = 160,
    val fabHideMs: Int = 180,
    val reducedMs: Int = 100,
    val standardEasing: Easing = FastOutSlowInEasing,
    val incomingEasing: Easing = LinearOutSlowInEasing,
    val outgoingEasing: Easing = FastOutLinearInEasing,
    val emphasizedEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f),
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }
val LocalMotion = staticCompositionLocalOf { Motion() }

val LocalStatusColors = compositionLocalOf { JemonDarkStatusColors }
