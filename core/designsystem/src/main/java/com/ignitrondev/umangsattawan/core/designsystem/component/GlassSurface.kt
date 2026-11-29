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

/** Crisp 3-stop prism rim gradient (0.22 -> 0.04 -> 0.12 white) for dark liquid glass surfaces. */
val DarkLiquidGlassPrismBorder: Brush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.22f),
        Color.White.copy(alpha = 0.04f),
        Color.White.copy(alpha = 0.12f),
    ),
)

/**
 * True Dark Liquid Glass modifier for player controls, action pills, and translucent containers:
 * - Dark translucent tint (`#121216` @ 55% alpha, never washed-out chalky white)
 * - Crisp `0.8.dp` linear-gradient prism rim (`0.22 -> 0.04 -> 0.12` white)
 * - GPU-cached offscreen compositing strategy for 120Hz smoothness
 */
fun Modifier.darkLiquidGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    fillAlpha: Float = 0.55f,
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .clip(shape)
    .background(Color(0xFF121216).copy(alpha = fillAlpha), shape)
    .border(width = PrismBorderWidth, brush = DarkLiquidGlassPrismBorder, shape = shape)

/** Which glass material a [GlassSurface] uses. */
enum class GlassStyle {
    /** Blurred and tinted dark glass for controls and cards. */
    Standard,

    /**
     * Floating chrome (mini player, navigation bar, player action pills): crisp lens refraction
     * over a True Dark Liquid Glass translucent fill with a subtle 0.8dp prism rim.
     */
    Floating,
}

/**
 * The base Liquid Glass material (spec section 8.2). Every glass component is built on it.
 *
 * Uses True Dark Liquid Glass in dark mode (`#121216` @ 0.55 alpha + `0.8.dp` prism gradient rim)
 * and GPU offscreen compositing (`CompositingStrategy.Offscreen`) so live blur/refraction stays
 * locked at 120Hz without washed-out milky fills.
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
    val backdrop = LocalGlassBackdrop.current
    val nested = LocalInsideGlass.current

    val material = when {
        nested -> Modifier
            .clip(shape)
            .background(if (colors.isDark) Color(0xFF121216).copy(alpha = 0.48f) else colors.selection)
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
            val fallbackFill = if (colors.isDark) {
                DarkLiquidGlassFill
            } else if (floating) {
                colors.surfaceGlassFallback.copy(alpha = 0.88f)
            } else {
                colors.surfaceGlassFallback
            }
            Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .clip(shape)
                .background(fallbackFill)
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

/**
 * Tint drawn over the blurred backdrop. In dark mode uses True Dark Liquid Glass (`#121216` @ 55%)
 * so controls and pills never look chalky or milky white over bright artwork.
 */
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

/** Subtle directional top-left rim light without milky glow. */
private fun edgeLightHighlight(colors: AuralisColors) = Highlight(
    width = 1.dp,
    alpha = colors.edgeLight.alpha,
    style = HighlightStyle.Default(color = colors.edgeLight.copy(alpha = 1f), angle = EdgeLightAngle, falloff = EdgeLightFalloff),
)

/** Minimal rim light for standard dark glass. */
private val FlatRim = Highlight(width = 0.8.dp, alpha = 0.14f, style = HighlightStyle.Plain())

private val PrismBorderWidth = 0.8.dp
private val GlassBlurRadius = 12.dp
private val FloatingBlurRadius = 2.dp
private const val EdgeLightAngle = 45f
private const val EdgeLightFalloff = 1f
private val GlassLensHeight = 14.dp
private val GlassLensAmount = 26.dp

/**
 * A small glass lens, used to mark the selected item inside a glass bar. It refracts the content
 * behind the bar, so selection reads as a crisp dark prism lens rather than a milky white fill.
 *
 * @param alpha Opacity, so the lens can fade in and out without animating the blur.
 */
@Composable
internal fun GlassIndicator(
    alpha: () -> Float,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = AuralisTheme.shapes.capsule,
) {
    val colors = AuralisTheme.colors
    val backdrop = LocalGlassBackdrop.current
    if (backdrop == null) {
        Box(
            modifier
                .graphicsLayer {
                    this.alpha = alpha()
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .clip(shape)
                .background(colors.selection)
                .then(
                    if (colors.isDark) {
                        Modifier.border(PrismBorderWidth, DarkLiquidGlassPrismBorder, shape)
                    } else {
                        Modifier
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
