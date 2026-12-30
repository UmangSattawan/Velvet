/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ignitrondev.umangsattawan.core.database.entity.StreamMappingEntity

@Dao
interface StreamMappingDao {
    @Query("SELECT * FROM stream_mapping WHERE trackId = :trackId LIMIT 1")
    suspend fun getByTrackId(trackId: String): StreamMappingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mapping: StreamMappingEntity)

    @Query("DELETE FROM stream_mapping WHERE trackId = :trackId")
    suspend fun deleteByTrackId(trackId: String)

    @Query("DELETE FROM stream_mapping WHERE expiresAtMs IS NOT NULL AND expiresAtMs <= :nowMs")
    suspend fun pruneExpired(nowMs: Long)
}
