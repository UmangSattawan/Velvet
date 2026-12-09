/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.theme

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import android.graphics.Color as AndroidColor

@Immutable
data class ExtractedColors(
    val vibrant: Color,
    val darkMuted: Color,
    val gradient: Color,
    val deep: Color,
    val meshStops: List<Color>,
)

object ColorMath {
    private val MESH_HUE_SHIFTS = floatArrayOf(25f, -25f, 55f, -55f, 120f, -120f, 180f)

    fun toHsv(argb: Int): FloatArray {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        return hsv
    }

    fun fromHsv(hue: Float, sat: Float, value: Float, alpha: Int = 255): Color {
        val normalizedHue = ((hue % 360f) + 360f) % 360f
        return Color(
            AndroidColor.HSVToColor(
                alpha.coerceIn(0, 255),
                floatArrayOf(normalizedHue, sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f)),
            ),
        )
    }

    fun calculateColorWeight(hsv: FloatArray, population: Int): Float {
        val sat = hsv[1]
        val value = hsv[2]
        val vibrancyBonus = if (sat > 0.30f && value in 0.20f..0.90f) 1.3f else 1.0f
        val satFactor = 0.45f + sat * 0.95f
        val lumPenalty = if (value < 0.08f || value > 0.96f) 0.55f else 1.0f
        return population.coerceAtLeast(1).toFloat() * vibrancyBonus * satFactor * lumPenalty
    }

    fun isNearGray(color: Color): Boolean = toHsv(color.toArgb())[1] < 0.12f

    fun isSimilarColor(a: Color, b: Color): Boolean =
        (abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)) < 0.24f

    fun boostVividness(color: Color, minSat: Float = 0.42f, maxVal: Float = 0.78f): Color {
        val hsv = toHsv(color.toArgb())
        val sat = if (hsv[1] < 0.10f) hsv[1] else max(hsv[1], minSat).coerceAtMost(0.92f)
        val value = hsv[2].coerceIn(0.22f, maxVal)
        return fromHsv(hsv[0], sat, value)
    }

    fun darkenForBase(color: Color, maxValue: Float = 0.18f): Color {
        val hsv = toHsv(color.toArgb())
        return fromHsv(hsv[0], (hsv[1] * 0.88f).coerceAtMost(0.75f), min(hsv[2], maxValue).coerceAtLeast(0.06f))
    }

    fun hueShift(color: Color, degrees: Float, satScale: Float = 1f, valScale: Float = 1f): Color {
        val hsv = toHsv(color.toArgb())
        return fromHsv(
            hue = hsv[0] + degrees,
            sat = (hsv[1] * satScale).coerceIn(0f, 0.95f),
            value = (hsv[2] * valScale).coerceIn(0.10f, 0.85f),
        )
    }

    fun generateGreyscaleStops(): List<Color> = listOf(
        Color(0xFF282830),
        Color(0xFF1E1E26),
        Color(0xFF15151B),
        Color(0xFF34343E),
        Color(0xFF101014),
        Color(0xFF22222A),
    )

    fun generateHueShiftMesh(seed: Color): List<Color> {
        if (isNearGray(seed)) return generateGreyscaleStops()
        val boosted = boostVividness(seed)
        return buildList(6) {
            add(boosted)
            for (i in 0 until 5) {
                add(hueShift(boosted, MESH_HUE_SHIFTS[i], satScale = 0.92f, valScale = if (i % 2 == 0) 0.72f else 0.56f))
            }
        }
    }
}

object PlayerColorExtractor {
    private val FallbackColors = ExtractedColors(
        vibrant = Color(0xFF5A5D70),
        darkMuted = Color(0xFF1F202A),
        gradient = Color(0xFF323442),
        deep = Color(0xFF0C0C10),
        meshStops = ColorMath.generateGreyscaleStops(),
    )

    fun defaultColors(): ExtractedColors = FallbackColors

    fun extractColors(bitmap: Bitmap): ExtractedColors {
        val scaled = if (bitmap.width > 128 || bitmap.height > 128) {
            val factor = 128f / max(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * factor).toInt().coerceAtLeast(1),
                (bitmap.height * factor).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val palette = Palette.from(scaled).maximumColorCount(24).generate()
        if (scaled !== bitmap) scaled.recycle()

        val mesh = extractGradientColors(palette, FallbackColors.vibrant)
        val vibrant = mesh.firstOrNull() ?: FallbackColors.vibrant
        val gradient = mesh.getOrNull(1) ?: ColorMath.hueShift(vibrant, 25f, valScale = 0.75f)
        val darkMuted = palette.darkMutedSwatch?.rgb?.let { Color(it) }
            ?: ColorMath.darkenForBase(vibrant, maxValue = 0.28f)
        val deep = ColorMath.darkenForBase(darkMuted, maxValue = 0.14f)

        return ExtractedColors(
            vibrant = vibrant,
            darkMuted = darkMuted,
            gradient = gradient,
            deep = deep,
            meshStops = mesh,
        )
    }

    fun extractGradientColors(palette: Palette, fallbackColor: Color): List<Color> {
        val ranked = palette.swatches
            .map { swatch -> swatch to ColorMath.calculateColorWeight(ColorMath.toHsv(swatch.rgb), swatch.population) }
            .sortedByDescending { it.second }
            .map { Color(it.first.rgb) }

        if (ranked.isEmpty()) return ColorMath.generateHueShiftMesh(fallbackColor)
        val primarySeed = ranked.first()
        if (ranked.take(3).all { ColorMath.isNearGray(it) }) {
            return ColorMath.generateGreyscaleStops()
        }

        val distinct = mutableListOf<Color>()
        for (candidate in ranked) {
            val boosted = ColorMath.boostVividness(candidate)
            if (distinct.none { ColorMath.isSimilarColor(it, boosted) }) {
                distinct += boosted
            }
            if (distinct.size >= 6) break
        }

        val seed = distinct.firstOrNull() ?: primarySeed
        val shifts = floatArrayOf(25f, -25f, 55f, -55f, 120f, -120f)
        var shiftIdx = 0
        while (distinct.size < 6 && shiftIdx < shifts.size) {
            distinct += ColorMath.hueShift(seed, shifts[shiftIdx++], satScale = 0.90f, valScale = 0.65f)
        }
        return distinct
    }
}

object PlayerPaletteExtractor {
    private val cache = LruCache<String, ExtractedColors>(128)

    fun cached(uri: String?): ExtractedColors? = uri?.let { cache.get(it) }

    suspend fun extract(context: Context, uri: String?): ExtractedColors {
        if (uri.isNullOrBlank()) return PlayerColorExtractor.defaultColors()
        cache.get(uri)?.let { return it }

        val appContext = context.applicationContext
        return try {
            val request = ImageRequest.Builder(appContext)
                .data(uri)
                .size(128, 128)
                .precision(Precision.INEXACT)
                .allowHardware(false)
                .build()
            val result = withContext(Dispatchers.IO) {
                SingletonImageLoader.get(appContext).execute(request) as? SuccessResult
            }
            val bitmap = result?.image?.toBitmap() ?: return PlayerColorExtractor.defaultColors()
            withContext(Dispatchers.Default) {
                PlayerColorExtractor.extractColors(bitmap).also { cache.put(uri, it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            PlayerColorExtractor.defaultColors()
        }
    }

    suspend fun prewarmNext(context: Context, nextUri: String?) {
        if (nextUri.isNullOrBlank() || cache.get(nextUri) != null) return
        delay(150L)
        extract(context, nextUri)
    }
}

@Composable
fun rememberExtractedPalette(uri: String?): State<ExtractedColors> {
    val context = LocalContext.current.applicationContext
    return produceState(
        initialValue = PlayerPaletteExtractor.cached(uri) ?: PlayerColorExtractor.defaultColors(),
        uri,
    ) {
        if (uri.isNullOrBlank()) {
            value = PlayerColorExtractor.defaultColors()
        } else {
            val cached = PlayerPaletteExtractor.cached(uri)
            value = cached ?: PlayerPaletteExtractor.extract(context, uri)
        }
    }
}
