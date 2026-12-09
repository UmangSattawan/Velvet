/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.lyrics

import android.util.LruCache
import com.ignitrondev.umangsattawan.core.database.dao.LyricsDao
import com.ignitrondev.umangsattawan.core.database.entity.LyricsEntity
import com.ignitrondev.umangsattawan.data.lyrics.localmedia.EmbeddedLyricsExtractor
import com.ignitrondev.umangsattawan.data.lyrics.parsing.LrcParser
import com.ignitrondev.umangsattawan.data.lyrics.provider.LyricsProviderCandidate
import com.ignitrondev.umangsattawan.data.lyrics.provider.LyricsQualityTier
import com.ignitrondev.umangsattawan.data.lyrics.provider.OnlineLyricsProviders
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parallel Quality-Race Lyrics Engine:
 * - Bounded `Semaphore(6)` concurrency across all 8 online providers
 * - `8s` / `12s` per-provider timeouts
 * - Quality-tiered grace periods (`350ms` for word-synced, `3000ms` for line-synced) via `select`
 * - RAM LRU cache (64 tracks) + Room `lyrics` table persistence + `inFlight` deduplication
 */
@Singleton
class LyricsHelper @Inject constructor(
    private val lyricsDao: LyricsDao,
    private val providers: OnlineLyricsProviders,
) {
    private val memoryCache = LruCache<String, Lyrics>(64)
    private val inFlight = ConcurrentHashMap<String, Deferred<Lyrics?>>()
    private val concurrencyLimit = Semaphore(6)
    private val helperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun getLyrics(track: MusicTrack): Lyrics? {
        if (track.id.isBlank()) return null
        memoryCache.get(track.id)?.let { return it }

        val existingDeferred = inFlight[track.id]
        if (existingDeferred != null) {
            return existingDeferred.await()
        }

        val deferred = CompletableDeferred<Lyrics?>()
        val raced = inFlight.putIfAbsent(track.id, deferred)
        if (raced != null) {
            return raced.await()
        }

        try {
            val resolved = resolveLyricsInternal(track)
            deferred.complete(resolved)
            return resolved
        } catch (t: Throwable) {
            deferred.complete(null)
            return null
        } finally {
            inFlight.remove(track.id, deferred)
        }
    }

    suspend fun saveCustomLyrics(trackId: String, rawLyrics: String) = withContext(Dispatchers.IO) {
        if (trackId.isBlank()) return@withContext
        val entity = LyricsEntity(
            id = trackId,
            lyrics = rawLyrics,
            provider = "Custom",
            updatedAt = System.currentTimeMillis(),
        )
        lyricsDao.upsert(entity)
        val parsed = LrcParser.parse(rawLyrics, source = "Source: Custom")
        if (parsed.lines.isNotEmpty()) {
            memoryCache.put(trackId, parsed)
        }
    }

    private suspend fun resolveLyricsInternal(track: MusicTrack): Lyrics? = withContext(Dispatchers.IO) {
        // 1. Check Room cache first (instant offline hit)
        val cachedEntity = runCatching { lyricsDao.getLyrics(track.id) }.getOrNull()
        if (cachedEntity != null) {
            if (cachedEntity.lyrics == LyricsEntity.LYRICS_NOT_FOUND) {
                val ageMs = System.currentTimeMillis() - cachedEntity.updatedAt
                if (ageMs < NEGATIVE_CACHE_TTL_MS) return@withContext null
            } else {
                val parsed = LrcParser.parse(
                    raw = cachedEntity.lyrics,
                    source = cachedEntity.provider?.let { "Source: $it" },
                )
                if (parsed.lines.isNotEmpty()) {
                    memoryCache.put(track.id, parsed)
                    return@withContext parsed
                }
            }
        }

        // 2. Check embedded local media lyrics if track ID is a local file path
        if (track.id.startsWith("/") || track.id.startsWith("file://")) {
            val embedded = EmbeddedLyricsExtractor.extract(track.id)
            if (!embedded.isNullOrBlank()) {
                val parsed = LrcParser.parse(embedded, source = "Source: Embedded")
                if (parsed.lines.isNotEmpty()) {
                    memoryCache.put(track.id, parsed)
                    return@withContext parsed
                }
            }
        }

        // 3. Parallel Quality-Race across all 8 online providers
        val winner = raceProviders(track)
        if (winner != null) {
            memoryCache.put(track.id, winner.lyrics)
            runCatching {
                lyricsDao.upsert(
                    LyricsEntity(
                        id = track.id,
                        lyrics = winner.rawContent,
                        provider = winner.providerName,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
            return@withContext winner.lyrics
        }

        // Persist negative hit briefly so back-to-back opens don't hammer APIs
        runCatching {
            lyricsDao.upsert(
                LyricsEntity(
                    id = track.id,
                    lyrics = LyricsEntity.LYRICS_NOT_FOUND,
                    provider = null,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
        null
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private suspend fun raceProviders(track: MusicTrack): LyricsProviderCandidate? = coroutineScope {
        val sources = providers.all
        if (sources.isEmpty()) return@coroutineScope null
        val channel = Channel<LyricsProviderCandidate?>(capacity = sources.size)

        val jobs = sources.map { provider ->
            launch(Dispatchers.IO) {
                val candidate = try {
                    concurrencyLimit.withPermit {
                        withTimeoutOrNull(provider.timeoutMs) {
                            runCatching { provider.fetch(track) }.getOrNull()
                        }
                    }
                } catch (_: Throwable) {
                    null
                }
                channel.trySend(candidate)
            }
        }

        var remaining = sources.size
        var best: LyricsProviderCandidate? = null
        var deadlineAtMs: Long? = null

        try {
            while (remaining > 0) {
                val now = System.currentTimeMillis()
                val timeoutMs = deadlineAtMs?.let { (it - now).coerceAtLeast(0L) }
                if (timeoutMs == 0L) break

                val result: Pair<Boolean, LyricsProviderCandidate?> = if (timeoutMs != null) {
                    select {
                        channel.onReceive { cand -> true to cand }
                        onTimeout(timeoutMs) { false to null }
                    }
                } else {
                    true to channel.receive()
                }

                if (!result.first) break // Grace window expired with a good candidate already in hand
                remaining--
                val candidate = result.second ?: continue

                if (isBetter(candidate, best)) {
                    best = candidate
                    val graceMs = when (candidate.quality) {
                        LyricsQualityTier.WORD_SYNCED -> if (candidate.priorityOrder == 0) 0L else WORD_SYNC_GRACE_MS
                        LyricsQualityTier.LINE_SYNCED -> LINE_SYNC_GRACE_MS
                        LyricsQualityTier.PLAIN -> null
                    }
                    if (graceMs == 0L) break
                    if (graceMs != null) {
                        val proposedDeadline = System.currentTimeMillis() + graceMs
                        deadlineAtMs = minOf(deadlineAtMs ?: Long.MAX_VALUE, proposedDeadline)
                    }
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
            channel.close()
        }
        best
    }

    private fun isBetter(
        candidate: LyricsProviderCandidate,
        current: LyricsProviderCandidate?,
    ): Boolean {
        if (current == null) return true
        if (candidate.quality.rank != current.quality.rank) {
            return candidate.quality.rank > current.quality.rank
        }
        return candidate.priorityOrder < current.priorityOrder
    }

    private companion object {
        const val WORD_SYNC_GRACE_MS = 350L
        const val LINE_SYNC_GRACE_MS = 3_000L
        const val NEGATIVE_CACHE_TTL_MS = 6 * 60 * 60 * 1_000L
    }
}
