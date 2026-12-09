/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.recommendation

import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.ContentFilterConfig
import com.ignitrondev.umangsattawan.domain.model.LocalRecommendations
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.RecommendationShelf
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Layers 2, 3, and 4 Recommendation Engine:
 * - Layer 2: Speed Dial (pinned + top played), Keep Listening (14-day window with random 0..5 offset
 *   mixing top songs, artists, and albums), Forgotten Favorites (> 30 days since last play).
 * - Layer 3: Similar Artists & Related Songs online shelves seeded from top 14-day & all-time seeds.
 * - Layer 4: Local Mix Queue seeded from local related-song graph with online fallback & deduplication.
 */
@Singleton
class HomeRecommendationUseCases @Inject constructor(
    private val songDao: SongDao,
    private val catalog: CatalogRepository,
) {
    suspend fun loadLocalRecommendations(filter: ContentFilterConfig): LocalRecommendations =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val fourteenDaysAgo = now - TimeUnit.DAYS.toMillis(14)
            val thirtyDaysAgo = now - TimeUnit.DAYS.toMillis(30)
            val blocked = songDao.blockedArtistIds().toSet()

            val pinned = songDao.pinnedSongs(limit = 16).map { it.toMusicTrack() }
            val topAllTime = songDao.topPlayedSongsAllTime(limit = 20).map { it.toMusicTrack() }
            val speedDial = (pinned + topAllTime)
                .distinctBy { it.id }
                .filter { it.passesContentFilter(blocked, filter) }
                .take(12)

            val randomOffset = Random.nextInt(0, 4)
            val keepSongs = songDao.mostPlayedSongs(fourteenDaysAgo, now, limit = 10, offset = randomOffset)
                .ifEmpty { songDao.mostPlayedSongs(fourteenDaysAgo, now, limit = 10, offset = 0) }
                .map { it.toMusicTrack() }
            val keepArtists = songDao.mostPlayedArtists(fourteenDaysAgo, now, limit = 5, offset = 0)
                .filterNot { it.id.startsWith("local_artist:") }
                .map { entity ->
                    val resolvedThumb = entity.thumbnailUrl?.takeIf { it.isNotBlank() }
                        ?: runCatching { catalog.artist(entity.id).artist.artworkUri }.getOrNull()
                            ?.also { url -> songDao.updateArtistThumbnail(entity.id, url) }
                    entity.copy(thumbnailUrl = resolvedThumb).toArtistSummary()
                }
            val keepAlbums = songDao.mostPlayedAlbums(fourteenDaysAgo, now, limit = 5, offset = 0)
                .map { it.toAlbumSummary() }

            val keepListening: List<CatalogItem> = (keepSongs + keepArtists + keepAlbums)
                .filter { it.passesContentFilter(blocked, filter) }
                .distinctBy { "${it::class.simpleName}:${it.id}" }
                .take(16)

            val forgotten = songDao.forgottenFavorites(thirtyDaysAgo, limit = 20)
                .map { it.toMusicTrack() }
                .filter { it.passesContentFilter(blocked, filter) }
                .take(16)

            LocalRecommendations(
                speedDial = speedDial,
                keepListening = keepListening,
                forgottenFavorites = forgotten,
            )
        }

    suspend fun loadSimilarRecommendations(filter: ContentFilterConfig): List<RecommendationShelf> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val fourteenDaysAgo = now - TimeUnit.DAYS.toMillis(14)
            val blocked = songDao.blockedArtistIds().toSet()
            val shelves = mutableListOf<RecommendationShelf>()

            val recentTopSongs = songDao.mostPlayedSongs(fourteenDaysAgo, now, limit = 6)
            val allTimeTopSongs = songDao.topPlayedSongsAllTime(limit = 8)
            val favoriteArtistNames = (recentTopSongs + allTimeTopSongs)
                .flatMap { it.artistText.split(",") }
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toSet()

            val seedSongs = (recentTopSongs.take(3) + allTimeTopSongs.take(3))
                .distinctBy { it.id }
                .take(2)

            for (seed in seedSongs) {
                val seedArtists = seed.artistText.split(",")
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .toSet()

                val rawRelated = songDao.getRelatedSongs(seed.id)
                    .map { it.toMusicTrack() }
                    .ifEmpty {
                        runCatching { catalog.relatedTracks(seed.id) }.getOrDefault(emptyList())
                    }
                    .filter { it.id != seed.id && it.passesContentFilter(blocked, filter) }
                    .distinctBy { it.id }

                val related = rawRelated
                    .mapIndexed { index, track ->
                        val trackArtists = track.artists.map { it.name.trim().lowercase() }
                        val sharesSeedArtist = trackArtists.any { it in seedArtists }
                        val sharesFavArtist = trackArtists.any { it in favoriteArtistNames }
                        val rankBonus = (rawRelated.size - index).coerceAtLeast(0)
                        val affinityScore = (if (sharesSeedArtist) 30 else 0) +
                            (if (sharesFavArtist) 15 else 0) +
                            rankBonus
                        track to affinityScore
                    }
                    .sortedByDescending { it.second }
                    .map { it.first }
                    .take(14)

                if (related.size >= 4) {
                    shelves += RecommendationShelf(
                        id = "similar_song_${seed.id}",
                        title = "Similar to ${seed.title}",
                        subtitle = seed.artistText.takeIf { it.isNotBlank() },
                        items = related,
                    )
                }
            }

            val topArtists = songDao.mostPlayedArtists(fourteenDaysAgo, now, limit = 6)
                .filter { !it.id.startsWith("local_artist:") }
                .take(1)

            for (artist in topArtists) {
                val artistPage = runCatching { catalog.artist(artist.id) }.getOrNull() ?: continue
                artistPage.artist.artworkUri?.takeIf { it.isNotBlank() }?.let { avatarUrl ->
                    songDao.updateArtistThumbnail(artist.id, avatarUrl)
                }
                val relatedItems = artistPage.sections
                    .filter { section ->
                        val title = section.title.orEmpty()
                        title.contains("fans might also like", ignoreCase = true) ||
                            title.contains("similar", ignoreCase = true) ||
                            title.contains("related", ignoreCase = true) ||
                            title.contains("featured", ignoreCase = true) ||
                            title.contains("songs", ignoreCase = true)
                    }
                    .flatMap { it.items }
                    .filter { it.passesContentFilter(blocked, filter) }
                    .distinctBy { "${it::class.simpleName}:${it.id}" }
                    .take(14)

                if (relatedItems.size >= 3) {
                    shelves += RecommendationShelf(
                        id = "similar_artist_${artist.id}",
                        title = "Because you listen to ${artist.name}",
                        items = relatedItems,
                    )
                }
            }

            shelves
        }

    suspend fun buildLocalMixQueue(
        seedTracks: List<MusicTrack>,
        excludeIds: Set<String>,
        filter: ContentFilterConfig,
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        val blocked = songDao.blockedArtistIds().toSet()
        val excluded = HashSet<String>(excludeIds).apply {
            seedTracks.forEach { add(it.id) }
        }
        val seedArtists = seedTracks
            .flatMap { it.artists }
            .map { it.name.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()

        val candidates = LinkedHashMap<String, MusicTrack>()
        val seedOverlapCount = HashMap<String, Int>()

        for (seed in seedTracks) {
            val localRelated = songDao.getRelatedSongs(seed.id)
                .map { it.toMusicTrack() }
                .filter { it.id !in excluded && it.passesContentFilter(blocked, filter) }
            for (track in localRelated) {
                candidates.putIfAbsent(track.id, track)
                seedOverlapCount[track.id] = (seedOverlapCount[track.id] ?: 0) + 1
            }
        }

        if (candidates.size < 10 && seedTracks.isNotEmpty()) {
            val onlineRelated = runCatching { catalog.relatedTracks(seedTracks.first().id) }
                .getOrDefault(emptyList())
                .filter { it.id !in excluded && it.passesContentFilter(blocked, filter) }
            for (track in onlineRelated) {
                candidates.putIfAbsent(track.id, track)
                seedOverlapCount[track.id] = (seedOverlapCount[track.id] ?: 0) + 1
            }
        }

        candidates.values
            .sortedByDescending { track ->
                val overlap = (seedOverlapCount[track.id] ?: 1) * 10
                val artistBonus = if (track.artists.any { it.name.trim().lowercase() in seedArtists }) 12 else 0
                overlap + artistBonus
            }
            .take(24)
    }

    suspend fun filterCatalogItems(
        items: List<CatalogItem>,
        filter: ContentFilterConfig,
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        val blocked = songDao.blockedArtistIds().toSet()
        items.filter { it.passesContentFilter(blocked, filter) }
    }
}
