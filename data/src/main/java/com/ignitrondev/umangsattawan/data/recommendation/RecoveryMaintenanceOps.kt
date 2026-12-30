/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.recommendation

import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.core.database.entity.EventEntity
import com.ignitrondev.umangsattawan.core.database.entity.RelatedSongMapEntity
import com.ignitrondev.umangsattawan.core.database.entity.SongArtistMapEntity
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Background Listening Telemetry & Related-Song Graph Maintenance:
 * - Persists every playback event (`song`, `artist`, `song_artist_map`, `event`).
 * - Lazily populates `related_song_map` off-main-thread whenever a song has no outgoing edges yet.
 */
@Singleton
class RecoveryMaintenanceOps @Inject constructor(
    private val songDao: SongDao,
    private val catalog: CatalogRepository,
) {
    private val inFlightGraphBuilds = ConcurrentHashMap.newKeySet<String>()

    suspend fun recordPlayEvent(track: MusicTrack, playTimeMs: Long) = withContext(Dispatchers.IO) {
        if (track.id.isBlank()) return@withContext
        val now = System.currentTimeMillis()
        val safeDelta = playTimeMs.coerceIn(1_000L, 4 * 60 * 60 * 1000L)

        val durationMs = track.durationMs ?: 0L
        val completionRatio = if (durationMs > 5_000L) {
            (safeDelta.toFloat() / durationMs.toFloat()).coerceIn(0f, 1.5f)
        } else {
            0f
        }
        upsertTrackAndArtists(track, nowMs = now, initialPlayDeltaMs = 0L)
        songDao.incrementPlayStats(
            songId = track.id,
            deltaMs = safeDelta,
            completionRatio = completionRatio,
            playedAt = now,
            title = track.title,
            thumbnailUrl = track.artworkUri,
            artistText = track.artists.joinToString(", ") { it.name },
            artistIdsCsv = track.artists.joinToString(",") { it.id.orEmpty() },
            albumId = track.album?.id,
            albumName = track.album?.title,
            durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0),
        )
        songDao.insertEvent(
            EventEntity(
                songId = track.id,
                timestamp = now,
                playTime = safeDelta,
            ),
        )
    }

    suspend fun ensureRelatedGraphBuilt(track: MusicTrack) = withContext(Dispatchers.IO) {
        if (track.id.isBlank()) return@withContext
        if (songDao.hasRelatedSongs(track.id)) return@withContext
        if (!inFlightGraphBuilds.add(track.id)) return@withContext

        try {
            upsertTrackAndArtists(track, nowMs = System.currentTimeMillis(), initialPlayDeltaMs = 0L)
            val related = runCatching { catalog.relatedTracks(track.id) }
                .getOrDefault(emptyList())
                .filter { it.id.isNotBlank() && it.id != track.id }
                .distinctBy { it.id }
                .take(MAX_RELATED_PER_SONG)

            if (related.isEmpty()) return@withContext

            val now = System.currentTimeMillis()
            val songEntities = related.map { rel -> rel.toSongEntity(nowMs = now, playDeltaMs = 0L) }
            val artistEntities = related.flatMap { it.toArtistEntities() }.distinctBy { it.id }
            val artistMaps = related.flatMap { rel ->
                rel.toArtistEntities().mapIndexed { idx, artist ->
                    SongArtistMapEntity(songId = rel.id, artistId = artist.id, position = idx)
                }
            }
            songDao.insertSongsIgnore(songEntities)
            if (artistEntities.isNotEmpty()) {
                songDao.insertArtistsIgnore(artistEntities)
            }
            if (artistMaps.isNotEmpty()) {
                songDao.insertSongArtistMaps(artistMaps)
            }
            val edges = related.map { rel ->
                RelatedSongMapEntity(songId = track.id, relatedSongId = rel.id)
            }
            songDao.insertRelatedSongs(edges)
        } finally {
            inFlightGraphBuilds.remove(track.id)
        }
    }

    private suspend fun upsertTrackAndArtists(
        track: MusicTrack,
        nowMs: Long,
        initialPlayDeltaMs: Long,
    ) {
        val songEntity = track.toSongEntity(nowMs = nowMs, playDeltaMs = initialPlayDeltaMs)
        songDao.insertSongIgnore(songEntity)
        val artists = track.toArtistEntities()
        if (artists.isNotEmpty()) {
            songDao.insertArtistsIgnore(artists)
            val maps = artists.mapIndexed { idx, artist ->
                SongArtistMapEntity(songId = track.id, artistId = artist.id, position = idx)
            }
            songDao.insertSongArtistMaps(maps)
        }
    }

    private companion object {
        const val MAX_RELATED_PER_SONG = 24
    }
}
