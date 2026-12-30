/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import com.ignitrondev.umangsattawan.core.designsystem.theme.LocalDisableAnimations
import com.ignitrondev.umangsattawan.core.designsystem.theme.VelvetMotion
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

@Composable
fun VelvetElasticSlider(
    valueProvider: () -> Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    accentColor: Color? = null,
) {
    val colors = AuralisTheme.colors
    val disabledAnim = LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion
    val haptics = LocalHapticFeedback.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)

    var dragging by remember { mutableStateOf(false) }
    var overscrollRaw by remember { mutableFloatStateOf(0f) }
    var particleClock by remember { mutableLongStateOf(0L) }

    val overscrollAnimated by animateFloatAsState(
        targetValue = if (dragging) overscrollRaw else 0f,
        animationSpec = VelvetMotion.gooSpring(disabledAnim),
        label = "elasticOverscroll",
    )
    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 8.dp else 5.dp,
        animationSpec = VelvetMotion.snappySpring(disabledAnim),
        label = "elasticTrackHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (dragging) 7.5.dp else 5.5.dp,
        animationSpec = VelvetMotion.snappySpring(disabledAnim),
        label = "elasticThumbRadius",
    )

    LaunchedEffect(dragging, disabledAnim) {
        if (!dragging || disabledAnim) return@LaunchedEffect
        while (true) {
            withFrameNanos { frame -> particleClock = frame / 1_000_000L }
        }
    }

    val activeColor = accentColor ?: colors.contentPrimary

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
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
                    overscrollRaw = 0f
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    var lastFraction = (down.position.x / width).coerceIn(0f, 1f)
                    var crossedMid = abs(lastFraction - 0.5f) < 0.015f
                    var hitEdge = lastFraction <= 0.001f || lastFraction >= 0.999f
                    currentOnValueChange(lastFraction)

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
                            val rawX = change.position.x
                            val next = (rawX / width).coerceIn(0f, 1f)
                            overscrollRaw = when {
                                rawX < 0f -> (rawX / width).coerceIn(-0.4f, 0f)
                                rawX > width -> ((rawX - width) / width).coerceIn(0f, 0.4f)
                                else -> 0f
                            }
                            val nowMid = (lastFraction < 0.5f && next >= 0.5f) || (lastFraction > 0.5f && next <= 0.5f)
                            val nowEdge = next <= 0.001f || next >= 0.999f
                            if ((nowMid && !crossedMid) || (nowEdge && !hitEdge)) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            crossedMid = abs(next - 0.5f) < 0.025f
                            hitEdge = nowEdge
                            lastFraction = next
                            currentOnValueChange(next)
                        }
                    }
                    dragging = false
                    overscrollRaw = 0f
                    currentOnFinished()
                }
            },
    ) {
        val clamped = valueProvider().coerceIn(0f, 1f)
        val maxStretchPx = 12.dp.toPx()
        val rubberPx = tanh((overscrollAnimated * 4.5f).toDouble()).toFloat() * maxStretchPx

        val baseHeight = trackHeight.toPx()
        val stretchedHeight = (baseHeight * (1f - abs(rubberPx) / (maxStretchPx * 3.8f))).coerceAtLeast(3.dp.toPx())
        val corner = CornerRadius(stretchedHeight / 2f, stretchedHeight / 2f)
        val y = size.height / 2f - stretchedHeight / 2f

        val startX = if (rubberPx < 0f) rubberPx else 0f
        val barWidth = (size.width + abs(rubberPx)).coerceAtLeast(1f)
        val filledWidth = (barWidth * clamped).coerceIn(0f, barWidth)
        val thumbX = (startX + filledWidth).coerceIn(startX, startX + barWidth)
        val centerY = size.height / 2f

        drawRoundRect(
            color = colors.contentPrimary.copy(alpha = 0.22f),
            topLeft = Offset(startX, y),
            size = Size(barWidth, stretchedHeight),
            cornerRadius = corner,
        )

        if (dragging && filledWidth > 0f) {
            val haloPad = 4.dp.toPx()
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(activeColor.copy(alpha = 0.16f), activeColor.copy(alpha = 0.42f)),
                    startX = startX,
                    endX = thumbX,
                ),
                topLeft = Offset(startX, y - haloPad / 2f),
                size = Size(filledWidth, stretchedHeight + haloPad),
                cornerRadius = CornerRadius((stretchedHeight + haloPad) / 2f),
            )
        }

        if (filledWidth > 0f) {
            drawRoundRect(
                color = if (dragging) Color.White else activeColor.copy(alpha = 0.94f),
                topLeft = Offset(startX, y),
                size = Size(filledWidth, stretchedHeight),
                cornerRadius = corner,
            )
        }

        if (dragging && !disabledAnim) {
            val t = (particleClock % 4_000L) / 1_000f
            val orbitMax = 16.dp.toPx()
            for (i in 0 until STARDUST_COUNT) {
                val seed = i * 0.3926991f
                val phase = (t * 1.4f + i * 0.19f) % 1f
                val dist = thumbRadius.toPx() + phase * orbitMax
                val angle = seed + sin(t + i) * 0.35f
                val px = thumbX + cos(angle) * dist
                val py = centerY + sin(angle) * dist * 0.65f
                val alpha = ((1f - phase) * 0.65f).coerceIn(0f, 0.65f)
                val radius = (1.1f + (1f - phase) * 1.3f).dp.toPx()
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(px, py),
                )
            }
        }

        drawCircle(
            color = Color.White,
            radius = thumbRadius.toPx(),
            center = Offset(thumbX, centerY),
        )
    }
}

private const val STARDUST_COUNT = 16
