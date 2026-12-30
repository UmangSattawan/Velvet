/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.Artwork
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassIconButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassLayers
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.component.HomeAmbientBackground
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetOrbitalLoader
import com.ignitrondev.umangsattawan.core.designsystem.component.rememberArtworkWash
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AppearancePreferences
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.rememberExtractedPalette
import com.ignitrondev.umangsattawan.core.ui.CatalogActions
import com.ignitrondev.umangsattawan.core.ui.CatalogCard
import com.ignitrondev.umangsattawan.core.ui.CatalogUiState
import com.ignitrondev.umangsattawan.core.ui.ErrorState
import com.ignitrondev.umangsattawan.core.ui.MessageState
import com.ignitrondev.umangsattawan.core.ui.SectionCarousel
import com.ignitrondev.umangsattawan.core.ui.SectionTitle
import com.ignitrondev.umangsattawan.domain.model.CatalogSection
import com.ignitrondev.umangsattawan.domain.model.HomeFeed
import com.ignitrondev.umangsattawan.domain.model.Mood
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.QuickPicksMode
import java.time.LocalTime
import com.ignitrondev.umangsattawan.core.designsystem.R as DesignR

@Composable
fun HomeDestination(
    actions: CatalogActions,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        actions = actions,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        onSelectMood = viewModel::selectMood,
        onTogglePlay = viewModel::togglePlayPause,
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    )
}

/**
 * Velvet Home Screen:
 * - Standard native Android Material 3 circular pull-to-refresh indicator (dark obsidian disc,
 *   smoothly pulls down from above and disappears cleanly without cluttering the screen).
 * - Single-track YouTube Music Radio seeding when tapping any song on Home (Quick Picks, Song Mixes, etc.)
 * - Smart "See all": only shown when a shelf exceeds [CAROUSEL_PREVIEW_LIMIT] items, and opens a
 *   true full-screen catalog overlay instead of a cramped half-height sheet.
 * - Visually centered loading state and endless lazy pagination via continuation tokens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    actions: CatalogActions,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectMood: (Mood) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()

    var expandedSection by remember { mutableStateOf<CatalogSection?>(null) }

    // Endless lazy scroll: load next YouTube Music continuation page only when near the bottom.
    val shouldLoadMore by remember(state.hasMore, state.isLoadingMore) {
        derivedStateOf {
            if (!state.hasMore || state.isLoadingMore) return@derivedStateOf false
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 2 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    val dynamicShelfTitles = state.recommendations.mapIndexed { index, rec ->
        if (index == 0 || rec.seedArtistName.isNullOrBlank()) {
            stringResource(R.string.feature_home_recommended_for, rec.seedTrackTitle)
        } else {
            stringResource(R.string.feature_home_more_like_artist, rec.seedArtistName)
        }
    }

    // Pinned ambient artwork + VDS 2.2 Home Ambient Canvas behind header and feed.
    val homeAmbientPreset by AppearancePreferences.homeAmbientPreset.collectAsStateWithLifecycle()
    val palette by rememberExtractedPalette(state.continueListening?.track?.artworkUri)
    val wash by rememberArtworkWash(state.continueListening?.track?.artworkUri)
    val washAlphaState = animateFloatAsState(
        targetValue = if (wash != null) WASH_ALPHA else 0f,
        animationSpec = AuralisTheme.motion.fade(),
        label = "homePinnedWash",
    )
    val colors = AuralisTheme.colors

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        state = pullToRefreshState,
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = state.isRefreshing,
                containerColor = Color(0xFF1A1A20),
                color = colors.contentPrimary,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = top),
            )
        },
    ) {
        val washFadeBrush = remember(colors.background) {
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.65f to colors.background.copy(alpha = 0.55f),
                1f to colors.background,
            )
        }
        // Continuous ambient artwork wash behind the header and pull-to-refresh space
        wash?.let { image ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(top + 360.dp),
            ) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = washAlphaState.value },
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(washFadeBrush),
                )
            }
        }
        // Layer ambient presets cleanly OVER the artwork wash (and behind the LazyColumn feed)
        // so AURORA_FIELD, DOT_GRID, SIGNAL_FLOW, PIXEL_SNOW, and AURORA_SNOW are clearly visible.
        HomeAmbientBackground(
            preset = homeAmbientPreset,
            accentColor = palette.vibrant,
            isObscured = expandedSection != null,
            drawBaseBackground = false,
            modifier = Modifier.fillMaxSize(),
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 0.dp, bottom = LocalBottomChromePadding.current + spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            item(key = "top", contentType = "top_group") {
                TopGroup(
                    state = state,
                    topInset = top,
                    onSelectMood = onSelectMood,
                    onTogglePlay = onTogglePlay,
                    onOpenSettings = onOpenSettings,
                )
            }
            // Layer 1: Local Graph Quick Picks / Based on Last Listen
            val hasLocalQuickPicks = state.selectedMood == null &&
                state.quickPicksMode != QuickPicksMode.DONT_SHOW &&
                state.quickPicks.size >= QUICK_MIN
            if (hasLocalQuickPicks) {
                item(key = "local_quick_picks", contentType = "quick_picks") {
                    val qpTitle = if (state.quickPicksMode == QuickPicksMode.LAST_LISTEN) {
                        "Based on your last listen"
                    } else {
                        stringResource(R.string.feature_home_quick_picks)
                    }
                    val qpSection = remember(state.quickPicks, qpTitle) {
                        CatalogSection(title = qpTitle, items = state.quickPicks)
                    }
                    Box(Modifier.animateItem()) { QuickPicks(qpSection, actions) }
                }
            }
            // Layer 2: Speed Dial, Keep Listening (14-day window), and Forgotten Favorites (30-day decay)
            if (state.selectedMood == null) {
                val localRecs = state.localRecommendations
                if (localRecs.speedDial.isNotEmpty()) {
                    item(key = "layer2_speed_dial", contentType = "section_carousel") {
                        val section = remember(localRecs.speedDial) {
                            CatalogSection(title = "Speed dial", items = localRecs.speedDial)
                        }
                        SectionCarousel(
                            section = section,
                            actions = actions,
                            onSeeAll = if (section.items.size > CAROUSEL_PREVIEW_LIMIT) {
                                { expandedSection = section }
                            } else {
                                null
                            },
                            maxItemsInRow = CAROUSEL_PREVIEW_LIMIT,
                            singleTrackRadio = true,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (localRecs.keepListening.isNotEmpty()) {
                    item(key = "layer2_keep_listening", contentType = "section_carousel") {
                        val section = remember(localRecs.keepListening) {
                            CatalogSection(title = "Keep listening", items = localRecs.keepListening)
                        }
                        SectionCarousel(
                            section = section,
                            actions = actions,
                            onSeeAll = if (section.items.size > CAROUSEL_PREVIEW_LIMIT) {
                                { expandedSection = section }
                            } else {
                                null
                            },
                            maxItemsInRow = CAROUSEL_PREVIEW_LIMIT,
                            singleTrackRadio = true,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (localRecs.forgottenFavorites.isNotEmpty()) {
                    item(key = "layer2_forgotten_favorites", contentType = "section_carousel") {
                        val section = remember(localRecs.forgottenFavorites) {
                            CatalogSection(title = "Forgotten favorites", items = localRecs.forgottenFavorites)
                        }
                        SectionCarousel(
                            section = section,
                            actions = actions,
                            onSeeAll = if (section.items.size > CAROUSEL_PREVIEW_LIMIT) {
                                { expandedSection = section }
                            } else {
                                null
                            },
                            maxItemsInRow = CAROUSEL_PREVIEW_LIMIT,
                            singleTrackRadio = true,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                // Layer 3: Similar Artists & Related Song online seeds
                state.similarShelves.forEach { shelf ->
                    item(key = "layer3_${shelf.id}", contentType = "section_carousel") {
                        val section = remember(shelf) {
                            CatalogSection(title = shelf.title, items = shelf.items)
                        }
                        SectionCarousel(
                            section = section,
                            actions = actions,
                            onSeeAll = if (section.items.size > CAROUSEL_PREVIEW_LIMIT) {
                                { expandedSection = section }
                            } else {
                                null
                            },
                            maxItemsInRow = CAROUSEL_PREVIEW_LIMIT,
                            singleTrackRadio = true,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
            if (state.recommendations.isNotEmpty() && state.selectedMood == null) {
                state.recommendations.forEachIndexed { index, rec ->
                    val title = dynamicShelfTitles.getOrNull(index) ?: return@forEachIndexed
                    item(key = "dynamic_rec_${rec.seedTrackId}_$index", contentType = "section_carousel") {
                        val recSection = remember(rec, title) {
                            CatalogSection(title = title, items = rec.tracks)
                        }
                        SectionCarousel(
                            section = recSection,
                            actions = actions,
                            onSeeAll = if (recSection.items.size > CAROUSEL_PREVIEW_LIMIT) {
                                { expandedSection = recSection }
                            } else {
                                null
                            },
                            maxItemsInRow = CAROUSEL_PREVIEW_LIMIT,
                            singleTrackRadio = true,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
            when (val feed = state.feed) {
                CatalogUiState.Loading -> item(key = "loading") {
                    FeedLoading(modifier = Modifier.fillParentMaxHeight(0.60f))
                }
                is CatalogUiState.Error -> item(key = "error") {
                    ErrorState(feed.reason, onRetry, Modifier.fillParentMaxHeight(0.58f))
                }
                is CatalogUiState.Content -> feedItems(
                    feed = feed.data,
                    mood = state.selectedMood != null,
                    skipRemoteQuickPicks = hasLocalQuickPicks || (state.selectedMood == null && state.quickPicksMode == QuickPicksMode.DONT_SHOW),
                    actions = actions,
                    onExpandSection = { expandedSection = it },
                )
            }
            if (state.isLoadingMore) {
                item(key = "loading_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.lg),
                        contentAlignment = Alignment.Center,
                    ) {
                        VelvetOrbitalLoader(size = 34.dp, showBars = false)
                    }
                }
            }
        }
    }

    // Full-screen "See all" catalog overlay (replaces cramped bottom sheet)
    expandedSection?.let { section ->
        FullScreenSectionOverlay(
            section = section,
            actions = actions,
            onDismiss = { expandedSection = null },
        )
    }
}

@Composable
private fun FullScreenSectionOverlay(
    section: CatalogSection,
    actions: CatalogActions,
    onDismiss: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        GlassLayers(
            modifier = Modifier.fillMaxSize(),
            overlay = {
                GlassIconButton(
                    icon = AuralisIcons.Back,
                    contentDescription = stringResource(R.string.feature_home_close_section),
                    onClick = onDismiss,
                    style = GlassStyle.Floating,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = topInset + spacing.sm + spacing.sm, start = spacing.screenGutter)
                        .testTag("home_section_fullscreen_back"),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .padding(top = topInset + spacing.sm),
            ) {
                // Full-screen edge-to-edge top bar with space reserved for the Floating Liquid Glass Back button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = spacing.screenGutter + 56.dp,
                            end = spacing.screenGutter,
                            top = spacing.sm,
                            bottom = spacing.sm,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = section.title.orEmpty(),
                            style = AuralisTheme.typography.sectionTitle,
                            color = colors.contentPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.feature_home_section_items_count, section.items.size),
                            style = AuralisTheme.typography.labelSmall,
                            color = colors.contentSecondary,
                            maxLines = 1,
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        start = spacing.screenGutter,
                        end = spacing.screenGutter,
                        top = spacing.md,
                        bottom = bottomInset + spacing.xl,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.lg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    items(
                        items = section.items,
                        key = { it::class.simpleName + it.id },
                        contentType = { it::class.simpleName ?: "catalog_card" },
                    ) { item ->
                        // Pass emptyList() queue for tracks so tapping any track starts category-matched YouTube Music Radio.
                        CatalogCard(
                            item = item,
                            fillWidth = true,
                            onClick = actions.onClick(item, emptyList())?.let { click ->
                                {
                                    onDismiss()
                                    click()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.feedItems(
    feed: HomeFeed,
    mood: Boolean,
    skipRemoteQuickPicks: Boolean,
    actions: CatalogActions,
    onExpandSection: (CatalogSection) -> Unit,
) {
    if (feed.sections.isEmpty()) {
        item(key = "empty") {
            MessageState(
                stringResource(if (mood) R.string.feature_home_empty_mood else R.string.feature_home_empty),
                Modifier.fillParentMaxHeight(0.55f),
            )
        }
        return
    }
    val quick = if (skipRemoteQuickPicks) {
        null
    } else {
        feed.sections.firstOrNull { section -> section.items.size >= QUICK_MIN && section.items.all { it is MusicTrack } }
    }
    quick?.let { section ->
        item(key = "quick", contentType = "quick_picks") {
            Box(Modifier.animateItem()) { QuickPicks(section, actions) }
        }
    }
    itemsIndexed(
        items = feed.sections.filter { it !== quick },
        key = { index, section -> "$index:${section.title}" },
        contentType = { _, _ -> "section_carousel" },
    ) { _, section ->
        SectionCarousel(
            section = section,
            actions = actions,
            onSeeAll = if (section.items.size > CAROUSEL_PREVIEW_LIMIT && !section.title.isNullOrBlank()) {
                { onExpandSection(section) }
            } else {
                null
            },
            maxItemsInRow = CAROUSEL_PREVIEW_LIMIT,
            singleTrackRadio = true,
            modifier = Modifier.animateItem(),
        )
    }
}

@Composable
private fun TopGroup(
    state: HomeUiState,
    topInset: androidx.compose.ui.unit.Dp,
    onSelectMood: (Mood) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val playing = state.continueListening
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topInset + spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        Header(
            hasPlayer = playing != null,
            initial = state.accountInitial,
            avatarUrl = state.accountAvatarUrl,
            onOpenSettings = onOpenSettings,
        )
        if (state.moods.isNotEmpty()) MoodChips(state.moods, state.selectedMood, onSelectMood)
        if (playing != null) ContinueCard(playing, onTogglePlay)
    }
}

@Composable
private fun Header(
    hasPlayer: Boolean,
    initial: String?,
    avatarUrl: String?,
    onOpenSettings: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    // 6 distinct time-of-day greetings; Evening strictly ends before 7 PM (19:00).
    val greeting = stringResource(
        when (LocalTime.now().hour) {
            in 5..11 -> R.string.feature_home_greeting_morning
            in 12..15 -> R.string.feature_home_greeting_afternoon
            in 16..18 -> R.string.feature_home_greeting_evening
            in 19..21 -> R.string.feature_home_greeting_night
            in 22..23 -> R.string.feature_home_greeting_late_night
            else -> R.string.feature_home_greeting_midnight
        },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.screenGutter),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                text = greeting,
                style = AuralisTheme.typography.screenTitle,
                color = AuralisTheme.colors.contentPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(if (hasPlayer) R.string.feature_home_subtitle_continue else R.string.feature_home_subtitle),
                style = AuralisTheme.typography.body,
                color = AuralisTheme.colors.contentSecondary,
            )
        }
        GlassIconButton(
            icon = AuralisIcons.Settings,
            contentDescription = stringResource(R.string.feature_home_account),
            onClick = onOpenSettings,
            content = when {
                !avatarUrl.isNullOrBlank() -> {
                    {
                        Artwork(
                            uri = avatarUrl,
                            contentDescription = stringResource(R.string.feature_home_account),
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(3.dp)
                                .border(1.dp, AuralisTheme.colors.borderSubtle, CircleShape),
                        )
                    }
                }
                initial != null -> {
                    {
                        Text(text = initial, style = AuralisTheme.typography.sectionTitle, color = AuralisTheme.colors.contentPrimary)
                    }
                }
                else -> null
            },
        )
    }
}

@Composable
private fun MoodChips(moods: List<Mood>, selected: String?, onSelect: (Mood) -> Unit) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    LazyRow(
        contentPadding = PaddingValues(horizontal = spacing.screenGutter),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        items(moods, key = { it.id }, contentType = { "mood_chip" }) { mood ->
            val isSelected = mood.id == selected
            val chipInteraction = remember { MutableInteractionSource() }
            Text(
                text = mood.label,
                style = AuralisTheme.typography.label,
                color = if (isSelected) colors.background else colors.contentPrimary,
                maxLines = 1,
                modifier = Modifier
                    .pressScale(chipInteraction)
                    .clip(AuralisTheme.shapes.capsule)
                    .background(if (isSelected) colors.contentPrimary else colors.selection)
                    .border(1.dp, if (isSelected) colors.contentPrimary else colors.borderSubtle, AuralisTheme.shapes.capsule)
                    .selectable(
                        selected = isSelected,
                        interactionSource = chipInteraction,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(mood) },
                    )
                    .padding(horizontal = spacing.lg, vertical = spacing.sm + spacing.xxs),
            )
        }
    }
}

@Composable
private fun ContinueCard(playing: ContinueListening, onTogglePlay: () -> Unit) {
    val spacing = AuralisTheme.spacing
    val track = playing.track
    GlassLayers(
        modifier = Modifier
            .padding(horizontal = spacing.screenGutter)
            .fillMaxWidth()
            .height(ContinueCardHeight)
            .clip(AuralisTheme.shapes.extraLarge),
        overlay = {
            GlassSurface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(spacing.md),
                shape = AuralisTheme.shapes.capsule,
            ) {
                Text(
                    text = stringResource(R.string.feature_home_continue_listening),
                    style = AuralisTheme.typography.labelSmall,
                    color = AuralisTheme.colors.contentPrimary,
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs + spacing.xxs),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(spacing.lg),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = AuralisTheme.typography.nowPlayingTitle,
                        color = AuralisTheme.colors.contentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(),
                    )
                    Text(
                        text = track.artistNames,
                        style = AuralisTheme.typography.body,
                        color = AuralisTheme.colors.contentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassIconButton(
                    icon = if (playing.isPlaying) AuralisIcons.Pause else AuralisIcons.Play,
                    contentDescription = stringResource(if (playing.isPlaying) DesignR.string.core_designsystem_pause else DesignR.string.core_designsystem_play),
                    onClick = onTogglePlay,
                    size = 56.dp,
                )
            }
        },
    ) {
        val cardScrim = remember {
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f)), startY = 120f)
        }
        Box(Modifier.fillMaxSize()) {
            Artwork(uri = track.artworkUri, contentDescription = null, shape = AuralisTheme.shapes.extraLarge, modifier = Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(cardScrim),
            )
        }
    }
}

@Composable
private fun QuickPicks(section: CatalogSection, actions: CatalogActions) {
    val spacing = AuralisTheme.spacing
    val tracks = section.items.filterIsInstance<MusicTrack>().take(QUICK_MAX)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        SectionTitle(section.title ?: stringResource(R.string.feature_home_quick_picks))
        Column(
            modifier = Modifier.padding(horizontal = spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            tracks.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    pair.forEach { track ->
                        // Start single-track YouTube Music Radio matching this track's vibe/category.
                        QuickPick(track, actions.onClick(track, emptyList()), Modifier.weight(1f))
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun QuickPick(track: MusicTrack, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val tileInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .then(if (onClick != null) Modifier.pressScale(tileInteraction) else Modifier)
            .clip(AuralisTheme.shapes.medium)
            .background(colors.selection)
            .border(1.dp, colors.borderSubtle, AuralisTheme.shapes.medium)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = tileInteraction, indication = null, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(spacing.xs + spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xxs),
    ) {
        Artwork(uri = track.artworkUri, contentDescription = null, shape = AuralisTheme.shapes.small, modifier = Modifier.size(QuickArtworkSize))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = AuralisTheme.typography.itemSubtitle.copy(color = colors.contentPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artistNames,
                style = AuralisTheme.typography.labelSmall,
                color = colors.contentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FeedLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = LocalBottomChromePadding.current / 2),
        contentAlignment = Alignment.Center,
    ) {
        VelvetOrbitalLoader(size = 48.dp)
    }
}

private val ContinueCardHeight = 214.dp
private val QuickArtworkSize = 48.dp
private const val QUICK_MIN = 4
private const val QUICK_MAX = 8
private const val CAROUSEL_PREVIEW_LIMIT = 6
private const val WASH_ALPHA = 0.45f
