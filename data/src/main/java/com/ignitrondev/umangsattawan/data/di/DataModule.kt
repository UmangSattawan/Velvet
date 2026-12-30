/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.di

import com.ignitrondev.umangsattawan.data.recommendation.RoomRecommendationRepository
import com.ignitrondev.umangsattawan.data.repository.DefaultAppUpdates
import com.ignitrondev.umangsattawan.data.repository.DefaultCatalogRepository
import com.ignitrondev.umangsattawan.data.repository.DefaultLibraryRepository
import com.ignitrondev.umangsattawan.data.repository.DefaultLyricsRepository
import com.ignitrondev.umangsattawan.data.repository.GitHubReleaseRepository
import com.ignitrondev.umangsattawan.data.repository.RoomPlaybackSnapshotRepository
import com.ignitrondev.umangsattawan.data.repository.RoomSearchHistoryRepository
import com.ignitrondev.umangsattawan.data.repository.RoomStreamMappingRepository
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import com.ignitrondev.umangsattawan.domain.repository.LibraryRepository
import com.ignitrondev.umangsattawan.domain.repository.LyricsRepository
import com.ignitrondev.umangsattawan.domain.repository.PlaybackSnapshotRepository
import com.ignitrondev.umangsattawan.domain.repository.RecommendationRepository
import com.ignitrondev.umangsattawan.domain.repository.SearchHistoryRepository
import com.ignitrondev.umangsattawan.domain.repository.StreamMappingRepository
import com.ignitrondev.umangsattawan.domain.update.AppReleaseRepository
import com.ignitrondev.umangsattawan.domain.update.AppUpdates
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun bindCatalogRepository(impl: DefaultCatalogRepository): CatalogRepository

    @Binds
    abstract fun bindSearchHistoryRepository(impl: RoomSearchHistoryRepository): SearchHistoryRepository

    @Binds
    abstract fun bindPlaybackSnapshotRepository(impl: RoomPlaybackSnapshotRepository): PlaybackSnapshotRepository

    @Binds
    abstract fun bindLibraryRepository(impl: DefaultLibraryRepository): LibraryRepository

    @Binds
    abstract fun bindLyricsRepository(impl: DefaultLyricsRepository): LyricsRepository

    @Binds
    abstract fun bindRecommendationRepository(impl: RoomRecommendationRepository): RecommendationRepository

    @Binds
    abstract fun bindAppReleaseRepository(impl: GitHubReleaseRepository): AppReleaseRepository

    @Binds
    abstract fun bindAppUpdates(impl: DefaultAppUpdates): AppUpdates

    @Binds
    abstract fun bindStreamMappingRepository(impl: RoomStreamMappingRepository): StreamMappingRepository
}
