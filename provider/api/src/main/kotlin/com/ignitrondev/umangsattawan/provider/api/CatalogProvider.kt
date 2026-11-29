/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.provider.api

import com.ignitrondev.umangsattawan.domain.model.AlbumDetail
import com.ignitrondev.umangsattawan.domain.model.ArtistDetail
import com.ignitrondev.umangsattawan.domain.model.HomeFeed
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.PlaylistDetail
import com.ignitrondev.umangsattawan.domain.model.SearchResults

/**
 * Contract every catalog source implements (spec section 6). Providers return domain
 * models only; their own response types never leave the provider module.
 * Failures are reported as [com.ignitrondev.umangsattawan.domain.repository.CatalogException].
 */
interface CatalogProvider {
    /** Matches the sourceId of every item this provider returns, for example "youtube". */
    val sourceId: String

    suspend fun home(mood: String? = null): HomeFeed

    /** Next page of home shelves for endless lazy scroll. */
    suspend fun homeMore(continuation: String): HomeFeed = HomeFeed(emptyList())

    /** Related radio/up-next tracks matching the mood and style of [trackId]. */
    suspend fun relatedTracks(trackId: String): List<MusicTrack> = emptyList()

    suspend fun search(query: String): SearchResults

    /** Live YouTube Music autocomplete suggestions (supports song names, artists, and lyric phrases). */
    suspend fun searchSuggestions(query: String): List<String> = emptyList()

    suspend fun album(id: String): AlbumDetail

    suspend fun artist(id: String): ArtistDetail

    suspend fun playlist(id: String): PlaylistDetail
}
