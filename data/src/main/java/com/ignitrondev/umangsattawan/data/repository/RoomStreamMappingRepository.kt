/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.core.database.dao.StreamMappingDao
import com.ignitrondev.umangsattawan.core.database.entity.StreamMappingEntity
import com.ignitrondev.umangsattawan.domain.repository.CachedStreamMapping
import com.ignitrondev.umangsattawan.domain.repository.StreamMappingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed persistence for verified catalog-to-stream mappings so repeat plays resolve
 * instantaneously until expiry. Never logs stream URLs or header values.
 */
@Singleton
class RoomStreamMappingRepository @Inject constructor(
    private val dao: StreamMappingDao,
) : StreamMappingRepository {

    override suspend fun get(trackId: String): CachedStreamMapping? = withContext(Dispatchers.IO) {
        if (trackId.isBlank()) return@withContext null
        val entity = dao.getByTrackId(trackId) ?: return@withContext null
        CachedStreamMapping(
            trackId = entity.trackId,
            sourceId = entity.sourceId,
            url = entity.streamUrl,
            headers = decodeHeaders(entity.headersJson),
            mimeType = entity.mimeType,
            contentLengthBytes = entity.contentLengthBytes,
            chunkSizeBytes = entity.chunkSizeBytes,
            expiresAtMs = entity.expiresAtMs,
            loudnessDb = entity.loudnessDb,
            bitrateBps = entity.bitrateBps,
            isPremiumQuality = entity.isPremiumQuality,
            verifiedAtMs = entity.verifiedAtMs,
        )
    }

    override suspend fun put(mapping: CachedStreamMapping) = withContext(Dispatchers.IO) {
        if (mapping.trackId.isBlank() || mapping.url.isBlank()) return@withContext
        dao.upsert(
            StreamMappingEntity(
                trackId = mapping.trackId,
                sourceId = mapping.sourceId,
                streamUrl = mapping.url,
                headersJson = encodeHeaders(mapping.headers),
                mimeType = mapping.mimeType,
                contentLengthBytes = mapping.contentLengthBytes,
                chunkSizeBytes = mapping.chunkSizeBytes,
                expiresAtMs = mapping.expiresAtMs,
                loudnessDb = mapping.loudnessDb,
                bitrateBps = mapping.bitrateBps,
                isPremiumQuality = mapping.isPremiumQuality,
                verifiedAtMs = mapping.verifiedAtMs,
            ),
        )
    }

    override suspend fun delete(trackId: String) = withContext(Dispatchers.IO) {
        if (trackId.isBlank()) return@withContext
        dao.deleteByTrackId(trackId)
    }

    override suspend fun pruneExpired(nowMs: Long) = withContext(Dispatchers.IO) {
        dao.pruneExpired(nowMs)
    }

    private fun encodeHeaders(headers: Map<String, String>): String? {
        if (headers.isEmpty()) return null
        val obj = JSONObject()
        headers.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeHeaders(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.optString(key))
                }
            }
        }.getOrDefault(emptyMap())
    }
}
