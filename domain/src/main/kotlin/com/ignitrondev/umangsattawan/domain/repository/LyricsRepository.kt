/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.repository

import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack

/** Multi-provider lyrics repository. Works signed out. Calls can fail with [CatalogException]. */
interface LyricsRepository {
    /** The lyrics of [trackId], or null when the source has none. */
    suspend fun lyrics(trackId: String): Lyrics?

    /**
     * Metadata-aware multi-provider lyrics lookup racing all enabled providers by quality tier
     * (word-synced TTML/ELRC -> line-synced LRC -> plain) and caching results locally.
     */
    suspend fun lyrics(track: MusicTrack): Lyrics? = lyrics(track.id)

    /** Preloads lyrics for upcoming queue tracks in the background when connectivity allows. */
    suspend fun preload(tracks: List<MusicTrack>) {}

    /** Persists user-edited or user-selected custom lyrics into local storage. */
    suspend fun saveCustomLyrics(trackId: String, rawLyrics: String) {}

    /** Transliterates non-Latin lyrics (Japanese, Korean, Chinese, Cyrillic, Devanagari, Arabic) into Latin script. */
    suspend fun romanize(text: String): String? = null
}
