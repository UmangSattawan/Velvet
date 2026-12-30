/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import com.ignitrondev.umangsattawan.core.database.dao.LyricsDao
import com.ignitrondev.umangsattawan.core.database.dao.PlaybackQueueDao
import com.ignitrondev.umangsattawan.core.database.dao.RecentSearchDao
import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.core.database.dao.StreamMappingDao
import com.ignitrondev.umangsattawan.core.database.entity.ArtistEntity
import com.ignitrondev.umangsattawan.core.database.entity.EventEntity
import com.ignitrondev.umangsattawan.core.database.entity.LyricsEntity
import com.ignitrondev.umangsattawan.core.database.entity.QueueItemEntity
import com.ignitrondev.umangsattawan.core.database.entity.QueueStateEntity
import com.ignitrondev.umangsattawan.core.database.entity.RecentSearchEntity
import com.ignitrondev.umangsattawan.core.database.entity.RelatedSongMapEntity
import com.ignitrondev.umangsattawan.core.database.entity.SongArtistMapEntity
import com.ignitrondev.umangsattawan.core.database.entity.SongEntity
import com.ignitrondev.umangsattawan.core.database.entity.StreamMappingEntity
import com.ignitrondev.umangsattawan.core.database.entity.TrackLikeSourceEntity

@Database(
    entities = [
        RecentSearchEntity::class,
        QueueItemEntity::class,
        QueueStateEntity::class,
        SongEntity::class,
        ArtistEntity::class,
        SongArtistMapEntity::class,
        EventEntity::class,
        RelatedSongMapEntity::class,
        LyricsEntity::class,
        StreamMappingEntity::class,
        TrackLikeSourceEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
    ],
)
abstract class AuralisDatabase : RoomDatabase() {
    abstract fun recentSearchDao(): RecentSearchDao

    abstract fun playbackQueueDao(): PlaybackQueueDao

    abstract fun songDao(): SongDao

    abstract fun lyricsDao(): LyricsDao

    abstract fun streamMappingDao(): StreamMappingDao
}
