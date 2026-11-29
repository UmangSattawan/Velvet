/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.domain.model.LyricLine
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Lightweight zero-dependency LRCLIB client (https://lrclib.net) that fetches real timestamped
 * LRC lyrics across all languages (including Hindi, Punjabi, regional, and indie tracks where
 * YouTube Music only exposes plain untimed lyrics).
 */
internal object LrcLibClient {

    private const val BASE_URL = "https://lrclib.net/api"
    private const val CONNECT_TIMEOUT_MS = 3_500
    private const val READ_TIMEOUT_MS = 4_500
    private const val USER_AGENT = "Velvet/1.0.1 (Android; Music Player)"

    private val NOISE_SUFFIX_REGEX = Regex(
        pattern = """\s*[\(\[](?:official\s*(?:music\s*)?video|official\s*audio|lyric\s*video|lyrics?|audio|full\s*(?:video|audio|song)|hd|4k|hq|slowed(?:\s*\+?\s*reverb)?|sped\s*up|lofi|lo-fi|from\s*["']?[^)\]]*["']?|feat\.?[^)\]]*|ft\.?[^)\]]*)[\)\]]""",
        option = RegexOption.IGNORE_CASE,
    )
    private val FEAT_TRAILING_REGEX = Regex(
        pattern = """\s+(?:feat\.?|ft\.?|featuring)\s+.+$""",
        option = RegexOption.IGNORE_CASE,
    )
    private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    /**
     * Fetches lyrics from LRCLIB for [track]. Prioritizes synced timestamped lyrics; may return
     * plain lyrics as a secondary fallback when YouTube Music had none.
     */
    suspend fun fetch(track: MusicTrack): Lyrics? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTrackTitle(track.title)
        val primaryArtist = track.artists.firstOrNull()?.name?.trim().orEmpty()
        val allArtists = track.artistNames.trim()
        val durationSec = track.durationMs?.takeIf { it > 0L }?.let { (it / 1_000L).toInt() }

        if (cleanTitle.isBlank()) return@withContext null

        // 1. Exact endpoint match (fastest & most accurate when duration/artist match)
        if (primaryArtist.isNotBlank()) {
            val exact = fetchExact(cleanTitle, primaryArtist, durationSec)
            if (exact != null && exact.isSynced) return@withContext exact
        }

        // 2. Search endpoint with title + primary artist (handles Hindi/Devanagari & transliterated titles)
        val searchQueries = buildList {
            if (primaryArtist.isNotBlank()) add("$cleanTitle $primaryArtist")
            if (allArtists.isNotBlank() && !allArtists.equals(primaryArtist, ignoreCase = true)) {
                add("$cleanTitle $allArtists")
            }
            add(cleanTitle)
        }.distinct()

        var plainFallback: Lyrics? = null
        for (q in searchQueries) {
            val candidates = searchCandidates(q)
            val bestSynced = pickBestCandidate(candidates, cleanTitle, primaryArtist, durationSec, requireSynced = true)
            if (bestSynced != null) return@withContext bestSynced
            if (plainFallback == null) {
                plainFallback = pickBestCandidate(candidates, cleanTitle, primaryArtist, durationSec, requireSynced = false)
            }
        }
        plainFallback
    }

    private fun fetchExact(title: String, artist: String, durationSec: Int?): Lyrics? {
        val params = buildString {
            append("track_name=").append(encode(title))
            append("&artist_name=").append(encode(artist))
            if (durationSec != null && durationSec > 10) {
                append("&duration=").append(durationSec)
            }
        }
        val body = httpGet("$BASE_URL/get?$params") ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return parseItem(json, requireSynced = false)
    }

    private fun searchCandidates(query: String): JSONArray? {
        val body = httpGet("$BASE_URL/search?q=${encode(query)}") ?: return null
        return runCatching { JSONArray(body) }.getOrNull()
    }

    private fun pickBestCandidate(
        candidates: JSONArray?,
        cleanTitle: String,
        primaryArtist: String,
        durationSec: Int?,
        requireSynced: Boolean,
    ): Lyrics? {
        if (candidates == null || candidates.length() == 0) return null
        var bestScore = Int.MIN_VALUE
        var bestLyrics: Lyrics? = null

        val normalizedTitle = cleanTitle.lowercase()
        val normalizedArtist = primaryArtist.lowercase()

        for (i in 0 until candidates.length().coerceAtMost(15)) {
            val obj = candidates.optJSONObject(i) ?: continue
            val parsed = parseItem(obj, requireSynced = requireSynced) ?: continue

            val candTitle = obj.optString("trackName", "").lowercase()
            val candArtist = obj.optString("artistName", "").lowercase()
            val candDuration = obj.optDouble("duration", -1.0)

            var score = if (parsed.isSynced) 100 else 0

            if (candTitle == normalizedTitle) {
                score += 45
            } else if (candTitle.contains(normalizedTitle) || normalizedTitle.contains(candTitle)) {
                score += 22
            }

            if (normalizedArtist.isNotBlank()) {
                if (candArtist.contains(normalizedArtist) || normalizedArtist.contains(candArtist)) {
                    score += 35
                }
            }

            if (durationSec != null && candDuration > 0.0) {
                val diff = abs(candDuration - durationSec)
                when {
                    diff <= 3.0 -> score += 40
                    diff <= 8.0 -> score += 25
                    diff <= 18.0 -> score += 10
                    diff > 35.0 -> score -= 45
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestLyrics = parsed
            }
        }
        return bestLyrics
    }

    private fun parseItem(json: JSONObject, requireSynced: Boolean): Lyrics? {
        val syncedRaw = json.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        if (syncedRaw != null) {
            val parsedLines = parseLrc(syncedRaw)
            if (parsedLines.isNotEmpty()) {
                return Lyrics(lines = parsedLines, source = "Synced via LRCLIB")
            }
        }
        if (requireSynced) return null
        val plainRaw = json.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
            ?: return null
        val plainLines = plainRaw.lines()
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }
            .map { LyricLine(text = it.trim(), startMs = null) }
        return plainLines.takeIf { it.isNotEmpty() }?.let { Lyrics(lines = it, source = "Lyrics via LRCLIB") }
    }

    /** Parses standard LRC `[mm:ss.xx]` or `[mm:ss.xxx]` lines (including multi-tag lines) sorted by startMs. */
    internal fun parseLrc(raw: String): List<LyricLine> {
        val timed = mutableListOf<LyricLine>()
        for (rawLine in raw.lineSequence()) {
            val matches = LRC_TAG_REGEX.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val text = LRC_TAG_REGEX.replace(rawLine, "").trim()
            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val startMs = minutes * 60_000L + seconds * 1_000L + millis
                timed += LyricLine(text = text, startMs = startMs)
            }
        }
        return timed
            .sortedBy { it.startMs ?: Long.MAX_VALUE }
            .dropWhile { it.text.isBlank() }
            .dropLastWhile { it.text.isBlank() }
    }

    internal fun cleanTrackTitle(raw: String): String {
        var cleaned = raw.trim()
        // Strip common YouTube Music suffixes like "(Official Video)", "[Lyrics]", "(From ...)"
        var prev: String
        do {
            prev = cleaned
            cleaned = NOISE_SUFFIX_REGEX.replace(cleaned, "").trim()
        } while (cleaned != prev)
        cleaned = FEAT_TRAILING_REGEX.replace(cleaned, "").trim()
        // If title has " | Movie Name" separator common in Indian tracks, keep the song title before "|"
        val pipeIdx = cleaned.indexOf('|')
        if (pipeIdx > 2) {
            cleaned = cleaned.substring(0, pipeIdx).trim()
        }
        return cleaned.ifBlank { raw.trim() }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun httpGet(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
