/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.HomeAmbientPreset
import com.ignitrondev.umangsattawan.core.designsystem.theme.LocalDisableAnimations
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeAmbientBackground(
    preset: HomeAmbientPreset,
    accentColor: Color,
    modifier: Modifier = Modifier,
    isObscured: Boolean = false,
) {
    val colors = AuralisTheme.colors
    val disabledAnim = LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion
    val lifecycleOwner = LocalLifecycleOwner.current

    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(preset, disabledAnim, isObscured, lifecycleOwner) {
        if (preset == HomeAmbientPreset.NONE || disabledAnim || isObscured) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var startNs = 0L
            var lastTickNs = 0L
            while (true) {
                withFrameNanos { frameNs ->
                    if (startNs == 0L) {
                        startNs = frameNs
                        lastTickNs = frameNs
                    }
                    if (frameNs - lastTickNs >= 33_333_333L) {
                        lastTickNs = frameNs
                        phase = ((frameNs - startNs) / 1_000_000_000f) % 60f
                    }
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(colors.background)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val glowRadius = maxOf(w * 0.92f, 340.dp.toPx())
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to accentColor.copy(alpha = 0.38f),
                        0.34f to accentColor.copy(alpha = 0.20f),
                        0.70f to accentColor.copy(alpha = 0.06f),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset(w * 0.5f, -glowRadius * 0.18f),
                    radius = glowRadius,
                ),
            )

            when (preset) {
                HomeAmbientPreset.NONE -> Unit
                HomeAmbientPreset.AURORA_FIELD -> drawAuroraField(phase, accentColor, w, h)
                HomeAmbientPreset.PIXEL_SNOW -> drawPixelSnow(phase, Color.White, w, h)
                HomeAmbientPreset.AURORA_SNOW -> {
                    drawAuroraField(phase, accentColor, w, h)
                    drawPixelSnow(phase, Color.White, w, h)
                }
                HomeAmbientPreset.SIGNAL_FLOW -> drawSignalFlow(phase, accentColor, w, h)
                HomeAmbientPreset.DOT_GRID -> drawDotGrid(phase, accentColor, w, h)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAuroraField(
    phase: Float,
    accent: Color,
    w: Float,
    h: Float,
) {
    val t = phase * 0.22f
    val yLimit = minOf(h * 0.52f, 440.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(w * (0.24f + 0.16f * sin(t)), yLimit * (0.36f + 0.12f * cos(t * 0.8f))),
            radius = w * 0.58f,
        ),
        radius = w * 0.58f,
        center = Offset(w * (0.24f + 0.16f * sin(t)), yLimit * (0.36f + 0.12f * cos(t * 0.8f))),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
            center = Offset(w * (0.78f + 0.14f * cos(t * 0.9f)), yLimit * (0.28f + 0.14f * sin(t * 1.1f))),
            radius = w * 0.48f,
        ),
        radius = w * 0.48f,
        center = Offset(w * (0.78f + 0.14f * cos(t * 0.9f)), yLimit * (0.28f + 0.14f * sin(t * 1.1f))),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPixelSnow(
    phase: Float,
    tint: Color,
    w: Float,
    h: Float,
) {
    val zoneH = minOf(h * 0.58f, 480.dp.toPx())
    for (i in 0 until 28) {
        val seed = (i * 197 + 37) % 1000 / 1000f
        val speed = 0.035f + (i % 5) * 0.012f
        val yFrac = (seed + phase * speed) % 1f
        val xFrac = ((i * 0.371f) % 1f) + sin(phase * 0.6f + i) * 0.025f
        val fade = (1f - yFrac).coerceIn(0f, 1f) * 0.28f
        val dotRadius = (1.1f + (i % 3) * 0.6f).dp.toPx()
        drawCircle(
            color = tint.copy(alpha = fade),
            radius = dotRadius,
            center = Offset(xFrac * w, yFrac * zoneH),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSignalFlow(
    phase: Float,
    accent: Color,
    w: Float,
    h: Float,
) {
    val zoneH = minOf(h * 0.42f, 360.dp.toPx())
    val strokeW = 1.25.dp.toPx()
    for (wave in 0 until 3) {
        val path = Path()
        val baseY = zoneH * (0.26f + wave * 0.20f)
        val amp = (14f + wave * 6f).dp.toPx()
        val freq = (1.4f + wave * 0.45f) * (2f * PI.toFloat() / w.coerceAtLeast(1f))
        val steps = 28
        for (s in 0..steps) {
            val x = (w / steps) * s
            val y = baseY + sin(x * freq + phase * (0.9f + wave * 0.25f) + wave) * amp
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = accent.copy(alpha = 0.14f - wave * 0.03f),
            style = Stroke(width = strokeW),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDotGrid(
    phase: Float,
    accent: Color,
    w: Float,
    h: Float,
) {
    val step = 28.dp.toPx()
    val maxY = minOf(h * 0.40f, 320.dp.toPx())
    val cols = (w / step).toInt().coerceAtMost(24)
    val rows = (maxY / step).toInt().coerceAtMost(14)
    val baseRadius = 1.3.dp.toPx()
    for (r in 0..rows) {
        val y = r * step + step * 0.5f
        val yFade = (1f - y / maxY).coerceIn(0f, 1f)
        for (c in 0..cols) {
            val x = c * step + step * 0.5f
            val pulse = 0.5f + 0.5f * sin(phase * 1.4f + c * 0.45f + r * 0.35f)
            drawCircle(
                color = accent.copy(alpha = yFade * (0.06f + pulse * 0.12f)),
                radius = baseRadius * (0.85f + pulse * 0.4f),
                center = Offset(x, y),
            )
        }
    }
}
