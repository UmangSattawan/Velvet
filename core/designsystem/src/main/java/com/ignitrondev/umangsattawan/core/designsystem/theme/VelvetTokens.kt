/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/** Global CompositionLocal controlling motion reduction across all VDS 2.2 springs & shaders. */
val LocalDisableAnimations = staticCompositionLocalOf { false }

/** VDS 2.2 Segmented Glass settings geometry tokens. */
object SettingsDimensions {
    val HorizontalPadding = 16.dp
    val SectionSpacing = 12.dp
    val SegmentGap = 1.5.dp
    val SegmentedCornerLarge = 22.dp
    val SegmentedCornerSmall = 5.dp
    val SegmentedItemMinHeight = 62.dp
    val SegmentedIconBoxSize = 46.dp
    val DialogCornerRadius = 28.dp
}

/** VDS 2.2 tactile press and motion constants. */
object SettingsAnimations {
    const val PressScale = 0.965f

    @Composable
    fun pressSpring(): FiniteAnimationSpec<Float> =
        if (LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = 0.62f, stiffness = 560f)
        }
}

/** VDS 2.2 unified spring physics palette. */
object VelvetMotion {
    fun <T> snappySpring(disabled: Boolean = false): FiniteAnimationSpec<T> =
        if (disabled) snap() else spring(dampingRatio = 0.78f, stiffness = 440f)

    fun <T> gooSpring(disabled: Boolean = false): FiniteAnimationSpec<T> =
        if (disabled) snap() else spring(dampingRatio = 0.56f, stiffness = 240f)

    fun <T> morphSpring(disabled: Boolean = false): FiniteAnimationSpec<T> =
        if (disabled) snap() else spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
}

/** VDS 2.2 Sheet Backdrop Recession tokens (92% scale + 28dp rounded corners). */
object SheetMotionTokens {
    const val BackdropRecessionDelta = 0.08f
    val BackdropMaxCornerRadius = 28.dp
}
