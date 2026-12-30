/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ignitrondev.umangsattawan.core.database.entity.AlbumPlaySummary
import com.ignitrondev.umangsattawan.core.database.entity.ArtistEntity
import com.ignitrondev.umangsattawan.core.database.entity.EventEntity
import com.ignitrondev.umangsattawan.core.database.entity.HourPlayBucket
import com.ignitrondev.umangsattawan.core.database.entity.RelatedSongMapEntity
import com.ignitrondev.umangsattawan.core.database.entity.SongArtistMapEntity
import com.ignitrondev.umangsattawan.core.database.entity.SongEntity
import com.ignitrondev.umangsattawan.core.database.entity.TrackLikeSourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongIgnore(song: SongEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongsIgnore(songs: List<SongEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtistsIgnore(artists: List<ArtistEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongArtistMaps(maps: List<SongArtistMapEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: EventEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRelatedSongs(edges: List<RelatedSongMapEntity>)

    @Query(
        """
        UPDATE song
        SET totalPlayTime = totalPlayTime + :deltaMs,
            playCount = playCount + 1,
            avgCompletionRatio = CASE
                WHEN :completionRatio > 0 THEN
                    CASE WHEN playCount = 0 THEN :completionRatio
                    ELSE (avgCompletionRatio * 0.7) + (:completionRatio * 0.3) END
                ELSE avgCompletionRatio
            END,
            lastPlayedAt = :playedAt,
            title = CASE WHEN :title != '' THEN :title ELSE title END,
            thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl),
            artistText = CASE WHEN :artistText != '' THEN :artistText ELSE artistText END,
            artistIdsCsv = CASE WHEN :artistIdsCsv != '' THEN :artistIdsCsv ELSE artistIdsCsv END,
            albumId = COALESCE(:albumId, albumId),
            albumName = COALESCE(:albumName, albumName),
            durationSec = CASE WHEN :durationSec > 0 THEN :durationSec ELSE durationSec END
        WHERE id = :songId
        """,
    )
    suspend fun incrementPlayStats(
        songId: String,
        deltaMs: Long,
        completionRatio: Float,
        playedAt: Long,
        title: String,
        thumbnailUrl: String?,
        artistText: String,
        artistIdsCsv: String,
        albumId: String?,
        albumName: String?,
        durationSec: Int,
    )

    @Query("SELECT * FROM song WHERE id = :songId LIMIT 1")
    suspend fun songById(songId: String): SongEntity?

    @Query("SELECT id FROM artist WHERE isBlocked = 1")
    suspend fun blockedArtistIds(): List<String>

    @Query("SELECT id FROM song WHERE isDisliked = 1")
    suspend fun dislikedSongIds(): List<String>

    @Query("SELECT id FROM song WHERE isDisliked = 1")
    fun observeDislikedSongIds(): Flow<List<String>>

    @Query("UPDATE song SET isDisliked = :disliked WHERE id = :songId")
    suspend fun setTrackDisliked(songId: String, disliked: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackLikeSource(entity: TrackLikeSourceEntity)

    @Query("SELECT DISTINCT trackId FROM track_like_source WHERE liked = 1")
    fun observeUnifiedLikedTrackIds(): Flow<List<String>>

    @Query("SELECT trackId FROM track_like_source WHERE liked = 1")
    suspend fun unifiedLikedTrackIds(): List<String>

    @Query("SELECT * FROM song WHERE liked = 1 AND isDisliked = 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    suspend fun likedSongs(limit: Int = 20): List<SongEntity>

    @Query("UPDATE artist SET isBlocked = :blocked WHERE id = :artistId")
    suspend fun setArtistBlocked(artistId: String, blocked: Boolean)

    @Query("UPDATE song SET isPinned = CASE WHEN isPinned = 1 THEN 0 ELSE 1 END WHERE id = :songId")
    suspend fun togglePin(songId: String)

    @Query(
        """
        SELECT * FROM song
        WHERE isDisliked = 0
          AND (
              title LIKE '%' || :query || '%'
              OR artistText LIKE '%' || :query || '%'
              OR COALESCE(albumName, '') LIKE '%' || :query || '%'
          )
        ORDER BY isPinned DESC, playCount DESC, totalPlayTime DESC
        LIMIT :limit
        """,
    )
    suspend fun searchLocalLibrary(query: String, limit: Int = 20): List<SongEntity>

    @Query(
        """
        SELECT CAST(strftime('%H', timestamp / 1000, 'unixepoch', 'localtime') AS INTEGER) AS hourOfDay,
               SUM(playTime) AS totalPlayTime
        FROM event
        GROUP BY hourOfDay
        ORDER BY totalPlayTime DESC
        """,
    )
    suspend fun listeningCountsByHour(): List<HourPlayBucket>

    @Query("SELECT EXISTS(SELECT 1 FROM related_song_map WHERE songId = :songId)")
    suspend fun hasRelatedSongs(songId: String): Boolean

    @Query(
        """
        SELECT s.* FROM related_song_map r
        JOIN song s ON r.relatedSongId = s.id
        WHERE r.songId = :songId
          AND s.isDisliked = 0
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = s.id AND a.isBlocked = 1
          )
        """,
    )
    suspend fun getRelatedSongs(songId: String): List<SongEntity>

    @Query(
        """
        SELECT s.* FROM related_song_map r
        JOIN song s ON r.relatedSongId = s.id
        WHERE r.songId = :songId
          AND s.isDisliked = 0
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = s.id AND a.isBlocked = 1
          )
        """,
    )
    fun relatedSongs(songId: String): Flow<List<SongEntity>>

    /**
     * Layer 1 Quick Picks SQL:
     * 3-seed union (last 5 played + 7-day top 5 + all-time top 10), expands via `related_song_map`,
     * excludes blocked artists, groups by song, and shuffles (`RANDOM()`).
     */
    @Query(
        """
        SELECT s.* FROM related_song_map r
        JOIN song s ON r.relatedSongId = s.id
        WHERE r.songId IN (
            SELECT songId FROM (
                SELECT songId FROM event ORDER BY timestamp DESC LIMIT 5
            )
            UNION
            SELECT songId FROM (
                SELECT songId FROM event
                WHERE timestamp >= :sevenDaysAgoMs
                GROUP BY songId
                ORDER BY SUM(playTime) DESC
                LIMIT 5
            )
            UNION
            SELECT id AS songId FROM (
                SELECT id FROM song
                WHERE totalPlayTime > 0
                ORDER BY totalPlayTime DESC
                LIMIT 10
            )
        )
          AND s.isDisliked = 0
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = s.id AND a.isBlocked = 1
          )
        GROUP BY s.id
        ORDER BY COUNT(DISTINCT r.songId) DESC, s.playCount DESC, s.totalPlayTime DESC, s.id ASC
        LIMIT :limit
        """,
    )
    fun quickPicks(sevenDaysAgoMs: Long, limit: Int = 20): Flow<List<SongEntity>>

    /** Most recent listening events (for Last Listen mode & maintenance). */
    @Query(
        """
        SELECT s.* FROM event e
        JOIN song s ON e.songId = s.id
        ORDER BY e.timestamp DESC
        LIMIT :limit
        """,
    )
    fun recentPlayedSongs(limit: Int = 10): Flow<List<SongEntity>>

    @Query(
        """
        SELECT * FROM song
        WHERE isPinned = 1
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = song.id AND a.isBlocked = 1
          )
        ORDER BY totalPlayTime DESC
        LIMIT :limit
        """,
    )
    suspend fun pinnedSongs(limit: Int = 16): List<SongEntity>

    /** Most played songs inside `[fromTimeStamp, toTimeStamp]` excluding blocked artists. */
    @Query(
        """
        SELECT s.* FROM event e
        JOIN song s ON e.songId = s.id
        WHERE e.timestamp >= :fromTimeStamp AND e.timestamp <= :toTimeStamp
          AND s.isDisliked = 0
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = s.id AND a.isBlocked = 1
          )
        GROUP BY s.id
        ORDER BY SUM(e.playTime) DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun mostPlayedSongs(
        fromTimeStamp: Long,
        toTimeStamp: Long,
        limit: Int = 20,
        offset: Int = 0,
    ): List<SongEntity>

    /** Most played artists inside `[fromTimeStamp, toTimeStamp]` excluding blocked artists. */
    @Query(
        """
        SELECT a.id AS id,
               a.name AS name,
               COALESCE(a.thumbnailUrl, MAX(s.thumbnailUrl)) AS thumbnailUrl,
               a.isBlocked AS isBlocked
        FROM event e
        JOIN song_artist_map sam ON e.songId = sam.songId
        JOIN artist a ON sam.artistId = a.id
        LEFT JOIN song s ON e.songId = s.id
        WHERE e.timestamp >= :fromTimeStamp AND e.timestamp <= :toTimeStamp
          AND a.isBlocked = 0
        GROUP BY a.id
        ORDER BY SUM(e.playTime) DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun mostPlayedArtists(
        fromTimeStamp: Long,
        toTimeStamp: Long,
        limit: Int = 12,
        offset: Int = 0,
    ): List<ArtistEntity>

    @Query("UPDATE artist SET thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl) WHERE id = :artistId")
    suspend fun updateArtistThumbnail(artistId: String, thumbnailUrl: String?)

    /** Most played albums inside `[fromTimeStamp, toTimeStamp]` excluding blocked artists. */
    @Query(
        """
        SELECT s.albumId AS albumId,
               MAX(s.albumName) AS albumName,
               MAX(s.thumbnailUrl) AS thumbnailUrl,
               MAX(s.artistText) AS artistText,
               SUM(e.playTime) AS totalPlayTime
        FROM event e
        JOIN song s ON e.songId = s.id
        WHERE e.timestamp >= :fromTimeStamp AND e.timestamp <= :toTimeStamp
          AND s.albumId IS NOT NULL AND s.albumId != ''
          AND s.albumName IS NOT NULL AND s.albumName != ''
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = s.id AND a.isBlocked = 1
          )
        GROUP BY s.albumId
        ORDER BY totalPlayTime DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun mostPlayedAlbums(
        fromTimeStamp: Long,
        toTimeStamp: Long,
        limit: Int = 10,
        offset: Int = 0,
    ): List<AlbumPlaySummary>

    /**
     * Layer 2 Forgotten Favorites SQL:
     * Songs played > 30 days ago with zero plays in the last 30 days, ranked by play count & time.
     */
    @Query(
        """
        SELECT s.* FROM song s
        JOIN (
            SELECT songId,
                   MAX(timestamp) AS lastTs,
                   COUNT(*) AS playCount,
                   SUM(playTime) AS totalTime
            FROM event
            GROUP BY songId
            HAVING lastTs < :thirtyDaysAgoMs
        ) hist ON hist.songId = s.id
        WHERE s.isDisliked = 0
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = s.id AND a.isBlocked = 1
          )
        ORDER BY hist.playCount DESC, hist.totalTime DESC
        LIMIT :limit
        """,
    )
    suspend fun forgottenFavorites(thirtyDaysAgoMs: Long, limit: Int = 20): List<SongEntity>

    @Query(
        """
        SELECT * FROM song
        WHERE totalPlayTime > 0
          AND isDisliked = 0
          AND NOT EXISTS (
              SELECT 1 FROM song_artist_map sam
              JOIN artist a ON a.id = sam.artistId
              WHERE sam.songId = song.id AND a.isBlocked = 1
          )
        ORDER BY totalPlayTime DESC
        LIMIT :limit
        """,
    )
    suspend fun topPlayedSongsAllTime(limit: Int = 20): List<SongEntity>
}
