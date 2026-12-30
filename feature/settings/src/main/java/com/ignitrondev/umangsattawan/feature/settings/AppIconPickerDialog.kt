/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassFill
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassPrismBorder
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.VelvetAppIcon

/**
 * Floating Apple Liquid Glass App Icon Picker Dialog.
 * While visible, the parent [SettingsScreen] blurs its full backdrop smoothly behind this dialog.
 */
@Composable
internal fun AppIconPickerDialog(
    selectedIcon: VelvetAppIcon,
    onSelect: (VelvetAppIcon) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val cardShape = remember { RoundedCornerShape(28.dp) }
    val rows = remember { VelvetAppIcon.entries.chunked(3) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = spacing.lg),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                    scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)),
                exit = fadeOut(spring(stiffness = Spring.StiffnessHigh)) +
                    scaleOut(targetScale = 0.92f),
            ) {
                GlassSurface(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .testTag("app_icon_picker_dialog")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    shape = cardShape,
                    style = GlassStyle.Floating,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkLiquidGlassFill)
                            .padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "App Icon",
                                    style = AuralisTheme.typography.sectionTitle.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp,
                                    ),
                                    color = colors.contentPrimary,
                                )
                                Text(
                                    text = "Updates on home screen & inside app",
                                    style = AuralisTheme.typography.labelSmall,
                                    color = colors.contentSecondary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        role = Role.Button,
                                        onClick = onDismiss,
                                    )
                                    .testTag("app_icon_picker_close"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .border(0.8.dp, DarkLiquidGlassPrismBorder, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AuralisIcons.Close,
                                        contentDescription = "Close",
                                        tint = colors.contentPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(spacing.md),
                        ) {
                            rows.forEach { rowIcons ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm + 2.dp),
                                ) {
                                    rowIcons.forEach { iconOption ->
                                        val isSelected = iconOption == selectedIcon
                                        val interaction = remember { MutableInteractionSource() }
                                        val iconTileShape = remember { RoundedCornerShape(20.dp) }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .pressScale(interaction)
                                                .clip(RoundedCornerShape(22.dp))
                                                .clickable(
                                                    interactionSource = interaction,
                                                    indication = ripple(color = colors.contentPrimary, bounded = true),
                                                    role = Role.RadioButton,
                                                    onClick = { onSelect(iconOption) },
                                                )
                                                .padding(vertical = 4.dp)
                                                .testTag("icon_option_${iconOption.name.lowercase()}"),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .clip(iconTileShape)
                                                    .border(
                                                        width = if (isSelected) 2.2.dp else 0.9.dp,
                                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.16f),
                                                        shape = iconTileShape,
                                                    ),
                                            ) {
                                                Image(
                                                    painter = painterResource(iconOption.markResId),
                                                    contentDescription = iconOption.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                if (isSelected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(6.dp)
                                                            .size(20.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.White),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            imageVector = AuralisIcons.Saved,
                                                            contentDescription = "Selected",
                                                            tint = Color(0xFF101012),
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = iconOption.displayName,
                                                style = AuralisTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                                color = if (isSelected) colors.contentPrimary else colors.contentSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                    repeat(3 - rowIcons.size) {
                                        Box(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Note: Android launcher may briefly refresh the home screen after switching.",
                            style = AuralisTheme.typography.labelSmall,
                            color = colors.contentTertiary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
