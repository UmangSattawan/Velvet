/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import kotlin.math.PI
import kotlin.math.sin

/**
 * Custom Velvet orbital wave loader shown during audio buffering.
 * Runs purely in the GPU draw phase without recomposing parent controls.
 */
@Composable
fun VelvetOrbitalLoader(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    color: Color = AuralisTheme.colors.contentPrimary,
    showBars: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "velvetBuffer")
    val rotationState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbitalSpin",
    )
    val wavePhaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "equalizerWave",
    )
    val haloColor = androidx.compose.runtime.remember(color) { color.copy(alpha = 0.18f) }
    val sweepBrush = androidx.compose.runtime.remember(color) {
        Brush.sweepGradient(
            0f to Color.Transparent,
            0.35f to color.copy(alpha = 0.35f),
            0.85f to color,
            1f to Color.Transparent,
        )
    }

    Canvas(modifier = modifier.size(size)) {
        val stroke = (this.size.minDimension * if (showBars) 0.065f else 0.095f).coerceAtLeast(2.4.dp.toPx())
        val inset = stroke / 2f + 1.dp.toPx()
        val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)

        // Subtle outer halo track
        drawOval(
            color = haloColor,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke),
        )

        // Primary luminous sweeping arc
        rotate(degrees = rotationState.value) {
            drawArc(
                brush = sweepBrush,
                startAngle = 0f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }

        if (showBars) {
            // Three harmonic liquid-wave bars inside the orbit
            val barWidth = (this.size.minDimension * 0.065f).coerceAtLeast(2.4.dp.toPx())
            val barGap = barWidth * 1.45f
            val maxBarHeight = this.size.minDimension * 0.34f
            val minBarHeight = this.size.minDimension * 0.12f
            val centerX = this.size.width / 2f
            val centerY = this.size.height / 2f
            for (i in -1..1) {
                val phaseOffset = i * 1.15f
                val factor = (sin(wavePhaseState.value + phaseOffset) + 1f) / 2f
                val h = minBarHeight + (maxBarHeight - minBarHeight) * factor
                val x = centerX + i * barGap
                drawLine(
                    color = color.copy(alpha = 0.7f + 0.3f * factor),
                    start = Offset(x, centerY - h / 2f),
                    end = Offset(x, centerY + h / 2f),
                    strokeWidth = barWidth,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
