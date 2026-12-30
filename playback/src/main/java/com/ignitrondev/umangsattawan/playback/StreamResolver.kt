/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.playback

import com.ignitrondev.umangsattawan.domain.repository.CachedStreamMapping
import com.ignitrondev.umangsattawan.domain.repository.StreamMappingRepository
import com.ignitrondev.umangsattawan.provider.api.PlayableStream
import com.ignitrondev.umangsattawan.provider.api.StreamProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a track id into a playable audio stream with:
 * - Two-level cache: fast in-memory map + Room persistence (`StreamMappingRepository`) so repeat
 *   plays resolve instantaneously until expiry (never logging stream URLs).
 * - Semaphore-throttled concurrent resolution (`MAX_CONCURRENT_RESOLVES = 3`) so bulk queue
 *   prefetching never triggers HTTP 429 rate limits.
 * - In-flight `Deferred` deduplication so concurrent requests for the same track share one call.
 * - Lazy queue resolution: immediate playback window first, remaining items lazily on IO.
 */
@Singleton
class StreamResolver @Inject constructor(
    private val provider: StreamProvider,
    private val streamMappings: StreamMappingRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<String, PlayableStream>()
    private val inFlight = ConcurrentHashMap<String, Deferred<PlayableStream>>()
    private val semaphore = Semaphore(MAX_CONCURRENT_RESOLVES)
    private var prefetchJob: Job? = null

    /** Called strictly on ExoPlayer's background IO loading thread — never on main. */
    fun resolveBlocking(trackId: String): PlayableStream =
        cachedInMemory(trackId) ?: runBlocking(Dispatchers.IO) { resolve(trackId) }

    /** Non-blocking resolution checking RAM -> Room -> semaphore-throttled provider. */
    suspend fun resolve(trackId: String): PlayableStream {
        cachedInMemory(trackId)?.let { return it }

        cachedInDatabase(trackId)?.let { fromDb ->
            cache[trackId] = fromDb
            return fromDb
        }

        val deferred = inFlight.computeIfAbsent(trackId) {
            scope.async {
                semaphore.withPermit {
                    cachedInMemory(trackId)?.let { return@withPermit it }
                    val resolved = provider.resolveStream(trackId)
                    cache[trackId] = resolved
                    runCatching { streamMappings.put(resolved.toCachedMapping()) }
                    resolved
                }
            }
        }
        return try {
            deferred.await()
        } finally {
            inFlight.remove(trackId, deferred)
        }
    }

    /** Resolves ahead of time (for example the next track) so the transition does not wait. */
    suspend fun prefetch(trackId: String) {
        if (cachedInMemory(trackId) != null) return
        runCatching { resolve(trackId) }
    }

    /**
     * Lazy queue resolution: resolves the immediate playback window (`startIndex..startIndex+2`)
     * FIRST so playback starts instantly, then lazily resolves the remaining upcoming items in the
     * background on `Dispatchers.IO` bounded by [semaphore].
     */
    fun prefetchQueueWindow(trackIds: List<String>, startIndex: Int) {
        if (trackIds.isEmpty()) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            runCatching { streamMappings.pruneExpired(System.currentTimeMillis()) }
            val safeStart = startIndex.coerceIn(0, trackIds.lastIndex)
            val immediateEnd = (safeStart + IMMEDIATE_WINDOW_SIZE).coerceAtMost(trackIds.size)
            for (i in safeStart until immediateEnd) {
                prefetch(trackIds[i])
            }
            val lazyEnd = (safeStart + MAX_LAZY_PREFETCH_COUNT).coerceAtMost(trackIds.size)
            for (i in immediateEnd until lazyEnd) {
                prefetch(trackIds[i])
            }
        }
    }

    /** Drops a stream the server rejected from both RAM and Room so the next attempt refreshes. */
    fun invalidate(trackId: String) {
        cache.remove(trackId)
        scope.launch { runCatching { streamMappings.delete(trackId) } }
    }

    /** Returns the already-resolved stream metadata in memory without triggering network calls. */
    fun peekCached(trackId: String): PlayableStream? = cachedInMemory(trackId)

    private fun cachedInMemory(trackId: String): PlayableStream? {
        val stream = cache[trackId] ?: return null
        val expiresAt = stream.expiresAtMs ?: (System.currentTimeMillis() + FALLBACK_LIFETIME_MS)
        return if (System.currentTimeMillis() < expiresAt - EXPIRY_MARGIN_MS) {
            stream
        } else {
            cache.remove(trackId)
            null
        }
    }

    private suspend fun cachedInDatabase(trackId: String): PlayableStream? {
        val mapping = runCatching { streamMappings.get(trackId) }.getOrNull() ?: return null
        val now = System.currentTimeMillis()
        val expiresAt = mapping.expiresAtMs ?: (mapping.verifiedAtMs + FALLBACK_LIFETIME_MS)
        if (now >= expiresAt - EXPIRY_MARGIN_MS) {
            runCatching { streamMappings.delete(trackId) }
            return null
        }
        return mapping.toPlayableStream()
    }

    private fun PlayableStream.toCachedMapping(): CachedStreamMapping = CachedStreamMapping(
        trackId = trackId,
        sourceId = DEFAULT_SOURCE_ID,
        url = url,
        headers = headers,
        mimeType = mimeType,
        contentLengthBytes = contentLengthBytes,
        chunkSizeBytes = chunkSizeBytes,
        expiresAtMs = expiresAtMs,
        loudnessDb = loudnessDb,
        bitrateBps = bitrateBps,
        isPremiumQuality = isPremiumQuality,
        verifiedAtMs = System.currentTimeMillis(),
    )

    private fun CachedStreamMapping.toPlayableStream(): PlayableStream = PlayableStream(
        trackId = trackId,
        url = url,
        headers = headers,
        mimeType = mimeType,
        contentLengthBytes = contentLengthBytes,
        chunkSizeBytes = chunkSizeBytes,
        expiresAtMs = expiresAtMs,
        loudnessDb = loudnessDb,
        bitrateBps = bitrateBps,
        isPremiumQuality = isPremiumQuality,
    )

    private companion object {
        const val DEFAULT_SOURCE_ID = "youtube"
        const val MAX_CONCURRENT_RESOLVES = 3
        const val IMMEDIATE_WINDOW_SIZE = 3
        const val MAX_LAZY_PREFETCH_COUNT = 12
        const val EXPIRY_MARGIN_MS = 2 * 60 * 1000L
        const val FALLBACK_LIFETIME_MS = 60 * 60 * 1000L
    }
}
