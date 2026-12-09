/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.lyrics.parsing

import com.ignitrondev.umangsattawan.domain.model.LyricLine
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.WordTimestamp

/**
 * Unified parser for Standard LRC (`[mm:ss.xx]`), Enhanced LRC (`<mm:ss.xx>word`),
 * QRC/YRC (`[start,dur](wStart,wDur,0)word`), and plain text lyrics.
 * Automatically inserts instrumental break markers for pauses >= 5000ms.
 */
object LrcParser {
    private val LINE_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG_REGEX = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?(?:\|(\d+))?>([^<]*)""")
    private val QRC_LINE_REGEX = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val QRC_WORD_REGEX = Regex("""([^(]+)\((\d+),(\d+)(?:,\d+)?\)""")
    private val YRC_WORD_REGEX = Regex("""\((\d+),(\d+)(?:,\d+)?\)([^(]+)""")
    private val METADATA_TAG_REGEX = Regex("""^\[(ar|ti|al|by|offset|re|ve|length):.*]$""", RegexOption.IGNORE_CASE)

    private const val INSTRUMENTAL_GAP_MS = 5_000L

    fun parse(raw: String, source: String?, songwriter: String? = null): Lyrics {
        val cleaned = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (cleaned.isEmpty()) return Lyrics(emptyList(), source, songwriter, isWordSynced = false)

        if (cleaned.startsWith("<?xml") || cleaned.contains("<tt ", ignoreCase = true) || cleaned.contains("<tt>", ignoreCase = true)) {
            return TtmlParser.parse(cleaned, source, songwriter)
        }

        val lines = mutableListOf<LyricLine>()
        val rawLines = cleaned.lines()

        var hasAnyTimestamp = false
        for (lineText in rawLines) {
            val trimmed = lineText.trim()
            if (trimmed.isEmpty()) continue
            if (METADATA_TAG_REGEX.matches(trimmed)) continue

            val qrcMatch = QRC_LINE_REGEX.matchEntire(trimmed)
            if (qrcMatch != null) {
                hasAnyTimestamp = true
                val startMs = qrcMatch.groupValues[1].toLongOrNull() ?: 0L
                val durMs = qrcMatch.groupValues[2].toLongOrNull() ?: 0L
                val body = qrcMatch.groupValues[3]
                val words = parseQrcOrYrcWords(body)
                val fullText = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else body.trim()
                if (fullText.isNotEmpty()) {
                    lines += LyricLine(
                        text = fullText,
                        startMs = startMs,
                        endMs = startMs + durMs,
                        words = words.takeIf { it.isNotEmpty() },
                    )
                }
                continue
            }

            val tagMatches = LINE_TAG_REGEX.findAll(trimmed).toList()
            if (tagMatches.isEmpty()) {
                lines += LyricLine(text = trimmed, startMs = null)
                continue
            }

            hasAnyTimestamp = true
            val contentStart = tagMatches.last().range.last + 1
            val content = trimmed.substring(contentStart).trim()

            for (tag in tagMatches) {
                val startMs = parseTimeTagMs(tag.groupValues[1], tag.groupValues[2], tag.groupValues[3])
                val enhancedWords = parseEnhancedWords(content)
                val plainContent = if (enhancedWords.isNotEmpty()) {
                    enhancedWords.joinToString("") { it.text }.trim()
                } else {
                    content.replace(WORD_TAG_REGEX, "$5").trim()
                }
                if (plainContent.isNotEmpty()) {
                    lines += LyricLine(
                        text = plainContent,
                        startMs = startMs,
                        endMs = enhancedWords.lastOrNull()?.endMs,
                        words = enhancedWords.takeIf { it.isNotEmpty() },
                    )
                }
            }
        }

        if (!hasAnyTimestamp) {
            return Lyrics(lines = lines, source = source, songwriter = songwriter, isWordSynced = false)
        }

        val sorted = lines
            .filter { it.startMs != null }
            .sortedBy { it.startMs ?: Long.MAX_VALUE }
        val hasExplicitWords = sorted.any { !it.words.isNullOrEmpty() }
        val withEndTimes = fillMissingEndTimes(sorted)
        val withInstrumentals = insertInstrumentalBreaks(withEndTimes)
        return Lyrics(
            lines = withInstrumentals,
            source = source,
            songwriter = songwriter,
            isWordSynced = hasExplicitWords,
        )
    }

    private fun parseEnhancedWords(content: String): List<WordTimestamp> {
        val matches = WORD_TAG_REGEX.findAll(content).toList()
        if (matches.isEmpty()) return emptyList()
        val parsed = matches.map { match ->
            val ts = parseTimeTagMs(match.groupValues[1], match.groupValues[2], match.groupValues[3])
            val dur = match.groupValues[4].toLongOrNull()
            Triple(ts, dur, match.groupValues[5])
        }
        return parsed.mapIndexedNotNull { idx, (startMs, explicitDur, text) ->
            if (text.isEmpty()) return@mapIndexedNotNull null
            val nextStart = parsed.getOrNull(idx + 1)?.first
            val endMs = when {
                explicitDur != null && explicitDur > 0L -> {
                    val rawEnd = startMs + explicitDur
                    if (nextStart != null && nextStart > startMs) minOf(rawEnd, nextStart) else rawEnd
                }
                nextStart != null && nextStart > startMs -> minOf(nextStart, startMs + 950L)
                else -> startMs + 420L
            }
            WordTimestamp(
                text = text,
                startMs = startMs,
                endMs = maxOf(startMs + 60L, endMs),
            )
        }
    }

    private fun parseQrcOrYrcWords(body: String): List<WordTimestamp> {
        val yrc = YRC_WORD_REGEX.findAll(body).mapNotNull { m ->
            val s = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val d = m.groupValues[2].toLongOrNull() ?: 250L
            val t = m.groupValues[3]
            if (t.isEmpty()) null else WordTimestamp(text = t, startMs = s, endMs = s + d.coerceAtLeast(80L))
        }.toList()
        if (yrc.isNotEmpty()) return yrc

        return QRC_WORD_REGEX.findAll(body).mapNotNull { m ->
            val t = m.groupValues[1]
            val s = m.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val d = m.groupValues[3].toLongOrNull() ?: 250L
            if (t.isEmpty()) null else WordTimestamp(text = t, startMs = s, endMs = s + d.coerceAtLeast(80L))
        }.toList()
    }

    private fun parseTimeTagMs(minStr: String, secStr: String, fracStr: String): Long {
        val minutes = minStr.toLongOrNull() ?: 0L
        val seconds = secStr.toLongOrNull() ?: 0L
        val millis = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return minutes * 60_000L + seconds * 1_000L + millis
    }

    internal fun fillMissingEndTimes(sorted: List<LyricLine>): List<LyricLine> =
        sorted.mapIndexed { idx, line ->
            val start = line.startMs ?: return@mapIndexed line
            val nextStart = sorted.getOrNull(idx + 1)?.startMs
            val computedEnd = line.endMs ?: if (nextStart != null && nextStart > start) {
                minOf(nextStart, start + 6_500L)
            } else {
                start + 4_200L
            }
            val synthesizedWords = line.words ?: synthesizeWordsForLine(line.text, start, computedEnd)
            line.copy(endMs = computedEnd, words = synthesizedWords)
        }

    /**
     * Synthesizes natural syllable/character-weighted word timestamps for line-synced LRC lines
     * so every synced song in Velvet gets smooth Apple Music word-by-word karaoke fill.
     */
    private fun synthesizeWordsForLine(
        text: String,
        startMs: Long,
        endMs: Long,
    ): List<WordTimestamp>? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val tokens = Regex("""\S+\s*""").findAll(trimmed).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        val rawSpan = (endMs - startMs).coerceAtLeast(240L)
        // Leave a small natural trailing breathing window at the end of long gaps so the vocal finishes on beat
        val vocalSpan = (rawSpan * 0.86).toLong().coerceIn(220L, 4_800L)
        val weights = tokens.map { token ->
            val trimmedToken = token.trim()
            val cleanLen = trimmedToken.length.coerceAtLeast(1)
            val lastChar = trimmedToken.lastOrNull()
            val punctuationPause = if (lastChar == ',' || lastChar == '.' || lastChar == ';' || lastChar == '!' || lastChar == '?') 2.2 else 0.0
            cleanLen.toDouble() + 1.4 + punctuationPause
        }
        val totalWeight = weights.sum().coerceAtLeast(1.0)
        var acc = 0.0
        return tokens.mapIndexed { i, token ->
            val wStart = startMs + ((acc / totalWeight) * vocalSpan).toLong()
            acc += weights[i]
            val wEnd = startMs + ((acc / totalWeight) * vocalSpan).toLong()
            WordTimestamp(
                text = token,
                startMs = wStart,
                endMs = maxOf(wStart + 50L, wEnd),
            )
        }
    }

    internal fun insertInstrumentalBreaks(sorted: List<LyricLine>): List<LyricLine> {
        if (sorted.isEmpty()) return sorted
        val out = mutableListOf<LyricLine>()
        val firstStart = sorted.first().startMs ?: 0L
        if (firstStart >= INSTRUMENTAL_GAP_MS) {
            out += LyricLine(
                text = "",
                startMs = 0L,
                endMs = firstStart,
                isInstrumental = true,
            )
        }
        for (i in sorted.indices) {
            val current = sorted[i]
            out += current
            val next = sorted.getOrNull(i + 1) ?: continue
            val currentEnd = current.endMs ?: current.startMs ?: continue
            val nextStart = next.startMs ?: continue
            if (nextStart - currentEnd >= INSTRUMENTAL_GAP_MS) {
                out += LyricLine(
                    text = "",
                    startMs = currentEnd + 200L,
                    endMs = nextStart,
                    isInstrumental = true,
                )
            }
        }
        return out
    }
}
