/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lightweight dominant vertical gradient pair sampled from a 6x11 artwork wash. */
data class ArtworkGradientColors(
    val top: Color,
    val bottom: Color,
)

/**
 * A soft wash of an artwork's colours: the artwork loaded tiny and scaled back up in steps. It
 * looks like a heavy blur, but it is a plain bitmap made once off the main thread, so drawing it
 * costs nothing per frame. A live blur of a full-screen image re-renders on every frame of an
 * animation, which made opening Now Playing stutter.
 *
 * Null until it is ready (the caller shows its fallback meanwhile) and when there is no artwork.
 * Washes of recent artworks are kept, so reopening Now Playing shows it at once.
 */
@Composable
fun rememberArtworkWash(uri: String?): State<ImageBitmap?> {
    val context = LocalContext.current.applicationContext
    return produceState(initialValue = uri?.let(ArtworkWash::cached), uri) {
        // The state outlives a change of artwork, so it still holds the last one's wash here. That
        // one stays up while the new one loads (no flash of the fallback), then gives way to it.
        if (uri == null) {
            value = null
        } else {
            val cached = ArtworkWash.cached(uri)
            if (cached != null) {
                value = cached
            } else {
                val loaded = ArtworkWash.load(context, uri)
                if (loaded != null) value = loaded
            }
        }
    }
}

/**
 * Returns the cached dominant vertical gradient colors for [uri] immediately on Frame 0 if known,
 * or updates seamlessly as soon as the wash is sampled.
 */
@Composable
fun rememberArtworkDominantColors(uri: String?): State<ArtworkGradientColors?> {
    val context = LocalContext.current.applicationContext
    return produceState(initialValue = uri?.let(ArtworkWash::cachedGradient), uri) {
        if (uri == null) {
            value = null
        } else {
            val cached = ArtworkWash.cachedGradient(uri)
            if (cached != null) {
                value = cached
            } else {
                ArtworkWash.load(context, uri)
                ArtworkWash.cachedGradient(uri)?.let { value = it }
            }
        }
    }
}

/**
 * Silently pre-warms both the full cover image (under its shared RAM cache key) and its ambient
 * backdrop wash so skipping songs or collapsing the player never flashes black.
 */
suspend fun prefetchArtworkAndWash(context: Context, uri: String?) {
    if (uri.isNullOrBlank()) return
    val appContext = context.applicationContext
    withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(appContext)
                .data(uri)
                .memoryCacheKey(uri)
                .precision(Precision.INEXACT)
                .build()
            SingletonImageLoader.get(appContext).enqueue(request)
        }
        if (ArtworkWash.cached(uri) == null) {
            ArtworkWash.load(appContext, uri)
        }
    }
}

internal object ArtworkWash {
    private const val SOURCE_WIDTH = 6
    private const val SOURCE_HEIGHT = 11
    private const val STEP = 4
    private const val TARGET_WIDTH = 384

    private val cache = LruCache<String, ImageBitmap>(24)
    private val gradientCache = LruCache<String, ArtworkGradientColors>(32)
    private val coverCache = LruCache<String, ImageBitmap>(32)

    fun cached(uri: String): ImageBitmap? = cache.get(uri)

    fun cachedGradient(uri: String): ArtworkGradientColors? = gradientCache.get(uri)

    fun cachedCover(uri: String): ImageBitmap? = coverCache.get(uri)

    fun putCover(uri: String, bitmap: ImageBitmap) {
        coverCache.put(uri, bitmap)
    }

    suspend fun load(context: Context, uri: String): ImageBitmap? = try {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .memoryCacheKey(uri)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .build()
        val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image
        image?.let {
            withContext(Dispatchers.Default) {
                val fullBitmap = it.toBitmap()
                coverCache.put(uri, fullBitmap.asImageBitmap())
                val tiny = Bitmap.createScaledBitmap(fullBitmap, SOURCE_WIDTH, SOURCE_HEIGHT, true)
                val topPixel = tiny.getPixel(SOURCE_WIDTH / 2, SOURCE_HEIGHT / 4)
                val bottomPixel = tiny.getPixel(SOURCE_WIDTH / 2, (SOURCE_HEIGHT * 3) / 4)
                gradientCache.put(
                    uri,
                    ArtworkGradientColors(
                        top = Color(topPixel).copy(alpha = 0.65f),
                        bottom = Color(bottomPixel).copy(alpha = 0.35f),
                    ),
                )
                var wash = tiny
                // Scaling up in 4x steps keeps it smooth; one big step shows soft blocks.
                while (wash.width < TARGET_WIDTH) wash = Bitmap.createScaledBitmap(wash, wash.width * STEP, wash.height * STEP, true)
                wash.asImageBitmap().also { cache.put(uri, it) }
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        null
    }
}
