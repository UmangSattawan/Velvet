/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.lyrics

import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Queue-Ahead Lyrics Preloader: silently warms lyrics for the next 3 tracks in the queue
 * so skipping songs reveals word-synced karaoke instantly.
 */
@Singleton
class LyricsPreloadManager @Inject constructor(
    private val lyricsHelper: LyricsHelper,
) {
    private val preloadedIds = ConcurrentHashMap.newKeySet<String>()

    suspend fun preload(tracks: List<MusicTrack>) = withContext(Dispatchers.IO) {
        val batch = tracks.take(MAX_PRELOAD_COUNT)
        for (track in batch) {
            if (track.id.isBlank()) continue
            if (!preloadedIds.add(track.id)) continue
            if (preloadedIds.size > 128) preloadedIds.clear()
            runCatching { lyricsHelper.getLyrics(track) }
        }
    }

    private companion object {
        const val MAX_PRELOAD_COUNT = 3
    }
}
