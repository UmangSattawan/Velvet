/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.search

import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VelvetTrackMatcherTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Arijit Singh",
        durationMs: Long? = 262_000L,
        isVideo: Boolean = false,
        isExplicit: Boolean = false,
    ) = MusicTrack(
        id = id,
        sourceId = "youtube",
        title = title,
        artists = listOf(ArtistRef(id = null, name = artist)),
        album = null,
        durationMs = durationMs,
        artworkUri = null,
        isVideo = isVideo,
        isExplicit = isExplicit,
    )

    @Test
    fun normalizeStripsOfficialNoiseAndFeat() {
        assertEquals(
            "midnight city",
            VelvetTrackMatcher.normalize("Midnight City (Official Music Video) [Remastered 2024]"),
        )
        assertEquals(
            "starboy",
            VelvetTrackMatcher.normalize("Starboy (feat. Daft Punk) - Official Audio"),
        )
    }

    @Test
    fun unwantedVariantsAreFilteredUnlessExplicitlySearched() {
        val candidates = listOf(
            track("studio", "Kesariya", durationMs = 268_000L, isVideo = false),
            track("karaoke", "Kesariya (Karaoke Version)", durationMs = 268_000L),
            track("cover", "Kesariya Cover by Someone", durationMs = 268_000L),
            track("sped", "Kesariya (Sped Up)", durationMs = 220_000L),
        )

        val defaultRanked = VelvetTrackMatcher.matchAndRank(
            TrackMatchQuery(rawQuery = "Kesariya", title = "Kesariya", artists = listOf("Arijit Singh")),
            candidates,
        )
        assertEquals("studio", defaultRanked.first().track.id)
        assertFalse(defaultRanked.any { it.track.id == "karaoke" })
        assertFalse(defaultRanked.any { it.track.id == "cover" })

        val spedQuery = VelvetTrackMatcher.matchAndRank(
            TrackMatchQuery(rawQuery = "Kesariya sped up", title = "Kesariya sped up"),
            candidates,
        )
        assertEquals("sped", spedQuery.first().track.id)
    }

    @Test
    fun crossScriptDevanagariAndLatinDuplicatesCollapse() {
        val latin = track("id_latin", "Tum Hi Ho", artist = "Arijit Singh", durationMs = 262_000L, isVideo = false)
        val devanagari = track("id_dev", "तुम ही हो", artist = "Arijit Singh", durationMs = 262_500L, isVideo = true)
        val ranked = VelvetTrackMatcher.matchAndRank(
            TrackMatchQuery(rawQuery = "Tum Hi Ho", title = "Tum Hi Ho", artists = listOf("Arijit Singh"), durationMs = 262_000L),
            listOf(devanagari, latin),
        )
        assertEquals(1, ranked.size)
        assertEquals("id_latin", ranked.first().track.id)
    }

    @Test
    fun exactIsrcMatchRanksHighest() {
        val isrcMap = mapOf("id_exact" to "USUM71703861", "id_other" to "GBUM71700001")
        val a = track("id_other", "Believer", artist = "Imagine Dragons", durationMs = 204_000L)
        val b = track("id_exact", "Believer - Radio Edit", artist = "Imagine Dragons", durationMs = 204_000L)
        val ranked = VelvetTrackMatcher.matchAndRank(
            TrackMatchQuery(
                rawQuery = "Believer",
                title = "Believer",
                artists = listOf("Imagine Dragons"),
                isrc = "USUM71703861",
                candidateIsrcProvider = { isrcMap[it.id] },
            ),
            listOf(a, b),
        )
        assertEquals("id_exact", ranked.first().track.id)
        assertTrue(ranked.first().isExactIsrcMatch)
    }

    @Test
    fun blocklistHookStripsUnwantedTracks() {
        val spam = track("id_spam", "Song", artist = "AI Slop Bot")
        val real = track("id_real", "Song", artist = "Real Artist")
        val cleaned = VelvetTrackMatcher.cleanPreservingOrder(
            rawQuery = "Song",
            tracks = listOf(spam, real),
            isBlocked = { it.artists.any { a -> a.name == "AI Slop Bot" } },
        )
        assertEquals(listOf("id_real"), cleaned.map { it.id })
    }
}
