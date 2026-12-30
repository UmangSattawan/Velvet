/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.search

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSearchBar
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetOrbitalLoader
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.ui.CatalogActions
import com.ignitrondev.umangsattawan.core.ui.CatalogRow
import com.ignitrondev.umangsattawan.core.ui.CatalogUiState
import com.ignitrondev.umangsattawan.core.ui.ErrorState
import com.ignitrondev.umangsattawan.core.ui.SectionTitle
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.SearchResults

@Composable
fun SearchDestination(
    actions: CatalogActions,
    modifier: Modifier = Modifier,
    viewModel: VelvetSearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val trackingActions = actions.copy(
        playTrack = actions.playTrack?.let { play ->
            { track, queue ->
                focusManager.clearFocus()
                viewModel.onResultOpened()
                play(track, queue)
            }
        },
        openAlbum = {
            focusManager.clearFocus()
            viewModel.onResultOpened()
            actions.openAlbum(it)
        },
        openArtist = {
            focusManager.clearFocus()
            viewModel.onResultOpened()
            actions.openArtist(it)
        },
        openPlaylist = {
            focusManager.clearFocus()
            viewModel.onResultOpened()
            actions.openPlaylist(it)
        },
    )
    SearchScreen(
        state = state,
        actions = trackingActions,
        onQueryChange = viewModel::onQueryChange,
        onSearch = { q ->
            focusManager.clearFocus()
            viewModel.onSearch(q)
        },
        onRemoveRecent = viewModel::onRemoveRecent,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

/**
 * Search screen with a Library-style solid-obsidian-to-feathered hazy blur top mask so scrolled
 * music results glide smoothly underneath the search header with zero hard clipping edge.
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    actions: CatalogActions,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerContentTop = topInset + spacing.xl
    val headerSolidHeight = headerContentTop + SearchHeaderSolidBand
    val maskHeight = headerSolidHeight + SearchHeaderFeatherTail
    val contentTopPadding = maskHeight + spacing.xs

    Box(modifier = modifier.fillMaxSize()) {
        // Scrollable search content runs full-bleed underneath the feathered top mask when scrolled,
        // while resting strictly below maskHeight so initial headings & rows have zero fade overlap.
        if (state.query.isBlank()) {
            RecentSearches(
                recent = state.recentSearches,
                topContentPadding = contentTopPadding,
                onSearch = onSearch,
                onRemove = onRemoveRecent,
            )
        } else {
            val queryState = state.results as? SearchResultsState.Query
            QueryResultsFeed(
                query = queryState?.query ?: state.query.trim(),
                suggestions = state.suggestions,
                catalogState = queryState?.state ?: CatalogUiState.Loading,
                topContentPadding = contentTopPadding,
                actions = actions,
                onSelectSuggestion = onSearch,
                onFillSuggestion = onQueryChange,
                onRetry = onRetry,
            )
        }

        // Solid-to-feathered top header so scrolled content disappears cleanly behind the search bar
        FeatheredSearchHeader(
            query = state.query,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            titleTopPadding = headerContentTop,
            solidHeight = headerSolidHeight,
            featherHeight = SearchHeaderFeatherTail,
            maskHeight = maskHeight,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FeatheredSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    titleTopPadding: Dp,
    solidHeight: Dp,
    featherHeight: Dp,
    maskHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val bg = AuralisTheme.colors.background
    val spacing = AuralisTheme.spacing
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
        // Layer 1: 100% solid obsidian crown completely covering status bar, title, and entire
        // GlassSearchBar, followed by a short feather tail strictly above resting content.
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = titleTopPadding, start = spacing.screenGutter, end = spacing.screenGutter),
        ) {
            Text(
                text = stringResource(R.string.feature_search_title),
                style = AuralisTheme.typography.screenTitle,
                color = AuralisTheme.colors.contentPrimary,
            )
            GlassSearchBar(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                placeholder = stringResource(R.string.feature_search_placeholder),
                modifier = Modifier.padding(top = spacing.lg),
            )
        }
    }
}

/**
 * YouTube Music-style unified search feed:
 * - While actively typing, shows max 5 vertical autocomplete rows at the top above live matches.
 * - As soon as search is submitted, suggestions disappear completely so ONLY Top Result, Songs,
 *   Artists, Albums, and Playlists appear.
 */
@Composable
private fun QueryResultsFeed(
    query: String,
    suggestions: List<String>,
    catalogState: CatalogUiState<SearchResults>,
    topContentPadding: Dp,
    actions: CatalogActions,
    onSelectSuggestion: (String) -> Unit,
    onFillSuggestion: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val songs = stringResource(R.string.feature_search_songs)
    val videos = stringResource(R.string.feature_search_videos)
    val albums = stringResource(R.string.feature_search_albums)
    val artists = stringResource(R.string.feature_search_artists)
    val playlists = stringResource(R.string.feature_search_playlists)
    val top = stringResource(R.string.feature_search_top_result)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topContentPadding + spacing.xs,
            bottom = LocalBottomChromePadding.current + spacing.xl,
        ),
    ) {
        if (suggestions.isNotEmpty()) {
            items(
                items = suggestions.take(5),
                key = { "sugg-$it" },
                contentType = { "suggestion_row" },
            ) { suggestion ->
                VerticalSuggestionRow(
                    suggestion = suggestion,
                    onSelect = { onSelectSuggestion(suggestion) },
                    onFill = { onFillSuggestion(suggestion) },
                )
            }
            item(key = "sugg-spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(spacing.sm))
            }
        }

        when (catalogState) {
            CatalogUiState.Loading -> item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 64.dp, bottom = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    VelvetOrbitalLoader(size = 42.dp)
                }
            }
            is CatalogUiState.Error -> item(key = "error") {
                ErrorState(catalogState.reason, onRetry, Modifier.fillParentMaxHeight(0.6f))
            }
            is CatalogUiState.Content -> {
                val data = catalogState.data
                if (data.isEmpty) {
                    item(key = "empty") {
                        VelvetSearchGraphicState(
                            isNotFound = true,
                            title = stringResource(R.string.feature_search_no_results, query),
                            subtitle = stringResource(R.string.feature_search_no_results_hint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 36.dp),
                        )
                    }
                } else {
                    data.topResult?.let { best ->
                        group(top, "top", listOf(best), actions)
                    }
                    group(songs, "songs", data.tracks, actions)
                    group(videos, "videos", data.videos, actions)
                    group(artists, "artists", data.artists, actions)
                    group(albums, "albums", data.albums, actions)
                    group(playlists, "playlists", data.playlists, actions)
                }
            }
        }
    }
}

@Composable
private fun VerticalSuggestionRow(
    suggestion: String,
    onSelect: () -> Unit,
    onFill: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_suggestion_row")
            .clickable(onClick = onSelect)
            .padding(start = spacing.screenGutter, end = spacing.xs, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = AuralisIcons.Search,
            contentDescription = null,
            tint = colors.contentTertiary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = suggestion,
            style = AuralisTheme.typography.body,
            color = colors.contentPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = spacing.md, vertical = 11.dp),
        )
        IconButton(onClick = onFill) {
            Icon(
                imageVector = AuralisIcons.Forward,
                contentDescription = stringResource(R.string.feature_search_fill_suggestion, suggestion),
                tint = colors.contentTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RecentSearches(
    recent: List<String>,
    topContentPadding: Dp,
    onSearch: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (recent.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topContentPadding, bottom = LocalBottomChromePadding.current),
            contentAlignment = Alignment.Center,
        ) {
            VelvetSearchGraphicState(
                isNotFound = false,
                title = stringResource(R.string.feature_search_hint_title),
                subtitle = stringResource(R.string.feature_search_hint),
            )
        }
        return
    }
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topContentPadding + spacing.xs,
            bottom = LocalBottomChromePadding.current + spacing.lg,
        ),
    ) {
        item(key = "recent-header", contentType = "section_title") { SectionTitle(stringResource(R.string.feature_search_recent)) }
        items(recent, key = { it }, contentType = { "recent_row" }) { query ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSearch(query) }
                    .padding(start = spacing.screenGutter, end = spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = AuralisIcons.Search,
                    contentDescription = null,
                    tint = colors.contentTertiary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = query,
                    style = AuralisTheme.typography.body,
                    color = colors.contentPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = spacing.md),
                )
                IconButton(onClick = { onRemove(query) }) {
                    Icon(
                        imageVector = AuralisIcons.Close,
                        contentDescription = stringResource(R.string.feature_search_remove_recent, query),
                        tint = colors.contentTertiary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

/**
 * Pure transparent Velvet Canvas graphic for empty / not-found search states:
 * zero solid background box, zero overlap, minimal concentric glass acoustic rings + waveform.
 */
@Composable
private fun VelvetSearchGraphicState(
    isNotFound: Boolean,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    Column(
        modifier = modifier.padding(horizontal = spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(modifier = Modifier.size(112.dp)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val outerR = size.minDimension * 0.44f
            val midR = size.minDimension * 0.30f

            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.11f),
                    0.7f to Color.White.copy(alpha = 0.03f),
                    1f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = outerR * 1.15f,
                ),
                radius = outerR * 1.15f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx()),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.24f),
                radius = midR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5.dp.toPx()),
            )

            if (isNotFound) {
                val barWidth = 3.2.dp.toPx()
                val gap = 7.dp.toPx()
                val heights = listOf(0.10f, 0.16f, 0.12f, 0.18f, 0.10f)
                val totalW = (heights.size - 1) * gap
                heights.forEachIndexed { i, hFrac ->
                    val x = cx - totalW / 2f + i * gap
                    val barH = size.height * hFrac
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.42f),
                        topLeft = Offset(x - barWidth / 2f, cy - barH / 2f),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                }
                drawLine(
                    color = Color.White.copy(alpha = 0.72f),
                    start = Offset(cx - midR * 0.62f, cy + midR * 0.62f),
                    end = Offset(cx + midR * 0.62f, cy - midR * 0.62f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            } else {
                val barWidth = 3.4.dp.toPx()
                val gap = 7.2.dp.toPx()
                val heights = listOf(0.14f, 0.28f, 0.36f, 0.22f, 0.12f)
                val totalW = (heights.size - 1) * gap
                heights.forEachIndexed { i, hFrac ->
                    val x = cx - totalW / 2f + i * gap
                    val barH = size.height * hFrac
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (i == 2) 0.92f else 0.62f),
                        topLeft = Offset(x - barWidth / 2f, cy - barH / 2f),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                }
                drawLine(
                    color = Color.White.copy(alpha = 0.52f),
                    start = Offset(cx + midR * 0.72f, cy + midR * 0.72f),
                    end = Offset(cx + outerR * 0.88f, cy + outerR * 0.88f),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        Spacer(Modifier.height(spacing.md))
        Text(
            text = title,
            style = AuralisTheme.typography.sectionTitle,
            color = colors.contentPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(spacing.xs))
        Text(
            text = subtitle,
            style = AuralisTheme.typography.body,
            color = colors.contentSecondary,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun LazyListScope.group(
    title: String,
    key: String,
    items: List<CatalogItem>,
    actions: CatalogActions,
) {
    if (items.isEmpty()) return
    item(key = "title-$key", contentType = "section_title") {
        SectionTitle(title, Modifier.padding(top = AuralisTheme.spacing.lg, bottom = AuralisTheme.spacing.xs))
    }
    items(
        items = items,
        key = { "$key-${it::class.simpleName}-${it.id}" },
        contentType = { "catalog_row" },
    ) { item ->
        CatalogRow(item = item, onClick = actions.onClick(item, emptyList()))
    }
}

private val SearchHeaderSolidBand = 110.dp
private val SearchHeaderFeatherTail = 18.dp
