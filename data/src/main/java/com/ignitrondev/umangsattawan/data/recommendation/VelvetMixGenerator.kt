/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.recommendation

import com.ignitrondev.umangsattawan.core.database.dao.SongDao
import com.ignitrondev.umangsattawan.core.database.entity.SongEntity
import com.ignitrondev.umangsattawan.domain.model.ContentFilterConfig
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.RecommendationShelf
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln

enum class TimeOfDaySlot(val title: String, val subtitle: String, val hours: Set<Int>) {
    MORNING("Morning Mix", "Fresh picks for your morning", (5..11).toSet()),
    AFTERNOON("Afternoon Flow", "Keep your rhythm going", (12..16).toSet()),
    EVENING("Evening Chill", "Unwind with your favorites", (17..20).toSet()),
    LATE_NIGHT("Late Night Vibes", "Low-key picks after dark", setOf(21, 22, 23, 0, 1, 2, 3, 4)),
}

/**
 * Dynamic local-seeded mix generator that works equally well for signed-in and guest users:
 * - Scores Room listening history by play count, completion ratio, recency, and liked status
 * - Shapes contextual Time-of-Day shelves using local hour + user listening-by-hour patterns
 * - Assembles non-repetitive **Daily Mix** and **Discover Weekly** shelves from the local graph
 */
@Singleton
class VelvetMixGenerator @Inject constructor(
    private val songDao: SongDao,
) {
    suspend fun generateContextualShelves(
        blockedArtistIds: Set<String>,
        dislikedSongIds: Set<String>,
        filter: ContentFilterConfig,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    ): List<RecommendationShelf> {
        val now = System.currentTimeMillis()
        val fourteenDaysAgo = now - TimeUnit.DAYS.toMillis(14)
        val recentTop = songDao.mostPlayedSongs(fourteenDaysAgo, now, limit = 24)
        val allTimeTop = songDao.topPlayedSongsAllTime(limit = 32)
        val liked = songDao.likedSongs(limit = 20)
        val hourBuckets = runCatching { songDao.listeningCountsByHour() }.getOrDefault(emptyList())

        val combinedPool = (recentTop + liked + allTimeTop)
            .distinctBy { it.id }
            .filter { !it.isDisliked && it.id !in dislikedSongIds }

        if (combinedPool.isEmpty()) return emptyList()

        val scoredSeeds = combinedPool
            .map { entity -> entity to affinityScore(entity, now) }
            .sortedByDescending { it.second }

        val shelves = mutableListOf<RecommendationShelf>()

        // 1. Time-of-Day contextual shelf (adapts to current hour + hourly history peak)
        val slot = slotForHour(hourOfDay)
        val peakHourInSlot = hourBuckets.firstOrNull { it.hourOfDay in slot.hours }?.hourOfDay
        val slotSubtitle = if (peakHourInSlot != null) {
            "Tailored to your ${formatHourLabel(peakHourInSlot)} listening"
        } else {
            slot.subtitle
        }
        val slotTracks = scoredSeeds
            .sortedByDescending { (entity, baseScore) ->
                val playedHour = Calendar.getInstance().apply { timeInMillis = entity.lastPlayedAt }.get(Calendar.HOUR_OF_DAY)
                val slotAffinityBoost = if (playedHour in slot.hours) 24.0 else 0.0
                baseScore + slotAffinityBoost
            }
            .map { it.first.toMusicTrack() }
            .filter { it.passesContentFilter(blockedArtistIds, filter, dislikedSongIds) }
            .take(10)
        if (slotTracks.size >= MIN_SHELF_SIZE) {
            shelves += RecommendationShelf(
                id = "velvet_time_${slot.name.lowercase()}",
                title = slot.title,
                subtitle = slotSubtitle,
                items = slotTracks,
            )
        }

        // 2. Daily Mix seeded from top high-completion tracks + local related graph
        val dailySeedIds = scoredSeeds.take(5).map { it.first.id }
        val dailyCandidates = LinkedHashMap<String, MusicTrack>()
        for (seedId in dailySeedIds) {
            songDao.getRelatedSongs(seedId)
                .map { it.toMusicTrack() }
                .filter { it.passesContentFilter(blockedArtistIds, filter, dislikedSongIds) }
                .forEach { dailyCandidates.putIfAbsent(it.id, it) }
        }
        scoredSeeds.map { it.first.toMusicTrack() }
            .filter { it.passesContentFilter(blockedArtistIds, filter, dislikedSongIds) }
            .forEach { dailyCandidates.putIfAbsent(it.id, it) }
        val dailyMix = dailyCandidates.values.take(14)
        if (dailyMix.size >= MIN_SHELF_SIZE) {
            shelves += RecommendationShelf(
                id = "velvet_daily_mix",
                title = "Daily Mix",
                subtitle = "Made from your plays & likes",
                items = dailyMix,
            )
        }

        // 3. Discover Weekly: related songs NOT yet heavily played by the user
        val heavyIds = allTimeTop.take(15).map { it.id }.toSet()
        val discoveryTracks = scoredSeeds.take(8)
            .flatMap { (seed, _) -> songDao.getRelatedSongs(seed.id) }
            .distinctBy { it.id }
            .filter { it.id !in heavyIds && !it.isDisliked && it.id !in dislikedSongIds }
            .sortedBy { it.playCount }
            .map { it.toMusicTrack() }
            .filter { it.passesContentFilter(blockedArtistIds, filter, dislikedSongIds) }
            .take(14)
        if (discoveryTracks.size >= MIN_SHELF_SIZE) {
            shelves += RecommendationShelf(
                id = "velvet_discover_weekly",
                title = "Discover Weekly",
                subtitle = "Fresh tracks matching your taste",
                items = discoveryTracks,
            )
        }

        return shelves
    }

    internal fun affinityScore(entity: SongEntity, nowMs: Long): Double {
        val playScore = ln((entity.playCount.coerceAtLeast(1) + 1).toDouble()) * 18.0
        val timeScore = ln(((entity.totalPlayTime / 60_000L).coerceAtLeast(0L) + 1L).toDouble()) * 12.0
        val completionBoost = entity.avgCompletionRatio.coerceIn(0f, 1.2f) * 24.0
        val ageDays = ((nowMs - entity.lastPlayedAt).coerceAtLeast(0L) / TimeUnit.DAYS.toMillis(1)).toDouble()
        val recencyBoost = (1.0 / (1.0 + ageDays / 7.0)) * 22.0
        val likedBoost = if (entity.liked) 28.0 else 0.0
        val pinnedBoost = if (entity.isPinned) 15.0 else 0.0
        return playScore + timeScore + completionBoost + recencyBoost + likedBoost + pinnedBoost
    }

    internal fun slotForHour(hourOfDay: Int): TimeOfDaySlot = when (hourOfDay) {
        in 5..11 -> TimeOfDaySlot.MORNING
        in 12..16 -> TimeOfDaySlot.AFTERNOON
        in 17..20 -> TimeOfDaySlot.EVENING
        else -> TimeOfDaySlot.LATE_NIGHT
    }

    private fun formatHourLabel(hour: Int): String = when {
        hour == 0 -> "12 AM"
        hour < 12 -> "$hour AM"
        hour == 12 -> "12 PM"
        else -> "${hour - 12} PM"
    }

    private companion object {
        const val MIN_SHELF_SIZE = 4
    }
}
