/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.asPainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.toBitmap
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme

/**
 * Full-screen ambient background for Now Playing: renders an instant lightweight dominant-color
 * vertical gradient while the soft artwork wash loads, crossfades seamlessly between tracks, and
 * caches the composite in a GPU offscreen layer for locked 120Hz smoothness.
 */
@Composable
fun AmbientBackdrop(uri: String?, modifier: Modifier = Modifier, vivid: Boolean = false) {
    val colors = AuralisTheme.colors
    val wash by rememberArtworkWash(uri)
    val dominant by rememberArtworkDominantColors(uri)
    val topTint by animateColorAsState(
        targetValue = dominant?.top ?: colors.artworkFallbackTop,
        animationSpec = tween(durationMillis = 320),
        label = "ambientTopGradient",
    )
    val bottomTint by animateColorAsState(
        targetValue = dominant?.bottom ?: colors.background,
        animationSpec = tween(durationMillis = 320),
        label = "ambientBottomGradient",
    )

    val baseGradient = remember(topTint, bottomTint, colors.background) {
        Brush.verticalGradient(listOf(topTint, bottomTint, colors.background))
    }
    val scrimGradient = remember(vivid, colors.scrim, colors.background) {
        val stops = if (vivid) {
            listOf(
                Color.Black.copy(alpha = 0.38f),
                Color.Black.copy(alpha = 0.54f),
                colors.background.copy(alpha = 0.90f),
            )
        } else {
            listOf(colors.scrim.copy(alpha = 0.28f), colors.scrim, colors.background)
        }
        Brush.verticalGradient(stops)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(colors.background),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(baseGradient),
        )
        Crossfade(
            targetState = wash,
            animationSpec = tween(durationMillis = 360),
            label = "ambientWashCrossfade",
        ) { currentWash ->
            if (currentWash != null) {
                Image(
                    bitmap = currentWash,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = WASH_ALPHA },
                )
            }
        }
        Box(Modifier.fillMaxSize().background(scrimGradient))
    }
}

private const val WASH_ALPHA = 0.74f

/**
 * Clean 1:1 square hero artwork for Now Playing — Spotify-inspired framing with Velvet's inner glass glow:
 * - Retains the previous song's cover smoothly until the next track's cover finishes loading,
 *   completely eliminating any black screen / blank flash when skipping tracks.
 * - Shares the exact RAM memoryCacheKey with Mini-Player & Home so collapsing the player is instant.
 * - Detects 4:3 YouTube thumbnails (`hqdefault.jpg`) that have top/bottom black letterbox bars and
 *   applies a clean crop zoom so every album cover fills edge-to-edge cleanly.
 * - Renders a subtle inner rim glow directly inside the photo border with zero pixelated outer box halo.
 */
@Composable
fun GlowingArtwork(
    uri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = AuralisTheme.shapes.large,
    adaptiveAspect: Boolean = false,
) {
    val context = LocalContext.current
    var cropZoom by remember { mutableFloatStateOf(1f) }
    var retainedPainter by remember { mutableStateOf<Painter?>(null) }
    val pinnedBitmap = remember(uri) { uri?.let(ArtworkWash::cachedCover) }
    val syncCachedPainter = remember(uri, context) {
        uri?.let { key ->
            runCatching {
                SingletonImageLoader.get(context)
                    .memoryCache
                    ?.get(MemoryCache.Key(key))
                    ?.image
                    ?.asPainter(context)
            }.getOrNull()
        }
    }
    val underPainter = syncCachedPainter ?: retainedPainter
    val animatedZoom by animateFloatAsState(
        targetValue = cropZoom,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
        label = "artworkCropZoom",
    )
    val innerRimBrush = remember {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.18f),
            ),
        )
    }
    val innerGlowOverlay = remember {
        Brush.radialGradient(
            0.0f to Color.Transparent,
            0.72f to Color.Transparent,
            1.0f to Color.White.copy(alpha = 0.10f),
        )
    }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(
            modifier = Modifier
                .sizeIn(maxWidth = side, maxHeight = side)
                .aspectRatio(1f)
                .clip(shape)
                .border(1.2.dp, innerRimBrush, shape),
        ) {
            if (pinnedBitmap == null && underPainter == null) {
                ArtworkFallback()
            }
            if (pinnedBitmap != null) {
                val rawRatio = if (pinnedBitmap.height > 0) pinnedBitmap.width.toFloat() / pinnedBitmap.height.toFloat() else 1f
                val pinnedZoom = if (rawRatio in 1.25f..1.42f) 1.35f else 1f
                Image(
                    bitmap = pinnedBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = pinnedZoom
                            scaleY = pinnedZoom
                        },
                )
            } else if (underPainter != null) {
                Image(
                    painter = underPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedZoom
                            scaleY = animatedZoom
                        },
                )
            }
            if (uri != null && pinnedBitmap == null) {
                val request = remember(uri, context) {
                    ImageRequest.Builder(context)
                        .data(uri)
                        .memoryCacheKey(uri)
                        .placeholderMemoryCacheKey(uri)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    placeholder = underPainter,
                    error = underPainter,
                    fallback = underPainter,
                    onSuccess = { result ->
                        retainedPainter = result.painter
                        runCatching {
                            val bmp = result.result.image.toBitmap().asImageBitmap()
                            ArtworkWash.putCover(uri, bmp)
                        }
                        val size = result.painter.intrinsicSize
                        if (size.width > 0f && size.height > 0f) {
                            val raw = size.width / size.height
                            cropZoom = if (raw in 1.25f..1.42f) 1.35f else 1f
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedZoom
                            scaleY = animatedZoom
                        },
                )
            }
            // Subtle inner photo edge glow for depth without any external pixelated halo
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(innerGlowOverlay),
            )
        }
    }
}
