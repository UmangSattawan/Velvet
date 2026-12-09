/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.database.di

import android.content.Context
import androidx.room.Room
import com.ignitrondev.umangsattawan.core.database.AuralisDatabase
import com.ignitrondev.umangsattawan.core.database.dao.LyricsDao
import com.ignitrondev.umangsattawan.core.database.dao.PlaybackQueueDao
import com.ignitrondev.umangsattawan.core.database.dao.RecentSearchDao
import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AuralisDatabase =
        Room.databaseBuilder(context, AuralisDatabase::class.java, "auralis.db")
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
}
