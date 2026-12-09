/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.asPainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Precision
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme

/**
 * Album, artist or playlist artwork. Reads Coil's RAM memory cache synchronously on Frame 0 and
 * retains the last loaded cover beneath [AsyncImage] while a new track loads so collapsing the
 * player (SharedElement transition) or skipping songs never flashes a blank/black box.
 *
 * @param contentDescription Null for decorative artwork next to a title that already says what it is.
 */
@Composable
fun Artwork(
    uri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = AuralisTheme.shapes.medium,
) {
    val context = LocalContext.current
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
    var retainedPainter by remember { mutableStateOf<androidx.compose.ui.graphics.painter.Painter?>(null) }
    val activePainter = syncCachedPainter ?: retainedPainter

    Box(modifier = modifier.clip(shape)) {
        if (pinnedBitmap == null && activePainter == null) {
            ArtworkFallback()
        }
        if (pinnedBitmap != null) {
            Image(
                bitmap = pinnedBitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (activePainter != null) {
            Image(
                painter = activePainter,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (uri != null && pinnedBitmap == null && syncCachedPainter == null) {
            val request = remember(uri, context) {
                ImageRequest.Builder(context)
                    .data(uri)
                    .memoryCacheKey(uri)
                    .placeholderMemoryCacheKey(uri)
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                placeholder = activePainter,
                error = activePainter,
                fallback = activePainter,
                onSuccess = { result ->
                    retainedPainter = result.painter
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
