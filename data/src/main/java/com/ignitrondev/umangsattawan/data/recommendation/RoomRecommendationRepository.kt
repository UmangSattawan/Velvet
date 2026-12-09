/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.recommendation

import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.ContentFilterConfig
import com.ignitrondev.umangsattawan.domain.model.LocalRecommendations
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.QuickPicksMode
import com.ignitrondev.umangsattawan.domain.model.RecommendationShelf
import com.ignitrondev.umangsattawan.domain.repository.RecommendationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomRecommendationRepository @Inject constructor(
    private val songDao: SongDao,
    private val maintenanceOps: RecoveryMaintenanceOps,
    private val quickPicksManager: HomeQuickPicksManager,
    private val useCases: HomeRecommendationUseCases,
) : RecommendationRepository {

    override suspend fun recordPlayEvent(track: MusicTrack, playTimeMs: Long) {
        maintenanceOps.recordPlayEvent(track, playTimeMs)
    }

    override suspend fun ensureRelatedGraphBuilt(track: MusicTrack) {
        maintenanceOps.ensureRelatedGraphBuilt(track)
    }

    override fun observeQuickPicks(
        mode: QuickPicksMode,
        filter: ContentFilterConfig,
    ): Flow<List<MusicTrack>> = quickPicksManager.observe(mode, filter)

    override suspend fun loadLocalRecommendations(
        filter: ContentFilterConfig,
    ): LocalRecommendations = useCases.loadLocalRecommendations(filter)

    override suspend fun loadSimilarRecommendations(
        filter: ContentFilterConfig,
    ): List<RecommendationShelf> = useCases.loadSimilarRecommendations(filter)

    override suspend fun buildLocalMixQueue(
        seedTracks: List<MusicTrack>,
        excludeIds: Set<String>,
        filter: ContentFilterConfig,
    ): List<MusicTrack> = useCases.buildLocalMixQueue(seedTracks, excludeIds, filter)

    override suspend fun filterCatalogItems(
        items: List<CatalogItem>,
        filter: ContentFilterConfig,
    ): List<CatalogItem> = useCases.filterCatalogItems(items, filter)

    override suspend fun setArtistBlocked(artistId: String, blocked: Boolean) = withContext(Dispatchers.IO) {
        songDao.setArtistBlocked(artistId, blocked)
    }

    override suspend fun toggleSpeedDialPin(trackId: String) = withContext(Dispatchers.IO) {
        songDao.togglePin(trackId)
    }
}
