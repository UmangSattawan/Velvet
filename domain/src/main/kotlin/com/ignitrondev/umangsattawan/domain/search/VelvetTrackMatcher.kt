/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.search

import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class TrackVariantTag {
    SPED_UP,
    SLOWED,
    REVERB,
    NIGHTCORE,
    LIVE,
    KARAOKE,
    INSTRUMENTAL,
    BACKING_TRACK,
    COVER,
}

data class TrackMatchQuery(
    val rawQuery: String,
    val title: String = rawQuery,
    val artists: List<String> = emptyList(),
    val durationMs: Long? = null,
    val isrc: String? = null,
    val candidateIsrcProvider: (MusicTrack) -> String? = { null },
)

data class ScoredTrackMatch(
    val track: MusicTrack,
    val score: Double,
    val variantTags: Set<TrackVariantTag>,
    val isExactIsrcMatch: Boolean,
)

/**
 * Two-tier search normalization, variant filtering, cross-script deduplication, and
 * deterministic weighted scoring engine for Velvet.
 */
object VelvetTrackMatcher {

    private val NOISE_PARENTHETICAL_REGEX = Regex(
        """\s*[\(\[]\s*(official\s*(music\s*)?(video|audio|lyric\s*video|lyrics|visualizer|hd|4k)|remaster(ed)?(\s*\d{4})?|audio|hd|hq|4k|lyric\s*video|lyrics|full\s*song|full\s*video|music\s*video|mv|from\s+[^)\]]+|feat\.?\s+[^)\]]+|ft\.?\s+[^)\]]+)\s*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_FEAT_REGEX = Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val HYPHEN_NOISE_REGEX = Regex(
        """\s*[-–—]\s*(official\s*(music\s*)?(video|audio)|remaster(ed)?(\s*\d{4})?|single\s*version|album\s*version|radio\s*edit|full\s*song|lyric\s*video|visualizer).*$""",
        RegexOption.IGNORE_CASE,
    )
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val ARTIST_SPLIT_REGEX = Regex("""\s*(,|&| x | × | feat\.? | ft\.? | featuring | and )\s*""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val PUNCT_REGEX = Regex("""[^\p{L}\p{N}\s]""")

    private val VARIANT_PATTERNS: List<Pair<TrackVariantTag, Regex>> = listOf(
        TrackVariantTag.SPED_UP to Regex("""\b(sped\s*up|speed\s*up|fast\s*version)\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.SLOWED to Regex("""\b(slowed(\s*\+\s*reverb)?|slow\s*version)\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.REVERB to Regex("""\breverb\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.NIGHTCORE to Regex("""\bnightcore\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.LIVE to Regex("""\b(live\s*(at|from|in|version|session|performance)?|unplugged|concert)\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.KARAOKE to Regex("""\bkaraoke\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.INSTRUMENTAL to Regex("""\binstrumental\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.BACKING_TRACK to Regex("""\bbacking\s*track\b""", RegexOption.IGNORE_CASE),
        TrackVariantTag.COVER to Regex("""\b(cover\s*(by|version)?|tribute)\b""", RegexOption.IGNORE_CASE),
    )

    private val STRICT_NOISE_VARIANTS = setOf(
        TrackVariantTag.KARAOKE,
        TrackVariantTag.BACKING_TRACK,
        TrackVariantTag.COVER,
    )

    /** Stage 1: lowercase, strip diacritics, official/remaster/feat noise, and punctuation. */
    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val cleaned = raw
            .replace(NOISE_PARENTHETICAL_REGEX, " ")
            .replace(HYPHEN_NOISE_REGEX, " ")
            .replace(TRAILING_FEAT_REGEX, " ")
        val decomposed = Normalizer.normalize(cleaned, Normalizer.Form.NFKD)
        return decomposed
            .replace(DIACRITICS_REGEX, "")
            .lowercase()
            .replace(PUNCT_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /** Detects explicit variant tags (`sped up`, `slowed`, `karaoke`, `live`, etc.) in text. */
    fun detectVariantTags(raw: String): Set<TrackVariantTag> {
        if (raw.isBlank()) return emptySet()
        return buildSet {
            for ((tag, regex) in VARIANT_PATTERNS) {
                if (regex.containsMatchIn(raw)) add(tag)
            }
        }
    }

    /** Extracts normalized primary + featured artist tokens. */
    fun extractArtists(rawArtists: List<String>): Set<String> =
        rawArtists
            .flatMap { it.split(ARTIST_SPLIT_REGEX) }
            .map { normalize(it) }
            .filter { it.isNotBlank() }
            .toSet()

    /**
     * Folds Devanagari (Hindi) and Cyrillic characters to rough Latin phonetic equivalents so
     * identical songs across scripts deduplicate cleanly (e.g., "तुम ही हो" == "tum hi ho").
     */
    fun foldCrossScript(raw: String): String {
        val norm = normalize(raw)
        if (norm.isEmpty()) return ""
        val sb = StringBuilder(norm.length * 2)
        for (ch in norm) {
            val mapped = DEVANAGARI_MAP[ch] ?: CYRILLIC_MAP[ch]
            if (mapped != null) {
                sb.append(mapped)
            } else {
                sb.append(ch)
            }
        }
        return sb.toString().replace(MULTI_SPACE_REGEX, " ").trim()
    }

    /** Builds a cross-script canonical key combining folded title + primary artist token. */
    fun crossScriptKey(track: MusicTrack): String {
        val titleKey = foldCrossScript(track.title)
        val primaryArtist = track.artists.firstOrNull()?.name?.let(::foldCrossScript).orEmpty()
        return "$titleKey|$primaryArtist"
    }

    /**
     * Stage 1 + Stage 2 pipeline:
     * - Strips blocklisted artists/tracks
     * - Filters/penalizes unwanted variants unless explicitly requested in the query
     * - Deduplicates exact IDs and cross-script / same-artist-same-duration duplicates
     * - Scores deterministically (ISRC > title > artist > duration > official/explicit)
     */
    fun matchAndRank(
        query: TrackMatchQuery,
        candidates: List<MusicTrack>,
        isBlocked: (MusicTrack) -> Boolean = { false },
        dropUnrequestedNoiseVariants: Boolean = true,
    ): List<ScoredTrackMatch> {
        if (candidates.isEmpty()) return emptyList()
        val requestedVariants = detectVariantTags(query.rawQuery) + detectVariantTags(query.title)

        val scored = candidates.asSequence()
            .filterNot(isBlocked)
            .mapNotNull { candidate ->
                val tags = detectVariantTags(candidate.title)
                val unrequested = tags - requestedVariants
                if (dropUnrequestedNoiseVariants && unrequested.any { it in STRICT_NOISE_VARIANTS }) {
                    return@mapNotNull null
                }
                val result = scoreCandidate(query, candidate, requestedVariants, tags)
                result
            }
            .sortedWith(
                compareByDescending<ScoredTrackMatch> { it.score }
                    .thenBy { if (it.track.isVideo) 1 else 0 }
                    .thenByDescending { if (it.track.isExplicit) 1 else 0 }
                    .thenBy { it.track.id },
            )
            .toList()

        return deduplicateCrossScript(scored)
    }

    /**
     * Deduplicates exact IDs and cross-script duplicates (Latin vs Devanagari/Cyrillic/CJK).
     * When two entries match on folded key OR share an artist with duration within 4 seconds and
     * overlapping script-folded tokens, keeps the highest-scored studio version.
     */
    fun deduplicateCrossScript(sortedMatches: List<ScoredTrackMatch>): List<ScoredTrackMatch> {
        if (sortedMatches.size <= 1) return sortedMatches
        val seenIds = HashSet<String>()
        val seenKeys = HashSet<String>()
        val kept = ArrayList<ScoredTrackMatch>(sortedMatches.size)

        for (match in sortedMatches) {
            val track = match.track
            if (!seenIds.add(track.id)) continue
            val key = crossScriptKey(track)
            val artistKey = track.artists.firstOrNull()?.name?.let(::foldCrossScript).orEmpty()
            val durationMs = track.durationMs

            val isDuplicateKey = key.length > 2 && key in seenKeys
            val isCrossScriptDurDupe = !isDuplicateKey && artistKey.isNotBlank() && durationMs != null &&
                kept.any { existing ->
                    val existingArtist = existing.track.artists.firstOrNull()?.name?.let(::foldCrossScript).orEmpty()
                    val existingDur = existing.track.durationMs ?: return@any false
                    val sameArtist = existingArtist == artistKey
                    val closeDuration = abs(existingDur - durationMs) <= CROSS_SCRIPT_DURATION_TOLERANCE_MS
                    if (!sameArtist || !closeDuration) return@any false
                    val scriptA = dominantScript(existing.track.title)
                    val scriptB = dominantScript(track.title)
                    val differentScripts = scriptA != scriptB
                    differentScripts || tokenJaccard(foldCrossScript(existing.track.title), foldCrossScript(track.title)) >= 0.72
                }

            if (isDuplicateKey || isCrossScriptDurDupe) continue
            if (key.length > 2) seenKeys.add(key)
            kept.add(match)
        }
        return kept
    }

    /** Gentle deduplication & noise filtering that preserves source ordering for YouTube Music feeds. */
    fun cleanPreservingOrder(
        rawQuery: String,
        tracks: List<MusicTrack>,
        isBlocked: (MusicTrack) -> Boolean = { false },
    ): List<MusicTrack> {
        if (tracks.isEmpty()) return tracks
        val requestedVariants = detectVariantTags(rawQuery)
        val seenIds = HashSet<String>()
        val seenKeys = HashSet<String>()
        val result = ArrayList<MusicTrack>(tracks.size)

        for (track in tracks) {
            if (isBlocked(track)) continue
            if (!seenIds.add(track.id)) continue
            val tags = detectVariantTags(track.title)
            val unrequested = tags - requestedVariants
            if (unrequested.any { it in STRICT_NOISE_VARIANTS }) continue
            val key = crossScriptKey(track)
            if (key.length > 2 && !seenKeys.add(key)) continue
            result.add(track)
        }
        return result
    }

    private fun scoreCandidate(
        query: TrackMatchQuery,
        candidate: MusicTrack,
        requestedVariants: Set<TrackVariantTag>,
        candidateVariants: Set<TrackVariantTag>,
    ): ScoredTrackMatch {
        var score = 0.0

        // 1. Exact ISRC match (highest priority)
        val queryIsrc = query.isrc?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val candIsrc = query.candidateIsrcProvider(candidate)?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val exactIsrc = queryIsrc != null && candIsrc != null && queryIsrc == candIsrc
        if (exactIsrc) score += 200.0

        // 2. Normalized + cross-script title similarity
        val normQueryTitle = foldCrossScript(query.title)
        val normCandTitle = foldCrossScript(candidate.title)
        val titleSim = when {
            normQueryTitle.isEmpty() || normCandTitle.isEmpty() -> 0.0
            normQueryTitle == normCandTitle -> 1.0
            normCandTitle.startsWith(normQueryTitle) -> 0.88
            normQueryTitle in normCandTitle -> 0.72
            else -> max(
                tokenJaccard(normQueryTitle, normCandTitle),
                similarityRatio(normQueryTitle, normCandTitle),
            )
        }
        score += titleSim * 100.0

        // 3. Primary + featured artist overlap
        val queryArtists = if (query.artists.isNotEmpty()) {
            extractArtists(query.artists)
        } else {
            emptySet()
        }
        val candArtists = extractArtists(candidate.artists.map { it.name })
        if (queryArtists.isNotEmpty() && candArtists.isNotEmpty()) {
            val overlap = queryArtists.intersect(candArtists).size.toDouble()
            val ratio = overlap / max(queryArtists.size, 1)
            score += ratio * 55.0
        } else if (query.rawQuery.isNotBlank() && candArtists.isNotEmpty()) {
            val normRaw = foldCrossScript(query.rawQuery)
            val hits = candArtists.count { artist -> artist.length >= 2 && artist in normRaw }
            if (hits > 0) score += (hits.toDouble() / candArtists.size) * 35.0
        }

        // 4. Duration tolerance window
        val targetDur = query.durationMs
        val candDur = candidate.durationMs
        if (targetDur != null && candDur != null && targetDur > 0L && candDur > 0L) {
            val diffMs = abs(targetDur - candDur)
            score += when {
                diffMs <= 2_000L -> 25.0
                diffMs <= 5_000L -> 15.0
                diffMs <= 10_000L -> 5.0
                diffMs <= 20_000L -> -5.0
                else -> -18.0
            }
        }

        // 5. Official studio / explicit boost
        if (!candidate.isVideo) score += 14.0
        if (candidate.isExplicit) score += 4.0

        // 6. Variant match / penalty
        val unrequested = candidateVariants - requestedVariants
        if (requestedVariants.isNotEmpty() && requestedVariants.all { it in candidateVariants }) {
            score += 22.0
        }
        for (tag in unrequested) {
            score -= when (tag) {
                TrackVariantTag.KARAOKE, TrackVariantTag.BACKING_TRACK -> 80.0
                TrackVariantTag.COVER -> 55.0
                TrackVariantTag.LIVE -> 35.0
                TrackVariantTag.NIGHTCORE, TrackVariantTag.SPED_UP, TrackVariantTag.SLOWED, TrackVariantTag.REVERB -> 30.0
                TrackVariantTag.INSTRUMENTAL -> 24.0
            }
        }

        return ScoredTrackMatch(
            track = candidate,
            score = score,
            variantTags = candidateVariants,
            isExactIsrcMatch = exactIsrc,
        )
    }

    private fun tokenJaccard(a: String, b: String): Double {
        val setA = a.split(' ').filter { it.isNotBlank() }.toSet()
        val setB = b.split(' ').filter { it.isNotBlank() }.toSet()
        if (setA.isEmpty() || setB.isEmpty()) return 0.0
        val intersection = setA.intersect(setB).size.toDouble()
        val union = setA.union(setB).size.toDouble()
        return if (union == 0.0) 0.0 else intersection / union
    }

    private fun similarityRatio(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        return 1.0 - (levenshtein(a, b).toDouble() / maxLen)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    private fun dominantScript(text: String): String {
        var dev = 0
        var cyr = 0
        var cjk = 0
        var lat = 0
        for (ch in text) {
            when (Character.UnicodeScript.of(ch.code)) {
                Character.UnicodeScript.DEVANAGARI -> dev++
                Character.UnicodeScript.CYRILLIC -> cyr++
                Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> cjk++
                Character.UnicodeScript.LATIN -> lat++
                else -> Unit
            }
        }
        return when (maxOf(dev, cyr, cjk, lat)) {
            0 -> "NONE"
            dev -> "DEV"
            cyr -> "CYR"
            cjk -> "CJK"
            else -> "LAT"
        }
    }

    private const val CROSS_SCRIPT_DURATION_TOLERANCE_MS = 4_000L

    private val DEVANAGARI_MAP = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
        'ं' to "n", 'ँ' to "n", '्' to "",
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        '\u093C' to "",
        '\u0958' to "q", '\u0959' to "kh", '\u095A' to "g", '\u095B' to "z", '\u095E' to "f",
    )

    private val CYRILLIC_MAP = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo",
        'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "h", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "sch",
        'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
    )
}
