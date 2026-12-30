/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.recommendation

import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.domain.model.ArtistDetail
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.ContentFilterConfig
import com.ignitrondev.umangsattawan.domain.model.LocalRecommendations
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.RecommendationShelf
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

private data class TimedEntry<T>(
    val value: T,
    val cachedAtMs: Long,
)

/**
 * Velvet's upgraded recommendation & discovery engine:
 * - **Negative-signal hygiene**: excludes blocked artists AND disliked songs from every shelf,
 *   seed, and automix queue.
 * - **5-minute in-memory TTL cache** + **`Mutex` / `Deferred` in-flight deduplication** for
 *   artist & seed discovery requests.
 * - **Cross-shelf deduplication**: ensures no track or entity repeats across assembled Home shelves.
 * - Blends local-seeded Time-of-Day, Daily Mix, and Discover Weekly shelves via [VelvetMixGenerator]
 *   so both signed-in and logged-out/guest users get sharp personalized shelves.
 */
@Singleton
class VelvetRecommendationEngine @Inject constructor(
    private val songDao: SongDao,
    private val catalog: CatalogRepository,
    private val mixGenerator: VelvetMixGenerator,
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val artistMutex = Mutex()
    private val artistCache = HashMap<String, TimedEntry<ArtistDetail>>()
    private val artistInFlight = HashMap<String, Deferred<ArtistDetail?>>()

    private val relatedMutex = Mutex()
    private val relatedCache = HashMap<String, TimedEntry<List<MusicTrack>>>()
    private val relatedInFlight = HashMap<String, Deferred<List<MusicTrack>>>()

    suspend fun loadLocalRecommendations(filter: ContentFilterConfig): LocalRecommendations =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val fourteenDaysAgo = now - TimeUnit.DAYS.toMillis(14)
            val thirtyDaysAgo = now - TimeUnit.DAYS.toMillis(30)
            val blocked = songDao.blockedArtistIds().toSet()
            val disliked = songDao.dislikedSongIds().toSet()

            val seenTracks = HashSet<String>()

            val pinned = songDao.pinnedSongs(limit = 16).map { it.toMusicTrack() }
            val topAllTime = songDao.topPlayedSongsAllTime(limit = 20).map { it.toMusicTrack() }
            val speedDial = (pinned + topAllTime)
                .distinctBy { it.id }
                .filter { it.passesContentFilter(blocked, filter, disliked) }
                .take(12)
            speedDial.forEach { seenTracks.add(it.id) }

            val randomOffset = Random.nextInt(0, 4)
            val keepSongs = songDao.mostPlayedSongs(fourteenDaysAgo, now, limit = 12, offset = randomOffset)
                .ifEmpty { songDao.mostPlayedSongs(fourteenDaysAgo, now, limit = 12, offset = 0) }
                .map { it.toMusicTrack() }
                .filter { it.id !in seenTracks }
            val keepArtists = songDao.mostPlayedArtists(fourteenDaysAgo, now, limit = 5, offset = 0)
                .filterNot { it.id.startsWith("local_artist:") }
                .map { entity ->
                    val resolvedThumb = entity.thumbnailUrl?.takeIf { it.isNotBlank() }
                        ?: cachedArtist(entity.id)?.artist?.artworkUri
                            ?.also { url -> songDao.updateArtistThumbnail(entity.id, url) }
                    entity.copy(thumbnailUrl = resolvedThumb).toArtistSummary()
                }
            val keepAlbums = songDao.mostPlayedAlbums(fourteenDaysAgo, now, limit = 5, offset = 0)
                .map { it.toAlbumSummary() }

            val keepListening: List<CatalogItem> = (keepSongs + keepArtists + keepAlbums)
                .filter { it.passesContentFilter(blocked, filter, disliked) }
                .distinctBy { "${it::class.simpleName}:${it.id}" }
                .take(16)
            keepListening.filterIsInstance<MusicTrack>().forEach { seenTracks.add(it.id) }

            val forgotten = songDao.forgottenFavorites(thirtyDaysAgo, limit = 20)
                .map { it.toMusicTrack() }
                .filter { it.id !in seenTracks && it.passesContentFilter(blocked, filter, disliked) }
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
            val disliked = songDao.dislikedSongIds().toSet()
            val rawShelves = mutableListOf<RecommendationShelf>()

            // Contextual local-seeded shelves (Time-of-Day, Daily Mix, Discover Weekly)
            rawShelves += mixGenerator.generateContextualShelves(
                blockedArtistIds = blocked,
                dislikedSongIds = disliked,
                filter = filter,
            )

            val recentTopSongs = songDao.mostPlayedSongs(fourteenDaysAgo, now, limit = 6)
            val allTimeTopSongs = songDao.topPlayedSongsAllTime(limit = 8)
            val favoriteArtistNames = (recentTopSongs + allTimeTopSongs)
                .flatMap { it.artistText.split(",") }
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toSet()

            val seedSongs = (recentTopSongs.take(3) + allTimeTopSongs.take(3))
                .distinctBy { it.id }
                .filter { it.id !in disliked }
                .take(2)

            for (seed in seedSongs) {
                val seedArtists = seed.artistText.split(",")
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .toSet()

                val rawRelated = songDao.getRelatedSongs(seed.id)
                    .map { it.toMusicTrack() }
                    .ifEmpty { cachedRelatedTracks(seed.id) }
                    .filter { it.id != seed.id && it.passesContentFilter(blocked, filter, disliked) }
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
                    rawShelves += RecommendationShelf(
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
                val artistPage = cachedArtist(artist.id) ?: continue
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
                    .filter { it.passesContentFilter(blocked, filter, disliked) }
                    .distinctBy { "${it::class.simpleName}:${it.id}" }
                    .take(14)

                if (relatedItems.size >= 3) {
                    rawShelves += RecommendationShelf(
                        id = "similar_artist_${artist.id}",
                        title = "Because you listen to ${artist.name}",
                        items = relatedItems,
                    )
                }
            }

            deduplicateShelves(rawShelves)
        }

    suspend fun buildLocalMixQueue(
        seedTracks: List<MusicTrack>,
        excludeIds: Set<String>,
        filter: ContentFilterConfig,
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        val blocked = songDao.blockedArtistIds().toSet()
        val disliked = songDao.dislikedSongIds().toSet()
        val excluded = HashSet<String>(excludeIds).apply {
            addAll(disliked)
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
                .filter { it.id !in excluded && it.passesContentFilter(blocked, filter, disliked) }
            for (track in localRelated) {
                candidates.putIfAbsent(track.id, track)
                seedOverlapCount[track.id] = (seedOverlapCount[track.id] ?: 0) + 1
            }
        }

        if (candidates.size < 10 && seedTracks.isNotEmpty()) {
            val onlineRelated = cachedRelatedTracks(seedTracks.first().id)
                .filter { it.id !in excluded && it.passesContentFilter(blocked, filter, disliked) }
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
        val disliked = songDao.dislikedSongIds().toSet()
        items.filter { it.passesContentFilter(blocked, filter, disliked) }
    }

    /**
     * Cross-shelf deduplication: maintains session-level `seenTrackIds` and `seenEntityIds` so
     * the same song, album, or artist never repeats across shelves on the same Home render.
     */
    internal fun deduplicateShelves(
        shelves: List<RecommendationShelf>,
        initialSeenTrackIds: Set<String> = emptySet(),
    ): List<RecommendationShelf> {
        val seenTrackIds = HashSet<String>(initialSeenTrackIds)
        val seenEntityIds = HashSet<String>()
        return shelves.mapNotNull { shelf ->
            val unique = shelf.items.filter { item ->
                if (item is MusicTrack) {
                    seenTrackIds.add(item.id)
                } else {
                    seenEntityIds.add("${item::class.simpleName}:${item.id}")
                }
            }
            if (unique.size >= 3) shelf.copy(items = unique) else null
        }
    }

    private suspend fun cachedArtist(artistId: String): ArtistDetail? {
        val now = System.currentTimeMillis()
        val deferred = artistMutex.withLock {
            val cached = artistCache[artistId]
            if (cached != null && now - cached.cachedAtMs < DISCOVERY_TTL_MS) {
                return cached.value
            }
            artistInFlight[artistId]?.let { return@withLock it }
            val created = ioScope.async {
                runCatching { catalog.artist(artistId) }.getOrNull()
            }
            artistInFlight[artistId] = created
            created
        }
        return try {
            val result = deferred.await()
            if (result != null) {
                artistMutex.withLock {
                    artistCache[artistId] = TimedEntry(result, System.currentTimeMillis())
                }
            }
            result
        } finally {
            artistMutex.withLock {
                if (artistInFlight[artistId] === deferred) {
                    artistInFlight.remove(artistId)
                }
            }
        }
    }

    private suspend fun cachedRelatedTracks(trackId: String): List<MusicTrack> {
        val now = System.currentTimeMillis()
        val deferred = relatedMutex.withLock {
            val cached = relatedCache[trackId]
            if (cached != null && now - cached.cachedAtMs < DISCOVERY_TTL_MS) {
                return cached.value
            }
            relatedInFlight[trackId]?.let { return@withLock it }
            val created = ioScope.async {
                runCatching { catalog.relatedTracks(trackId) }.getOrDefault(emptyList())
            }
            relatedInFlight[trackId] = created
            created
        }
        return try {
            val result = deferred.await()
            if (result.isNotEmpty()) {
                relatedMutex.withLock {
                    relatedCache[trackId] = TimedEntry(result, System.currentTimeMillis())
                }
            }
            result
        } finally {
            relatedMutex.withLock {
                if (relatedInFlight[trackId] === deferred) {
                    relatedInFlight.remove(trackId)
                }
            }
        }
    }

    private companion object {
        const val DISCOVERY_TTL_MS = 5 * 60 * 1000L
    }
}
