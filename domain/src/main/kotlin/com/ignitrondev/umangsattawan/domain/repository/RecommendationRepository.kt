/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.repository

import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.ContentFilterConfig
import com.ignitrondev.umangsattawan.domain.model.LocalRecommendations
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.QuickPicksMode
import com.ignitrondev.umangsattawan.domain.model.RecommendationShelf
import kotlinx.coroutines.flow.Flow

/**
 * 4-layer personalized recommendation engine contract:
 * - Layer 1: Quick Picks / Last Listen reactive local graph
 * - Layer 2: Keep Listening (14-day offset window) & Forgotten Favorites (30-day decay) & Speed Dial
 * - Layer 3: Similar Artists & Related Song online seeds
 * - Layer 4: Local Mix Queue & seamless Automix deduplication/filtering
 */
interface RecommendationRepository {

    /** Records a track play event and increments cumulative play time in Room. */
    suspend fun recordPlayEvent(track: MusicTrack, playTimeMs: Long)

    /** Ensures the local related-song graph has outgoing edges for [track]. */
    suspend fun ensureRelatedGraphBuilt(track: MusicTrack)

    /** Reactive Layer-1 Quick Picks or Last Listen track stream (distinct until song IDs change). */
    fun observeQuickPicks(
        mode: QuickPicksMode,
        filter: ContentFilterConfig = ContentFilterConfig(),
    ): Flow<List<MusicTrack>>

    /** Layer-2 local recommendations: Speed Dial, Keep Listening, Forgotten Favorites. */
    suspend fun loadLocalRecommendations(
        filter: ContentFilterConfig = ContentFilterConfig(),
    ): LocalRecommendations

    /** Layer-3 online similar artist & song shelves seeded from top 14-day/all-time listeners. */
    suspend fun loadSimilarRecommendations(
        filter: ContentFilterConfig = ContentFilterConfig(),
    ): List<RecommendationShelf>

    /** Layer-4 local mix queue built from related songs of [seedTracks], falling back to online radio. */
    suspend fun buildLocalMixQueue(
        seedTracks: List<MusicTrack>,
        excludeIds: Set<String> = emptySet(),
        filter: ContentFilterConfig = ContentFilterConfig(),
    ): List<MusicTrack>

    /** Filters a list of catalog items against blocked artists, explicit, and video preferences. */
    suspend fun filterCatalogItems(
        items: List<CatalogItem>,
        filter: ContentFilterConfig = ContentFilterConfig(),
    ): List<CatalogItem>

    /** Blocks or unblocks an artist from appearing in recommendations and radio queues. */
    suspend fun setArtistBlocked(artistId: String, blocked: Boolean)

    /** Pins or unpins a track in Speed Dial. */
    suspend fun toggleSpeedDialPin(trackId: String)

    /** Marks a track as disliked (or undoes dislike) to exclude it from shelves, seeds, and queues. */
    suspend fun setTrackDisliked(trackId: String, disliked: Boolean) = Unit

    /** Reactive stream of disliked track IDs for dimming queue rows and negative-signal hygiene. */
    fun observeDislikedTrackIds(): Flow<Set<String>> = kotlinx.coroutines.flow.flowOf(emptySet())

    /** Stores a source-specific like flag while keeping unified UI like state consistent. */
    suspend fun recordSourceTrackLike(trackId: String, sourceId: String, liked: Boolean) = Unit
}
