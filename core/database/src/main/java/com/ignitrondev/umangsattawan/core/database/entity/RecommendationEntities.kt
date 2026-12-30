/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "song",
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["totalPlayTime"]),
        Index(value = ["isPinned"]),
    ],
)
data class SongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val durationSec: Int = 0,
    val thumbnailUrl: String? = null,
    val albumId: String? = null,
    val albumName: String? = null,
    val artistText: String = "",
    val artistIdsCsv: String = "",
    @ColumnInfo(defaultValue = "0") val isExplicit: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isVideo: Boolean = false,
    @ColumnInfo(defaultValue = "0") val totalPlayTime: Long = 0L,
    @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val liked: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isDisliked: Boolean = false,
    @ColumnInfo(defaultValue = "0") val playCount: Int = 0,
    @ColumnInfo(defaultValue = "0.0") val avgCompletionRatio: Float = 0f,
    @ColumnInfo(defaultValue = "0") val inLibrary: Long? = null,
    @ColumnInfo(defaultValue = "0") val lastPlayedAt: Long = 0L,
)

@Entity(
    tableName = "artist",
    indices = [Index(value = ["isBlocked"])],
)
data class ArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
    @ColumnInfo(defaultValue = "0") val isBlocked: Boolean = false,
)

@Entity(
    tableName = "song_artist_map",
    primaryKeys = ["songId", "artistId"],
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ArtistEntity::class,
            parentColumns = ["id"],
            childColumns = ["artistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["songId"]),
        Index(value = ["artistId"]),
    ],
)
data class SongArtistMapEntity(
    val songId: String,
    val artistId: String,
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
)

@Entity(
    tableName = "event",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["songId"]),
        Index(value = ["timestamp"]),
    ],
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val songId: String,
    val timestamp: Long,
    val playTime: Long,
)

@Entity(
    tableName = "related_song_map",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["relatedSongId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["songId"]),
        Index(value = ["relatedSongId"]),
        Index(value = ["songId", "relatedSongId"], unique = true),
    ],
)
data class RelatedSongMapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val songId: String,
    val relatedSongId: String,
)

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val id: String,
    val lyrics: String,
    val provider: String? = null,
    val updatedAt: Long = 0L,
) {
    companion object {
        const val LYRICS_NOT_FOUND = "LYRICS_NOT_FOUND"
    }
}

data class AlbumPlaySummary(
    val albumId: String,
    val albumName: String,
    val thumbnailUrl: String?,
    val artistText: String,
    val totalPlayTime: Long,
)

/** Room-cached verified catalog-track-to-stream mapping for fast repeat playback. */
@Entity(
    tableName = "stream_mapping",
    indices = [Index(value = ["expiresAtMs"])],
)
data class StreamMappingEntity(
    @PrimaryKey val trackId: String,
    val sourceId: String,
    val streamUrl: String,
    val headersJson: String? = null,
    val mimeType: String? = null,
    val contentLengthBytes: Long? = null,
    val chunkSizeBytes: Long? = null,
    val expiresAtMs: Long? = null,
    val loudnessDb: Double? = null,
    val bitrateBps: Int? = null,
    @ColumnInfo(defaultValue = "0") val isPremiumQuality: Boolean = false,
    val verifiedAtMs: Long = 0L,
)

/** Source-separated track Like flag so multi-source likes never clobber one another. */
@Entity(
    tableName = "track_like_source",
    primaryKeys = ["trackId", "sourceId"],
    indices = [Index(value = ["trackId"]), Index(value = ["liked"])],
)
data class TrackLikeSourceEntity(
    val trackId: String,
    val sourceId: String,
    val liked: Boolean,
    val updatedAtMs: Long,
)

data class HourPlayBucket(
    val hourOfDay: Int,
    val totalPlayTime: Long,
)
