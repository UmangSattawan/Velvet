/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navOptions
import com.ignitrondev.umangsattawan.R
import com.ignitrondev.umangsattawan.core.designsystem.component.Artwork
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassLayers
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassMiniPlayer
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassNavigationBar
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassNavigationBarItem
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalLiquidGlassEnabled
import com.ignitrondev.umangsattawan.core.designsystem.component.glassNavigationBarPadding
import com.ignitrondev.umangsattawan.core.designsystem.component.prefetchArtworkAndWash
import com.ignitrondev.umangsattawan.core.designsystem.component.velvetSheetBackdropRecession
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.LocalDisableAnimations
import com.ignitrondev.umangsattawan.core.designsystem.theme.VelvetMotion
import com.ignitrondev.umangsattawan.domain.player.PlaybackError
import com.ignitrondev.umangsattawan.feature.browse.navigation.navigateToArtist
import com.ignitrondev.umangsattawan.feature.player.NowPlayingScreen
import com.ignitrondev.umangsattawan.feature.settings.navigation.navigateToSignIn
import com.ignitrondev.umangsattawan.navigation.AuralisNavHost
import com.ignitrondev.umangsattawan.navigation.TopLevelDestination
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Velvet app shell: full-bleed screens with floating elastic glass navigation bar, in-place
 * mini-player long-press inline session bar morph, and shared-element morph into the full player.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AuralisApp(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val player = appViewModel.player
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                player.restoreLastSessionIfNeeded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val playerUi by remember(player) {
        player.state.distinctUntilChanged { old, new ->
            old.currentTrack == new.currentTrack &&
                old.isPlaying == new.isPlaying &&
                old.isBuffering == new.isBuffering &&
                old.error == new.error &&
                old.currentIndex == new.currentIndex &&
                old.queue.size == new.queue.size
        }
    }.collectAsStateWithLifecycle(initialValue = player.state.value)
    val track = playerUi.currentTrack
    val appContext = LocalContext.current
    val spacing = AuralisTheme.spacing
    val motion = AuralisTheme.motion
    val barPadding = glassNavigationBarPadding()
    val chromePadding = if (track != null) barPadding + MiniPlayerGap + MiniPlayerHeight + spacing.sm else barPadding
    val currentDestination = navController.currentBackStackEntryAsState().value?.destination
    var selectedTab by rememberSaveable { mutableStateOf(TopLevelDestination.HOME) }
    TopLevelDestination.entries.firstOrNull { currentDestination.isInHierarchy(it) }?.let { selectedTab = it }

    var playerExpanded by rememberSaveable { mutableStateOf(false) }
    var showSessionMenu by remember { mutableStateOf(false) }
    val showPlayer = playerExpanded && track != null
    LaunchedEffect(track?.artworkUri, playerUi.currentIndex, playerUi.queue.size) {
        prefetchArtworkAndWash(appContext, track?.artworkUri)
        val nextUri = playerUi.queue.getOrNull(playerUi.currentIndex + 1)?.artworkUri
        prefetchArtworkAndWash(appContext, nextUri)
    }
    LaunchedEffect(track == null, showPlayer) {
        if (track == null) {
            playerExpanded = false
            showSessionMenu = false
        } else if (showPlayer) {
            showSessionMenu = false
        }
    }
    val containerCorner by animateDpAsState(if (showPlayer) 0.dp else MiniPlayerHeight / 2, motion.fade(), label = "player corner")
    val artworkCorner by animateDpAsState(if (showPlayer) 18.dp else 8.dp, motion.fade(), label = "artwork corner")
    val availableUpdate by appViewModel.availableUpdate.collectAsStateWithLifecycle()
    val updatePromptVisible by appViewModel.updatePromptVisible.collectAsStateWithLifecycle()
    val showUpdatePopup = updatePromptVisible && availableUpdate != null
    val disableAnimations = LocalDisableAnimations.current || motion.reducedMotion
    val playerRecessionProgress by animateFloatAsState(
        targetValue = if (showPlayer) 1f else 0f,
        animationSpec = VelvetMotion.morphSpring(disableAnimations),
        label = "playerSheetBackdropRecession",
    )
    val updateBackdropBlurDp by animateDpAsState(
        targetValue = if (showUpdatePopup) 16.dp else 0.dp,
        animationSpec = if (disableAnimations) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "updatePopupBackdropBlur",
    )

    Box(modifier = modifier.fillMaxSize()) {
        SharedTransitionLayout(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && updateBackdropBlurDp > 0.5.dp) {
                        Modifier.blur(updateBackdropBlurDp)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
            GlassLayers(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AuralisTheme.colors.background),
                overlay = {
                    val bgColor = AuralisTheme.colors.background
                    val topScrimBrush = remember(bgColor) {
                        Brush.verticalGradient(listOf(bgColor, Color.Transparent))
                    }
                    val bottomScrimBrush = remember(bgColor) {
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.42f to bgColor.copy(alpha = 0.44f),
                            0.78f to bgColor.copy(alpha = 0.78f),
                            1.0f to bgColor.copy(alpha = 0.92f),
                        )
                    }
                    // Subtle top scrim under status bar so scrolling content never clashes with system icons.
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + spacing.md)
                            .background(topScrimBrush),
                    )
                    // Soft dark bottom gradient shadow behind the floating toggle so scrolling
                    // titles and artwork gently fade underneath and never visually overlap the toggle.
                    if (!showPlayer) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(barPadding + 36.dp)
                                .background(bottomScrimBrush),
                        )
                    }
                    // Tap-outside backdrop scrim when the mini-player inline close controls are open.
                    AnimatedVisibility(
                        visible = showSessionMenu && track != null && !showPlayer,
                        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
                        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)),
                    ) {
                        BackHandler { showSessionMenu = false }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.42f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { showSessionMenu = false },
                                ),
                        )
                    }
                    // Stationary GlassMiniPlayer stays right in place playing live even when holding to close.
                    AnimatedVisibility(
                        visible = track != null && !showPlayer,
                        enter = motion.enter,
                        exit = motion.exit,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = spacing.lg)
                            .padding(bottom = barPadding + MiniPlayerGap),
                    ) {
                        val current = track ?: return@AnimatedVisibility
                        val error = playerUi.error
                        val progressState = remember(player) {
                            combine(
                                player.positionMs,
                                player.state.map { it.durationMs }.distinctUntilChanged(),
                            ) { pos, dur ->
                                if (dur > 0L) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
                            }.distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = 0f)
                        GlassMiniPlayer(
                            title = current.title,
                            artist = error?.let { playbackErrorText(it) } ?: current.artistNames.ifBlank { null },
                            isPlaying = playerUi.isPlaying,
                            isBuffering = playerUi.isBuffering,
                            progress = { progressState.value },
                            onPlayPauseClick = player::togglePlayPause,
                            onClick = when {
                                showSessionMenu -> { { showSessionMenu = false } }
                                error == PlaybackError.SignInRequired -> { { navController.navigateToSignIn() } }
                                error == PlaybackError.Network || error == PlaybackError.Unknown -> player::retry
                                else -> { { playerExpanded = true } }
                            },
                            onNextClick = if (playerUi.currentIndex < playerUi.queue.lastIndex) player::next else null,
                            onLongClick = { showSessionMenu = !showSessionMenu },
                            artwork = {
                                Artwork(
                                    uri = current.artworkUri,
                                    contentDescription = null,
                                    shape = AuralisTheme.shapes.small,
                                    modifier = Modifier.sharedArtwork(
                                        shared = this@SharedTransitionLayout,
                                        visibility = this@AnimatedVisibility,
                                        clipShape = RoundedCornerShape(artworkCorner),
                                    ),
                                )
                            },
                            modifier = Modifier
                                .sharedContainer(this@SharedTransitionLayout, this@AnimatedVisibility, RoundedCornerShape(containerCorner))
                                .swipeToDismiss(
                                    onDismiss = {
                                        showSessionMenu = false
                                        player.stop()
                                    },
                                    onOpen = {
                                        if (showSessionMenu) {
                                            showSessionMenu = false
                                        } else if (error == null) {
                                            playerExpanded = true
                                        }
                                    },
                                    dismissLabel = stringResource(R.string.mini_player_stop),
                                ),
                        )
                    }
                    // Bottom bar smoothly morphs inline between GlassNavigationBar and Keep/Close session actions.
                    AnimatedVisibility(
                        visible = !showPlayer,
                        enter = motion.chromeEnter,
                        exit = motion.chromeExit,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        AnimatedContent(
                            targetState = showSessionMenu && track != null,
                            transitionSpec = {
                                (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + scaleIn(initialScale = 0.94f))
                                    .togetherWith(
                                        fadeOut(spring(stiffness = Spring.StiffnessMedium)) + scaleOut(targetScale = 0.94f),
                                    )
                            },
                            label = "bottomBarSessionMorph",
                        ) { sessionMode ->
                            if (sessionMode) {
                                InlineMiniPlayerSessionBar(
                                    onKeepPlaying = { showSessionMenu = false },
                                    onCloseSession = {
                                        showSessionMenu = false
                                        player.stop()
                                    },
                                )
                            } else {
                                val destinations = TopLevelDestination.entries
                                GlassNavigationBar(
                                    selectedIndex = destinations.indexOf(selectedTab).coerceAtLeast(0),
                                    itemCount = destinations.size,
                                ) {
                                    destinations.forEach { destination ->
                                        GlassNavigationBarItem(
                                            selected = destination == selectedTab,
                                            onClick = { navController.navigateToTopLevel(destination) },
                                            icon = destination.icon,
                                            label = stringResource(destination.labelRes),
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            ) {
                val sessionMenuBlurDp by animateDpAsState(
                    targetValue = if (showSessionMenu && track != null && !showPlayer) 14.dp else 0.dp,
                    animationSpec = if (disableAnimations) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.85f, stiffness = 360f),
                    label = "sessionMenuBackdropBlur",
                )
                CompositionLocalProvider(LocalBottomChromePadding provides chromePadding) {
                    AuralisNavHost(
                        navController = navController,
                        player = player,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sessionMenuBlurDp > 0.5.dp) {
                                    Modifier.blur(sessionMenuBlurDp)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }

            AnimatedVisibility(visible = showPlayer, enter = motion.enter, exit = motion.exit) {
                BackHandler(enabled = transition.targetState == EnterExitState.Visible) { playerExpanded = false }
                NowPlayingScreen(
                    onCollapse = { playerExpanded = false },
                    onOpenArtist = { artistId ->
                        playerExpanded = false
                        navController.navigateToArtist(artistId)
                    },
                    modifier = Modifier.sharedContainer(this@SharedTransitionLayout, this@AnimatedVisibility, RoundedCornerShape(containerCorner)),
                    artworkModifier = { renderInOverlay ->
                        Modifier.sharedArtwork(
                            shared = this@SharedTransitionLayout,
                            visibility = this@AnimatedVisibility,
                            renderInOverlay = renderInOverlay,
                            clipShape = RoundedCornerShape(artworkCorner),
                        )
                    },
                    revealModifier = Modifier.animateEnterExit(enter = motion.reveal, exit = motion.conceal),
                )
            }
        }
    }

        UpdateAvailablePopup(
            visible = showUpdatePopup,
            installedVersion = appViewModel.installedVersion,
            release = availableUpdate,
            onDismiss = appViewModel::dismissUpdatePrompt,
        )
    }
}

/**
 * Inline bottom session control bar that replaces the navigation bar directly beneath the
 * stationary mini-player when long-pressed: zero rising overlay card, instant Keep / Close access.
 */
@Composable
private fun InlineMiniPlayerSessionBar(
    onKeepPlaying: () -> Unit,
    onCloseSession: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val keepInteraction = remember { MutableInteractionSource() }
    val closeInteraction = remember { MutableInteractionSource() }

    val dockShape = RoundedCornerShape(24.dp)
    val buttonShape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = spacing.lg)
            .padding(bottom = spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .height(62.dp)
                .testTag("mini_player_session_menu"),
            shape = dockShape,
            style = GlassStyle.Floating,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pressScale(keepInteraction)
                        .clip(buttonShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), buttonShape)
                        .clickable(
                            interactionSource = keepInteraction,
                            indication = ripple(color = colors.contentPrimary, bounded = true),
                            role = Role.Button,
                            onClick = onKeepPlaying,
                        )
                        .testTag("mini_player_keep_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.mini_player_keep_playing),
                        style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.contentPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pressScale(closeInteraction)
                        .clip(buttonShape)
                        .background(Color(0xFFE53935).copy(alpha = 0.24f))
                        .border(0.8.dp, Color(0xFFFF6B6B).copy(alpha = 0.50f), buttonShape)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = ripple(color = Color(0xFFFFD6D6), bounded = true),
                            role = Role.Button,
                            onClick = onCloseSession,
                        )
                        .testTag("mini_player_close_session_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = AuralisIcons.Close,
                            contentDescription = null,
                            tint = Color(0xFFFFB4B4),
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = stringResource(R.string.mini_player_close_session),
                            style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFFFD6D6),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.sharedContainer(
    shared: SharedTransitionScope,
    visibility: AnimatedVisibilityScope,
    clip: RoundedCornerShape,
): Modifier {
    if (LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion) {
        return this
    }
    return with(shared) {
        this@sharedContainer.sharedBounds(
            sharedContentState = rememberSharedContentState(SHARED_PLAYER),
            animatedVisibilityScope = visibility,
            boundsTransform = AuralisTheme.motion.sharedBounds,
            clipInOverlayDuringTransition = OverlayClip(clip),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.sharedArtwork(
    shared: SharedTransitionScope,
    visibility: AnimatedVisibilityScope,
    renderInOverlay: Boolean = true,
    clipShape: RoundedCornerShape = RoundedCornerShape(10.dp),
): Modifier {
    if (LocalDisableAnimations.current || AuralisTheme.motion.reducedMotion) {
        return this
    }
    return with(shared) {
        this@sharedArtwork.sharedElement(
            sharedContentState = rememberSharedContentState(SHARED_ARTWORK),
            animatedVisibilityScope = visibility,
            boundsTransform = AuralisTheme.motion.sharedBounds,
            renderInOverlayDuringTransition = renderInOverlay,
            clipInOverlayDuringTransition = OverlayClip(clipShape),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private object NoOverlayClip : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? = null
}

private const val SHARED_PLAYER = "player"
private const val SHARED_ARTWORK = "player-artwork"

private val MiniPlayerHeight = 64.dp
private val MiniPlayerGap = 12.dp

@Composable
private fun playbackErrorText(error: PlaybackError): String = stringResource(
    when (error) {
        PlaybackError.SignInRequired -> R.string.playback_error_sign_in
        PlaybackError.Network -> R.string.playback_error_network
        PlaybackError.Unavailable -> R.string.playback_error_unavailable
        PlaybackError.Unknown -> R.string.playback_error_unknown
    },
)

private fun NavDestination?.isInHierarchy(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.route::class) } == true

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    val options = navOptions {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    navigate(destination.route, options)
}
