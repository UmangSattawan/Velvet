/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.AmbientBackdrop
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSlider
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.component.GlowingArtwork
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetOrbitalLoader
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.ui.formatDuration
import com.ignitrondev.umangsattawan.domain.model.LyricLine
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Velvet Full-Screen Landscape Study Mode:
 * - Opens either when tapping the top-right corner Velvet orb on Now Playing (`forcedLandscape = true`)
 *   OR automatically when the user is on the Now Playing screen with phone Auto-Rotate enabled and
 *   rotates the device to landscape.
 * - Rest of the app (Home, Search, Library, Settings) stays locked to clean Portrait so auto-rotate
 *   never shows a broken/stretched UI outside the player.
 * - Lyrics are OFF by default (`studyLyricsEnabled = false`); user enables them via the lyrics button.
 * - Lyrics render WITHOUT any box or border — pure flowing synced lines that rise from the bottom
 *   and fade out smoothly at the top and bottom edges (`fadingStudyLyricsMask`).
 * - Pressing the phone's Back button smoothly returns to normal Portrait Now Playing.
 */
@Composable
internal fun StudyModeLandscapeOverlay(
    forcedLandscape: Boolean,
    track: MusicTrack,
    isPlaying: Boolean,
    isBuffering: Boolean,
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    lyrics: Lyrics?,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onExitForcedLandscape: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isDeviceInLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // When the user presses Back to exit auto-rotated landscape Study Mode, temporarily hold
    // portrait until the physical device is upright again so it doesn't immediately flip back.
    var suppressAutoRotateToLandscape by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(context, suppressAutoRotateToLandscape) {
        if (!suppressAutoRotateToLandscape) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val isUprightPortrait = orientation <= 35 || orientation >= 325 || orientation in 155..205
                if (isUprightPortrait) {
                    suppressAutoRotateToLandscape = false
                }
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        onDispose {
            listener.disable()
        }
    }

    LaunchedEffect(forcedLandscape) {
        if (forcedLandscape) {
            suppressAutoRotateToLandscape = false
        }
    }

    val studyModeActive = forcedLandscape || (isDeviceInLandscape && !suppressAutoRotateToLandscape)

    // Manage Activity orientation and immersive fullscreen bars while NowPlayingScreen is active.
    DisposableEffect(forcedLandscape, suppressAutoRotateToLandscape, studyModeActive) {
        val activity = context.findActivity()
        val window = activity?.window
        val insetsController = if (window != null) WindowCompat.getInsetsController(window, view) else null

        if (activity != null) {
            activity.requestedOrientation = when {
                forcedLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                suppressAutoRotateToLandscape -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                else -> ActivityInfo.SCREEN_ORIENTATION_USER
            }
        }

        if (studyModeActive && activity != null) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            if (activity != null) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                insetsController?.show(WindowInsetsCompat.Type.systemBars())
                // Lock back to Portrait when leaving NowPlayingScreen so Home/Search/Library never rotate
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    // Phone Back button exits Study Mode back to normal portrait Now Playing.
    BackHandler(enabled = studyModeActive) {
        suppressAutoRotateToLandscape = true
        onExitForcedLandscape()
    }

    AnimatedVisibility(
        visible = studyModeActive,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
            scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 280f),
            ),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            scaleOut(
                targetScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 340f),
            ),
        modifier = Modifier.fillMaxSize(),
    ) {
        StudyModeContent(
            track = track,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            durationMs = durationMs,
            positionMsFlow = positionMsFlow,
            lyrics = lyrics,
            onTogglePlayPause = onTogglePlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onSeek = onSeek,
        )
    }
}

@Composable
private fun StudyModeContent(
    track: MusicTrack,
    isPlaying: Boolean,
    isBuffering: Boolean,
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    lyrics: Lyrics?,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    val colors = AuralisTheme.colors
    val typography = AuralisTheme.typography
    var controlsVisible by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    // Lyrics are OFF by default in Study Mode; the user turns them on manually when desired.
    var studyLyricsEnabled by rememberSaveable { mutableStateOf(false) }

    val hasLyrics = lyrics != null && lyrics.lines.isNotEmpty()
    val showLiveLyrics = hasLyrics && studyLyricsEnabled
    val activelyShowingLyrics = showLiveLyrics && !controlsVisible

    // Auto-hide controls after 3.5 seconds of inactivity so the study clock / lyrics stay clean.
    LaunchedEffect(controlsVisible, interactionTick) {
        if (controlsVisible) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    val bumpControls: () -> Unit = {
        controlsVisible = true
        interactionTick++
    }

    val posterScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.95f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "studyPosterScale",
    )

    // When flowing lyrics are actively shown below (and controls are hidden), the clock gently
    // compacts and glides upward; when controls are tapped (or lyrics are off), it smoothly
    // expands back to the full 84.sp hero clock with zero gap above the transport buttons.
    val clockFontSize by animateFloatAsState(
        targetValue = if (activelyShowingLyrics) 58f else 84f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 260f),
        label = "studyClockSize",
    )
    val amPmFontSize by animateFloatAsState(
        targetValue = if (activelyShowingLyrics) 17f else 22f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 260f),
        label = "studyAmPmSize",
    )
    val dateFontSize by animateFloatAsState(
        targetValue = if (activelyShowingLyrics) 17f else 22f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 260f),
        label = "studyDateSize",
    )
    val sectionGap by animateDpAsState(
        targetValue = if (activelyShowingLyrics) 8.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 260f),
        label = "studySectionGap",
    )

    val lowerStage = when {
        controlsVisible -> StudyLowerStage.Controls
        showLiveLyrics -> StudyLowerStage.Lyrics
        else -> StudyLowerStage.Hidden
    }

    val posterShape = remember { RoundedCornerShape(28.dp) }
    val rootTapSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("study_mode_overlay")
            .clickable(
                interactionSource = rootTapSource,
                indication = null,
                onClick = {
                    controlsVisible = !controlsVisible
                    if (controlsVisible) interactionTick++
                },
            ),
    ) {
        // Warm ambient artwork wash background
        AmbientBackdrop(uri = track.artworkUri, vivid = true)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 32.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(34.dp),
        ) {
            // LEFT PANE: Poster + Centered Song Title & Artist
            Column(
                modifier = Modifier
                    .weight(0.43f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val posterSide = minOf(maxWidth * 0.84f, maxHeight * 0.78f, 244.dp)
                    if (posterSide > 48.dp) {
                        GlowingArtwork(
                            uri = track.artworkUri,
                            contentDescription = track.title,
                            shape = posterShape,
                            modifier = Modifier
                                .size(posterSide)
                                .graphicsLayer {
                                    scaleX = posterScale
                                    scaleY = posterScale
                                },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = track.title,
                    style = typography.nowPlayingTitle.copy(
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.contentPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .basicMarquee(iterations = Int.MAX_VALUE, velocity = 30.dp),
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = track.artistNames.ifBlank { "Velvet" },
                    style = typography.body.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.contentSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                )
            }

            // RIGHT PANE: Study Clock + Date + Seekbar + Smoothly Animated Controls / Flowing Lyrics
            // Always centered vertically so transitions in and out glide with spring physics and never snap.
            Column(
                modifier = Modifier
                    .weight(0.57f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                // Top Row: Live Study Clock + discreet Lyrics Toggle orb when controls are visible
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StudyClockHeader(
                        clockSizeSp = clockFontSize,
                        amPmSizeSp = amPmFontSize,
                        dateSizeSp = dateFontSize,
                        modifier = Modifier.weight(1f),
                    )

                    // Minimal Lyrics mode toggle orb appears when controls are tapped & lyrics exist
                    AnimatedVisibility(
                        visible = controlsVisible && hasLyrics,
                        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            scaleIn(initialScale = 0.85f),
                        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                            scaleOut(targetScale = 0.85f),
                    ) {
                        StudyLyricsToggleOrb(
                            active = studyLyricsEnabled,
                            onClick = {
                                studyLyricsEnabled = !studyLyricsEnabled
                                bumpControls()
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(sectionGap))

                // Interactive Seekbar + Timestamps (isolated StateFlow collection)
                StudySeekBarSection(
                    trackId = track.id,
                    positionMsFlow = positionMsFlow,
                    durationMs = durationMs,
                    onSeek = { targetMs ->
                        onSeek(targetMs)
                        if (controlsVisible) interactionTick++
                    },
                )

                        StudyLowerStageHost(
                            lowerStage = lowerStage,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            lyrics = lyrics,
                            positionMsFlow = positionMsFlow,
                            durationMs = durationMs,
                            onPrevious = {
                                onPrevious()
                                bumpControls()
                            },
                            onTogglePlayPause = {
                                onTogglePlayPause()
                                bumpControls()
                            },
                            onNext = {
                                onNext()
                                bumpControls()
                            },
                            onLyricsTap = {
                                controlsVisible = true
                                interactionTick++
                            },
                        )
            }
        }
    }
}

@Composable
private fun StudyLowerStageHost(
    lowerStage: StudyLowerStage,
    isPlaying: Boolean,
    isBuffering: Boolean,
    lyrics: Lyrics?,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onLyricsTap: () -> Unit,
) {
    // Unified Lower Stage with smooth spring SizeTransform in BOTH directions:
    // - Controls: always sits directly 18.dp below the seekbar (zero gap, whether lyrics are ON or OFF).
    // - Lyrics: smoothly expands unboxed flowing lyrics when controls auto-hide and lyrics are enabled.
    // - Hidden: smoothly collapses to 0.dp so the clock and seekbar glide back to center without jumping.
    AnimatedContent(
        targetState = lowerStage,
        transitionSpec = {
            val enterTransition = fadeIn(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + slideInVertically(
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 260f),
            ) { fullHeight -> fullHeight / 4 } + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 260f),
            )
            val exitTransition = fadeOut(
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
            ) + slideOutVertically(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 300f),
            ) { fullHeight -> fullHeight / 4 } + scaleOut(
                targetScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 300f),
            )
            (enterTransition togetherWith exitTransition).using(
                SizeTransform(clip = false) { _, _ ->
                    spring(dampingRatio = 0.84f, stiffness = 260f)
                },
            )
        },
        label = "studyLowerStageTransition",
        modifier = Modifier.fillMaxWidth(),
    ) { stage ->
        when (stage) {
            StudyLowerStage.Controls -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    StudyTransportControlsRow(
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        onPrevious = onPrevious,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                    )
                }
            }
            StudyLowerStage.Lyrics -> {
                if (lyrics != null) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        StudyFlowingLyricsStage(
                            lyrics = lyrics,
                            positionMsFlow = positionMsFlow,
                            durationMs = durationMs,
                            isPlaying = isPlaying,
                            onTap = onLyricsTap,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(152.dp),
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.fillMaxWidth())
                }
            }
            StudyLowerStage.Hidden -> {
                Spacer(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private enum class StudyLowerStage {
    Hidden,
    Controls,
    Lyrics,
}

/**
 * Isolated live clock & date composable so time ticks never recompose the rest of Study Mode.
 */
@Composable
private fun StudyClockHeader(
    clockSizeSp: Float,
    amPmSizeSp: Float,
    dateSizeSp: Float,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val typography = AuralisTheme.typography
    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm", Locale.US) }
    val amPmFormatter = remember { DateTimeFormatter.ofPattern("a", Locale.US) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US) }

    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            val delayMs = (60 - now.second) * 1_000L
            delay(delayMs.coerceIn(1_000L, 30_000L))
        }
    }

    val timeText = remember(now.hour, now.minute) { now.format(timeFormatter) }
    val amPmText = remember(now.hour) { now.format(amPmFormatter).uppercase(Locale.US) }
    val dateText = remember(now.dayOfYear) { now.format(dateFormatter) }

    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = timeText,
                style = typography.wordmark.copy(
                    fontSize = clockSizeSp.sp,
                    lineHeight = (clockSizeSp * 1.02f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-2.2).sp,
                    fontFeatureSettings = "tnum",
                ),
                color = colors.contentPrimary,
                maxLines = 1,
            )
            Text(
                text = amPmText,
                style = typography.sectionTitle.copy(
                    fontSize = amPmSizeSp.sp,
                    lineHeight = (amPmSizeSp * 1.2f).sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                ),
                color = colors.contentSecondary,
                maxLines = 1,
                modifier = Modifier.padding(bottom = (clockSizeSp * 0.13f).dp),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = dateText,
            style = typography.sectionTitle.copy(
                fontSize = dateSizeSp.sp,
                lineHeight = (dateSizeSp * 1.25f).sp,
                fontWeight = FontWeight.Medium,
            ),
            color = colors.contentSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StudySeekBarSection(
    trackId: String,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    onSeek: (Long) -> Unit,
) {
    val colors = AuralisTheme.colors
    val duration = durationMs.coerceAtLeast(0L)
    val positionMsState = positionMsFlow.collectAsStateWithLifecycle()
    var dragFraction by remember(trackId) { mutableStateOf<Float?>(null) }
    var optimisticSeekMs by remember(trackId) { mutableStateOf<Long?>(null) }

    LaunchedEffect(optimisticSeekMs) {
        if (optimisticSeekMs != null) {
            delay(850L)
            optimisticSeekMs = null
        }
    }
    LaunchedEffect(positionMsState.value, optimisticSeekMs) {
        val target = optimisticSeekMs ?: return@LaunchedEffect
        if (abs(positionMsState.value - target) < 1_500L) {
            optimisticSeekMs = null
        }
    }

    val displayedMs by remember(trackId, duration) {
        derivedStateOf {
            when {
                dragFraction != null -> (dragFraction!! * duration).toLong()
                optimisticSeekMs != null -> optimisticSeekMs!!
                else -> positionMsState.value
            }
        }
    }
    val fractionProvider = remember(trackId, duration) {
        {
            if (duration > 0L) (displayedMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        GlassSlider(
            valueProvider = fractionProvider,
            onValueChange = { dragFraction = it },
            onValueChangeFinished = {
                val finalFraction = dragFraction
                if (finalFraction != null && duration > 0L) {
                    val targetMs = (finalFraction * duration).toLong().coerceIn(0L, duration)
                    optimisticSeekMs = targetMs
                    onSeek(targetMs)
                }
                dragFraction = null
            },
            contentDescription = stringResource(R.string.feature_player_seek),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDuration(displayedMs),
                style = AuralisTheme.typography.timestamp.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.contentSecondary,
            )
            Text(
                text = if (duration > 0L) formatDuration(duration) else "--:--",
                style = AuralisTheme.typography.timestamp.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.contentSecondary,
            )
        }
    }
}

/**
 * Velvet's custom Liquid Glass transport deck for Study Mode:
 * - Sculpted asymmetric tactile pill shapes rendered in Velvet's signature True Dark Liquid Glass.
 */
@Composable
private fun StudyTransportControlsRow(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val prevShape = remember {
        RoundedCornerShape(
            topStart = 34.dp,
            bottomStart = 34.dp,
            topEnd = 18.dp,
            bottomEnd = 18.dp,
        )
    }
    val centerShape = remember { RoundedCornerShape(24.dp) }
    val nextShape = remember {
        RoundedCornerShape(
            topStart = 18.dp,
            bottomStart = 18.dp,
            topEnd = 34.dp,
            bottomEnd = 34.dp,
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudySidePillButton(
            icon = AuralisIcons.SkipPrevious,
            contentDescription = stringResource(R.string.feature_player_previous),
            shape = prevShape,
            onClick = onPrevious,
            modifier = Modifier.testTag("study_previous_button"),
        )
        StudyCenterPlayPausePill(
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            shape = centerShape,
            onClick = onTogglePlayPause,
            modifier = Modifier.testTag("study_play_pause_button"),
        )
        StudySidePillButton(
            icon = AuralisIcons.SkipNext,
            contentDescription = stringResource(R.string.feature_player_next),
            shape = nextShape,
            onClick = onNext,
            modifier = Modifier.testTag("study_next_button"),
        )
    }
}

@Composable
private fun StudySidePillButton(
    icon: ImageVector,
    contentDescription: String,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    GlassSurface(
        modifier = modifier
            .width(82.dp)
            .height(64.dp)
            .pressScale(interactionSource)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.contentPrimary, bounded = true),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        shape = shape,
        style = GlassStyle.Floating,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = colors.contentPrimary,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun StudyCenterPlayPausePill(
    isPlaying: Boolean,
    isBuffering: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val description = stringResource(if (isPlaying) R.string.feature_player_pause else R.string.feature_player_play)
    val fillTint by animateColorAsState(
        targetValue = if (isPlaying) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.20f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "studyPlayPillFill",
    )
    val glyphTint by animateColorAsState(
        targetValue = if (isPlaying) Color(0xFF101014) else colors.contentPrimary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "studyPlayPillGlyph",
    )

    GlassSurface(
        modifier = modifier
            .width(114.dp)
            .height(64.dp)
            .pressScale(interactionSource)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = glyphTint, bounded = true),
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick,
            ),
        shape = shape,
        style = GlassStyle.Floating,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fillTint),
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering) {
                VelvetOrbitalLoader(
                    size = 28.dp,
                    color = glyphTint,
                    showBars = false,
                )
            } else {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(initialScale = 0.80f))
                            .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMedium)) + scaleOut(targetScale = 0.80f))
                    },
                    label = "studyPlayPauseGlyph",
                ) { playing ->
                    Icon(
                        imageVector = if (playing) AuralisIcons.Pause else AuralisIcons.Play,
                        contentDescription = description,
                        tint = glyphTint,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyLyricsToggleOrb(
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val fill by animateColorAsState(
        targetValue = if (active) Color.White else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "studyLyricsToggleFill",
    )
    val tint by animateColorAsState(
        targetValue = if (active) Color(0xFF101014) else colors.contentPrimary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "studyLyricsToggleTint",
    )

    GlassSurface(
        modifier = Modifier
            .size(44.dp)
            .testTag("study_lyrics_toggle_button")
            .pressScale(interactionSource)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = tint, bounded = true),
                role = Role.Button,
                onClickLabel = stringResource(R.string.feature_player_study_lyrics_toggle),
                onClick = onClick,
            ),
        shape = CircleShape,
        style = GlassStyle.Floating,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AuralisIcons.Lyrics,
                contentDescription = stringResource(R.string.feature_player_study_lyrics_toggle),
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

/**
 * Unboxed Flowing Study Lyrics Stage:
 * - Zero box, zero border, zero card fill — lyrics float directly over the ambient wash below the seekbar.
 * - Lines rise smoothly from the bottom of the landscape screen with spring physics, shine at the
 *   focus zone, and fade out into transparency at the top and bottom edges (`fadingStudyLyricsMask`).
 */
@Composable
private fun StudyFlowingLyricsStage(
    lyrics: Lyrics,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val typography = AuralisTheme.typography
    val motion = AuralisTheme.motion
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()

    val effectiveLyrics = remember(lyrics, durationMs) {
        if (lyrics.isSynced || durationMs <= 5_000L || lyrics.lines.isEmpty()) {
            lyrics
        } else {
            estimateStudySyncedLyrics(lyrics, durationMs)
        }
    }

    val liveMs = remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, isPlaying) {
        liveMs.longValue = positionMs
        if (!isPlaying) return@LaunchedEffect
        val reportedAt = SystemClock.elapsedRealtime()
        while (true) {
            delay(50L)
            liveMs.longValue = positionMs + (SystemClock.elapsedRealtime() - reportedAt)
        }
    }

    val activeIndex by remember(effectiveLyrics) {
        derivedStateOf {
            effectiveLyrics.activeLineIndex(liveMs.longValue + 200L)
                .coerceIn(0, (effectiveLyrics.lines.size - 1).coerceAtLeast(0))
        }
    }

    val listState = remember(effectiveLyrics) { LazyListState() }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    val scrollInProgress by remember { derivedStateOf { listState.isScrollInProgress } }
    var manualBrowsing by remember(effectiveLyrics) { mutableStateOf(false) }
    var resumeTrigger by remember(effectiveLyrics) { mutableIntStateOf(0) }
    var didInitialSnap by remember(effectiveLyrics) { mutableStateOf(false) }
    val velocity = remember(effectiveLyrics) { FloatArray(1) }
    val liquidGlassEnabled = com.ignitrondev.umangsattawan.core.designsystem.component.LocalLiquidGlassEnabled.current
    val blurCache = rememberQuantizedBlurCache()

    LaunchedEffect(dragged, scrollInProgress) {
        if (dragged) {
            manualBrowsing = true
        } else if (manualBrowsing && !scrollInProgress) {
            delay(1_800L)
            manualBrowsing = false
            resumeTrigger++
        }
    }

    // Smoothly glide the active lyric line into focus; returns with animation after manual scroll.
    LaunchedEffect(effectiveLyrics, activeIndex, resumeTrigger, manualBrowsing) {
        if (manualBrowsing) return@LaunchedEffect
        val target = activeIndex.coerceIn(0, (effectiveLyrics.lines.size - 1).coerceAtLeast(0))
        if (!didInitialSnap) {
            didInitialSnap = true
            listState.scrollToItem(target)
        }
        var lastFrame = 0L
        var calmSince = 0L
        while (true) {
            val frame = withFrameNanos { it }
            if (dragged || manualBrowsing) {
                velocity[0] = 0f
                return@LaunchedEffect
            }
            val seconds = if (lastFrame == 0L) 0.016f else ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(0.032f)
            lastFrame = frame
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == target }
            if (item == null) {
                val viewportHeight = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(1)
                val targetOffset = -(viewportHeight * STUDY_LYRICS_FOCUS * 0.65f).toInt()
                velocity[0] = 0f
                listState.animateScrollToItem(index = target, scrollOffset = targetOffset)
                lastFrame = 0L
                continue
            }
            val delta = focusDelta(item.offset, item.size, info.viewportStartOffset, info.viewportEndOffset, STUDY_LYRICS_FOCUS)
            val step = if (motion.reducedMotion) {
                velocity[0] = 0f
                delta
            } else {
                velocity[0] += (115f * delta - 21.5f * velocity[0]) * seconds
                velocity[0] * seconds
            }
            var resting = abs(delta) <= 0.5f && abs(velocity[0]) < 6f
            if (!resting) {
                val blocked = abs(step) > 0.5f && abs(listState.scrollBy(step)) < 0.01f
                if (blocked) {
                    velocity[0] = 0f
                    resting = true
                }
            }
            if (!resting) {
                calmSince = 0L
            } else {
                if (calmSince == 0L) calmSince = frame
                if ((frame - calmSince) / 1_000_000 >= 280L) return@LaunchedEffect
            }
        }
    }

    val density = LocalDensity.current
    val topFadePx = with(density) { 26.dp.toPx() }
    val bottomFadePx = with(density) { 34.dp.toPx() }
    val liftPx = with(density) { 3.5.dp.toPx() }
    val tapInteraction = remember { MutableInteractionSource() }
    val blurFactorState = animateFloatAsState(
        targetValue = if (liquidGlassEnabled && !manualBrowsing && !dragged) 1f else 0f,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 260f),
        label = "studyLyricsBlurFactor",
    )

    BoxWithConstraints(
        modifier = modifier
            .fadingStudyLyricsMask(topFadePx = topFadePx, bottomFadePx = bottomFadePx)
            .clickable(
                interactionSource = tapInteraction,
                indication = null,
                onClick = onTap,
            ),
    ) {
        val stageHeight = maxHeight
        LazyColumn(
            state = listState,
            userScrollEnabled = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = stageHeight * STUDY_LYRICS_FOCUS,
                bottom = stageHeight * (1f - STUDY_LYRICS_FOCUS),
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(
                items = effectiveLyrics.lines,
                key = { index, _ -> index },
                contentType = { _, _ -> "study_lyric_line" },
            ) { index, line ->
                val isActive = index == activeIndex
                val distanceState = animateFloatAsState(
                    targetValue = (index - activeIndex).toFloat(),
                    animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 240f),
                    label = "studyLyricDist",
                )
                val activeFocusState = animateFloatAsState(
                    targetValue = if (isActive) 1f else 0f,
                    animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.66f, stiffness = 250f),
                    label = "studyLyricFocus",
                )

                Text(
                    text = line.text.ifBlank { "♪" },
                    style = typography.nowPlayingTitle.copy(
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = colors.contentPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp)
                        .graphicsLayer {
                            val dist = distanceState.value
                            val focus = activeFocusState.value
                            val blurAmt = blurFactorState.value
                            val absDist = abs(dist)
                            val targetAlpha = when {
                                absDist < 0.25f -> 1f
                                dist < 0f -> (0.28f - (absDist - 1f).coerceAtLeast(0f) * 0.14f).coerceIn(0.06f, 0.30f)
                                else -> (0.58f - (absDist - 1f).coerceAtLeast(0f) * 0.16f).coerceIn(0.14f, 0.58f)
                            }
                            val shrinkPenalty = ((absDist - 1f).coerceAtLeast(0f) * 0.03f).coerceAtMost(0.08f)
                            val scale = (0.85f - shrinkPenalty + focus * 0.18f).coerceIn(0.78f, 1.04f)
                            alpha = if (manualBrowsing) {
                                targetAlpha + (0.88f - targetAlpha) * (1f - blurAmt)
                            } else {
                                targetAlpha
                            }
                            scaleX = scale
                            scaleY = scale
                            translationY = -liftPx * focus
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            renderEffect = if (blurAmt > 0.02f) {
                                val blurDp = if (absDist <= 0.30f) {
                                    0f
                                } else {
                                    ((absDist - 0.30f) * 1.55f).coerceAtMost(4.2f) * blurAmt
                                }
                                blurCache.forDp(blurDp)
                            } else {
                                null
                            }
                        },
                )
            }
        }
    }
}

private fun Modifier.fadingStudyLyricsMask(
    topFadePx: Float,
    bottomFadePx: Float,
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height
        if (h <= 0f) return@drawWithContent
        val topStop = (topFadePx / h).coerceIn(0.05f, 0.38f)
        val bottomStop = (1f - (bottomFadePx / h)).coerceIn(0.62f, 0.95f)
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                topStop to Color.Black,
                bottomStop to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

private fun estimateStudySyncedLyrics(lyrics: Lyrics, durationMs: Long): Lyrics {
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val STUDY_LYRICS_FOCUS = 0.34f
private const val CONTROLS_AUTO_HIDE_MS = 3_500L
