/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.SettingsAnimations
import com.ignitrondev.umangsattawan.core.designsystem.theme.SettingsDimensions
import com.ignitrondev.umangsattawan.core.designsystem.theme.SheetMotionTokens

enum class VelvetSegmentPosition {
    Single,
    First,
    Middle,
    Last,
}

fun velvetSegmentAlphas(position: VelvetSegmentPosition): Pair<Float, Float> = when (position) {
    VelvetSegmentPosition.Single -> 0.20f to 0.04f
    VelvetSegmentPosition.First -> 0.20f to 0.08f
    VelvetSegmentPosition.Middle -> 0.08f to 0.08f
    VelvetSegmentPosition.Last -> 0.08f to 0.04f
}

fun segmentedPreferenceItemShape(position: VelvetSegmentPosition): Shape {
    val large = SettingsDimensions.SegmentedCornerLarge
    val small = SettingsDimensions.SegmentedCornerSmall
    return when (position) {
        VelvetSegmentPosition.Single -> RoundedCornerShape(large)
        VelvetSegmentPosition.First -> RoundedCornerShape(topStart = large, topEnd = large, bottomStart = small, bottomEnd = small)
        VelvetSegmentPosition.Middle -> RoundedCornerShape(small)
        VelvetSegmentPosition.Last -> RoundedCornerShape(topStart = small, topEnd = small, bottomStart = large, bottomEnd = large)
    }
}

fun segmentPositionFor(index: Int, count: Int): VelvetSegmentPosition = when {
    count <= 1 -> VelvetSegmentPosition.Single
    index == 0 -> VelvetSegmentPosition.First
    index == count - 1 -> VelvetSegmentPosition.Last
    else -> VelvetSegmentPosition.Middle
}

fun Modifier.velvetClickable(
    enabled: Boolean = true,
    pressedScale: Float = SettingsAnimations.PressScale,
    role: Role? = Role.Button,
    haptic: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = SettingsAnimations.pressSpring(),
        label = "velvetClickScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            role = role,
            onClick = {
                if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

@Composable
fun Modifier.velvetGlassCard(
    position: VelvetSegmentPosition = VelvetSegmentPosition.Single,
    selected: Boolean = false,
): Modifier {
    val colors = AuralisTheme.colors
    val shape = remember(position) { segmentedPreferenceItemShape(position) }
    val (topAlpha, bottomAlpha) = velvetSegmentAlphas(position)
    val tint = if (selected) {
        colors.contentPrimary.copy(alpha = 0.16f)
    } else if (colors.isDark) {
        Color(0xFF17171D).copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.82f)
    }
    val borderBrush = remember(colors.isDark, topAlpha, bottomAlpha, selected) {
        val base = if (colors.isDark) Color.White else Color.Black
        val boost = if (selected) 1.35f else 1f
        Brush.verticalGradient(
            listOf(
                base.copy(alpha = (topAlpha * boost).coerceAtMost(0.45f)),
                base.copy(alpha = (bottomAlpha * boost).coerceAtMost(0.28f)),
            ),
        )
    }
    return this
        .clip(shape)
        .background(tint, shape)
        .border(0.9.dp, borderBrush, shape)
}

fun Modifier.velvetSheetBackdropRecession(progressProvider: () -> Float): Modifier =
    this.graphicsLayer {
        val p = progressProvider().coerceIn(0f, 1f)
        val scale = 1f - SheetMotionTokens.BackdropRecessionDelta * p
        scaleX = scale
        scaleY = scale
        shape = RoundedCornerShape(SheetMotionTokens.BackdropMaxCornerRadius * p)
        clip = p > 0f
        compositingStrategy = if (p > 0f && p < 1f) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
