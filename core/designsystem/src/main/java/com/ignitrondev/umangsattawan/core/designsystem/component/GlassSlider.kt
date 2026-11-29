/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import kotlin.math.abs

/**
 * Apple Music–inspired elastic capsule seek slider.
 *
 * Uses a single unified pointer gesture loop (`awaitEachGesture`) with up-to-date callbacks so
 * tapping OR press-holding and dragging never fights another gesture recognizer or drops seeks.
 * While dragging, the track smoothly expands vertically for tactile precision.
 */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlassSlider(
        valueProvider = { value },
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        modifier = modifier,
        contentDescription = contentDescription,
    )
}

/**
 * Lambda-driven [GlassSlider] that defers reading playback progress until the Canvas draw phase,
 * eliminating recomposition storms across parent player containers while the seekbar ticks.
 */
@Composable
fun GlassSlider(
    valueProvider: () -> Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val colors = AuralisTheme.colors
    val haptics = LocalHapticFeedback.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    var dragging by remember { mutableStateOf(false) }

    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 10.dp else 5.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "sliderTrackHeight",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (dragging) 0.35f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "sliderGlow",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .semantics {
                contentDescription?.let { this.contentDescription = it }
                progressBarRangeInfo = ProgressBarRangeInfo(valueProvider().coerceIn(0f, 1f), 0f..1f)
                setProgress { target ->
                    currentOnValueChange(target.coerceIn(0f, 1f))
                    currentOnFinished()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    dragging = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    currentOnValueChange((down.position.x / width).coerceIn(0f, 1f))

                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId }
                            ?: event.changes.firstOrNull()
                            ?: break
                        pointerId = change.id
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (abs(change.positionChange().x) > 0.1f || abs(change.positionChange().y) > 0.1f) {
                            change.consume()
                            currentOnValueChange((change.position.x / width).coerceIn(0f, 1f))
                        }
                    }
                    dragging = false
                    currentOnFinished()
                }
            },
    ) {
        val clamped = valueProvider().coerceIn(0f, 1f)
        val barHeight = trackHeight.toPx()
        val corner = CornerRadius(barHeight / 2f, barHeight / 2f)
        val y = size.height / 2f - barHeight / 2f
        val barWidth = size.width
        val filledWidth = (barWidth * clamped).coerceIn(if (clamped > 0f) barHeight else 0f, barWidth)

        // Base translucent track
        drawRoundRect(
            color = colors.contentPrimary.copy(alpha = 0.22f),
            topLeft = Offset(0f, y),
            size = Size(barWidth, barHeight),
            cornerRadius = corner,
        )

        // Subtle luminous halo when actively scrubbing
        if (glowAlpha > 0.01f && filledWidth > 0f) {
            val haloPad = 4.dp.toPx()
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        colors.contentPrimary.copy(alpha = glowAlpha * 0.4f),
                        colors.contentPrimary.copy(alpha = glowAlpha),
                    ),
                    startX = 0f,
                    endX = filledWidth,
                ),
                topLeft = Offset(0f, y - haloPad / 2f),
                size = Size(filledWidth, barHeight + haloPad),
                cornerRadius = CornerRadius((barHeight + haloPad) / 2f),
            )
        }

        // Active filled progress bar
        if (filledWidth > 0f) {
            drawRoundRect(
                color = if (dragging) Color.White else colors.contentPrimary.copy(alpha = 0.92f),
                topLeft = Offset(0f, y),
                size = Size(filledWidth, barHeight),
                cornerRadius = corner,
            )
        }
    }
}
