/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.LocalDisableAnimations
import com.ignitrondev.umangsattawan.core.designsystem.theme.rememberExtractedPalette
import kotlin.math.cos
import kotlin.math.sin

private const val LOOP_SECONDS = 52f
private const val TARGET_FRAME_STEP_NS = 33_333_333L

private const val VELVET_AMBIENT_AGSL = """
uniform float2 resolution;
uniform float time;
layout(color) uniform half4 seamLeft;
layout(color) uniform half4 seamRight;
layout(color) uniform half4 deep;
layout(color) uniform half4 accent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(resolution, float2(1.0));
    float t = time * 0.1208;

    half3 col = deep.rgb;

    float2 pLeft = float2(0.24 + 0.14 * sin(t * 1.1), 0.30 + 0.12 * cos(t * 0.9));
    float2 dLeft = uv - pLeft;
    float wLeft = exp(-dot(dLeft, dLeft) * 1.6) * 0.85;
    col = mix(col, seamLeft.rgb, half(clamp(wLeft, 0.0, 1.0)));

    float ribbonY = 0.48 + 0.14 * sin(uv.x * 3.1 + t * 1.3) + 0.06 * cos(uv.x * 5.2 - t * 0.8);
    float distRibbon = uv.y - ribbonY;
    float wRibbon = exp(-distRibbon * distRibbon * 24.0) * 0.88;
    col = mix(col, seamRight.rgb, half(clamp(wRibbon, 0.0, 1.0)));

    float2 pAccent = float2(0.76 + 0.13 * cos(t * 1.2), 0.24 + 0.14 * sin(t * 1.0));
    float2 dAccent = uv - pAccent;
    float wAccent = exp(-dot(dAccent, dAccent) * 2.2) * 0.62;
    col = mix(col, accent.rgb, half(clamp(wAccent, 0.0, 1.0)));

    float2 c = uv - float2(0.5, 0.45);
    float vig = clamp(1.0 - dot(c, c) * 0.22, 0.68, 1.0);
    float bottomShade = mix(1.0, 0.32, smoothstep(0.45, 1.0, uv.y));
    col *= half(vig * bottomShade);

    float grain = (fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    col = clamp(col + half3(grain), half3(0.0), half3(1.0));

    return half4(col, 1.0);
}
"""

@Composable
fun AgslAmbientBackdrop(
    uri: String?,
    modifier: Modifier = Modifier,
    vivid: Boolean = false,
) {
    val palette by rememberExtractedPalette(uri)
    val disabledAnim = LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion

    val colorSpec = remember(disabledAnim) { tween<Color>(durationMillis = if (disabledAnim) 0 else 480) }
    val seamLeft by animateColorAsState(palette.gradient, colorSpec, label = "agslSeamLeft")
    val seamRight by animateColorAsState(palette.vibrant, colorSpec, label = "agslSeamRight")
    val deep by animateColorAsState(palette.deep, colorSpec, label = "agslDeep")
    val accent by animateColorAsState(
        palette.meshStops.getOrElse(2) { palette.darkMuted },
        colorSpec,
        label = "agslAccent",
    )

    var shaderTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(disabledAnim) {
        if (disabledAnim) return@LaunchedEffect
        var startNs = 0L
        var lastTickNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                if (startNs == 0L) {
                    startNs = frameNs
                    lastTickNs = frameNs
                }
                if (frameNs - lastTickNs >= TARGET_FRAME_STEP_NS) {
                    lastTickNs = frameNs
                    shaderTime = ((frameNs - startNs) / 1_000_000_000f) % LOOP_SECONDS
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(deep),
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AgslShaderSurface(
                time = shaderTime,
                seamLeft = seamLeft,
                seamRight = seamRight,
                deep = deep,
                accent = accent,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            RadialFallbackSurface(
                time = shaderTime,
                seamLeft = seamLeft,
                seamRight = seamRight,
                deep = deep,
                accent = accent,
                modifier = Modifier.fillMaxSize(),
            )
        }

        val scrimAlpha = if (vivid) 0.42f else 0.56f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.14f),
                        0.48f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color(0xFF09090C).copy(alpha = scrimAlpha),
                    ),
                ),
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslShaderSurface(
    time: Float,
    seamLeft: Color,
    seamRight: Color,
    deep: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val shader = remember { RuntimeShader(VELVET_AMBIENT_AGSL) }
    Box(
        modifier = modifier.drawBehind {
            shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            shader.setFloatUniform("time", time)
            shader.setColorUniform("seamLeft", seamLeft.toArgb())
            shader.setColorUniform("seamRight", seamRight.toArgb())
            shader.setColorUniform("deep", deep.toArgb())
            shader.setColorUniform("accent", accent.toArgb())
            drawRect(brush = ShaderBrush(shader))
        },
    )
}

@Composable
private fun RadialFallbackSurface(
    time: Float,
    seamLeft: Color,
    seamRight: Color,
    deep: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val t = time * 0.1208f
        drawRect(color = deep)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(seamLeft.copy(alpha = 0.72f), Color.Transparent),
                center = Offset(w * (0.25f + 0.12f * sin(t)), h * (0.30f + 0.10f * cos(t))),
                radius = maxOf(w, h) * 0.72f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(seamRight.copy(alpha = 0.65f), Color.Transparent),
                center = Offset(w * (0.72f + 0.12f * cos(t * 1.1f)), h * (0.48f + 0.10f * sin(t * 0.9f))),
                radius = maxOf(w, h) * 0.68f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.50f), Color.Transparent),
                center = Offset(w * (0.68f - 0.10f * sin(t)), h * (0.22f + 0.08f * cos(t))),
                radius = maxOf(w, h) * 0.56f,
            ),
        )
    }
}

@Composable
fun PlayerCoverGlow(
    uri: String?,
    modifier: Modifier = Modifier,
) {
    if (uri.isNullOrBlank() || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val context = LocalContext.current
    val blurPx = with(LocalDensity.current) { 32.dp.toPx() }
    val glowEffect = remember(blurPx) {
        val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.DECAL)
        val matrix = ColorMatrix(
            floatArrayOf(
                1.25f, 0f, 0f, 0f, 0f,
                0f, 1.25f, 0f, 0f, 0f,
                0f, 0f, 1.25f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val bright = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix), blur)
        bright.asComposeRenderEffect()
    }
    val request = remember(uri, context) {
        ImageRequest.Builder(context)
            .data(uri)
            .size(80, 80)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.graphicsLayer {
            scaleX = 1.04f
            scaleY = 1.04f
            alpha = 0.95f
            renderEffect = glowEffect
        },
    )
}
