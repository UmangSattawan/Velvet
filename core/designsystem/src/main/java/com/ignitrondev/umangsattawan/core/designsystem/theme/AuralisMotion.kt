/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.core.designsystem.theme

import android.provider.Settings
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Every spring, duration and easing in Auralis (spec section 8.3). Feature modules take their
 * animation specs from here and never use magic numbers.
 *
 * When [reducedMotion] is on (the system "Remove animations" setting), movement is replaced by
 * an instant change and visibility changes become short fades.
 */
@Immutable
class AuralisMotion(val reducedMotion: Boolean) {

    /** Default iOS-style fluid spring for UI movement, sheets, and selection changes. */
    fun <T> standard(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 420f)

    /** Expressive fluid spring for large hero moves like Now Playing and cover morphs. */
    fun <T> emphasized(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.74f, stiffness = 320f)

    /** Tactile Apple press feedback: crisp squish down with elastic rebound on release. */
    fun <T> press(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.56f, stiffness = 760f)

    /** Short tween for color and opacity changes. Snaps immediately when reduced motion is enabled. */
    fun <T> fade(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = DURATION_SHORT_MS)

    /** Fade used to show elements. Instant when reduced motion is enabled. */
    val enter: EnterTransition
        get() = if (reducedMotion) EnterTransition.None else fadeIn(tween(DURATION_MEDIUM_MS))

    /** Fade used to hide elements. Instant when reduced motion is enabled. */
    val exit: ExitTransition
        get() = if (reducedMotion) ExitTransition.None else fadeOut(tween(DURATION_SHORT_MS))

    /**
     * How an element shared between two layouts moves and resizes (mini player <-> Now Playing).
     * Fluid iOS elastic cushion spring with zero mechanical stop.
     */
    val sharedBounds: BoundsTransform
        get() = BoundsTransform { _, _ ->
            if (reducedMotion) snap() else spring(dampingRatio = 0.84f, stiffness = 430f)
        }

    /** Content that appears once a larger transition has settled, such as Now Playing's controls. */
    val reveal: EnterTransition
        get() = if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(tween(DURATION_MEDIUM_MS, delayMillis = 65)) +
                slideInVertically(spring(dampingRatio = 0.78f, stiffness = 400f)) { it / REVEAL_OFFSET_DIVISOR }
        }

    /** The reverse of [reveal]: gone quickly, before the larger transition runs back. */
    val conceal: ExitTransition
        get() = if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(tween(DURATION_SHORT_MS)) +
                slideOutVertically(tween(DURATION_SHORT_MS)) { it / REVEAL_OFFSET_DIVISOR }
        }

    /** Floating chrome (the navigation bar) leaving or returning along the bottom edge. */
    val chromeEnter: EnterTransition
        get() = if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(tween(DURATION_MEDIUM_MS)) + slideInVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) { it }
        }

    val chromeExit: ExitTransition
        get() = if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(tween(DURATION_SHORT_MS)) + slideOutVertically(spring(dampingRatio = 0.88f, stiffness = 480f)) { it }
        }

    /** Scale a pressed control shrinks to before springing back. */
    val pressedScale: Float get() = if (reducedMotion) 1f else PRESSED_SCALE

    companion object {
        const val DURATION_SHORT_MS = 115
        const val DURATION_MEDIUM_MS = 220
        const val DURATION_LONG_MS = 340
        private const val PRESSED_SCALE = 0.945f
        private const val REVEAL_OFFSET_DIVISOR = 6
    }
}

/** Reads the system animator duration scale. 0 means the user turned animations off. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

internal val LocalAuralisMotion = staticCompositionLocalOf { AuralisMotion(reducedMotion = false) }
