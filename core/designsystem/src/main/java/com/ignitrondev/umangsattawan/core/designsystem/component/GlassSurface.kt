/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisColors
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle

/** True inside another glass surface, so nested glass draws a subtle inner layer. */
private val LocalInsideGlass = staticCompositionLocalOf { false }

/** True Dark Liquid Glass base color (never milky white). */
val DarkLiquidGlassFill: Color = Color(0xFF121216).copy(alpha = 0.55f)

/** Crisp 3-stop prism rim gradient (0.24 -> 0.05 -> 0.14 white) for dark liquid glass surfaces. */
val DarkLiquidGlassPrismBorder: Brush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.24f),
        Color.White.copy(alpha = 0.05f),
        Color.White.copy(alpha = 0.14f),
    ),
)

/** Cached single-pass vertical specular gradients used when Liquid Glass refraction is OFF. */
private val FloatingDarkGlassBrush: Brush = Brush.verticalGradient(
    0.0f to Color(0xFF1D1D24).copy(alpha = 0.90f),
    0.35f to Color(0xFF131318).copy(alpha = 0.86f),
    1.0f to Color(0xFF0C0C10).copy(alpha = 0.92f),
)

private val StandardDarkGlassBrush: Brush = Brush.verticalGradient(
    0.0f to Color(0xFF1B1B22).copy(alpha = 0.78f),
    0.5f to Color(0xFF131318).copy(alpha = 0.72f),
    1.0f to Color(0xFF0E0E13).copy(alpha = 0.78f),
)

private val NestedDarkGlassBrush: Brush = Brush.verticalGradient(
    0.0f to Color(0xFF22222A).copy(alpha = 0.56f),
    1.0f to Color(0xFF14141A).copy(alpha = 0.50f),
)

private val DarkIndicatorBrush: Brush = Brush.verticalGradient(
    0.0f to Color.White.copy(alpha = 0.18f),
    0.5f to Color.White.copy(alpha = 0.11f),
    1.0f to Color.White.copy(alpha = 0.08f),
)

/**
 * True Dark Liquid Glass modifier for player controls, action pills, and translucent containers:
 * - Dark translucent tint (`#121216`, never washed-out chalky white)
 * - Crisp `0.8.dp` linear-gradient prism rim (`0.24 -> 0.05 -> 0.14` white)
 * - Single-pass GPU fill with zero offscreen FBO allocation
 */
fun Modifier.darkLiquidGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    fillAlpha: Float = 0.58f,
): Modifier = this
    .clip(shape)
    .background(Color(0xFF121216).copy(alpha = fillAlpha), shape)
    .border(width = PrismBorderWidth, brush = DarkLiquidGlassPrismBorder, shape = shape)

/** Which glass material a [GlassSurface] uses. */
enum class GlassStyle {
    /** Blurred and tinted dark glass for controls and cards. */
    Standard,

    /**
     * Floating chrome (mini player, navigation bar, player action pills): crisp lens refraction
     * when Liquid Glass is enabled, or specular obsidian glass in performance mode.
     */
    Floating,
}

/**
 * Base Liquid Glass material. Switches live between real-time refractive Liquid Glass
 * (when [LocalLiquidGlassEnabled] is ON and a backdrop is active) and zero-overhead single-pass
 * specular obsidian glass (when OFF).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = AuralisTheme.shapes.large,
    style: GlassStyle = GlassStyle.Standard,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = AuralisTheme.colors
    val floating = style == GlassStyle.Floating
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val backdrop = if (liquidGlassEnabled) LocalGlassBackdrop.current else null
    val nested = LocalInsideGlass.current

    val material = when {
        nested -> Modifier
            .clip(shape)
            .background(
                if (colors.isDark) NestedDarkGlassBrush
                else remember(colors.selection) {
                    Brush.verticalGradient(listOf(colors.selection.copy(alpha = 0.90f), colors.selection.copy(alpha = 0.78f)))
                },
                shape,
            )
        backdrop != null -> {
            val tint = remember(colors, floating) { glassTint(colors, floating) }
            val highlight = remember(colors, floating) { if (floating) edgeLightHighlight(colors) else FlatRim }
            Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        blur((if (floating) FloatingBlurRadius else GlassBlurRadius).toPx())
                        if (floating) {
                            lens(
                                refractionHeight = GlassLensHeight.toPx(),
                                refractionAmount = GlassLensAmount.toPx(),
                            )
                        }
                    },
                    highlight = { highlight },
                    shadow = null,
                    onDrawSurface = { drawRect(tint) },
                )
                .clip(shape)
        }
        else -> {
            val fillBrush = if (colors.isDark) {
                if (floating) FloatingDarkGlassBrush else StandardDarkGlassBrush
            } else {
                remember(colors.surfaceGlassFallback, floating) {
                    val topAlpha = if (floating) 0.94f else 0.88f
                    val botAlpha = if (floating) 0.88f else 0.82f
                    Brush.verticalGradient(
                        listOf(
                            colors.surfaceGlassFallback.copy(alpha = topAlpha),
                            colors.surfaceGlassFallback.copy(alpha = botAlpha),
                        ),
                    )
                }
            }
            Modifier
                .clip(shape)
                .background(brush = fillBrush, shape = shape)
        }
    }

    val borderModifier = if (colors.isDark) {
        Modifier.border(width = PrismBorderWidth, brush = DarkLiquidGlassPrismBorder, shape = shape)
    } else {
        Modifier.border(
            width = 1.dp,
            color = if (floating && !nested) colors.borderGlassFloating else colors.borderSubtle,
            shape = shape,
        )
    }

    Box(
        modifier = modifier
            .then(material)
            .then(borderModifier),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colors.contentPrimary,
            LocalInsideGlass provides true,
        ) {
            content()
        }
    }
}

private fun glassTint(colors: AuralisColors, floating: Boolean): Color =
    if (colors.isDark) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            DarkLiquidGlassFill
        } else {
            colors.surfaceGlassFallback
        }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (floating) {
            colors.surfaceGlassFloating.compositeOver(colors.scrimGlassFloating)
        } else {
            colors.surfaceGlass.compositeOver(colors.scrim)
        }
    } else {
        colors.surfaceGlassFallback
    }

private fun edgeLightHighlight(colors: AuralisColors) = Highlight(
    width = 1.dp,
    alpha = colors.edgeLight.alpha,
    style = HighlightStyle.Default(color = colors.edgeLight.copy(alpha = 1f), angle = EdgeLightAngle, falloff = EdgeLightFalloff),
)

private val FlatRim = Highlight(width = 0.8.dp, alpha = 0.14f, style = HighlightStyle.Plain())

private val PrismBorderWidth = 0.8.dp
private val GlassBlurRadius = 12.dp
private val FloatingBlurRadius = 2.dp
private const val EdgeLightAngle = 45f
private const val EdgeLightFalloff = 1f
private val GlassLensHeight = 14.dp
private val GlassLensAmount = 26.dp

/**
 * Selection pill inside glass bars. Uses live lens refraction when Liquid Glass is enabled,
 * or single-pass GPU specular obsidian fill when disabled.
 */
@Composable
internal fun GlassIndicator(
    alpha: () -> Float,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = AuralisTheme.shapes.capsule,
) {
    val colors = AuralisTheme.colors
    val backdrop = if (LocalLiquidGlassEnabled.current) LocalGlassBackdrop.current else null
    if (backdrop == null) {
        Box(
            modifier
                .graphicsLayer { this.alpha = alpha() }
                .clip(shape)
                .then(
                    if (colors.isDark) {
                        Modifier
                            .background(DarkIndicatorBrush, shape)
                            .border(PrismBorderWidth, DarkLiquidGlassPrismBorder, shape)
                    } else {
                        Modifier.background(colors.selection, shape)
                    },
                ),
        )
        return
    }
    val indicatorHighlight = remember(colors) { edgeLightHighlight(colors) }
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    blur(IndicatorBlurRadius.toPx())
                    lens(
                        refractionHeight = IndicatorLensHeight.toPx(),
                        refractionAmount = IndicatorLensAmount.toPx(),
                    )
                },
                highlight = { indicatorHighlight },
                shadow = null,
                layerBlock = {
                    this.alpha = alpha()
                    this.compositingStrategy = CompositingStrategy.Offscreen
                },
                onDrawSurface = { drawRect(colors.selection) },
            ),
    )
}

private val IndicatorBlurRadius = 3.dp
private val IndicatorLensHeight = 10.dp
private val IndicatorLensAmount = 20.dp
