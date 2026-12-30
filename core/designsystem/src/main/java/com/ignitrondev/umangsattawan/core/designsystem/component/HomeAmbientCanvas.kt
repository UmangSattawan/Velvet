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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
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
    drawBaseBackground: Boolean = true,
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
                        phase = ((frameNs - startNs) / 1_000_000_000f) % 120f
                    }
                }
            }
        }
    }

    val visibleAccent = remember(accentColor) { accentColor.ensureVisibleAccent() }
    val containerModifier = if (drawBaseBackground) {
        modifier.fillMaxSize().background(colors.background)
    } else {
        modifier.fillMaxSize()
    }

    Box(modifier = containerModifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val glowRadius = maxOf(w * 0.96f, 360.dp.toPx())
            val topGlowScale = if (drawBaseBackground) 1f else 0.72f
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to visibleAccent.copy(alpha = 0.36f * topGlowScale),
                        0.36f to visibleAccent.copy(alpha = 0.18f * topGlowScale),
                        0.72f to visibleAccent.copy(alpha = 0.05f * topGlowScale),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset(w * 0.5f, -glowRadius * 0.16f),
                    radius = glowRadius,
                ),
            )

            when (preset) {
                HomeAmbientPreset.NONE -> Unit
                HomeAmbientPreset.AURORA_FIELD -> drawAuroraField(phase, visibleAccent, w, h)
                HomeAmbientPreset.PIXEL_SNOW -> drawPixelSnow(phase, Color.White, w, h)
                HomeAmbientPreset.AURORA_SNOW -> {
                    drawAuroraField(phase, visibleAccent, w, h)
                    drawPixelSnow(phase, Color.White, w, h)
                }
                HomeAmbientPreset.SIGNAL_FLOW -> drawSignalFlow(phase, visibleAccent, w, h)
                HomeAmbientPreset.DOT_GRID -> drawDotGrid(phase, visibleAccent, w, h)
            }
        }
    }
}

private fun Color.ensureVisibleAccent(): Color {
    val lum = 0.2126f * red + 0.7152f * green + 0.0722f * blue
    return when {
        alpha <= 0.05f -> Color(0xFFD8DEFF)
        lum < 0.28f -> lerp(this, Color.White, 0.45f).copy(alpha = 1f)
        else -> copy(alpha = 1f)
    }
}

private fun DrawScope.drawAuroraField(
    phase: Float,
    accent: Color,
    w: Float,
    h: Float,
) {
    val t = phase * 0.34f
    val yLimit = minOf(h * 0.74f, 620.dp.toPx())
    val secondary = lerp(accent, Color(0xFF8EC5FF), 0.38f)

    val c1 = Offset(w * (0.22f + 0.18f * sin(t)), yLimit * (0.34f + 0.14f * cos(t * 0.85f)))
    val r1 = w * 0.68f
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to accent.copy(alpha = 0.42f),
                0.5f to accent.copy(alpha = 0.18f),
                1.0f to Color.Transparent,
            ),
            center = c1,
            radius = r1,
        ),
        radius = r1,
        center = c1,
    )

    val c2 = Offset(w * (0.80f + 0.16f * cos(t * 0.92f)), yLimit * (0.30f + 0.16f * sin(t * 1.1f)))
    val r2 = w * 0.60f
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to secondary.copy(alpha = 0.34f),
                0.55f to secondary.copy(alpha = 0.14f),
                1.0f to Color.Transparent,
            ),
            center = c2,
            radius = r2,
        ),
        radius = r2,
        center = c2,
    )

    val c3 = Offset(w * (0.50f + 0.20f * sin(t * 0.65f + 1.4f)), yLimit * (0.62f + 0.10f * cos(t * 0.75f)))
    val r3 = w * 0.52f
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.18f),
                0.5f to accent.copy(alpha = 0.08f),
                1.0f to Color.Transparent,
            ),
            center = c3,
            radius = r3,
        ),
        radius = r3,
        center = c3,
    )
}

private fun DrawScope.drawPixelSnow(
    phase: Float,
    tint: Color,
    w: Float,
    h: Float,
) {
    val zoneH = h * 0.88f
    for (i in 0 until 44) {
        val seed = ((i * 197 + 37) % 1000) / 1000f
        val speed = 0.032f + (i % 6) * 0.011f
        val yFrac = (seed + phase * speed) % 1f
        val xFrac = ((i * 0.371f) % 1f) + sin(phase * 0.65f + i) * 0.028f
        val fade = (1f - yFrac * 0.85f).coerceIn(0f, 1f) * (0.34f + (i % 3) * 0.11f)
        val dotRadius = (1.25f + (i % 4) * 0.55f).dp.toPx()
        drawCircle(
            color = tint.copy(alpha = fade),
            radius = dotRadius,
            center = Offset(xFrac.coerceIn(0f, 1f) * w, yFrac * zoneH),
        )
    }
}

private fun DrawScope.drawSignalFlow(
    phase: Float,
    accent: Color,
    w: Float,
    h: Float,
) {
    val zoneH = minOf(h * 0.70f, 560.dp.toPx())
    val coreStroke = 1.75.dp.toPx()
    val glowStroke = 4.6.dp.toPx()
    val secondary = lerp(accent, Color.White, 0.32f)
    for (wave in 0 until 4) {
        val path = Path()
        val baseY = zoneH * (0.18f + wave * 0.21f)
        val amp = (16f + wave * 6.5f).dp.toPx()
        val freq = (1.25f + wave * 0.38f) * (2f * PI.toFloat() / w.coerceAtLeast(1f))
        val steps = 36
        for (s in 0..steps) {
            val x = (w / steps) * s
            val y = baseY + sin(x * freq + phase * (0.95f + wave * 0.22f) + wave * 1.1f) * amp
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val waveTint = if (wave % 2 == 0) accent else secondary
        val alpha = (0.38f - wave * 0.06f).coerceAtLeast(0.16f)
        drawPath(
            path = path,
            color = waveTint.copy(alpha = alpha * 0.35f),
            style = Stroke(width = glowStroke),
        )
        drawPath(
            path = path,
            color = waveTint.copy(alpha = alpha),
            style = Stroke(width = coreStroke),
        )
    }
}

private fun DrawScope.drawDotGrid(
    phase: Float,
    accent: Color,
    w: Float,
    h: Float,
) {
    val step = 24.dp.toPx()
    val maxY = minOf(h * 0.72f, 580.dp.toPx())
    val cols = (w / step).toInt().coerceAtMost(28)
    val rows = (maxY / step).toInt().coerceAtMost(28)
    val baseRadius = 1.65.dp.toPx()
    for (r in 0..rows) {
        val y = r * step + step * 0.5f
        val yFade = (1f - (y / maxY) * 0.88f).coerceIn(0f, 1f)
        for (c in 0..cols) {
            val x = c * step + step * 0.5f
            val pulse = 0.5f + 0.5f * sin(phase * 1.6f + c * 0.48f + r * 0.38f)
            val dotColor = if (pulse > 0.72f) lerp(accent, Color.White, 0.35f) else accent
            drawCircle(
                color = dotColor.copy(alpha = yFade * (0.14f + pulse * 0.34f)),
                radius = baseRadius * (0.85f + pulse * 0.65f),
                center = Offset(x, y),
            )
        }
    }
}
