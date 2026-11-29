/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.core.database.dao.RecentSearchDao
import com.ignitrondev.umangsattawan.core.database.entity.RecentSearchEntity
import com.ignitrondev.umangsattawan.domain.repository.SearchHistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class RoomSearchHistoryRepository @Inject constructor(
    private val dao: RecentSearchDao,
) : SearchHistoryRepository {

    override fun recentSearches(): Flow<List<String>> =
        dao.observeRecent(SHOWN).map { rows -> rows.map { it.query } }.flowOn(Dispatchers.IO)

    override suspend fun add(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        withContext(Dispatchers.IO) {
            dao.upsert(RecentSearchEntity(trimmed, System.currentTimeMillis()))
            dao.trim(keep = KEPT)
        }
    }

    override suspend fun remove(query: String) = withContext(Dispatchers.IO) { dao.delete(query) }

    override suspend fun clear() = withContext(Dispatchers.IO) { dao.clear() }

    private companion object {
        const val SHOWN = 10
        const val KEPT = 50
    }
}
