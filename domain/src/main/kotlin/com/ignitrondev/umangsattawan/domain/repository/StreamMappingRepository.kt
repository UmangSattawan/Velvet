/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.repository

/**
 * Verified catalog-track-to-stream mapping cached in Room so repeat plays resolve immediately
 * from the local database until [expiresAtMs]. Stream URLs must never be logged.
 */
data class CachedStreamMapping(
    val trackId: String,
    val sourceId: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val mimeType: String? = null,
    val contentLengthBytes: Long? = null,
    val chunkSizeBytes: Long? = null,
    val expiresAtMs: Long? = null,
    val loudnessDb: Double? = null,
    val bitrateBps: Int? = null,
    val isPremiumQuality: Boolean = false,
    val verifiedAtMs: Long = 0L,
) {
    override fun toString(): String =
        "CachedStreamMapping(trackId=$trackId, sourceId=$sourceId, url=<redacted>, expiresAtMs=$expiresAtMs)"
}

interface StreamMappingRepository {
    suspend fun get(trackId: String): CachedStreamMapping?

    suspend fun put(mapping: CachedStreamMapping)

    suspend fun delete(trackId: String)

    suspend fun pruneExpired(nowMs: Long)
}
