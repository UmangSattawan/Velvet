/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.lyrics.parsing

import android.util.Xml
import com.ignitrondev.umangsattawan.domain.model.LyricLine
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.WordTimestamp
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

/**
 * Pull-based TTML (Timed Text Markup Language) XML parser supporting:
 * - Word-synced `<span>` elements with `begin`/`end` timestamps
 * - Background vocals (`ttm:role="x-bg"`)
 * - Singer/duet agent attributes (`ttm:agent`)
 * - Multi-format timestamp parsing (`hh:mm:ss.mmm`, `mm:ss.mmm`, `ss.mmm`, `12.5s`, `12500ms`)
 */
object TtmlParser {
    fun parse(xml: String, source: String?, songwriter: String? = null): Lyrics {
        val lines = mutableListOf<LyricLine>()
        try {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(StringReader(xml))
            }

            var inParagraph = false
            var pBegin: Long? = null
            var pEnd: Long? = null
            var pAgent: String? = null
            val pTextBuilder = StringBuilder()
            val pWords = mutableListOf<WordTimestamp>()

            var inSpan = false
            var spanBegin: Long? = null
            var spanEnd: Long? = null
            var spanIsBg = false
            val spanTextBuilder = StringBuilder()

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':').lowercase()
                        when (tag) {
                            "p" -> {
                                inParagraph = true
                                pBegin = parseTimestampMs(parser.getAttributeValue(null, "begin"))
                                pEnd = parseTimestampMs(parser.getAttributeValue(null, "end"))
                                pAgent = parser.getAttributeValue(null, "ttm:agent")
                                    ?: parser.getAttributeValue(null, "agent")
                                pTextBuilder.clear()
                                pWords.clear()
                            }
                            "span" -> if (inParagraph) {
                                val role = parser.getAttributeValue(null, "ttm:role")
                                    ?: parser.getAttributeValue(null, "role")
                                inSpan = true
                                spanIsBg = role.equals("x-bg", ignoreCase = true)
                                spanBegin = parseTimestampMs(parser.getAttributeValue(null, "begin"))
                                spanEnd = parseTimestampMs(parser.getAttributeValue(null, "end"))
                                spanTextBuilder.clear()
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val text = parser.text.orEmpty()
                        if (inSpan) {
                            spanTextBuilder.append(text)
                        } else if (inParagraph) {
                            pTextBuilder.append(text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':').lowercase()
                        when (tag) {
                            "span" -> if (inSpan) {
                                val token = spanTextBuilder.toString()
                                if (token.isNotBlank()) {
                                    if (pTextBuilder.isNotEmpty() && !pTextBuilder.endsWith(" ") && !token.startsWith(" ")) {
                                        pTextBuilder.append(' ')
                                    }
                                    pTextBuilder.append(token)
                                    val sBegin = spanBegin ?: pBegin
                                    val sEnd = spanEnd ?: sBegin?.plus(350L)
                                    if (sBegin != null && sEnd != null) {
                                        val wordText = if (pWords.isNotEmpty() && !token.startsWith(" ")) " $token" else token
                                        pWords += WordTimestamp(
                                            text = wordText,
                                            startMs = sBegin,
                                            endMs = maxOf(sEnd, sBegin + 60L),
                                            isBackground = spanIsBg,
                                        )
                                    }
                                }
                                inSpan = false
                                spanTextBuilder.clear()
                            }
                            "p" -> if (inParagraph) {
                                val fullText = pTextBuilder.toString().replace(Regex("\\s+"), " ").trim()
                                val start = pBegin ?: pWords.firstOrNull()?.startMs
                                val end = pEnd ?: pWords.lastOrNull()?.endMs
                                if (fullText.isNotEmpty() && start != null) {
                                    lines += LyricLine(
                                        text = fullText,
                                        startMs = start,
                                        endMs = end,
                                        words = pWords.takeIf { it.isNotEmpty() }?.toList(),
                                        agent = pAgent,
                                    )
                                }
                                inParagraph = false
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {
            return Lyrics(emptyList(), source, songwriter, isWordSynced = false)
        }

        val sorted = LrcParser.fillMissingEndTimes(lines.sortedBy { it.startMs ?: Long.MAX_VALUE })
        val withInstrumentals = LrcParser.insertInstrumentalBreaks(sorted)
        return Lyrics(
            lines = withInstrumentals,
            source = source,
            songwriter = songwriter,
            isWordSynced = withInstrumentals.any { !it.words.isNullOrEmpty() },
        )
    }

    internal fun parseTimestampMs(raw: String?): Long? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (value.endsWith("ms", ignoreCase = true)) {
            return value.dropLast(2).toDoubleOrNull()?.toLong()
        }
        if (value.endsWith("s", ignoreCase = true)) {
            return value.dropLast(1).toDoubleOrNull()?.times(1_000.0)?.toLong()
        }
        val parts = value.split(':')
        return when (parts.size) {
            1 -> parts[0].toDoubleOrNull()?.times(1_000.0)?.toLong()
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                m * 60_000L + (s * 1_000.0).toLong()
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                h * 3_600_000L + m * 60_000L + (s * 1_000.0).toLong()
            }
            else -> null
        }
    }
}
