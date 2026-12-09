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

enum class YumaSegmentPosition {
    Single,
    First,
    Middle,
    Last,
}

fun yumaSegmentAlphas(position: YumaSegmentPosition): Pair<Float, Float> = when (position) {
    YumaSegmentPosition.Single -> 0.20f to 0.04f
    YumaSegmentPosition.First -> 0.20f to 0.08f
    YumaSegmentPosition.Middle -> 0.08f to 0.08f
    YumaSegmentPosition.Last -> 0.08f to 0.04f
}

fun segmentedPreferenceItemShape(position: YumaSegmentPosition): Shape {
    val large = SettingsDimensions.SegmentedCornerLarge
    val small = SettingsDimensions.SegmentedCornerSmall
    return when (position) {
        YumaSegmentPosition.Single -> RoundedCornerShape(large)
        YumaSegmentPosition.First -> RoundedCornerShape(topStart = large, topEnd = large, bottomStart = small, bottomEnd = small)
        YumaSegmentPosition.Middle -> RoundedCornerShape(small)
        YumaSegmentPosition.Last -> RoundedCornerShape(topStart = small, topEnd = small, bottomStart = large, bottomEnd = large)
    }
}

fun segmentPositionFor(index: Int, count: Int): YumaSegmentPosition = when {
    count <= 1 -> YumaSegmentPosition.Single
    index == 0 -> YumaSegmentPosition.First
    index == count - 1 -> YumaSegmentPosition.Last
    else -> YumaSegmentPosition.Middle
}

fun Modifier.yumaClickable(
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
        label = "yumaClickScale",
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
fun Modifier.yumaGlassCard(
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
    selected: Boolean = false,
): Modifier {
    val colors = AuralisTheme.colors
    val shape = remember(position) { segmentedPreferenceItemShape(position) }
    val (topAlpha, bottomAlpha) = yumaSegmentAlphas(position)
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

fun Modifier.yumaSheetBackdropRecession(progressProvider: () -> Float): Modifier =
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
