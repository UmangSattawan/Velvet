/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.data.lyrics.LyricsHelper
import com.ignitrondev.umangsattawan.data.lyrics.LyricsPreloadManager
import com.ignitrondev.umangsattawan.data.lyrics.language.Romanizer
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.repository.LyricsRepository
import com.ignitrondev.umangsattawan.provider.api.LyricsProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-provider lyrics repository backed by Velvet's Parallel Quality-Race [LyricsHelper]
 * (8 online providers, TTML/Enhanced LRC/QRC/LRC parsing, Room persistence) and [LyricsPreloadManager].
 */
@Singleton
class DefaultLyricsRepository @Inject constructor(
    private val provider: LyricsProvider,
    private val lyricsHelper: LyricsHelper,
    private val preloadManager: LyricsPreloadManager,
) : LyricsRepository {

    override suspend fun lyrics(trackId: String): Lyrics? = provider.lyrics(trackId)

    override suspend fun lyrics(track: MusicTrack): Lyrics? = lyricsHelper.getLyrics(track)

    override suspend fun preload(tracks: List<MusicTrack>) {
        preloadManager.preload(tracks)
    }

    override suspend fun saveCustomLyrics(trackId: String, rawLyrics: String) {
        lyricsHelper.saveCustomLyrics(trackId, rawLyrics)
    }

    override suspend fun romanize(text: String): String? = Romanizer.romanize(text)
}
