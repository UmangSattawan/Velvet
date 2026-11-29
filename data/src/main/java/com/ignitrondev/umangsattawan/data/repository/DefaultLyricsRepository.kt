/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.repository.CatalogException
import com.ignitrondev.umangsattawan.domain.repository.LyricsRepository
import com.ignitrondev.umangsattawan.provider.api.LyricsProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lyrics from YouTube Music enriched with LRCLIB real synced timestamps whenever YouTube Music
 * only provides plain untimed lyrics (common on Hindi, Punjabi, and regional tracks). Kept in a
 * tiny RAM LRU cache (zero disk bloat).
 */
@Singleton
class DefaultLyricsRepository @Inject constructor(
    private val provider: LyricsProvider,
) : LyricsRepository {

    private val lock = Mutex()
    private val cache = object : LinkedHashMap<String, Lyrics?>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lyrics?>): Boolean = size > CACHE_SIZE
    }

    override suspend fun lyrics(trackId: String): Lyrics? {
        lock.withLock { if (cache.containsKey(trackId)) return cache[trackId] }
        val lyrics = provider.lyrics(trackId)
        lock.withLock { cache[trackId] = lyrics }
        return lyrics
    }

    override suspend fun lyrics(track: MusicTrack): Lyrics? {
        lock.withLock { if (cache.containsKey(track.id)) return cache[track.id] }

        var ytFailure: CatalogException? = null
        val ytLyrics = try {
            provider.lyrics(track.id)
        } catch (error: CatalogException) {
            ytFailure = error
            null
        }

        // Fast path: YouTube Music already gave us real synced timestamps.
        if (ytLyrics != null && ytLyrics.isSynced) {
            lock.withLock { cache[track.id] = ytLyrics }
            return ytLyrics
        }

        // Enrich plain/missing lyrics with real LRC timestamps from LRCLIB across all languages.
        val lrcLyrics = LrcLibClient.fetch(track)
        val resolved = when {
            lrcLyrics != null && lrcLyrics.isSynced -> lrcLyrics
            ytLyrics != null -> ytLyrics
            lrcLyrics != null -> lrcLyrics
            ytFailure != null -> throw ytFailure
            else -> null
        }

        lock.withLock { cache[track.id] = resolved }
        return resolved
    }

    private companion object {
        const val CACHE_SIZE = 8
    }
}
