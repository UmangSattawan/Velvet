/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.domain.repository

import com.ignitrondev.umangsattawan.domain.model.AlbumDetail
import com.ignitrondev.umangsattawan.domain.model.ArtistDetail
import com.ignitrondev.umangsattawan.domain.model.HomeFeed
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.PlaylistDetail
import com.ignitrondev.umangsattawan.domain.model.SearchResults

/**
 * Read access to the music catalog: discovery, search and detail pages. Works signed out.
 * Every call can fail with [CatalogException].
 */
interface CatalogRepository {
    /** Returns the last persisted unfiltered home feed snapshot for instant cold-start rendering. */
    suspend fun cachedHome(): HomeFeed? = null

    /** The home feed, filtered to [mood] when given (a [com.ignitrondev.umangsattawan.domain.model.Mood.id]). */
    suspend fun home(mood: String? = null): HomeFeed

    /** Forces a fresh home feed load, bypassing memory cache (for pull-to-refresh or account login). */
    suspend fun refreshHome(mood: String? = null): HomeFeed = home(mood)

    /** Loads the next lazy page of home feed shelves using a continuation token. */
    suspend fun homeMore(continuation: String): HomeFeed = HomeFeed(emptyList())

    /** Fetches similar music recommendations for background radio queue and personalized home shelves. */
    suspend fun relatedTracks(trackId: String): List<MusicTrack> = emptyList()

    suspend fun search(query: String): SearchResults

    /** Live autocomplete suggestions matching songs, artists, or partial lyrics. */
    suspend fun searchSuggestions(query: String): List<String> = emptyList()

    suspend fun album(id: String): AlbumDetail

    suspend fun artist(id: String): ArtistDetail

    suspend fun playlist(id: String): PlaylistDetail
}

/** A catalog request that failed. [reason] lets the UI show the right state without parsing messages. */
class CatalogException(
    val reason: Reason,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Reason {
        /** No connection, timeout or server error. Retrying may help. */
        Network,

        /** The item does not exist or is not available in this region. */
        NotFound,

        /** The response could not be understood, usually after a change on the service side. */
        UnexpectedResponse,

        /** The data belongs to an account: signed out, or the session no longer works. */
        SignInRequired,
    }
}
