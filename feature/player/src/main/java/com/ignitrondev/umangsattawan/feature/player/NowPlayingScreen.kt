/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.player

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.AmbientBackdrop
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassIconButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassLayers
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.component.GlowingArtwork
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetOrbitalLoader
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetElasticSlider
import com.ignitrondev.umangsattawan.core.designsystem.component.prefetchArtworkAndWash
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.PlayerPaletteExtractor
import com.ignitrondev.umangsattawan.core.share.ShareCard
import com.ignitrondev.umangsattawan.core.share.ShareSheet
import com.ignitrondev.umangsattawan.core.ui.MessageState
import com.ignitrondev.umangsattawan.core.ui.formatDuration
import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.player.RepeatMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt
import com.ignitrondev.umangsattawan.core.designsystem.R as DesignR
import com.ignitrondev.umangsattawan.core.share.R as ShareR

/**
 * Velvet Now Playing Screen:
 * - Zero touch pass-through to screens behind the player.
 * - Top-right corner displays Velvet's transparent logo PNG in an iOS floating glass orb.
 * - Lyrics pill disappears completely when lyrics are unavailable; tapping it morphs smoothly
 *   into Apple Music-style full-screen lyrics (everything slides up cleanly, inactive lines blurred).
 * - Individual comma-separated artist names are directly clickable (with zero highlight clutter)
 *   to open each artist's full immersive page.
 * - All circular buttons use iOS Floating Liquid Glass refraction matching the bottom nav bar,
 *   with smooth press/hold spring bounce animations.
 * - Bottom bar features Share, Queue (no X / no white handle bar), and More (3-dot blurred glass
 *   Track & High-Quality Audio Details popup).
 */
@Composable
fun NowPlayingScreen(
    onCollapse: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    artworkModifier: @Composable (renderInOverlay: Boolean) -> Modifier = { Modifier },
    revealModifier: Modifier = Modifier,
    viewModel: NowPlayingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val like by viewModel.like.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshLike() }
    val track = state.currentTrack
    if (track == null) {
        MessageState(stringResource(R.string.feature_player_nothing))
        return
    }

    val motion = AuralisTheme.motion
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val context = LocalContext.current
    val lyrics = (lyricsState as? LyricsUiState.Shown)?.lyrics

    // Proactively prefetch next & previous queue track artworks + washes + palettes in RAM so song skipping
    // swaps covers & ambient backdrops instantaneously with zero black flash.
    LaunchedEffect(state.currentIndex, state.queue.size) {
        val nextUri = state.queue.getOrNull(state.currentIndex + 1)?.artworkUri
        val prevUri = state.queue.getOrNull(state.currentIndex - 1)?.artworkUri
        prefetchArtworkAndWash(context, nextUri)
        prefetchArtworkAndWash(context, prevUri)
        PlayerPaletteExtractor.prewarmNext(context, nextUri)
    }

    var sharing by remember { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var studyModeOpen by rememberSaveable { mutableStateOf(false) }

    if (sharing) {
        val kind = stringResource(if (track.isVideo) ShareR.string.core_share_kind_video else ShareR.string.core_share_kind_song)
        ShareSheet(
            card = ShareCard(
                title = track.title,
                subtitle = listOf(kind, track.artistNames).filter { it.isNotBlank() }.joinToString(" • "),
                artworkUri = track.artworkUri,
                link = viewModel.shareLink(track),
            ),
            onDismiss = { sharing = false },
        )
    }

    // Sticky user preference for Lyrics view: once opened by tapping the Lyrics button,
    // skipping to another song automatically displays lyrics if the new song has lyrics,
    // or falls back to the album cover if the new song has no lyrics.
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    val showingLyrics = lyricsOpen && lyrics != null

    BackHandler(enabled = studyModeOpen || moreOpen || queueOpen || showingLyrics) {
        when {
            studyModeOpen -> studyModeOpen = false
            moreOpen -> moreOpen = false
            queueOpen -> queueOpen = false
            showingLyrics -> lyricsOpen = false
        }
    }

    val morphSpec: FiniteAnimationSpec<Float> =
        if (motion.reducedMotion) snap() else spring(dampingRatio = 0.84f, stiffness = 310f)
    val lyricsProgressState = animateFloatAsState(
        targetValue = if (showingLyrics) 1f else 0f,
        animationSpec = morphSpec,
        label = "appleLyricsMorph",
    )
    val lyricsProgress = remember { { lyricsProgressState.value.coerceIn(0f, 1f) } }
    val showTopBar by remember { derivedStateOf { lyricsProgress() < 0.99f } }
    val showArtwork by remember { derivedStateOf { lyricsProgress() < 0.98f } }
    val showLyricsStage by remember(lyrics) { derivedStateOf { lyrics != null && lyricsProgress() > 0.01f } }

    // Authentic Apple Music bouncy cover-art shrink on pause / expand on play.
    // Applied directly to the artwork layout size so the mini-player -> Now Playing shared
    // element lands at the exact paused or playing size with ZERO post-transition jump.
    val playArtScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.90f,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.64f, stiffness = 340f),
        label = "playerArtBreathScale",
    )
    // Drop shared artwork out of the SharedTransitionLayout overlay immediately whenever any
    // popup, sheet, lyrics, or landscape mode is active.
    val overlayBlockingArtwork = moreOpen || queueOpen || showingLyrics || studyModeOpen || sharing

    // Always blur the background behind ANY popup (Queue, More, Share) regardless of Liquid Glass toggle
    val overlayBlurDp by animateDpAsState(
        targetValue = if (moreOpen || queueOpen || sharing) 18.dp else 0.dp,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "popupBackdropBlur",
    )

    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 44.dp.toPx() }

    val handleArtistTap: (ArtistRef) -> Unit = { artist ->
        viewModel.resolveArtist(artist) { artistId ->
            onOpenArtist(artistId)
        }
    }

    // Root intercepts all unhandled background taps so ZERO touches ever bleed through to screens behind!
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        GlassLayers(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && overlayBlurDp > 0.5.dp) {
                        Modifier.blur(overlayBlurDp)
                    } else {
                        Modifier
                    },
                ),
            overlay = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.systemBars)
                        .padding(horizontal = spacing.screenGutter),
                ) {
                    // Top Bar smoothly collapses when lyrics open so the pinned lyrics track header
                    // sits comfortably below the status bar with clean breathing room.
                    CollapsibleBlock(progress = lyricsProgress) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HeaderHeight),
                        ) {
                            if (showTopBar) {
                                PlayerTopBar(
                                    onCollapse = onCollapse,
                                    onOpenStudyMode = { studyModeOpen = true },
                                    modifier = Modifier.graphicsLayer {
                                        alpha = (1f - lyricsProgress() * 1.45f).coerceIn(0f, 1f)
                                    },
                                )
                            }
                        }
                    }

                    // Center Stage: Album Artwork <-> Pinned Track Header + Synced Lyrics
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (showLyricsStage && lyrics != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = lyricsProgress()
                                        alpha = p
                                        translationY = (1f - p) * slideOffsetPx
                                    },
                            ) {
                                Spacer(modifier = Modifier.height(22.dp))
                                LyricsTopHeader(
                                    track = track,
                                    onTapHeader = { lyricsOpen = false },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = spacing.sm),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                VelvetKaraokeView(
                                    track = track,
                                    lyrics = lyrics,
                                    positionMsFlow = viewModel.positionMs,
                                    durationMs = state.durationMs,
                                    isPlaying = state.isPlaying,
                                    onSeek = viewModel::seekTo,
                                    romanizeLine = viewModel::romanize,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                )
                            }
                        }

                        if (showArtwork) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = lyricsProgress()
                                        alpha = (1f - p * 1.4f).coerceIn(0f, 1f)
                                        val scale = 1f - p * 0.16f
                                        scaleX = scale
                                        scaleY = scale
                                        translationY = -slideOffsetPx * p
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val artSide = minOf(maxWidth * 0.80f, maxHeight * 0.86f, 344.dp)
                                val targetArtSide = (artSide * playArtScale).coerceAtLeast(48.dp)
                                val artShape = remember { RoundedCornerShape(18.dp) }
                                if (artSide > 48.dp) {
                                    // Keep GlowingArtwork continuously mounted across song switches so it
                                    // crossfades directly from the previous cover into the next with ZERO black flash.
                                    GlowingArtwork(
                                        uri = track.artworkUri,
                                        contentDescription = stringResource(R.string.feature_player_artwork),
                                        shape = artShape,
                                        modifier = artworkModifier(!overlayBlockingArtwork).size(targetArtSide),
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Controls Column directly over the ambient wash / masked video blur
                    Column(
                        modifier = revealModifier
                            .fillMaxWidth()
                            .padding(bottom = spacing.md),
                    ) {
                        // Collapsible upper metadata block (Lyrics pill + Title + Clickable Artists + Heart)
                        // smoothly folds away when Apple Music lyrics expand upward.
                        CollapsibleBlock(progress = lyricsProgress) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                val showLyricsPill = lyricsState is LyricsUiState.Shown || lyricsState is LyricsUiState.Failed
                                // Fixed-height slot prevents the title, artist row, and album artwork from
                                // jumping up and down when lyrics finish loading or differ across tracks.
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = showLyricsPill,
                                        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                                            scaleIn(
                                                initialScale = 0.92f,
                                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 280f),
                                            ),
                                        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                            scaleOut(
                                                targetScale = 0.92f,
                                                animationSpec = spring(dampingRatio = 0.88f, stiffness = 320f),
                                            ),
                                    ) {
                                        LyricsPillButton(
                                            lyricsState = lyricsState,
                                            active = showingLyrics,
                                            onClick = {
                                                when (lyricsState) {
                                                    is LyricsUiState.Shown -> lyricsOpen = !lyricsOpen
                                                    is LyricsUiState.Failed -> viewModel.retryLyrics()
                                                    else -> Unit
                                                }
                                            },
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(spacing.sm))

                                // Song Title + Clickable Individual Comma-Separated Artists + Heart
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = AuralisTheme.typography.nowPlayingTitle.copy(
                                                fontSize = 23.sp,
                                                lineHeight = 28.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = colors.contentPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .basicMarquee(iterations = Int.MAX_VALUE, velocity = 36.dp)
                                                .semantics { heading() },
                                        )
                                        ClickableArtistsRow(
                                            artists = track.artists,
                                            fallbackName = "Velvet",
                                            onArtistClick = handleArtistTap,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 3.dp),
                                        )
                                    }
                                    if (like.visible) {
                                        val liked = like.liked == true
                                        val likeScale by animateFloatAsState(
                                            targetValue = if (liked) 1.08f else 1f,
                                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                                            label = "likeBounce",
                                        )
                                        TransportIconButton(
                                            icon = if (liked) AuralisIcons.Liked else AuralisIcons.NotLiked,
                                            contentDescription = stringResource(if (liked) R.string.feature_player_unlike else R.string.feature_player_like),
                                            onClick = viewModel::toggleLike,
                                            enabled = !like.pending,
                                            selected = liked,
                                            showActiveDot = false,
                                            size = 48.dp,
                                            iconSize = 25.dp,
                                            modifier = Modifier
                                                .testTag("player_like_button")
                                                .graphicsLayer {
                                                    scaleX = likeScale
                                                    scaleY = likeScale
                                                },
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(spacing.md))
                            }
                        }

                        // Seek Bar + Timestamps (always pure white timeline for crisp contrast on every cover)
                        PlayerSeekSection(
                            trackId = track.id,
                            positionMsFlow = viewModel.positionMs,
                            durationMs = state.durationMs,
                            accentColor = Color.White,
                            onSeek = viewModel::seekTo,
                        )

                        Spacer(modifier = Modifier.height(spacing.md))

                        // 5-Button Transport Row with iOS Floating Liquid Glass Play/Pause Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TransportIconButton(
                                icon = AuralisIcons.Shuffle,
                                contentDescription = stringResource(R.string.feature_player_shuffle),
                                onClick = viewModel::toggleShuffle,
                                selected = state.shuffleEnabled,
                                showActiveDot = true,
                                size = 48.dp,
                                iconSize = 23.dp,
                                modifier = Modifier.testTag("player_shuffle_button"),
                            )
                            TransportIconButton(
                                icon = AuralisIcons.SkipPrevious,
                                contentDescription = stringResource(R.string.feature_player_previous),
                                onClick = viewModel::previous,
                                size = 54.dp,
                                iconSize = 32.dp,
                                modifier = Modifier.testTag("player_previous_button"),
                            )
                            LiquidGlassPlayPauseButton(
                                isPlaying = state.isPlaying,
                                isBuffering = state.isBuffering,
                                onClick = viewModel::togglePlayPause,
                            )
                            TransportIconButton(
                                icon = AuralisIcons.SkipNext,
                                contentDescription = stringResource(R.string.feature_player_next),
                                onClick = viewModel::next,
                                enabled = state.currentIndex < state.queue.lastIndex || state.repeatMode != RepeatMode.OFF,
                                size = 54.dp,
                                iconSize = 32.dp,
                                modifier = Modifier.testTag("player_next_button"),
                            )
                            TransportIconButton(
                                icon = if (state.repeatMode == RepeatMode.ONE) AuralisIcons.RepeatOne else AuralisIcons.Repeat,
                                contentDescription = stringResource(
                                    when (state.repeatMode) {
                                        RepeatMode.OFF -> R.string.feature_player_repeat_off
                                        RepeatMode.ALL -> R.string.feature_player_repeat_all
                                        RepeatMode.ONE -> R.string.feature_player_repeat_one
                                    },
                                ),
                                onClick = viewModel::cycleRepeat,
                                selected = state.repeatMode != RepeatMode.OFF,
                                showActiveDot = true,
                                size = 48.dp,
                                iconSize = 23.dp,
                                modifier = Modifier.testTag("player_repeat_button"),
                            )
                        }

                        // Bottom iOS Floating Liquid Glass Utility Row (Share, Queue, More) — collapses cleanly in Lyrics Mode
                        CollapsibleBlock(progress = lyricsProgress) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = spacing.lg, bottom = spacing.xs),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlassIconButton(
                                    icon = AuralisIcons.Share,
                                    contentDescription = stringResource(R.string.feature_player_share),
                                    onClick = { sharing = true },
                                    size = 48.dp,
                                    style = GlassStyle.Floating,
                                    modifier = Modifier.testTag("player_share_button"),
                                )
                                GlassIconButton(
                                    icon = AuralisIcons.Queue,
                                    contentDescription = stringResource(R.string.feature_player_queue),
                                    onClick = { queueOpen = true },
                                    selected = queueOpen,
                                    size = 48.dp,
                                    style = GlassStyle.Floating,
                                    modifier = Modifier.testTag("player_queue_button"),
                                )
                                GlassIconButton(
                                    icon = AuralisIcons.More,
                                    contentDescription = stringResource(R.string.feature_player_more),
                                    onClick = { moreOpen = true },
                                    selected = moreOpen,
                                    size = 48.dp,
                                    style = GlassStyle.Floating,
                                    modifier = Modifier.testTag("player_more_button"),
                                )
                            }
                        }
                    }
                }
            },
        ) {
            AmbientBackdrop(uri = track.artworkUri, vivid = true)
        }

        // Queue Sheet (no X button, no white drag bar, silky spring slide-up)
        QueueOverlaySheet(
            visible = queueOpen,
            state = state,
            onSelectTrack = { index ->
                viewModel.skipTo(index)
                queueOpen = false
            },
            onDismiss = { queueOpen = false },
        )

        // 3-Dot More Floating Liquid-Glass Track & Audio Details Popup
        TrackDetailsGlassPopup(
            visible = moreOpen,
            track = track,
            streamInfo = state.streamInfo,
            shareLink = viewModel.shareLink(track),
            onArtistClick = handleArtistTap,
            onShare = { sharing = true },
            onDismiss = { moreOpen = false },
        )

        // Full-Screen Landscape Study Mode (opens on corner orb tap OR auto-rotate on NowPlayingScreen)
        StudyModeLandscapeOverlay(
            forcedLandscape = studyModeOpen,
            track = track,
            isPlaying = state.isPlaying,
            isBuffering = state.isBuffering,
            durationMs = state.durationMs,
            positionMsFlow = viewModel.positionMs,
            lyrics = lyrics,
            onTogglePlayPause = viewModel::togglePlayPause,
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
            onSeek = viewModel::seekTo,
            onExitForcedLandscape = { studyModeOpen = false },
        )
    }
}

@Composable
private fun PlayerTopBar(
    onCollapse: () -> Unit,
    onOpenStudyMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val studyInteraction = remember { MutableInteractionSource() }
    val studyDesc = stringResource(R.string.feature_player_study_mode)
    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(
            icon = AuralisIcons.Collapse,
            contentDescription = stringResource(R.string.feature_player_collapse),
            onClick = onCollapse,
            size = 44.dp,
            style = GlassStyle.Floating,
            modifier = Modifier.testTag("player_collapse_button"),
        )
        // Top-right corner: Velvet's crisp transparent logo PNG in an iOS floating glass orb.
        // Tapping it rotates smoothly into Full-Screen Landscape Study Mode.
        GlassSurface(
            modifier = Modifier
                .size(44.dp)
                .testTag("player_study_mode_button")
                .pressScale(studyInteraction)
                .clip(CircleShape)
                .clickable(
                    interactionSource = studyInteraction,
                    indication = ripple(color = colors.contentPrimary, bounded = true),
                    role = Role.Button,
                    onClickLabel = studyDesc,
                    onClick = onOpenStudyMode,
                ),
            shape = CircleShape,
            style = GlassStyle.Floating,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(DesignR.drawable.ic_velvet_mark),
                    contentDescription = studyDesc,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun LyricsTopHeader(
    track: MusicTrack,
    onTapHeader: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val posterShape = remember { RoundedCornerShape(14.dp) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = stringResource(R.string.feature_player_close_lyrics),
                onClick = onTapHeader,
            )
            .padding(vertical = 4.dp)
            .testTag("lyrics_pinned_track_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlowingArtwork(
            uri = track.artworkUri,
            contentDescription = track.title,
            shape = posterShape,
            modifier = Modifier.size(56.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = track.title,
                style = AuralisTheme.typography.nowPlayingTitle.copy(
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                ),
                color = colors.contentPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE, velocity = 30.dp),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = track.artistNames.ifBlank { "Velvet" },
                style = AuralisTheme.typography.body.copy(
                    fontSize = 14.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.contentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Renders individual comma-separated artists with NO underline/highlight — looks like clean plain
 * subtitle text, while tapping ANY individual artist opens that artist's full channel page.
 */
@Composable
private fun ClickableArtistsRow(
    artists: List<ArtistRef>,
    fallbackName: String,
    onArtistClick: (ArtistRef) -> Unit,
    modifier: Modifier = Modifier,
    textSizeSp: androidx.compose.ui.unit.TextUnit = 15.5.sp,
) {
    val colors = AuralisTheme.colors
    val style = AuralisTheme.typography.body.copy(fontSize = textSizeSp)
    if (artists.isEmpty()) {
        Text(
            text = fallbackName,
            style = style,
            color = colors.contentSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        artists.forEachIndexed { index, artist ->
            Text(
                text = artist.name,
                style = style,
                color = colors.contentSecondary,
                maxLines = 1,
                modifier = Modifier
                    .testTag("player_artist_item_$index")
                    .clickable(
                        interactionSource = remember(artist.name, index) { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onArtistClick(artist) },
                    ),
            )
            if (index < artists.lastIndex) {
                Text(
                    text = ", ",
                    style = style,
                    color = colors.contentSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LyricsPillButton(
    lyricsState: LyricsUiState,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (active) Color.White else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lyricsPillBg",
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) Color(0xFF101012) else colors.contentPrimary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lyricsPillText",
    )
    val label = if (lyricsState is LyricsUiState.Failed) {
        stringResource(R.string.feature_player_lyrics_retry)
    } else {
        stringResource(R.string.feature_player_lyrics)
    }

    GlassSurface(
        modifier = Modifier
            .testTag("player_lyrics_pill")
            .pressScale(interactionSource)
            .clip(AuralisTheme.shapes.capsule)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = labelColor, bounded = true),
                role = Role.Button,
                onClickLabel = stringResource(R.string.feature_player_open_lyrics),
                onClick = onClick,
            ),
        shape = AuralisTheme.shapes.capsule,
        style = GlassStyle.Floating,
    ) {
        Box(
            modifier = Modifier
                .background(containerColor)
                .padding(horizontal = 20.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = AuralisTheme.typography.label.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                ),
                color = labelColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PlayerSeekSection(
    trackId: String,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    accentColor: Color,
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
        VelvetElasticSlider(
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
            accentColor = accentColor,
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
                style = AuralisTheme.typography.timestamp.copy(fontSize = 12.sp),
                color = colors.contentSecondary,
            )
            Text(
                text = if (duration > 0L) formatDuration(duration) else "--:--",
                style = AuralisTheme.typography.timestamp.copy(fontSize = 12.sp),
                color = colors.contentSecondary,
            )
        }
    }
}

/**
 * Apple iOS Floating Liquid Glass Play/Pause button matching the bottom navigation bar glass material,
 * with tactile press/hold bounce animation and a pure orbital buffering spinner (zero ghost icon).
 */
@Composable
private fun LiquidGlassPlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onClick: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val description = stringResource(if (isPlaying) R.string.feature_player_pause else R.string.feature_player_play)

    GlassSurface(
        modifier = Modifier
            .size(68.dp)
            .testTag("player_play_pause_button")
            .pressScale(interactionSource)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.contentPrimary, bounded = true),
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick,
            ),
        shape = CircleShape,
        style = GlassStyle.Floating,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = isBuffering,
                transitionSpec = {
                    (fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(initialScale = 0.78f))
                        .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMedium)) + scaleOut(targetScale = 0.78f))
                },
                label = "playPauseBufferingSwap",
            ) { buffering ->
                if (buffering) {
                    VelvetOrbitalLoader(
                        size = 30.dp,
                        color = colors.contentPrimary,
                        showBars = false,
                    )
                } else {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            (fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(initialScale = 0.82f))
                                .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMedium)) + scaleOut(targetScale = 0.82f))
                        },
                        label = "playPauseGlyphSwap",
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) AuralisIcons.Pause else AuralisIcons.Play,
                            contentDescription = description,
                            tint = colors.contentPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleBlock(
    progress: () -> Float,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val p = progress()
                val placeable = measurable.measure(constraints)
                val height = (placeable.height * (1f - p)).roundToInt().coerceAtLeast(0)
                layout(placeable.width, height) {
                    if (height > 0) {
                        placeable.placeRelativeWithLayer(0, 0) {
                            alpha = (1f - p * 1.55f).coerceIn(0f, 1f)
                        }
                    }
                }
            },
    ) {
        content()
    }
}

@Composable
private fun TransportIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    showActiveDot: Boolean = false,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
) {
    val colors = AuralisTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interactionSource)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = colors.contentPrimary, bounded = true),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> colors.contentDisabled
                selected -> colors.contentPrimary
                showActiveDot -> colors.contentSecondary
                else -> colors.contentPrimary
            },
            modifier = Modifier.size(iconSize),
        )
        if (showActiveDot && selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(colors.contentPrimary),
            )
        }
    }
}

private val HeaderHeight = 52.dp
