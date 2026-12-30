/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import android.graphics.Matrix
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.pill
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.SettingsDimensions

enum class VelvetBadgeShape {
    GHOSTISH,
    CLOVER_4_LEAF,
    COOKIE_9_SIDED,
    PILL,
}

private class RoundedPolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val bounds = polygon.calculateBounds()
        val width = (bounds[2] - bounds[0]).coerceAtLeast(0.001f)
        val height = (bounds[3] - bounds[1]).coerceAtLeast(0.001f)
        val scale = minOf(size.width / width, size.height / height)
        val matrix = Matrix().apply {
            postTranslate(-bounds[0] - width / 2f, -bounds[1] - height / 2f)
            postScale(scale, scale)
            postTranslate(size.width / 2f, size.height / 2f)
        }
        val androidPath = polygon.toPath()
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}

@Composable
fun rememberVelvetBadgeShape(kind: VelvetBadgeShape): Shape = remember(kind) {
    val polygon = when (kind) {
        VelvetBadgeShape.GHOSTISH -> RoundedPolygon(
            numVertices = 4,
            rounding = CornerRounding(radius = 0.42f, smoothing = 0.85f),
        )
        VelvetBadgeShape.CLOVER_4_LEAF -> RoundedPolygon.star(
            numVerticesPerRadius = 4,
            innerRadius = 0.62f,
            rounding = CornerRounding(radius = 0.36f, smoothing = 0.9f),
        )
        VelvetBadgeShape.COOKIE_9_SIDED -> RoundedPolygon.star(
            numVerticesPerRadius = 9,
            innerRadius = 0.80f,
            rounding = CornerRounding(radius = 0.24f, smoothing = 0.6f),
        )
        VelvetBadgeShape.PILL -> RoundedPolygon.pill(width = 1.15f, height = 0.92f)
    }
    RoundedPolygonShape(polygon)
}

@Composable
fun VelvetSegmentedGroup(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SectionSpacing),
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = AuralisTheme.typography.sectionTitle,
                color = AuralisTheme.colors.contentPrimary,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap),
        ) {
            content()
        }
    }
}

@Composable
fun VelvetExpressiveIconBadge(
    icon: ImageVector,
    badgeIndex: Int,
    modifier: Modifier = Modifier,
    tint: Color = AuralisTheme.colors.contentPrimary,
) {
    val shapes = VelvetBadgeShape.entries
    val shape = rememberVelvetBadgeShape(shapes[badgeIndex.mod(shapes.size)])
    Box(
        modifier = modifier
            .size(SettingsDimensions.SegmentedIconBoxSize)
            .clip(shape)
            .background(AuralisTheme.colors.contentPrimary.copy(alpha = 0.11f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
fun VelvetSegmentedPreferenceRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    badgeIndex: Int = 0,
    position: VelvetSegmentPosition = VelvetSegmentPosition.Single,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = AuralisTheme.colors
    val baseModifier = modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.velvetClickable(onClick = onClick) else Modifier)
        .velvetGlassCard(position = position, selected = selected)
        .heightIn(min = SettingsDimensions.SegmentedItemMinHeight)
        .padding(horizontal = 16.dp, vertical = 12.dp)

    Row(
        modifier = baseModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) {
            VelvetExpressiveIconBadge(icon = icon, badgeIndex = badgeIndex)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = AuralisTheme.typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
                color = colors.contentPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AuralisTheme.typography.bodySmall,
                    color = colors.contentSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun <T> VelvetSegmentedSelectionDialog(
    title: String,
    options: List<T>,
    selectedOption: T,
    optionLabel: (T) -> String,
    optionSubtitle: ((T) -> String?)? = null,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val dialogShape = RoundedCornerShape(SettingsDimensions.DialogCornerRadius)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window?.attributes = window?.attributes?.apply {
                    blurBehindRadius = 44
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(dialogShape)
                .background(Color(0xFF121218).copy(alpha = 0.94f), dialogShape)
                .border(1.dp, Color.White.copy(alpha = 0.18f), dialogShape)
                .padding(20.dp),
        ) {
            Text(
                text = title,
                style = AuralisTheme.typography.sectionTitle,
                color = colors.contentPrimary,
            )
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap)) {
                options.forEachIndexed { index, item ->
                    val isSelected = item == selectedOption
                    val position = segmentPositionFor(index, options.size)
                    VelvetSegmentedPreferenceRow(
                        title = optionLabel(item),
                        subtitle = optionSubtitle?.invoke(item),
                        position = position,
                        selected = isSelected,
                        onClick = {
                            onSelect(item)
                            onDismiss()
                        },
                        trailing = if (isSelected) {
                            {
                                Icon(
                                    imageVector = AuralisIcons.Check,
                                    contentDescription = "Selected",
                                    tint = colors.contentPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}
