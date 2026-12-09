/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.library

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassButton
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.ui.CatalogActions
import com.ignitrondev.umangsattawan.core.ui.CatalogRow
import com.ignitrondev.umangsattawan.core.ui.CatalogUiState
import com.ignitrondev.umangsattawan.core.ui.ErrorState
import com.ignitrondev.umangsattawan.core.ui.LoadingState
import com.ignitrondev.umangsattawan.core.ui.MessageState
import com.ignitrondev.umangsattawan.core.ui.SectionCarousel
import com.ignitrondev.umangsattawan.core.ui.SectionTitle
import com.ignitrondev.umangsattawan.domain.model.AlbumRef
import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.CatalogSection
import com.ignitrondev.umangsattawan.domain.model.HistorySection
import com.ignitrondev.umangsattawan.domain.model.LibraryCollection
import com.ignitrondev.umangsattawan.domain.model.ListeningHistory
import com.ignitrondev.umangsattawan.domain.model.MusicAlbum
import com.ignitrondev.umangsattawan.domain.model.MusicPlaylist
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.repository.CatalogException
import com.ignitrondev.umangsattawan.domain.repository.LibraryRepository

@Composable
fun LibraryDestination(
    actions: CatalogActions,
    onSignIn: () -> Unit,
    onOpenCollection: (LibraryCollection) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LibraryScreen(
        state = state,
        actions = actions,
        onSignIn = onSignIn,
        onRetry = viewModel::retry,
        onOpenCollection = onOpenCollection,
        modifier = modifier,
    )
}

/**
 * Library screen with a solid-dark-to-feathered hazy blur top header mask so signed-in library
 * artwork and rows glide seamlessly underneath the title with a soft feathered edge.
 */
@Composable
fun LibraryScreen(
    state: CatalogUiState<LibraryContent>,
    actions: CatalogActions,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onOpenCollection: (LibraryCollection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerContentTop = topInset + spacing.xl
    val headerSolidHeight = headerContentTop + LibraryTitleBandHeight
    val headerMaskHeight = headerSolidHeight + LibraryFeatherTail

    Box(modifier = modifier.fillMaxSize()) {
        // Content scrolls underneath the feathered top mask while resting cleanly below headerMaskHeight.
        when (state) {
            CatalogUiState.Loading -> LibrarySkeletonLoader(
                topContentPadding = headerMaskHeight + spacing.xs,
            )
            is CatalogUiState.Error -> Box(Modifier.fillMaxSize().padding(top = headerMaskHeight)) {
                if (state.reason == CatalogException.Reason.SignInRequired) {
                    MessageState(message = stringResource(R.string.feature_library_sign_in_message)) {
                        GlassButton(text = stringResource(R.string.feature_library_sign_in), onClick = onSignIn)
                    }
                } else {
                    ErrorState(state.reason, onRetry)
                }
            }
            is CatalogUiState.Content -> LibraryContentList(
                content = state.data,
                topContentPadding = headerMaskHeight + spacing.xs,
                actions = actions,
                onOpenCollection = onOpenCollection,
            )
        }

        // Solid obsidian crown with a short feather tail strictly above the Liked Music row.
        FeatheredLibraryHeader(
            title = stringResource(R.string.feature_library_title),
            titleTopPadding = headerContentTop,
            solidHeight = headerSolidHeight,
            featherHeight = LibraryFeatherTail,
            maskHeight = headerMaskHeight,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

/**
 * Exact structural skeleton loader for LibraryScreen:
 * - Row 1: Liked Music row skeleton (52dp rounded square + title & subtitle shimmer bars)
 * - Section 1: Playlists / Albums horizontal carousel skeleton (header + 148dp square cards)
 * - Section 2: Artists horizontal carousel skeleton (header + 148dp circular artist cards)
 * - Section 3: Recently played header + track row skeletons (52dp rounded squares + text bars)
 */
@Composable
private fun LibrarySkeletonLoader(
    topContentPadding: Dp,
) {
    val spacing = AuralisTheme.spacing
    val motion = AuralisTheme.motion
    val shimmerBrush = rememberLibraryShimmerBrush(reducedMotion = motion.reducedMotion)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = false,
        contentPadding = PaddingValues(
            top = topContentPadding,
            bottom = LocalBottomChromePadding.current + spacing.xl,
        ),
    ) {
        // 1. Liked Music row skeleton
        item(key = "skeleton_liked_row") {
            SkeletonCatalogRow(
                brush = shimmerBrush,
                titleWidthFraction = 0.44f,
                subtitleWidthFraction = 0.28f,
            )
        }

        // 2. Playlists / Albums carousel skeleton (square 148dp cards)
        item(key = "skeleton_carousel_square") {
            SkeletonSectionCarousel(
                brush = shimmerBrush,
                circular = false,
                modifier = Modifier.padding(top = spacing.xl),
            )
        }

        // 3. Subscribed Artists carousel skeleton (circular 148dp artist avatars)
        item(key = "skeleton_carousel_artists") {
            SkeletonSectionCarousel(
                brush = shimmerBrush,
                circular = true,
                modifier = Modifier.padding(top = spacing.xl),
            )
        }

        // 4. Recently played section title + track rows skeleton
        item(key = "skeleton_history_header") {
            Box(
                modifier = Modifier
                    .padding(top = spacing.xl)
                    .padding(horizontal = spacing.screenGutter, vertical = spacing.xs)
                    .height(22.dp)
                    .fillMaxWidth(0.42f)
                    .background(shimmerBrush, RoundedCornerShape(6.dp)),
            )
        }

        items(count = 5, key = { "skeleton_track_$it" }) { idx ->
            SkeletonCatalogRow(
                brush = shimmerBrush,
                titleWidthFraction = if (idx % 2 == 0) 0.62f else 0.50f,
                subtitleWidthFraction = if (idx % 2 == 0) 0.36f else 0.42f,
            )
        }
    }
}

@Composable
private fun SkeletonCatalogRow(
    brush: Brush,
    titleWidthFraction: Float,
    subtitleWidthFraction: Float,
) {
    val spacing = AuralisTheme.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.screenGutter, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(brush, AuralisTheme.shapes.small),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .height(15.dp)
                    .fillMaxWidth(titleWidthFraction)
                    .background(brush, RoundedCornerShape(5.dp)),
            )
            Box(
                modifier = Modifier
                    .height(12.dp)
                    .fillMaxWidth(subtitleWidthFraction)
                    .background(brush, RoundedCornerShape(4.dp)),
            )
        }
    }
}

@Composable
private fun SkeletonSectionCarousel(
    brush: Brush,
    circular: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val cardShape = if (circular) CircleShape else AuralisTheme.shapes.medium
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.screenGutter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .height(20.dp)
                    .fillMaxWidth(0.36f)
                    .background(brush, RoundedCornerShape(6.dp)),
            )
            Box(
                modifier = Modifier
                    .height(14.dp)
                    .width(48.dp)
                    .background(brush, RoundedCornerShape(5.dp)),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.screenGutter),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            repeat(3) {
                Column(
                    modifier = Modifier.width(148.dp),
                    horizontalAlignment = if (circular) Alignment.CenterHorizontally else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    Box(
                        modifier = Modifier
                            .size(148.dp)
                            .background(brush, cardShape),
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .height(14.dp)
                            .width(106.dp)
                            .background(brush, RoundedCornerShape(4.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .height(11.dp)
                            .width(68.dp)
                            .background(brush, RoundedCornerShape(4.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberLibraryShimmerBrush(reducedMotion: Boolean): Brush {
    val baseColor = Color.White.copy(alpha = 0.06f)
    val highlightColor = Color.White.copy(alpha = 0.14f)
    if (reducedMotion) {
        return androidx.compose.runtime.remember {
            Brush.linearGradient(listOf(baseColor, highlightColor, baseColor))
        }
    }
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "librarySkeletonShimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -300f,
        targetValue = 1100f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 1250,
                easing = androidx.compose.animation.core.LinearEasing,
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "shimmerTranslate",
    )
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = androidx.compose.ui.geometry.Offset(translateAnim - 260f, translateAnim - 260f),
        end = androidx.compose.ui.geometry.Offset(translateAnim, translateAnim),
    )
}

@Composable
private fun FeatheredLibraryHeader(
    title: String,
    titleTopPadding: Dp,
    solidHeight: Dp,
    featherHeight: Dp,
    maskHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val bg = AuralisTheme.colors.background
    val featherBrush = androidx.compose.runtime.remember(bg) {
        Brush.verticalGradient(
            0.0f to bg,
            0.45f to bg.copy(alpha = 0.45f),
            1.0f to Color.Transparent,
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(maskHeight),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(solidHeight)
                    .background(bg),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(featherHeight)
                    .background(featherBrush),
            )
        }

        // Header title pinned over the crown
        Text(
            text = title,
            style = AuralisTheme.typography.screenTitle,
            color = AuralisTheme.colors.contentPrimary,
            modifier = Modifier
                .padding(top = titleTopPadding, start = AuralisTheme.spacing.screenGutter, end = AuralisTheme.spacing.screenGutter)
                .semantics { heading() },
        )
    }
}

@Composable
private fun LibraryContentList(
    content: LibraryContent,
    topContentPadding: Dp,
    actions: CatalogActions,
    onOpenCollection: (LibraryCollection) -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val likedMusic = MusicPlaylist(
        id = LibraryRepository.LIKED_MUSIC_PLAYLIST_ID,
        sourceId = "youtube",
        title = stringResource(R.string.feature_library_liked_music),
        author = null,
        artworkUri = null,
    )
    val titles = LibraryCollection.entries.associateWith { stringResource(it.title) }
    val emptyHistory = stringResource(R.string.feature_library_history_empty)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topContentPadding,
            bottom = LocalBottomChromePadding.current + spacing.xl,
        ),
    ) {
        item(key = "liked") {
            CatalogRow(
                item = likedMusic,
                onClick = actions.onClick(likedMusic),
                subtitle = stringResource(R.string.feature_library_liked_music_subtitle),
                leadingIcon = AuralisIcons.Liked,
            )
        }
        LibraryCollection.entries.forEach { collection ->
            val items = content.items(collection)
            if (items.isNotEmpty()) {
                item(key = collection.name) {
                    SectionCarousel(
                        section = CatalogSection(titles.getValue(collection), items),
                        actions = actions,
                        modifier = Modifier.padding(top = spacing.xl),
                        onSeeAll = { onOpenCollection(collection) },
                    )
                }
            }
        }
        item(key = "history-heading") {
            SectionTitle(
                text = stringResource(R.string.feature_library_recently_played),
                modifier = Modifier.padding(top = spacing.xl),
            )
        }
        if (content.history.isEmpty) {
            item(key = "history-empty") {
                Text(
                    text = emptyHistory,
                    style = AuralisTheme.typography.body,
                    color = AuralisTheme.colors.contentSecondary,
                    modifier = Modifier.padding(horizontal = spacing.screenGutter, vertical = spacing.md),
                )
            }
        } else {
            history(content.history, actions)
        }
    }
}

private fun LazyListScope.history(history: ListeningHistory, actions: CatalogActions) {
    history.sections.forEachIndexed { sectionIndex, section ->
        section.title?.let { title ->
            item(key = "title:$sectionIndex", contentType = "history_section_title") {
                Text(
                    text = title,
                    style = AuralisTheme.typography.label,
                    color = AuralisTheme.colors.contentSecondary,
                    modifier = Modifier
                        .padding(horizontal = AuralisTheme.spacing.screenGutter)
                        .padding(top = AuralisTheme.spacing.lg, bottom = AuralisTheme.spacing.xs)
                        .semantics { heading() },
                )
            }
        }
        itemsIndexed(
            items = section.tracks,
            key = { index, track -> "$sectionIndex:$index:${track.id}" },
            contentType = { _, _ -> "catalog_row" },
        ) { _, track ->
            CatalogRow(item = track, onClick = actions.onClick(track, section.tracks))
        }
    }
}

private val LibraryTitleBandHeight = 44.dp
private val LibraryFeatherTail = 16.dp

@Preview
@Composable
private fun LibraryScreenPreview() {
    val track = MusicTrack("1", "youtube", "Teh Hijau", listOf(ArtistRef(null, "Tulus")), AlbumRef(null, "Manusia"), 212_000, null)
    val album = MusicAlbum("MPRE1", "youtube", "Manusia", listOf(ArtistRef(null, "Tulus")), "2022", null)
    AuralisTheme {
        LibraryScreen(
            state = CatalogUiState.Content(
                LibraryContent(
                    mapOf(LibraryCollection.ALBUMS to listOf(album)),
                    ListeningHistory(listOf(HistorySection("Today", listOf(track)))),
                ),
            ),
            actions = CatalogActions.None,
            onSignIn = {},
            onRetry = {},
            onOpenCollection = {},
        )
    }
}
