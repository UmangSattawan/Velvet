/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.lyrics.language

import android.icu.text.Transliterator
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight on-device multi-script lyrics Romanizer (Japanese Hiragana/Katakana/Kanji,
 * Korean Hangul, Chinese Han, Cyrillic, Devanagari/Hindi, Arabic, Greek, Thai).
 * Uses Android's built-in ICU `Transliterator` on API 29+ with an automatic Hepburn Kana fallback
 * on API 26-28 — zero dictionary bloat in the APK.
 */
object Romanizer {
    private val cache = ConcurrentHashMap<String, String>()

    private val icuTransliterator: Transliterator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                Transliterator.getInstance("Hiragana-Latin; Katakana-Latin; Han-Latin; Any-Latin; Latin-ASCII")
            }.getOrNull()
        } else {
            null
        }
    }

    suspend fun romanize(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !needsRomanization(trimmed)) return null
        cache[trimmed]?.let { return it }

        return withContext(Dispatchers.Default) {
            val out = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { icuTransliterator?.transliterate(trimmed) }.getOrNull()
            } else {
                fallbackKanaRomanize(trimmed)
            }?.replace(Regex("\\s+"), " ")?.trim()

            if (!out.isNullOrBlank() && !out.equals(trimmed, ignoreCase = true)) {
                if (cache.size > 1_024) cache.clear()
                cache[trimmed] = out
                out
            } else {
                null
            }
        }
    }

    fun needsRomanization(text: String): Boolean {
        for (ch in text) {
            val block = Character.UnicodeBlock.of(ch)
            if (
                block == Character.UnicodeBlock.HIRAGANA ||
                block == Character.UnicodeBlock.KATAKANA ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                block == Character.UnicodeBlock.HANGUL_SYLLABLES ||
                block == Character.UnicodeBlock.HANGUL_JAMO ||
                block == Character.UnicodeBlock.CYRILLIC ||
                block == Character.UnicodeBlock.DEVANAGARI ||
                block == Character.UnicodeBlock.ARABIC ||
                block == Character.UnicodeBlock.THAI ||
                block == Character.UnicodeBlock.GREEK
            ) {
                return true
            }
        }
        return false
    }

    private fun fallbackKanaRomanize(text: String): String? {
        val sb = StringBuilder(text.length * 2)
        var changed = false
        for (ch in text) {
            val normalized = if (ch in '\u30A1'..'\u30F6') (ch.code - 0x60).toChar() else ch
            val mapped = BASIC_HIRAGANA[normalized]
            if (mapped != null) {
                sb.append(mapped)
                changed = true
            } else {
                sb.append(ch)
            }
        }
        return if (changed) sb.toString() else null
    }

    private val BASIC_HIRAGANA = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "wo", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
    )
}
