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
    var isLoaded by remember(uri) { mutableStateOf(syncCachedPainter != null) }

    Box(modifier = modifier.clip(shape)) {
        if (!isLoaded) {
            ArtworkFallback()
        }
        if (uri != null) {
            if (syncCachedPainter != null) {
                Image(
                    painter = syncCachedPainter,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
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
                    onSuccess = {
                        if (!isLoaded) isLoaded = true
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
