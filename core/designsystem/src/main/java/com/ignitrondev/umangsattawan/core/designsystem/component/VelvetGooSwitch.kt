/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.LocalDisableAnimations
import com.ignitrondev.umangsattawan.core.designsystem.theme.VelvetMotion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun VelvetGooSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = AuralisTheme.colors
    val disabledAnim = LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    val target = if (checked) 1f else 0f
    val leadFraction by animateFloatAsState(
        targetValue = target,
        animationSpec = VelvetMotion.snappySpring(disabledAnim),
        label = "gooSwitchLead",
    )
    val trailFraction by animateFloatAsState(
        targetValue = target,
        animationSpec = if (disabledAnim) snap() else spring(dampingRatio = 0.48f, stiffness = 175f),
        label = "gooSwitchTrail",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            colors.contentPrimary.copy(alpha = if (enabled) 0.96f else 0.45f)
        } else {
            colors.contentPrimary.copy(alpha = if (enabled) 0.14f else 0.08f)
        },
        animationSpec = VelvetMotion.snappySpring(disabledAnim),
        label = "gooSwitchTrack",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) {
            colors.contentPrimary.copy(alpha = 0.85f)
        } else {
            colors.contentPrimary.copy(alpha = 0.24f)
        },
        animationSpec = VelvetMotion.snappySpring(disabledAnim),
        label = "gooSwitchBorder",
    )
    val thumbColor = if (checked) colors.background else colors.contentPrimary.copy(alpha = 0.86f)
    val ledColor = if (checked) Color(0xFF4ADE80) else colors.contentTertiary.copy(alpha = 0.55f)

    Canvas(
        modifier = modifier
            .size(width = 50.dp, height = 28.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { next ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(next)
                },
            ),
    ) {
        val h = size.height
        val w = size.width
        val corner = CornerRadius(h / 2f, h / 2f)

        drawRoundRect(color = trackColor, size = size, cornerRadius = corner)
        drawRoundRect(color = borderColor, size = size, cornerRadius = corner, style = Stroke(width = 1.dp.toPx()))

        val pad = 3.5.dp.toPx()
        val baseRadius = (h - pad * 2f) / 2f
        val minCenterX = pad + baseRadius
        val maxCenterX = w - pad - baseRadius
        val span = (maxCenterX - minCenterX).coerceAtLeast(1f)

        val leadX = minCenterX + span * leadFraction.coerceIn(0f, 1f)
        val trailX = minCenterX + span * trailFraction.coerceIn(0f, 1f)
        val leftX = min(leadX, trailX)
        val rightX = max(leadX, trailX)
        val stretch = abs(rightX - leftX)
        val squeezeY = (baseRadius * (1f - (stretch / span) * 0.16f)).coerceAtLeast(baseRadius * 0.78f)
        val cy = h / 2f

        val gooPath = Path().apply {
            addOval(Rect(leftX - baseRadius, cy - squeezeY, leftX + baseRadius, cy + squeezeY))
            if (stretch > 0.5f) {
                addOval(Rect(rightX - baseRadius, cy - squeezeY, rightX + baseRadius, cy + squeezeY))
                val waistY = squeezeY * (1f - (stretch / span) * 0.24f)
                val midX = (leftX + rightX) / 2f
                moveTo(leftX, cy - squeezeY)
                quadraticTo(midX, cy - waistY, rightX, cy - squeezeY)
                lineTo(rightX, cy + squeezeY)
                quadraticTo(midX, cy + waistY, leftX, cy + squeezeY)
                close()
            }
        }
        drawPath(path = gooPath, color = thumbColor)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = if (checked) 0.24f else 0.42f), Color.Transparent),
                center = Offset(leadX - baseRadius * 0.25f, cy - baseRadius * 0.25f),
                radius = baseRadius * 0.9f,
            ),
            radius = baseRadius * 0.9f,
            center = Offset(leadX, cy),
        )

        drawCircle(
            color = ledColor,
            radius = 2.1.dp.toPx(),
            center = Offset(leadX, cy),
        )
    }
}
