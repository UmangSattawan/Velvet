/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val BarHeight = 64.dp
private val BarMaxWidth = 480.dp
private val BarInnerPadding = 6.dp
private val ItemIconSize = 22.dp
private val BadgeSize = 8.dp
private val BadgeOffset = 2.dp

/**
 * Space the floating chrome (navigation bar, and later the mini player) covers at the bottom of
 * the window, including the system navigation inset. Scrolling screens add it to their bottom
 * content padding so their last item ends above the glass while content still scrolls under it.
 */
val LocalBottomChromePadding = compositionLocalOf { 0.dp }

/**
 * Floating capsule navigation bar with an elastic stretching glass indicator pill that glides
 * smoothly between tabs purely in the layout & draw phases (zero recompositions per frame).
 */
@Composable
fun GlassNavigationBar(
    selectedIndex: Int = 0,
    itemCount: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val motion = AuralisTheme.motion
    val shape = AuralisTheme.shapes.capsule
    val safeCount = itemCount.coerceAtLeast(1)
    val clampedIndex = selectedIndex.coerceIn(0, safeCount - 1).toFloat()

    // Dual-spring elastic stretch: read exclusively inside layout & graphicsLayer lambdas so
    // switching tabs never recomposes GlassNavigationBar or its destination items.
    val fastSpring = remember(motion.reducedMotion) {
        if (motion.reducedMotion) snap<Float>()
        else spring(dampingRatio = 0.74f, stiffness = 580f)
    }
    val slowSpring = remember(motion.reducedMotion) {
        if (motion.reducedMotion) snap<Float>()
        else spring(dampingRatio = 0.78f, stiffness = 280f)
    }
    val leadPosState = animateFloatAsState(targetValue = clampedIndex, animationSpec = fastSpring, label = "navPillLead")
    val trailPosState = animateFloatAsState(targetValue = clampedIndex, animationSpec = slowSpring, label = "navPillTrail")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = spacing.lg)
            .padding(bottom = spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier
                .widthIn(max = BarMaxWidth)
                .fillMaxWidth()
                .height(BarHeight)
                .shadow(
                    elevation = 14.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.55f),
                    spotColor = Color.Black.copy(alpha = 0.65f),
                ),
            shape = shape,
            style = GlassStyle.Floating,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AuralisTheme.colors.background.copy(alpha = 0.24f), shape)
                    .padding(BarInnerPadding),
            ) {
                if (itemCount > 0) {
                    GlassIndicator(
                        alpha = { 1f },
                        shape = shape,
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val totalWidthPx = constraints.maxWidth.toFloat()
                                val gapPx = BarInnerPadding.toPx()
                                val slotWidthPx = ((totalWidthPx - gapPx * (itemCount - 1)) / itemCount).coerceAtLeast(1f)
                                val stridePx = slotWidthPx + gapPx

                                val lead = leadPosState.value
                                val trail = trailPosState.value
                                val startSlot = min(lead, trail)
                                val endSlot = max(lead, trail)

                                val pillLeftPx = (startSlot * stridePx).roundToInt()
                                val pillWidthPx = ((endSlot - startSlot) * stridePx + slotWidthPx)
                                    .roundToInt()
                                    .coerceIn(1, constraints.maxWidth.coerceAtLeast(1))
                                val placeable = measurable.measure(
                                    Constraints.fixed(pillWidthPx, constraints.maxHeight.coerceAtLeast(0)),
                                )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.placeRelative(pillLeftPx, 0)
                                }
                            }
                            .graphicsLayer {
                                val stretchFactor = (abs(leadPosState.value - trailPosState.value) * 0.14f).coerceAtMost(0.22f)
                                scaleY = 1f - stretchFactor * 0.35f
                            },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(BarInnerPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

/** Height [GlassNavigationBar] covers above the system navigation inset, margins included. */
@Composable
private fun glassNavigationBarHeight(): Dp = BarHeight + AuralisTheme.spacing.md

/** Total bottom padding for content under [GlassNavigationBar], system inset included. */
@Composable
fun glassNavigationBarPadding(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + glassNavigationBarHeight()

/**
 * One destination in [GlassNavigationBar]. Active selection is shown by the shared elastic
 * indicator pill in [GlassNavigationBar] plus crisp GPU-only icon bounce and heavier typography.
 */
@Composable
fun RowScope.GlassNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val colors = AuralisTheme.colors
    val shape = AuralisTheme.shapes.capsule
    val interactionSource = remember { MutableInteractionSource() }
    val iconScaleState = animateFloatAsState(
        targetValue = if (selected) 1.08f else 0.96f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 540f),
        label = "navIconScale",
    )
    val contentColor = if (selected) colors.contentPrimary else colors.contentSecondary

    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .pressScale(interactionSource),
    ) {
        Column(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick,
                )
                .then(if (badge != null) Modifier.semantics { stateDescription = badge } else Modifier)
                .padding(horizontal = AuralisTheme.spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val s = iconScaleState.value
                    scaleX = s
                    scaleY = s
                },
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(ItemIconSize),
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = BadgeOffset, y = -BadgeOffset)
                            .size(BadgeSize)
                            .background(colors.contentPrimary, CircleShape),
                    )
                }
            }
            Text(
                text = label,
                style = AuralisTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
