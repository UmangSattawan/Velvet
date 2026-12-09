/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.model

/**
 * Word-level timestamp for karaoke sweep synchronization (TTML, Enhanced LRC, QRC/YRC).
 */
data class WordTimestamp(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val isBackground: Boolean = false,
)

/**
 * Lyrics of a track.
 *
 * @property source Who provides them (for example "Source: BetterLyrics" or "Source: LRCLIB").
 * @property songwriter Optional songwriter / publisher credit.
 * @property isWordSynced True when at least one line carries word-level [WordTimestamp] data.
 */
data class Lyrics(
    val lines: List<LyricLine>,
    val source: String?,
    val songwriter: String? = null,
    val isWordSynced: Boolean = lines.any { !it.words.isNullOrEmpty() },
) {
    /** True when at least one line carries timing data so active lines follow playback. */
    val isSynced: Boolean get() = lines.any { it.startMs != null }

    /**
     * The line being sung at [positionMs]: the last line that has started. -1 before the first
     * line, or when the lyrics are not synced.
     */
    fun activeLineIndex(positionMs: Long): Int {
        if (!isSynced) return -1
        return lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= positionMs }
    }
}

/**
 * One line of lyrics. [startMs] is null when the lyrics have no timing.
 * Supports karaoke [words], optional [romanizedText] / [translationText], and [isInstrumental]
 * gap markers (>= 5000ms pauses rendered as 3 breathing dots).
 */
data class LyricLine(
    val text: String,
    val startMs: Long?,
    val endMs: Long? = null,
    val words: List<WordTimestamp>? = null,
    val isInstrumental: Boolean = false,
    val romanizedText: String? = null,
    val translationText: String? = null,
    val agent: String? = null,
)
