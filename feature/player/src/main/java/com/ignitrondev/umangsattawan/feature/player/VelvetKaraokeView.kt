/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.player

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlowingArtwork
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalLiquidGlassEnabled
import com.ignitrondev.umangsattawan.core.designsystem.theme.AppearancePreferences
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.LocalDisableAnimations
import com.ignitrondev.umangsattawan.domain.model.LyricLine
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.WordTimestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * High-precision frame-clock position state interpolating smoothly between player position ticks
 * via `withFrameNanos` for locked 60/120fps Apple Music word-level karaoke sweeps.
 *
 * Uses a monotonic clock anchor with drift correction so ExoPlayer's 250ms polling ticks never
 * reset or restart the frame loop (eliminating micro-stutters on word fills).
 */
@Composable
internal fun rememberKaraokePositionMs(
    positionMsFlow: StateFlow<Long>,
    isPlaying: Boolean,
): LongState {
    val reportedPos by positionMsFlow.collectAsStateWithLifecycle()
    val latestReported by rememberUpdatedState(reportedPos)
    val live = remember { mutableLongStateOf(reportedPos) }
    val disabledAnim = LocalDisableAnimations.current

    LaunchedEffect(isPlaying, disabledAnim) {
        if (!isPlaying) {
            live.longValue = latestReported
            return@LaunchedEffect
        }
        var basePositionMs = latestReported
        var baseElapsedMs = SystemClock.elapsedRealtime()
        var lastSeenReported = latestReported
        live.longValue = basePositionMs

        if (disabledAnim) {
            while (true) {
                delay(90L)
                val nowElapsed = SystemClock.elapsedRealtime()
                val currentReported = latestReported
                if (currentReported != lastSeenReported) {
                    lastSeenReported = currentReported
                    basePositionMs = currentReported
                    baseElapsedMs = nowElapsed
                }
                live.longValue = basePositionMs + (nowElapsed - baseElapsedMs)
            }
        } else {
            while (true) {
                withFrameNanos {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val currentReported = latestReported
                    val predicted = basePositionMs + (nowElapsed - baseElapsedMs)
                    if (currentReported != lastSeenReported) {
                        lastSeenReported = currentReported
                        val drift = currentReported - predicted
                        if (abs(drift) > 320L) {
                            // Hard seek or track change: snap immediately
                            basePositionMs = currentReported
                            baseElapsedMs = nowElapsed
                        } else {
                            // Gentle drift correction so word sweep never stutters backward
                            basePositionMs += (drift * 0.25f).toLong()
                        }
                    }
                    live.longValue = basePositionMs + (nowElapsed - baseElapsedMs)
                }
            }
        }
    }

    LaunchedEffect(reportedPos) {
        if (!isPlaying) {
            live.longValue = reportedPos
        }
    }

    return live
}

/**
 * Full-Screen Velvet Karaoke View (Apple Music / iOS 26 Style):
 * - Top Inline Track Header (Poster + Song Title + Artist) sits inside the top space of the
 *   scrolling lyrics list so skipping songs while in Lyrics mode immediately shows the new song's
 *   poster and details. As lyrics advance, the header naturally scrolls upward, blurs with the
 *   same progressive depth-of-field blur as past lyric lines, and fades into the top edge.
 * - Active singing line stays anchored in the middle of the stage (`anchorRatio = 0.44f`) with
 *   a 60/120fps damped spring physics scroll solver (zero `animateScrollToItem` jitter).
 * - Touching/holding or dragging lyrics temporarily clears the iOS Liquid Glass depth blur so every
 *   line and the top poster are crystal clear while browsing; releasing automatically re-syncs
 *   and restores the blur after 1.5 seconds with NO "Resume Autoscroll" button clutter.
 */
@Composable
internal fun VelvetKaraokeView(
    track: MusicTrack,
    lyrics: Lyrics,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    romanizeLine: suspend (String) -> String?,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val disabledAnim = LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val romanizeEnabled by AppearancePreferences.romanizeLyricsEnabled.collectAsStateWithLifecycle()
    val blurCache = rememberQuantizedBlurCache()

    val effectiveLyrics = remember(lyrics, durationMs) {
        if (lyrics.isSynced || durationMs <= 5_000L || lyrics.lines.isEmpty()) {
            lyrics
        } else {
            val introMs = (durationMs * 0.055).toLong().coerceIn(2_000L, 16_000L)
            val outroMs = (durationMs * 0.935).toLong().coerceAtLeast(introMs + 3_000L)
            val spanMs = (outroMs - introMs).coerceAtLeast(3_000L)
            val weights = lyrics.lines.map { (it.text.trim().length.coerceIn(8, 72) + 12).toDouble() }
            val total = weights.sum().coerceAtLeast(1.0)
            var acc = 0.0
            lyrics.copy(
                lines = lyrics.lines.mapIndexed { idx, line ->
                    val start = introMs + ((acc / total) * spanMs).toLong()
                    acc += weights[idx]
                    val end = introMs + ((acc / total) * spanMs).toLong()
                    line.copy(startMs = start, endMs = end)
                },
            )
        }
    }

    val synced = effectiveLyrics.isSynced
    val hasRealSync = lyrics.isSynced
    val livePosition = rememberKaraokePositionMs(positionMsFlow, isPlaying)
    val activeIndex by remember(effectiveLyrics) {
        derivedStateOf {
            if (!synced) -1
            else effectiveLyrics.activeLineIndex(livePosition.longValue + VelvetLyricsStyle.TimingTokens.lineOffsetMs)
        }
    }

    // Key listState by track.id + effectiveLyrics so skipping tracks starts cleanly at the top header
    val listState = remember(track.id, effectiveLyrics) { LazyListState() }
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var userHolding by remember(track.id) { mutableStateOf(false) }
    var userScrolling by remember(track.id, effectiveLyrics) { mutableStateOf(false) }
    var scrollResumeGeneration by remember(track.id, effectiveLyrics) { mutableIntStateOf(0) }
    var didInitialSnap by remember(track.id, effectiveLyrics) { mutableStateOf(false) }
    val scrollVelocity = remember(track.id, effectiveLyrics) { FloatArray(1) }

    val nestedScrollConnection = remember(track.id, effectiveLyrics) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 1.5f) {
                    userScrolling = true
                    scrollResumeGeneration++
                }
                return Offset.Zero
            }
        }
    }

    // Automatically re-sync 1.5 seconds after user finishes scrolling or holding — zero button needed
    LaunchedEffect(userScrolling, isDragged, userHolding, scrollResumeGeneration) {
        if (isDragged || userHolding) {
            if (isDragged) userScrolling = true
            return@LaunchedEffect
        }
        if (!userScrolling) return@LaunchedEffect
        delay((VelvetLyricsStyle.TimingTokens.userScrollResumeSec * 1_000f).toLong())
        userScrolling = false
    }

    val density = LocalDensity.current
    val fadePx = with(density) { 46.dp.toPx() }

    // Depth blur unblurs immediately when the user holds or scrolls the lyrics while iOS Liquid Glass is ON
    val blurFactor by animateFloatAsState(
        targetValue = if (synced && liquidGlassEnabled && !userScrolling && !userHolding && !isDragged) 1f else 0f,
        animationSpec = if (disabledAnim) snap() else spring(dampingRatio = 0.86f, stiffness = 280f),
        label = "karaokeBlurFactor",
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        val focusFraction = VelvetLyricsStyle.VisualTokens.anchorRatio

        // Continuous 60/120fps damped spring autoscroll engine that keeps the active lyric line
        // centered at `focusFraction` (44% of stage height) while past lines glide smoothly
        // underneath the pinned top track header and fade cleanly into the top edge mask.
        LaunchedEffect(track.id, effectiveLyrics, activeIndex, userScrolling, isDragged, userHolding) {
            if (!synced || userScrolling || isDragged || userHolding || effectiveLyrics.lines.isEmpty()) return@LaunchedEffect
            val targetLazyIndex = activeIndex.coerceIn(0, effectiveLyrics.lines.lastIndex)

            if (!didInitialSnap) {
                didInitialSnap = true
                if (targetLazyIndex == 0) {
                    listState.scrollToItem(0)
                } else {
                    val viewportPx = with(density) { viewportHeight.toPx() }
                    listState.scrollToItem(targetLazyIndex, -(viewportPx * focusFraction * 0.65f).toInt())
                }
            }

            var lastFrameNanos = 0L
            var settledSinceNanos = 0L
            while (true) {
                val frameNanos = withFrameNanos { it }
                if (userScrolling || isDragged || userHolding) {
                    scrollVelocity[0] = 0f
                    return@LaunchedEffect
                }
                val dt = if (lastFrameNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceAtMost(0.032f)
                }
                lastFrameNanos = frameNanos

                val info = listState.layoutInfo
                val targetItem = info.visibleItemsInfo.firstOrNull { it.index == targetLazyIndex }
                if (targetItem == null) {
                    val vpHeight = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(1)
                    val targetOffset = -(vpHeight * focusFraction * 0.65f).toInt()
                    scrollVelocity[0] = 0f
                    if (disabledAnim) {
                        listState.scrollToItem(targetLazyIndex, targetOffset)
                    } else {
                        listState.animateScrollToItem(targetLazyIndex, targetOffset)
                    }
                    lastFrameNanos = 0L
                    continue
                }

                val delta = focusDelta(
                    itemOffset = targetItem.offset,
                    itemSize = targetItem.size,
                    viewportStart = info.viewportStartOffset,
                    viewportEnd = info.viewportEndOffset,
                    fraction = focusFraction,
                )

                val step = if (disabledAnim) {
                    scrollVelocity[0] = 0f
                    delta
                } else {
                    // Critically damped spring: smooth Apple Music glide with zero overshoot or pop glitch
                    scrollVelocity[0] += (105f * delta - 20.5f * scrollVelocity[0]) * dt
                    scrollVelocity[0] * dt
                }

                var resting = abs(delta) <= 0.6f && abs(scrollVelocity[0]) < 5f
                if (!resting) {
                    val consumed = listState.scrollBy(step)
                    if (abs(step) > 0.6f && abs(consumed) < 0.02f) {
                        scrollVelocity[0] = 0f
                        resting = true
                    }
                }

                if (!resting) {
                    settledSinceNanos = 0L
                } else {
                    if (settledSinceNanos == 0L) settledSinceNanos = frameNanos
                    if ((frameNanos - settledSinceNanos) / 1_000_000L >= 260L) {
                        return@LaunchedEffect
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .pointerInput(track.id) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        userHolding = true
                        try {
                            do {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            userHolding = false
                            scrollResumeGeneration++
                        }
                    }
                }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val h = size.height
                    if (h <= 0f) return@drawWithContent
                    val frac = (fadePx / h).coerceIn(0.03f, 0.22f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            frac to Color.Black,
                            (1f - frac) to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 24.dp,
                    bottom = viewportHeight * (1f - focusFraction),
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(
                    items = effectiveLyrics.lines,
                    key = { index, _ -> "lyric_${track.id}_$index" },
                ) { index, line ->
                    val isActive = synced && index == activeIndex
                    val distance = if (synced && activeIndex >= 0) index - activeIndex else 0
                    val scale by animateFloatAsState(
                        targetValue = if (isActive) VelvetLyricsStyle.MotionTokens.activeScale else VelvetLyricsStyle.MotionTokens.restScale,
                        animationSpec = if (disabledAnim) snap() else spring(dampingRatio = 0.80f, stiffness = 260f),
                        label = "karaokeLineScale",
                    )
                    val targetAlpha = when {
                        !synced -> 0.88f
                        userScrolling || userHolding -> if (isActive) 1f else 0.78f
                        isActive -> 1f
                        abs(distance) == 1 -> if (distance > 0) 0.56f else 0.40f
                        else -> VelvetLyricsStyle.VisualTokens.dimAlpha
                    }
                    val lineAlpha by animateFloatAsState(
                        targetValue = targetAlpha,
                        animationSpec = if (disabledAnim) snap() else tween((VelvetLyricsStyle.MotionTokens.opacityTransitionSecs * 1000).toInt()),
                        label = "karaokeLineAlpha",
                    )

                    val romanized by produceState<String?>(initialValue = line.romanizedText, line.text, romanizeEnabled) {
                        value = when {
                            !romanizeEnabled || line.isInstrumental -> null
                            !line.romanizedText.isNullOrBlank() -> line.romanizedText
                            else -> romanizeLine(line.text)
                        }
                    }

                    val start = line.startMs
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm)
                            .graphicsLayer {
                                alpha = lineAlpha
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                renderEffect = if (synced && blurFactor > 0.02f && abs(distance) > 0) {
                                    val blurDp = (abs(distance) * 1.45f).coerceAtMost(4.5f) * blurFactor
                                    blurCache.forDp(blurDp)
                                } else {
                                    null
                                }
                            }
                            .then(
                                if (hasRealSync && start != null) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                    ) {
                                        userScrolling = false
                                        onSeek(start)
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (line.isInstrumental) {
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                InstrumentalDots(
                                    dotSizeDp = if (isActive) 9f else 6f,
                                    isPlaying = isPlaying && isActive,
                                )
                            }
                        } else {
                            KaraokeLyricLineText(
                                line = line,
                                isActive = isActive,
                                livePositionMs = livePosition,
                                activeColor = colors.contentPrimary,
                                dimColor = colors.contentPrimary.copy(alpha = 0.36f),
                            )

                            if (!romanized.isNullOrBlank()) {
                                Text(
                                    text = romanized!!,
                                    style = AuralisTheme.typography.bodySmall.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = colors.contentSecondary.copy(alpha = if (isActive) 0.90f else 0.58f),
                                )
                            }

                            if (!line.translationText.isNullOrBlank()) {
                                Text(
                                    text = line.translationText!!,
                                    style = AuralisTheme.typography.bodySmall.copy(fontSize = 14.sp),
                                    color = colors.contentTertiary.copy(alpha = if (isActive) 0.86f else 0.50f),
                                )
                            }
                        }
                    }
                }

                if (!effectiveLyrics.songwriter.isNullOrBlank() || !effectiveLyrics.source.isNullOrBlank()) {
                    item(key = "karaoke_credits_${track.id}") {
                        Column(
                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            effectiveLyrics.songwriter?.takeIf { it.isNotBlank() }?.let { writers ->
                                Text(
                                    text = "Written by $writers",
                                    style = AuralisTheme.typography.labelSmall,
                                    color = colors.contentSecondary,
                                )
                            }
                            effectiveLyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
                                Text(
                                    text = src,
                                    style = AuralisTheme.typography.labelSmall,
                                    color = colors.contentTertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KaraokeLyricLineText(
    line: LyricLine,
    isActive: Boolean,
    livePositionMs: LongState,
    activeColor: Color,
    dimColor: Color,
) {
    val baseSp = VelvetLyricsStyle.VisualTokens.baseFontSizeSp
    // Keep fontSize constant across active/inactive states so multi-line wrapping NEVER reflows
    // or causes a pop/jump glitch when a line becomes active; visual emphasis comes from the
    // smooth GPU scaleX/scaleY transform and word-level karaoke glow.
    val style = AuralisTheme.typography.nowPlayingTitle.copy(
        fontSize = (baseSp * 1.06f).sp,
        lineHeight = (baseSp * VelvetLyricsStyle.VisualTokens.lineHeightMultiplier).sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    )
    val words = line.words
    if (isActive && !words.isNullOrEmpty()) {
        val annotated = buildKaraokeAnnotatedString(
            words = words,
            positionMs = livePositionMs.longValue + VelvetLyricsStyle.TimingTokens.richsyncOffsetMs,
            activeColor = activeColor,
            dimColor = dimColor,
            bgColor = activeColor.copy(alpha = 0.64f),
        )
        Text(text = annotated, style = style, modifier = Modifier.fillMaxWidth())
    } else {
        Text(
            text = line.text,
            style = style,
            color = activeColor,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun buildKaraokeAnnotatedString(
    words: List<WordTimestamp>,
    positionMs: Long,
    activeColor: Color,
    dimColor: Color,
    bgColor: Color,
): AnnotatedString = buildAnnotatedString {
    for (word in words) {
        val dur = (word.endMs - word.startMs).coerceAtLeast(60L)
        val rawProgress = ((positionMs - word.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        // Smooth cubic ease-out curve for authentic Apple Music vocal sweep
        val eased = 1f - (1f - rawProgress) * (1f - rawProgress)
        val targetColor = if (word.isBackground) bgColor else activeColor
        val blended = androidx.compose.ui.graphics.lerp(dimColor, targetColor, eased)
        withStyle(
            SpanStyle(
                color = blended,
                fontSize = if (word.isBackground) 20.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
            ),
        ) {
            append(word.text)
        }
    }
}

/**
 * 3-dot breathing wave indicator rendered during >= 5s instrumental breaks.
 */
@Composable
internal fun InstrumentalDots(
    dotSizeDp: Float = 8f,
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val disabledAnim = LocalDisableAnimations.current
    val transition = rememberInfiniteTransition(label = "instrumentalDots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "instrumentalPhase",
    )
    val dotColor = AuralisTheme.colors.contentPrimary
    val effectivePhase = if (isPlaying && !disabledAnim) phase else 0f

    Canvas(
        modifier = modifier.size(width = (dotSizeDp * 5.2f).dp, height = (dotSizeDp * 1.8f).dp),
    ) {
        val baseR = (dotSizeDp / 2f).dp.toPx()
        val spacing = baseR * 3.1f
        val startX = baseR * 1.4f
        val cy = size.height / 2f
        for (i in 0 until 3) {
            val wave = 0.5f + 0.5f * sin(effectivePhase - i * 0.9f)
            val r = baseR * (0.72f + wave * 0.36f)
            val a = 0.34f + wave * 0.66f
            drawCircle(
                color = dotColor.copy(alpha = a),
                radius = r,
                center = Offset(startX + i * spacing, cy),
            )
        }
    }
}

internal class QuantizedBlurCache(private val density: Float) {
    private val buckets = arrayOfNulls<androidx.compose.ui.graphics.RenderEffect>(32)

    fun forDp(dp: Float): androidx.compose.ui.graphics.RenderEffect? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S || dp < 0.25f) return null
        val bucket = (dp * 4f).toInt().coerceIn(1, buckets.lastIndex)
        buckets[bucket]?.let { return it }
        val px = (bucket / 4f) * density
        val created = androidx.compose.ui.graphics.BlurEffect(
            radiusX = px,
            radiusY = px,
            edgeTreatment = androidx.compose.ui.graphics.TileMode.Decal,
        )
        buckets[bucket] = created
        return created
    }
}

@Composable
internal fun rememberQuantizedBlurCache(): QuantizedBlurCache {
    val density = LocalDensity.current.density
    return remember(density) { QuantizedBlurCache(density) }
}

internal data class LineLook(val alpha: Float, val sizeSp: Float)

internal fun lineLook(distance: Int, expand: Float, synced: Boolean): LineLook {
    val clampedExpand = expand.coerceIn(0f, 1f)
    if (!synced) {
        val size = 18f + 4f * clampedExpand
        return LineLook(alpha = 0.86f, sizeSp = size)
    }
    val liveAlpha = when (distance) {
        0 -> 1f
        1 -> 0.52f
        2 -> 0.28f
        else -> 0.14f
    }
    val fullAlpha = when {
        distance == 0 -> 1f
        distance == 1 -> 0.56f
        distance > 1 -> 0.34f
        else -> 0.24f
    }
    val liveSize = if (distance == 0) 20f else 17f
    val fullSize = if (distance == 0) 26f else 22f
    return LineLook(
        alpha = liveAlpha + (fullAlpha - liveAlpha) * clampedExpand,
        sizeSp = liveSize + (fullSize - liveSize) * clampedExpand,
    )
}

internal fun lineLook(distance: Float, expand: Float, synced: Boolean): LineLook {
    val floor = kotlin.math.floor(distance).toInt()
    val ceil = kotlin.math.ceil(distance).toInt()
    if (floor == ceil) return lineLook(floor, expand, synced)
    val t = distance - floor
    val a = lineLook(floor, expand, synced)
    val b = lineLook(ceil, expand, synced)
    return LineLook(
        alpha = a.alpha + (b.alpha - a.alpha) * t,
        sizeSp = a.sizeSp + (b.sizeSp - a.sizeSp) * t,
    )
}

internal fun focusDelta(
    itemOffset: Int,
    itemSize: Int,
    viewportStart: Int,
    viewportEnd: Int,
    fraction: Float,
): Float {
    val viewportHeight = (viewportEnd - viewportStart).coerceAtLeast(1)
    val desiredCenter = viewportStart + viewportHeight * fraction
    val itemCenter = itemOffset + itemSize * 0.5f
    return itemCenter - desiredCenter
}
