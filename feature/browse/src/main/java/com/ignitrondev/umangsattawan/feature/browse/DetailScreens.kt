/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.browse

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.Artwork
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassCard
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassIconButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassLayers
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.ui.CatalogActions
import com.ignitrondev.umangsattawan.core.ui.CatalogRow
import com.ignitrondev.umangsattawan.core.ui.CatalogUiState
import com.ignitrondev.umangsattawan.core.ui.ErrorState
import com.ignitrondev.umangsattawan.core.ui.LoadingState
import com.ignitrondev.umangsattawan.core.ui.SectionCarousel
import com.ignitrondev.umangsattawan.core.ui.SectionTitle
import com.ignitrondev.umangsattawan.core.ui.formatDuration
import com.ignitrondev.umangsattawan.domain.model.ArtistDetail
import com.ignitrondev.umangsattawan.core.designsystem.R as DesignR
import com.ignitrondev.umangsattawan.core.ui.R as UiR

@Composable
fun AlbumDestination(
    actions: CatalogActions,
    onBack: () -> Unit,
    viewModel: AlbumViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val save by viewModel.save.collectAsStateWithLifecycle()
    DetailScaffold(state = state, onBack = onBack, onRetry = viewModel::retry) { detail ->
        item(key = "header") {
            DetailHeader(
                artworkUri = detail.album.artworkUri,
                title = detail.album.title,
                lines = listOfNotNull(
                    listOfNotNull(detail.album.artistNames.ifBlank { null }, detail.album.year).joinToString(" • "),
                    detail.trackCountText,
                ),
            )
        }
        if (save.visible) {
            item(key = "save") { SaveToLibrary(save = save, onToggle = viewModel::toggleSaved) }
        }
        itemsIndexed(
            items = detail.tracks,
            key = { index, track -> "$index-${track.id}" },
            contentType = { _, _ -> "catalog_row" },
        ) { index, track ->
            CatalogRow(
                item = track,
                onClick = actions.onClick(track, detail.tracks),
                subtitle = track.artistNames,
                leadingNumber = index + 1,
                trailing = track.durationMs?.let(::formatDuration),
            )
        }
        detail.description?.let { description ->
            item(key = "description", contentType = "description") { Description(description) }
        }
    }
}

/**
 * Full-bleed immersive Artist / Channel screen:
 * - Edge-to-edge full backdrop hero image spanning behind the status bar with deep black
 *   bottom masking gradient, bold artist title, subscriber subtitle, and quick Play/Shuffle controls.
 * - Top Songs, Albums / Singles / Related Artists carousels, and About card cleanly below.
 */
@Composable
fun ArtistDestination(
    actions: CatalogActions,
    onBack: () -> Unit,
    viewModel: ArtistViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    GlassLayers(
        modifier = Modifier.fillMaxSize(),
        overlay = {
            // Floating iOS Liquid Glass Back button cleanly over the live-refracted artist backdrop
            GlassIconButton(
                icon = AuralisIcons.Back,
                contentDescription = stringResource(UiR.string.core_ui_back),
                onClick = onBack,
                style = GlassStyle.Floating,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = spacing.screenGutter, vertical = spacing.sm),
            )
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            when (val current = state) {
                CatalogUiState.Loading -> LoadingState()
                is CatalogUiState.Error -> ErrorState(current.reason, viewModel::retry)
                is CatalogUiState.Content -> {
                    val detail: ArtistDetail = current.data
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = LocalBottomChromePadding.current + spacing.xl),
                    ) {
                        item(key = "artist-hero-backdrop") {
                            ArtistBackdropHero(
                                detail = detail,
                                topInset = topInset,
                                onPlayAll = detail.topTracks.firstOrNull()?.let { first ->
                                    actions.onClick(first, detail.topTracks)
                                },
                                onShuffleAll = if (detail.topTracks.size > 1) {
                                    {
                                        val shuffled = detail.topTracks.shuffled()
                                        actions.onClick(shuffled.first(), shuffled)?.invoke()
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                        if (detail.topTracks.isNotEmpty()) {
                            item(key = "top-title") {
                                SectionTitle(
                                    text = stringResource(R.string.feature_browse_top_songs),
                                    modifier = Modifier.padding(top = spacing.lg, bottom = spacing.xs),
                                )
                            }
                            itemsIndexed(
                                items = detail.topTracks,
                                key = { idx, track -> "top-$idx-${track.id}" },
                                contentType = { _, _ -> "catalog_row" },
                            ) { idx, track ->
                                CatalogRow(
                                    item = track,
                                    onClick = actions.onClick(track, detail.topTracks),
                                    leadingNumber = idx + 1,
                                    trailing = track.durationMs?.let(::formatDuration),
                                )
                            }
                        }
                        detail.sections.forEachIndexed { index, section ->
                            item(key = "section-$index", contentType = "section_carousel") {
                                Spacer(Modifier.height(spacing.xl))
                                SectionCarousel(section = section, actions = actions)
                            }
                        }
                        detail.description?.let { description ->
                            item(key = "description") {
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = spacing.screenGutter, vertical = spacing.xl),
                                ) {
                                    Text(
                                        text = description,
                                        style = AuralisTheme.typography.bodySmall,
                                        color = colors.contentSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistBackdropHero(
    detail: ArtistDetail,
    topInset: androidx.compose.ui.unit.Dp,
    onPlayAll: (() -> Unit)?,
    onShuffleAll: (() -> Unit)?,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(360.dp + topInset),
    ) {
        // Full-bleed edge-to-edge artist backdrop image
        Artwork(
            uri = detail.artist.artworkUri,
            contentDescription = detail.artist.name,
            shape = RectangleShape,
            modifier = Modifier.fillMaxSize(),
        )
        // Top subtle vignette for status bar icons + deep black bottom masking gradient
        val heroMaskBrush = androidx.compose.runtime.remember(colors.background) {
            Brush.verticalGradient(
                0.0f to Color.Black.copy(alpha = 0.36f),
                0.32f to Color.Transparent,
                0.62f to Color.Black.copy(alpha = 0.54f),
                0.88f to colors.background.copy(alpha = 0.94f),
                1.0f to colors.background,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(heroMaskBrush),
        )
        // Bottom-aligned Artist Identity & Quick Controls over the dark mask
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = spacing.screenGutter, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(
                text = detail.artist.name,
                style = AuralisTheme.typography.screenTitle.copy(
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = colors.contentPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            detail.artist.subtitle?.takeIf { it.isNotBlank() }?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = AuralisTheme.typography.body,
                    color = colors.contentSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onPlayAll != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    GlassButton(
                        text = stringResource(DesignR.string.core_designsystem_play),
                        icon = AuralisIcons.Play,
                        onClick = onPlayAll,
                        modifier = Modifier.weight(1f),
                    )
                    if (onShuffleAll != null) {
                        GlassIconButton(
                            icon = AuralisIcons.Shuffle,
                            contentDescription = "Shuffle",
                            onClick = onShuffleAll,
                            style = GlassStyle.Floating,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistDestination(
    actions: CatalogActions,
    onBack: () -> Unit,
    viewModel: PlaylistViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DetailScaffold(state = state, onBack = onBack, onRetry = viewModel::retry) { detail ->
        item(key = "header") {
            DetailHeader(
                artworkUri = detail.playlist.artworkUri,
                title = detail.playlist.title,
                lines = listOfNotNull(detail.playlist.author, detail.trackCountText),
            )
        }
        itemsIndexed(
            items = detail.tracks,
            key = { index, track -> "$index-${track.id}" },
            contentType = { _, _ -> "catalog_row" },
        ) { _, track ->
            CatalogRow(
                item = track,
                onClick = actions.onClick(track, detail.tracks),
                subtitle = track.artistNames,
                trailing = track.durationMs?.let(::formatDuration),
            )
        }
        if (detail.hasMore) {
            item(key = "more", contentType = "description") { Description(pluralStringResource(R.plurals.feature_browse_more_tracks, detail.tracks.size, detail.tracks.size)) }
        }
    }
}

@Composable
private fun Description(text: String) {
    Text(
        text = text,
        style = AuralisTheme.typography.bodySmall,
        color = AuralisTheme.colors.contentTertiary,
        modifier = Modifier.padding(horizontal = AuralisTheme.spacing.screenGutter, vertical = AuralisTheme.spacing.xl),
    )
}

/** Save state is shown by icon and label (check vs plus), never by colour (spec 8.2.1). */
@Composable
private fun SaveToLibrary(save: SaveUiState, onToggle: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = AuralisTheme.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.sm),
    ) {
        GlassButton(
            text = stringResource(if (save.saved) R.string.feature_browse_in_library else R.string.feature_browse_save_to_library),
            icon = if (save.saved) AuralisIcons.Saved else AuralisIcons.Add,
            onClick = onToggle,
            enabled = !save.pending,
        )
        if (save.failed) {
            Text(
                text = stringResource(R.string.feature_browse_save_failed),
                style = AuralisTheme.typography.bodySmall,
                color = AuralisTheme.colors.contentSecondary,
            )
        }
    }
}
