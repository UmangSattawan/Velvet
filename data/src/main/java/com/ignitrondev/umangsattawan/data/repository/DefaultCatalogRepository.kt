/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.domain.model.AlbumDetail
import com.ignitrondev.umangsattawan.domain.model.ArtistDetail
import com.ignitrondev.umangsattawan.domain.model.HomeFeed
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.PlaylistDetail
import com.ignitrondev.umangsattawan.domain.model.SearchResults
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import com.ignitrondev.umangsattawan.provider.api.CatalogProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Catalog backed by the music provider. Keeps the home feed in memory briefly so tab switches
 * are instant, while pull-to-refresh or account login drops the cache and fetches fresh data.
 */
@Singleton
class DefaultCatalogRepository internal constructor(
    private val provider: CatalogProvider,
    private val clock: () -> Long,
) : CatalogRepository {

    @Inject
    constructor(provider: CatalogProvider) : this(provider, System::currentTimeMillis)

    private val homeLock = Mutex()
    private var cachedHome: HomeFeed? = null
    private var cachedHomeAtMs = 0L

    override suspend fun home(mood: String?): HomeFeed {
        if (mood != null) return provider.home(mood)
        return unfilteredHome()
    }

    private suspend fun unfilteredHome(): HomeFeed = homeLock.withLock {
        val cached = cachedHome
        if (cached != null && clock() - cachedHomeAtMs < HOME_TTL_MS) return cached
        provider.home().also {
            cachedHome = it
            cachedHomeAtMs = clock()
        }
    }

    override suspend fun refreshHome(mood: String?): HomeFeed {
        if (mood != null) return provider.home(mood)
        homeLock.withLock { cachedHome = null }
        return unfilteredHome()
    }

    override suspend fun homeMore(continuation: String): HomeFeed = provider.homeMore(continuation)

    override suspend fun relatedTracks(trackId: String): List<MusicTrack> = provider.relatedTracks(trackId)

    override suspend fun search(query: String): SearchResults = provider.search(query)

    override suspend fun searchSuggestions(query: String): List<String> = provider.searchSuggestions(query)

    override suspend fun album(id: String): AlbumDetail = provider.album(id)

    override suspend fun artist(id: String): ArtistDetail = provider.artist(id)

    override suspend fun playlist(id: String): PlaylistDetail = provider.playlist(id)

    private companion object {
        const val HOME_TTL_MS = 10 * 60 * 1000L
    }
}
