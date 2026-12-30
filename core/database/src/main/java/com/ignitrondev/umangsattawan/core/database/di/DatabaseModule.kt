/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ignitrondev.umangsattawan.core.database.AuralisDatabase
import com.ignitrondev.umangsattawan.core.database.dao.LyricsDao
import com.ignitrondev.umangsattawan.core.database.dao.PlaybackQueueDao
import com.ignitrondev.umangsattawan.core.database.dao.RecentSearchDao
import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.core.database.dao.StreamMappingDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `song` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `durationSec` INTEGER NOT NULL,
                    `thumbnailUrl` TEXT,
                    `albumId` TEXT,
                    `albumName` TEXT,
                    `artistText` TEXT NOT NULL,
                    `artistIdsCsv` TEXT NOT NULL,
                    `isExplicit` INTEGER NOT NULL DEFAULT 0,
                    `isVideo` INTEGER NOT NULL DEFAULT 0,
                    `totalPlayTime` INTEGER NOT NULL DEFAULT 0,
                    `isPinned` INTEGER NOT NULL DEFAULT 0,
                    `liked` INTEGER NOT NULL DEFAULT 0,
                    `inLibrary` INTEGER DEFAULT 0,
                    `lastPlayedAt` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_albumId` ON `song` (`albumId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_totalPlayTime` ON `song` (`totalPlayTime`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_isPinned` ON `song` (`isPinned`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `artist` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `thumbnailUrl` TEXT,
                    `isBlocked` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_artist_isBlocked` ON `artist` (`isBlocked`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `song_artist_map` (
                    `songId` TEXT NOT NULL,
                    `artistId` TEXT NOT NULL,
                    `position` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`songId`, `artistId`),
                    FOREIGN KEY(`songId`) REFERENCES `song`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`artistId`) REFERENCES `artist`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_artist_map_songId` ON `song_artist_map` (`songId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_artist_map_artistId` ON `song_artist_map` (`artistId`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `event` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `songId` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `playTime` INTEGER NOT NULL,
                    FOREIGN KEY(`songId`) REFERENCES `song`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_songId` ON `event` (`songId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_timestamp` ON `event` (`timestamp`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `related_song_map` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `songId` TEXT NOT NULL,
                    `relatedSongId` TEXT NOT NULL,
                    FOREIGN KEY(`songId`) REFERENCES `song`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`relatedSongId`) REFERENCES `song`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_related_song_map_songId` ON `related_song_map` (`songId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_related_song_map_relatedSongId` ON `related_song_map` (`relatedSongId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_related_song_map_songId_relatedSongId` ON `related_song_map` (`songId`, `relatedSongId`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `lyrics` (
                    `id` TEXT NOT NULL,
                    `lyrics` TEXT NOT NULL,
                    `provider` TEXT,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val existingCols = HashSet<String>()
            db.query("PRAGMA table_info(`song`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) existingCols.add(cursor.getString(nameIdx))
                }
            }
            if ("isDisliked" !in existingCols) {
                db.execSQL("ALTER TABLE `song` ADD COLUMN `isDisliked` INTEGER NOT NULL DEFAULT 0")
            }
            if ("playCount" !in existingCols) {
                db.execSQL("ALTER TABLE `song` ADD COLUMN `playCount` INTEGER NOT NULL DEFAULT 0")
            }
            if ("avgCompletionRatio" !in existingCols) {
                db.execSQL("ALTER TABLE `song` ADD COLUMN `avgCompletionRatio` REAL NOT NULL DEFAULT 0.0")
            }
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `stream_mapping` (
                    `trackId` TEXT NOT NULL,
                    `sourceId` TEXT NOT NULL,
                    `streamUrl` TEXT NOT NULL,
                    `headersJson` TEXT,
                    `mimeType` TEXT,
                    `contentLengthBytes` INTEGER,
                    `chunkSizeBytes` INTEGER,
                    `expiresAtMs` INTEGER,
                    `loudnessDb` REAL,
                    `bitrateBps` INTEGER,
                    `isPremiumQuality` INTEGER NOT NULL DEFAULT 0,
                    `verifiedAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`trackId`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stream_mapping_expiresAtMs` ON `stream_mapping` (`expiresAtMs`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `track_like_source` (
                    `trackId` TEXT NOT NULL,
                    `sourceId` TEXT NOT NULL,
                    `liked` INTEGER NOT NULL,
                    `updatedAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`trackId`, `sourceId`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_like_source_trackId` ON `track_like_source` (`trackId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_like_source_liked` ON `track_like_source` (`liked`)")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AuralisDatabase =
        Room.databaseBuilder(context, AuralisDatabase::class.java, "auralis.db")
            .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
            .fallbackToDestructiveMigrationOnDowngrade(true)
            .build()

    @Provides
    fun provideRecentSearchDao(database: AuralisDatabase): RecentSearchDao = database.recentSearchDao()

    @Provides
    fun providePlaybackQueueDao(database: AuralisDatabase): PlaybackQueueDao = database.playbackQueueDao()

    @Provides
    fun provideSongDao(database: AuralisDatabase): SongDao = database.songDao()

    @Provides
    fun provideLyricsDao(database: AuralisDatabase): LyricsDao = database.lyricsDao()

    @Provides
    fun provideStreamMappingDao(database: AuralisDatabase): StreamMappingDao = database.streamMappingDao()
}
