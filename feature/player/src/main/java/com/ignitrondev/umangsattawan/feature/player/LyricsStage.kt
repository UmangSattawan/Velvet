/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.player

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalLiquidGlassEnabled
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.domain.model.LyricLine
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * How one lyric line looks (opacity + scale-simulated font size).
 */
internal data class LineLook(val alpha: Float, val sizeSp: Float)

/**
 * Pre-allocated quantized [BlurEffect] lookup table so Apple Music depth-of-field blur runs at
 * locked 120Hz/144Hz with ZERO per-frame BlurEffect heap allocations.
 */
internal class QuantizedBlurCache(private val density: Float) {
    private val effects: Array<RenderEffect?> = Array(BUCKET_COUNT) { bucket ->
        if (bucket == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            null
        } else {
            val radiusPx = (bucket * STEP_DP) * density
            BlurEffect(radiusX = radiusPx, radiusY = radiusPx, edgeTreatment = TileMode.Decal)
        }
    }

    fun forDp(blurDp: Float): RenderEffect? {
        if (blurDp <= 0.35f || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val bucket = (blurDp / STEP_DP).roundToInt().coerceIn(1, BUCKET_COUNT - 1)
        return effects[bucket]
    }

    private companion object {
        const val STEP_DP = 0.5f
        const val BUCKET_COUNT = 12 // 0.0dp .. 5.5dp in 0.5dp steps
    }
}

@Composable
internal fun rememberQuantizedBlurCache(): QuantizedBlurCache {
    val density = LocalDensity.current.density
    return remember(density) { QuantizedBlurCache(density) }
}

/**
 * Authentic Apple Music synced lyrics hierarchy:
 * - Active line shines at crisp full brightness & bold popped scale.
 * - Upcoming & sung lines progressively shrink and softly blur for cinematic depth-of-field.
 */
internal fun lineLook(distance: Int, expand: Float, synced: Boolean): LineLook {
    if (!synced) return LineLook(alpha = 0.88f, sizeSp = lerp(LIVE_PLAIN_SP, FULL_OTHER_SP, expand))
    val absDist = abs(distance)
    val liveAlpha = when (absDist) {
        0 -> 1f
        1 -> if (distance < 0) 0.40f else 0.56f
        2 -> 0.22f
        else -> 0.10f
    }
    val liveSize = when (absDist) {
        0 -> LIVE_ACTIVE_SP
        1 -> 18.2f
        else -> 16.0f
    }
    val fullAlpha = when {
        distance == 0 -> 1f
        distance > 0 -> (0.62f - (distance - 1) * 0.08f).coerceAtLeast(0.30f)
        else -> (0.28f + distance * 0.04f).coerceAtLeast(0.14f)
    }
    val fullSize = when {
        distance == 0 -> FULL_ACTIVE_SP
        absDist == 1 -> FULL_OTHER_SP
        else -> (FULL_OTHER_SP - (absDist - 1) * 1.1f).coerceAtLeast(22.2f)
    }
    return LineLook(alpha = lerp(liveAlpha, fullAlpha, expand), sizeSp = lerp(liveSize, fullSize, expand))
}

internal fun lineLook(distance: Float, expand: Float, synced: Boolean): LineLook {
    val below = floor(distance).toInt()
    val from = lineLook(below, expand, synced)
    val part = distance - below
    if (!synced || part == 0f) return from
    val to = lineLook(below + 1, expand, synced)
    return LineLook(alpha = lerp(from.alpha, to.alpha, part), sizeSp = lerp(from.sizeSp, to.sizeSp, part))
}

internal fun focusDelta(itemOffset: Int, itemSize: Int, viewportStart: Int, viewportEnd: Int, fraction: Float): Float =
    itemOffset + itemSize / 2f - (viewportStart + (viewportEnd - viewportStart) * fraction)

@Composable
private fun rememberLivePosition(positionMs: Long, isPlaying: Boolean): LongState {
    val live = remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, isPlaying) {
        live.longValue = positionMs
        if (!isPlaying) return@LaunchedEffect
        val reportedAt = SystemClock.elapsedRealtime()
        while (true) {
            delay(LIVE_TICK_MS)
            live.longValue = positionMs + (SystemClock.elapsedRealtime() - reportedAt)
        }
    }
    return live
}

/**
 * Apple Music-style synced & plain lyrics stage:
 * - Active line pops smoothly in scale & brightness while inactive lines shrink and softly blur
 *   with zero-allocation cached depth-of-field blur.
 * - Manually scrolling immediately clears blur so every line is sharp to read, then smoothly
 *   glides back with animation to the live active lyric ~1.8 seconds after scrolling stops.
 */
@Composable
internal fun LyricsStage(
    lyrics: Lyrics,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    expand: () -> Float,
    expanded: Boolean,
    topInset: Float,
    bottomInset: () -> Float,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = AuralisTheme.motion
    val spacing = AuralisTheme.spacing
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val blurCache = rememberQuantizedBlurCache()
    val hasRealSync = lyrics.isSynced
    val effectiveLyrics = remember(lyrics, durationMs) {
        if (lyrics.isSynced || durationMs <= 5_000L || lyrics.lines.isEmpty()) {
            lyrics
        } else {
            buildEstimatedSyncedLyrics(lyrics, durationMs)
        }
    }
    val synced = effectiveLyrics.isSynced
    val list = remember(effectiveLyrics) { LazyListState() }
    val livePosition = rememberLivePosition(positionMs, isPlaying)
    val active by remember(effectiveLyrics) { derivedStateOf { effectiveLyrics.activeLineIndex(livePosition.longValue + LEAD_MS) } }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    val scrollInProgress by remember { derivedStateOf { list.isScrollInProgress } }

    var manualBrowsing by remember(effectiveLyrics) { mutableStateOf(false) }
    var resumeTrigger by remember(effectiveLyrics) { mutableIntStateOf(0) }
    var didInitialSnap by remember(effectiveLyrics) { mutableStateOf(false) }

    // Detect manual user scroll, keep lyrics unblurred while browsing, then wait 1.8s after
    // drag + fling settle before smoothly animating right back to the active singing line.
    LaunchedEffect(dragged, scrollInProgress) {
        if (dragged) {
            manualBrowsing = true
        } else if (manualBrowsing && !scrollInProgress) {
            delay(FOLLOW_PAUSE_MS)
            manualBrowsing = false
            resumeTrigger++
        }
    }

    val currentExpand by rememberUpdatedState(expand)
    val currentBottomInset by rememberUpdatedState(bottomInset)
    val velocity = remember(effectiveLyrics) { FloatArray(1) }

    // Smoothly track the active lyric with critically damped Apple spring physics.
    // Never performs an abrupt teleport when returning from manual scroll — smoothly animates back!
    LaunchedEffect(effectiveLyrics, active, expanded, resumeTrigger, manualBrowsing) {
        if (!synced) return@LaunchedEffect
        if (expanded && manualBrowsing) return@LaunchedEffect
        val target = active.coerceAtLeast(0).coerceAtMost(effectiveLyrics.lines.lastIndex.coerceAtLeast(0))
        if (!didInitialSnap) {
            didInitialSnap = true
            list.scrollToItem(target)
        }
        var lastFrame = 0L
        var calmSince = 0L
        while (true) {
            val frame = withFrameNanos { it }
            if (dragged || manualBrowsing) {
                velocity[0] = 0f
                return@LaunchedEffect
            }
            val seconds = if (lastFrame == 0L) FRAME_S else ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(2 * FRAME_S)
            lastFrame = frame
            val info = list.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == target }
            if (item == null) {
                // Target scrolled off-screen (e.g., user browsed far away): glide smoothly back with animation!
                val viewportHeight = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(1)
                val targetOffset = -(viewportHeight * LIST_FOCUS * 0.65f).roundToInt()
                velocity[0] = 0f
                list.animateScrollToItem(index = target, scrollOffset = targetOffset)
                lastFrame = 0L
                continue
            }
            val delta = focusDelta(item.offset, item.size, info.viewportStartOffset, info.viewportEndOffset, LIST_FOCUS)
            val step = if (motion.reducedMotion) {
                velocity[0] = 0f
                delta
            } else {
                // Smooth Apple Music spring glide (critically damped so it eases gently into focus)
                velocity[0] += (FOLLOW_OMEGA * FOLLOW_OMEGA * delta - 2f * FOLLOW_OMEGA * velocity[0]) * seconds
                velocity[0] * seconds
            }
            var resting = abs(delta) <= 0.5f && abs(velocity[0]) < REST_SPEED
            if (!resting) {
                val blocked = abs(step) > 0.5f && abs(list.scrollBy(step)) < 0.01f
                if (blocked) {
                    velocity[0] = 0f
                    resting = true
                }
            }
            if (!resting) {
                calmSince = 0L
            } else {
                if (calmSince == 0L) calmSince = frame
                if ((frame - calmSince) / 1_000_000 >= SETTLE_MS) return@LaunchedEffect
            }
        }
    }

    val baseSp = lineLook(0, 1f, synced).sizeSp
    val fadePx = with(LocalDensity.current) { EdgeFade.toPx() }
    val liftPx = with(LocalDensity.current) { 5.dp.toPx() }
    val openLabel = stringResource(R.string.feature_player_open_lyrics)
    val tapInteraction = remember { MutableInteractionSource() }

    // Smoothly fade Apple Music depth-of-field blur out while browsing, and restore on auto-follow.
    // Stored as State<Float> so reading it inside graphicsLayer causes ZERO recompositions!
    val blurFactorState = animateFloatAsState(
        targetValue = if (synced && liquidGlassEnabled && !manualBrowsing && !dragged) 1f else 0f,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 260f),
        label = "lyricsBlurFactor",
    )

    BoxWithConstraints(modifier = modifier) {
        val anchor = if (synced) LIST_FOCUS else PLAIN_TOP
        val stageHeight = maxHeight
        Box(
            modifier = Modifier
                .fillMaxSize()
                .fadingEdges(
                    top = { lerp(topInset, 0f, currentExpand()) },
                    bottom = { currentBottomInset() },
                    fade = fadePx,
                )
                .then(
                    if (!expanded) {
                        Modifier.clickable(
                            interactionSource = tapInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = openLabel,
                            onClick = onExpand,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            LazyColumn(
                state = list,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val open = currentExpand()
                        val scale = lineLook(0, open, synced).sizeSp / baseSp
                        transformOrigin = TransformOrigin(0.5f, anchor)
                        scaleX = scale
                        scaleY = scale
                        val liveY = if (synced) (topInset + size.height - currentBottomInset()) / 2f else topInset + fadePx
                        translationY = (liveY - size.height * anchor) * (1f - open)
                    },
                userScrollEnabled = expanded,
                contentPadding = PaddingValues(
                    top = stageHeight * anchor,
                    bottom = stageHeight * (if (synced) 1f - LIST_FOCUS else PLAIN_BOTTOM),
                ),
                verticalArrangement = Arrangement.spacedBy(LINE_GAP),
            ) {
                itemsIndexed(effectiveLyrics.lines, key = { index, _ -> index }) { index, line ->
                    val isActiveLine = synced && index == active
                    val distance = animateFloatAsState(
                        targetValue = if (synced) (index - active).toFloat() else 0f,
                        animationSpec = if (motion.reducedMotion) {
                            snap()
                        } else {
                            spring(dampingRatio = 0.78f, stiffness = 220f)
                        },
                        label = "lyricDistance",
                    )
                    // Expressive Apple Music living shrink/expand focus pop + upward float
                    val activeFocusState = animateFloatAsState(
                        targetValue = if (isActiveLine) 1f else 0f,
                        animationSpec = if (motion.reducedMotion) {
                            snap()
                        } else {
                            spring(dampingRatio = 0.66f, stiffness = 250f)
                        },
                        label = "lyricFocusPop",
                    )
                    val start = line.startMs
                    val textLayout = remember { arrayOfNulls<TextLayoutResult>(1) }
                    Text(
                        text = line.text.ifBlank { BREAK },
                        style = AuralisTheme.typography.nowPlayingTitle.copy(
                            fontSize = baseSp.sp,
                            lineHeight = (baseSp * 1.24f).sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = AuralisTheme.colors.contentPrimary,
                        onTextLayout = { textLayout[0] = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm, vertical = 2.dp)
                            .graphicsLayer {
                                val open = currentExpand()
                                val dist = distance.value
                                val focus = activeFocusState.value
                                val blurAmt = blurFactorState.value
                                val look = lineLook(dist, open, synced)
                                val baseScale = look.sizeSp / lineLook(0, open, synced).sizeSp
                                // Active line swells gently while inactive lines shrink cleanly (Apple Music physics)
                                val popScale = baseScale * (0.97f + focus * 0.065f)
                                alpha = if (manualBrowsing && synced) {
                                    lerp(look.alpha, 0.88f, 1f - blurAmt)
                                } else {
                                    look.alpha
                                }
                                scaleX = popScale
                                scaleY = popScale
                                translationY = -liftPx * focus
                                transformOrigin = TransformOrigin(lerp(0.5f, 0f, open), 0.5f)
                                // Zero-allocation cached Apple Music progressive depth-of-field blur
                                renderEffect = if (synced && blurAmt > 0.02f) {
                                    val absDist = abs(dist)
                                    val blurDp = if (absDist <= 0.28f) {
                                        0f
                                    } else {
                                        ((absDist - 0.28f) * 1.85f).coerceAtMost(5.2f) * blurAmt
                                    }
                                    blurCache.forDp(blurDp)
                                } else {
                                    null
                                }
                            }
                            .centredLines(layout = { textLayout[0] }, amount = { 1f - currentExpand() })
                            .then(
                                if (expanded && hasRealSync && start != null) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                    ) {
                                        manualBrowsing = false
                                        onSeek(start)
                                        resumeTrigger++
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }

                effectiveLyrics.source?.takeIf { it.isNotBlank() }?.let { credit ->
                    item(key = "lyrics_source") {
                        Text(
                            text = credit,
                            style = AuralisTheme.typography.labelSmall,
                            color = AuralisTheme.colors.contentTertiary,
                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.lg),
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.centredLines(layout: () -> TextLayoutResult?, amount: () -> Float): Modifier = drawWithContent {
    val result = layout()
    val centred = amount()
    if (result == null || centred <= 0f) {
        drawContent()
        return@drawWithContent
    }
    val last = result.lineCount - 1
    for (line in 0..last) {
        val top = if (line == 0) 0f else result.getLineTop(line)
        val bottom = if (line == last) size.height else result.getLineBottom(line)
        val lineWidth = result.getLineRight(line) - result.getLineLeft(line)
        val shift = (size.width - lineWidth) / 2f - result.getLineLeft(line)
        clipRect(0f, top, size.width, bottom) {
            translate(left = shift * centred) { this@drawWithContent.drawContent() }
        }
    }
}

private fun Modifier.fadingEdges(top: () -> Float, bottom: () -> Float, fade: Float): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val height = size.height
        if (height <= 0f) return@drawWithContent
        val from = top().coerceIn(0f, height)
        val to = (height - bottom()).coerceIn(from, height)
        val ramp = fade.coerceAtMost((to - from) / 2f)
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                from / height to Color.Transparent,
                (from + ramp) / height to Color.Black,
                (to - ramp) / height to Color.Black,
                to / height to Color.Transparent,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

private val LINE_GAP = 22.dp
private val EdgeFade = 44.dp
private const val LIVE_PLAIN_SP = 17.5f
private const val LIVE_ACTIVE_SP = 23.5f
private const val FULL_ACTIVE_SP = 32f
private const val FULL_OTHER_SP = 25.5f
private const val LIST_FOCUS = 0.30f
private const val PLAIN_TOP = 0.05f
private const val PLAIN_BOTTOM = 0.4f
private const val FOLLOW_PAUSE_MS = 1_800L
private const val LIVE_TICK_MS = 50L
private const val LEAD_MS = 200L
private const val FOLLOW_OMEGA = 10.5f
private const val REST_SPEED = 6f
private const val FRAME_S = 0.016f
private const val SETTLE_MS = 300L
private const val BREAK = "♪"

/**
 * Generates smooth character-weighted pacing timestamps for plain untimed lyrics so tracks
 * without LRC files still smoothly animate, highlight, and scroll with playback across all scripts
 * (Devanagari, Gurmukhi, Latin, etc.).
 */
private fun buildEstimatedSyncedLyrics(lyrics: Lyrics, durationMs: Long): Lyrics {
    val lines = lyrics.lines
    if (lines.isEmpty()) return lyrics
    val introMs = (durationMs * 0.055).toLong().coerceIn(2_000L, 16_000L)
    val outroMs = (durationMs * 0.935).toLong().coerceAtLeast(introMs + 3_000L)
    val spanMs = (outroMs - introMs).coerceAtLeast(3_000L)

    val weights = lines.map { line ->
        val trimmed = line.text.trim()
        if (trimmed.isEmpty()) 14.0 else (trimmed.length.coerceIn(8, 72) + 12).toDouble()
    }
    val totalWeight = weights.sum().coerceAtLeast(1.0)
    var cumulative = 0.0
    val timed = lines.mapIndexed { index, line ->
        val start = introMs + ((cumulative / totalWeight) * spanMs).toLong()
        cumulative += weights[index]
        LyricLine(text = line.text, startMs = start)
    }
    return lyrics.copy(lines = timed)
}
