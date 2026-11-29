/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.provider.api

import com.ignitrondev.umangsattawan.domain.model.Lyrics

/**
 * Lyrics from a provider. Null when it has none for the track. Calls fail with
 * [com.ignitrondev.umangsattawan.domain.repository.CatalogException].
 */
interface LyricsProvider {
    suspend fun lyrics(trackId: String): Lyrics?
}
