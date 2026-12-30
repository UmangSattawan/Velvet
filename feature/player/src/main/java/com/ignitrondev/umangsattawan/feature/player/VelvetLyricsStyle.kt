/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.player

/**
 * Velvet Lyrics & Karaoke visual, timing, and motion tokens (VDS 2.2).
 */
internal object VelvetLyricsStyle {
    object TimingTokens {
        const val lineOffsetMs: Long = 120L
        const val richsyncOffsetMs: Long = 80L
        const val userScrollResumeSec: Float = 1.5f
    }

    object VisualTokens {
        const val baseFontSizeSp: Float = 24f
        const val lineHeightMultiplier: Float = 1.32f
        const val anchorRatio: Float = 0.44f
        const val dimAlpha: Float = 0.24f
    }

    object MotionTokens {
        const val activeScale: Float = 1.03f
        const val restScale: Float = 0.96f
        const val opacityTransitionSecs: Float = 0.26f
    }
}
