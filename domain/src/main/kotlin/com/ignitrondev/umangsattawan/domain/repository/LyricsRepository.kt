/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.domain.repository

import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack

/** Lyrics for tracks. Works signed out. Calls can fail with [CatalogException]. */
interface LyricsRepository {
    /** The lyrics of [trackId], or null when the source has none. */
    suspend fun lyrics(trackId: String): Lyrics?

    /**
     * Metadata-aware lyrics lookup. Implementations may enrich unsynced lyrics with real synced
     * timestamps using [track]'s title, artist, and duration.
     */
    suspend fun lyrics(track: MusicTrack): Lyrics? = lyrics(track.id)
}
