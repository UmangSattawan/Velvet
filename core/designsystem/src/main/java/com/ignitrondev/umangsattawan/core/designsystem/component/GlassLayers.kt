/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** Controls whether real-time refractive Liquid Glass is enabled (toggleable in Appearance). */
val LocalLiquidGlassEnabled = compositionLocalOf { true }

/** The backdrop that glass surfaces in an overlay sample. Null when Liquid Glass is disabled. */
internal val LocalGlassBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * True on virtualized Android emulators where full-screen offscreen backdrop recording plus
 * AGSL blur/lens refraction shaders run on virtual/software GPUs and cause severe frame drops.
 */
internal val IsEmulatorRuntime: Boolean by lazy {
    val fingerprint = Build.FINGERPRINT.lowercase()
    val model = Build.MODEL.lowercase()
    val hardware = Build.HARDWARE.lowercase()
    val product = Build.PRODUCT.lowercase()
    val brand = Build.BRAND.lowercase()
    val device = Build.DEVICE.lowercase()
    fingerprint.startsWith("generic") ||
        fingerprint.startsWith("unknown") ||
        fingerprint.contains("emulator") ||
        model.contains("google_sdk") ||
        model.contains("emulator") ||
        model.contains("android sdk built for") ||
        hardware.contains("goldfish") ||
        hardware.contains("ranchu") ||
        hardware.contains("cuttlefish") ||
        product.contains("sdk") ||
        product.contains("emulator") ||
        product.contains("cuttlefish") ||
        (brand.startsWith("generic") && device.startsWith("generic"))
}

/**
 * Stacks floating glass over content.
 *
 * When [LocalLiquidGlassEnabled] is true (and not on a software emulator), records [content]
 * into a GPU backdrop so floating glass controls render real-time blur and lens refraction.
 * When disabled in Appearance settings, bypasses all offscreen backdrop passes completely for
 * zero-overhead single-pass obsidian glass.
 */
@Composable
fun GlassLayers(
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val useBackdrop = LocalLiquidGlassEnabled.current && !IsEmulatorRuntime
    if (!useBackdrop) {
        Box(modifier) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AuralisTheme.colors.background),
            ) {
                content()
            }
            val scope = this
            CompositionLocalProvider(LocalGlassBackdrop provides null) {
                scope.overlay()
            }
        }
        return
    }
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .layerBackdrop(backdrop)
                .background(AuralisTheme.colors.background),
        ) {
            content()
        }
        val scope = this
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            scope.overlay()
        }
    }
}
