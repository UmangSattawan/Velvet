/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.SpaceGrotesk

private val BarHeight = 62.dp
private val BarMaxWidth = 420.dp
private val BarInnerPadding = 6.dp
private val DockOuterRadius = 24.dp
private val DockInnerRadius = 18.dp
private val ActiveIconSize = 20.dp
private val InactiveIconSize = 22.dp
private val BadgeSize = 7.dp
private val BadgeOffset = 2.dp

private val DockShape = RoundedCornerShape(DockOuterRadius)
private val ConcentricPillShape = RoundedCornerShape(DockInnerRadius)

/**
 * Space the floating chrome (navigation bar, and later the mini player) covers at the bottom of
 * the window, including the system navigation inset. Scrolling screens add it to their bottom
 * content padding so their last item ends above the glass while content still scrolls under it.
 */
val LocalBottomChromePadding = compositionLocalOf { 0.dp }

/**
 * Velvet Sculpted Expanding Dock: an architectural squircle floating glass dock where the active
 * destination expands smoothly into a concentric high-contrast pill with icon + label while
 * inactive destinations remain crisp, minimalist icons.
 */
@Composable
fun GlassNavigationBar(
    selectedIndex: Int = 0,
    itemCount: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    // Keep parameters for source compatibility with callers; expansion is driven per-item.
    @Suppress("UNUSED_VARIABLE")
    val unusedSelection = selectedIndex + itemCount

    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val rimBrush = remember(colors.isDark, colors.edgeLight, colors.borderGlassFloating) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to colors.edgeLight.copy(alpha = if (colors.isDark) 0.44f else 0.72f),
                0.35f to colors.borderGlassFloating.copy(alpha = if (colors.isDark) 0.24f else 0.30f),
                1.0f to colors.borderSubtle.copy(alpha = if (colors.isDark) 0.14f else 0.18f),
            ),
        )
    }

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
                    elevation = 16.dp,
                    shape = DockShape,
                    ambientColor = Color.Black.copy(alpha = 0.58f),
                    spotColor = Color.Black.copy(alpha = 0.72f),
                )
                .testTag("velvet_bottom_dock"),
            shape = DockShape,
            style = GlassStyle.Floating,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        color = colors.background.copy(alpha = if (colors.isDark) 0.34f else 0.16f),
                        shape = DockShape,
                    )
                    .border(width = 0.85.dp, brush = rimBrush, shape = DockShape)
                    .padding(BarInnerPadding),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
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
 * One destination inside Velvet's expanding dock.
 * - Selected: expands horizontally via spring physics into a luminous concentric pill with
 *   high-contrast icon + Space Grotesk label side-by-side.
 * - Unselected: stays a compact minimalist icon slot (>= 48dp touch target) with full TalkBack
 *   semantics so the bar stays uncluttered and unmistakably Velvet.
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
    val motion = AuralisTheme.motion
    val interactionSource = remember { MutableInteractionSource() }

    val layoutSpring = remember(motion.reducedMotion) {
        if (motion.reducedMotion) snap<Float>()
        else spring(dampingRatio = 0.78f, stiffness = 460f)
    }
    val itemWeight by animateFloatAsState(
        targetValue = if (selected) 1.88f else 1.0f,
        animationSpec = layoutSpring,
        label = "velvetDockWeight",
    )
    val iconScaleState = animateFloatAsState(
        targetValue = if (selected) 1.0f else 0.96f,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "velvetDockIconScale",
    )
    val activePillAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 520f),
        label = "velvetDockPillAlpha",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) colors.background else colors.contentSecondary.copy(alpha = 0.80f),
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "velvetDockIconTint",
    )
    val activePillBrush = remember(colors.isDark, colors.contentPrimary) {
        if (colors.isDark) {
            Brush.verticalGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFEBEBF2)),
            )
        } else {
            Brush.verticalGradient(
                listOf(Color(0xFF1A1A20), Color(0xFF0B0B0E)),
            )
        }
    }

    Box(
        modifier = modifier
            .weight(itemWeight)
            .fillMaxHeight()
            .pressScale(interactionSource)
            .clip(ConcentricPillShape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                contentDescription = label
                if (badge != null) stateDescription = badge
            }
            .testTag("nav_item_${label.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        // Concentric luminous pill backing for the active destination.
        if (activePillAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = activePillAlpha }
                    .shadow(
                        elevation = if (selected) 4.dp else 0.dp,
                        shape = ConcentricPillShape,
                        ambientColor = Color.Black.copy(alpha = 0.30f),
                        spotColor = Color.Black.copy(alpha = 0.42f),
                    )
                    .background(brush = activePillBrush, shape = ConcentricPillShape),
            )
        }

        Row(
            modifier = Modifier.padding(horizontal = if (selected) 12.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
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
                    tint = iconTint,
                    modifier = Modifier.size(if (selected) ActiveIconSize else InactiveIconSize),
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = BadgeOffset, y = -BadgeOffset)
                            .size(BadgeSize)
                            .background(
                                color = if (selected) colors.background else colors.contentPrimary,
                                shape = CircleShape,
                            ),
                    )
                }
            }

            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(
                    animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 500f),
                ) + expandHorizontally(
                    expandFrom = Alignment.Start,
                    animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 460f),
                ),
                exit = fadeOut(
                    animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.90f, stiffness = 620f),
                ) + shrinkHorizontally(
                    shrinkTowards = Alignment.Start,
                    animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 560f),
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = label,
                        style = AuralisTheme.typography.labelSmall.copy(
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            letterSpacing = (-0.01).em,
                        ),
                        color = colors.background,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
