/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.search

import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.data.recommendation.toMusicTrack
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.SearchResults
import com.ignitrondev.umangsattawan.domain.repository.CatalogException
import com.ignitrondev.umangsattawan.domain.search.VelvetTrackMatcher
import com.ignitrondev.umangsattawan.provider.api.CatalogProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pluggable source contract for Velvet's unified multi-source search layer.
 */
interface VelvetSearchSource {
    val sourceId: String
    suspend fun search(query: String): SearchResults
}

/**
 * Unified multi-source search orchestrator:
 * - Queries YouTube Music (`WEB_REMIX` with guest fallback via [CatalogProvider])
 * - Queries the local Room library ([SongDao]) so saved/recent tracks appear instantly even offline
 * - Applies [VelvetTrackMatcher] stage 1/2 hygiene (cross-script dedup, variant filtering,
 *   blocked-artist & dislike removal) while preserving YouTube Music's real studio ordering
 * - Exposes separated typed [SearchResults.tracks] (songs) and [SearchResults.videos] lists
 */
@Singleton
class VelvetSearchEngine @Inject constructor(
    private val provider: CatalogProvider,
    private val songDao: SongDao,
) {
    suspend fun search(query: String): SearchResults = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext SearchResults(trimmed, null, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        }

        val blockedArtistIds = runCatching { songDao.blockedArtistIds().toSet() }.getOrDefault(emptySet())
        val dislikedSongIds = runCatching { songDao.dislikedSongIds().toSet() }.getOrDefault(emptySet())
        val isBlocked: (MusicTrack) -> Boolean = { track ->
            track.id in dislikedSongIds || (blockedArtistIds.isNotEmpty() && track.artists.any { ref ->
                val id = ref.id?.takeIf { it.isNotBlank() }
                    ?: "local_artist:${ref.name.trim().lowercase(Locale.ROOT)}"
                id in blockedArtistIds
            })
        }

        val localTracks = runCatching {
            songDao.searchLocalLibrary(trimmed, limit = 16).map { it.toMusicTrack() }
        }.getOrDefault(emptyList())

        val remote = try {
            provider.search(trimmed)
        } catch (error: CatalogException) {
            if (localTracks.isNotEmpty()) {
                val cleanedLocal = VelvetTrackMatcher.cleanPreservingOrder(trimmed, localTracks, isBlocked)
                return@withContext SearchResults(
                    query = trimmed,
                    topResult = cleanedLocal.firstOrNull(),
                    tracks = cleanedLocal.filterNot { it.isVideo },
                    albums = emptyList(),
                    artists = emptyList(),
                    playlists = emptyList(),
                    videos = cleanedLocal.filter { it.isVideo },
                )
            }
            throw error
        }

        val topTrackId = (remote.topResult as? MusicTrack)?.id
        val combinedTracks = (remote.tracks + remote.videos + localTracks)
            .filterNot { it.id == topTrackId }
        val cleaned = VelvetTrackMatcher.cleanPreservingOrder(trimmed, combinedTracks, isBlocked)

        val songs = cleaned.filterNot { it.isVideo }
        val videos = cleaned.filter { it.isVideo }
        val safeTop = remote.topResult?.takeUnless { it is MusicTrack && isBlocked(it) }

        remote.copy(
            query = trimmed,
            topResult = safeTop,
            tracks = songs,
            videos = videos,
            artists = remote.artists.filterNot { it.id in blockedArtistIds },
        )
    }

    suspend fun suggestions(query: String): List<String> = provider.searchSuggestions(query)
}
