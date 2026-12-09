/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.model

/** Mode controlling Velvet's Layer-1 Home Quick Picks shelf. */
enum class QuickPicksMode {
    /** 3-seed local related-graph picks (last 5 played + 7-day top 5 + all-time top 10). */
    QUICK_PICKS,

    /** Recommendations anchored specifically to the most recently played song. */
    LAST_LISTEN,

    /** Hides the Quick Picks shelf completely. */
    DONT_SHOW,
}

/** Content filters applied consistently across all recommendation, feed, and radio pipelines. */
data class ContentFilterConfig(
    val hideExplicit: Boolean = false,
    val hideVideos: Boolean = false,
)

/** One titled discovery shelf emitted by Velvet's 4-layer recommendation engine. */
data class RecommendationShelf(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val items: List<CatalogItem>,
)

/** Layer 2 local history shelves computed from Room listening events. */
data class LocalRecommendations(
    val speedDial: List<MusicTrack> = emptyList(),
    val keepListening: List<CatalogItem> = emptyList(),
    val forgottenFavorites: List<MusicTrack> = emptyList(),
)
