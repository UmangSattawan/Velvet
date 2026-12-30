/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.recommendation

import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.domain.model.ContentFilterConfig
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.QuickPicksMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Layer 1: Reactive Home Quick Picks Engine (`QUICK_PICKS`, `LAST_LISTEN`, `DONT_SHOW`).
 * Uses deterministic affinity ordering, instant first emission, and 2.5s trailing debounce
 * so rapid Next/Previous track skipping never causes Quick Picks to churn or flip rapidly.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@Singleton
class HomeQuickPicksManager @Inject constructor(
    private val songDao: SongDao,
) {
    fun observe(mode: QuickPicksMode, filter: ContentFilterConfig): Flow<List<MusicTrack>> {
        val rawFlow: Flow<List<MusicTrack>> = when (mode) {
            QuickPicksMode.DONT_SHOW -> flowOf(emptyList())
            QuickPicksMode.QUICK_PICKS -> {
                val sevenDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
                songDao.quickPicks(sevenDaysAgoMs = sevenDaysAgo, limit = 20)
                    .map { entities -> entities.map { it.toMusicTrack() } }
            }
            QuickPicksMode.LAST_LISTEN -> {
                songDao.recentPlayedSongs(limit = 1)
                    .map { it.firstOrNull()?.id }
                    .distinctUntilChanged()
                    .flatMapLatest { lastId ->
                        if (lastId == null) flowOf(emptyList())
                        else songDao.relatedSongs(lastId).map { list ->
                            list.sortedWith(compareByDescending<com.ignitrondev.umangsattawan.core.database.entity.SongEntity> { it.totalPlayTime }.thenBy { it.id })
                                .map { it.toMusicTrack() }
                                .take(20)
                        }
                    }
            }
        }

        var hasEmittedFirst = false
        return rawFlow
            .conflate()
            .debounce {
                if (!hasEmittedFirst) {
                    hasEmittedFirst = true
                    0L
                } else {
                    SETTLE_DEBOUNCE_MS
                }
            }
            .map { tracks ->
                val blocked = songDao.blockedArtistIds().toSet()
                val disliked = songDao.dislikedSongIds().toSet()
                tracks.filter { it.passesContentFilter(blocked, filter, disliked) }.distinctBy { it.id }
            }
            .distinctUntilChanged { old, new -> old.map { it.id } == new.map { it.id } }
    }

    private companion object {
        const val SETTLE_DEBOUNCE_MS = 2_500L
    }
}
