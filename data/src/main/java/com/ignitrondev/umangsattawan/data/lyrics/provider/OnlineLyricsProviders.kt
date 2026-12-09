/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.lyrics.provider

import com.ignitrondev.umangsattawan.data.lyrics.parsing.LrcParser
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.provider.api.LyricsProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import android.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class LyricsQualityTier(val rank: Int) {
    WORD_SYNCED(3),
    LINE_SYNCED(2),
    PLAIN(1),
}

data class LyricsProviderCandidate(
    val providerName: String,
    val rawContent: String,
    val lyrics: Lyrics,
    val quality: LyricsQualityTier,
    val priorityOrder: Int,
)

interface MultiSourceLyricsProvider {
    val name: String
    val priorityOrder: Int
    val timeoutMs: Long get() = 8_000L

    suspend fun fetch(track: MusicTrack): LyricsProviderCandidate?
}

@Singleton
class LyricsHttpClientProvider @Inject constructor() {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }
    val client = HttpClient(OkHttp) {
        engine {
            config {
                followRedirects(true)
            }
        }
    }
}

/**
 * All 8 Online Synced/Karaoke Lyrics Providers:
 * 1. BetterLyrics (TTML word-synced)
 * 2. YouLyPlus (KPOE word-synced)
 * 3. LRCLIB (Synced LRC + Plain)
 * 4. KuGou (Enhanced LRC / KRC)
 * 5. SimpMusic (Synced LRC)
 * 6. Unison (Multi-format)
 * 7. YouTube Music (Native Innertube lyrics)
 * 8. YouTube Subtitles (TimedText XML captions)
 */
@Singleton
class OnlineLyricsProviders @Inject constructor(
    private val http: LyricsHttpClientProvider,
    private val youtubeMusicProvider: LyricsProvider,
) {
    val all: List<MultiSourceLyricsProvider> by lazy {
        listOf(
            BetterLyricsProvider(http),
            YouLyPlusProvider(http),
            LrcLibProvider(http),
            KuGouProvider(http),
            SimpMusicProvider(http),
            UnisonProvider(http),
            YouTubeMusicLyricsSource(youtubeMusicProvider),
            YouTubeSubtitlesProvider(http),
        )
    }
}

private fun buildCandidate(
    providerName: String,
    priorityOrder: Int,
    rawContent: String,
    songwriter: String? = null,
): LyricsProviderCandidate? {
    val parsed = LrcParser.parse(rawContent, source = "Source: $providerName", songwriter = songwriter)
    if (parsed.lines.isEmpty()) return null
    val quality = when {
        parsed.isWordSynced -> LyricsQualityTier.WORD_SYNCED
        parsed.isSynced -> LyricsQualityTier.LINE_SYNCED
        else -> LyricsQualityTier.PLAIN
    }
    return LyricsProviderCandidate(
        providerName = providerName,
        rawContent = rawContent,
        lyrics = parsed,
        quality = quality,
        priorityOrder = priorityOrder,
    )
}

private class BetterLyricsProvider(private val http: LyricsHttpClientProvider) : MultiSourceLyricsProvider {
    override val name = "BetterLyrics"
    override val priorityOrder = 0
    override val timeoutMs = 12_000L

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        val artist = track.artistNames.takeIf { it.isNotBlank() } ?: return null
        val resp = http.client.get("https://lyrics-api.boidu.dev/getLyrics") {
            parameter("s", track.title)
            parameter("a", artist)
            track.album?.title?.takeIf { it.isNotBlank() }?.let { parameter("al", it) }
            track.durationMs?.let { parameter("d", (it / 1000L).toInt()) }
        }
        if (!resp.status.isSuccess()) return null
        val body = resp.bodyAsText()
        val obj = runCatching { http.json.parseToJsonElement(body).jsonObject }.getOrNull()
        val ttml = obj?.get("ttml")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: body.takeIf { it.contains("<tt", ignoreCase = true) }
            ?: return null
        return buildCandidate(name, priorityOrder, ttml)
    }
}

private class YouLyPlusProvider(private val http: LyricsHttpClientProvider) : MultiSourceLyricsProvider {
    override val name = "YouLyPlus"
    override val priorityOrder = 1
    override val timeoutMs = 10_000L

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        val artist = track.artistNames.takeIf { it.isNotBlank() } ?: return null
        val resp = http.client.get("https://lyricsplus.prjktla.workers.dev/v2/lyrics/get") {
            parameter("title", track.title)
            parameter("artist", artist)
            track.album?.title?.takeIf { it.isNotBlank() }?.let { parameter("album", it) }
            track.durationMs?.let { parameter("duration", (it / 1000L).toInt()) }
        }
        if (!resp.status.isSuccess()) return null
        val root = runCatching { http.json.parseToJsonElement(resp.bodyAsText()).jsonObject }.getOrNull() ?: return null
        val lyricsArr = root["lyrics"]?.jsonArray ?: return null
        val lrcBuilder = StringBuilder()
        for (el in lyricsArr) {
            val lineObj = el as? JsonObject ?: continue
            val timeMs = lineObj["time"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: continue
            val text = lineObj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val syllabus = lineObj["syllabus"] as? JsonArray
            if (syllabus != null && syllabus.isNotEmpty()) {
                lrcBuilder.append(formatLrcBracket(timeMs))
                for (wEl in syllabus) {
                    val wObj = wEl as? JsonObject ?: continue
                    val wTime = wObj["time"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: timeMs
                    val wDur = wObj["duration"]?.jsonPrimitive?.doubleOrNull?.toLong()
                    val wText = wObj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (wText.isNotEmpty()) {
                        lrcBuilder.append(formatEnhancedWordTag(wTime, wDur)).append(wText)
                    }
                }
                lrcBuilder.append('\n')
            } else if (text.isNotEmpty()) {
                lrcBuilder.append(formatLrcBracket(timeMs)).append(text).append('\n')
            }
        }
        val raw = lrcBuilder.toString().trim()
        if (raw.isEmpty()) return null
        return buildCandidate(name, priorityOrder, raw)
    }
}

private class LrcLibProvider(private val http: LyricsHttpClientProvider) : MultiSourceLyricsProvider {
    override val name = "LRCLIB"
    override val priorityOrder = 2

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        val artist = track.artistNames.takeIf { it.isNotBlank() } ?: return null
        val durationSec = track.durationMs?.div(1000L)
        val exactResp = http.client.get("https://lrclib.net/api/get") {
            header("User-Agent", "Velvet/1.0.4 (https://github.com/ignitrondev)")
            parameter("track_name", track.title)
            parameter("artist_name", artist)
            track.album?.title?.takeIf { it.isNotBlank() }?.let { parameter("album_name", it) }
            durationSec?.let { parameter("duration", it) }
        }
        if (exactResp.status.isSuccess()) {
            val obj = runCatching { http.json.parseToJsonElement(exactResp.bodyAsText()).jsonObject }.getOrNull()
            val raw = obj?.get("syncedLyrics")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: obj?.get("plainLyrics")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (raw != null) return buildCandidate(name, priorityOrder, raw)
        }

        val searchResp = http.client.get("https://lrclib.net/api/search") {
            header("User-Agent", "Velvet/1.0.4 (https://github.com/ignitrondev)")
            parameter("track_name", track.title)
            parameter("artist_name", artist)
        }
        if (!searchResp.status.isSuccess()) return null
        val arr = runCatching { http.json.parseToJsonElement(searchResp.bodyAsText()).jsonArray }.getOrNull() ?: return null
        val best = arr
            .mapNotNull { it as? JsonObject }
            .filter {
                val dur = it["duration"]?.jsonPrimitive?.doubleOrNull?.toLong()
                durationSec == null || dur == null || abs(dur - durationSec) <= 8L
            }
            .sortedByDescending { !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
            .firstOrNull() ?: return null
        val raw = best["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: best["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        return buildCandidate(name, priorityOrder, raw)
    }
}

private class KuGouProvider(private val http: LyricsHttpClientProvider) : MultiSourceLyricsProvider {
    override val name = "KuGou"
    override val priorityOrder = 3

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        val keyword = listOf(track.artistNames, track.title).filter { it.isNotBlank() }.joinToString(" - ")
        val searchResp = http.client.get("https://lyrics.kugou.com/search") {
            parameter("ver", 1)
            parameter("man", "yes")
            parameter("client", "pc")
            parameter("keyword", keyword)
            track.durationMs?.let { parameter("duration", it) }
        }
        if (!searchResp.status.isSuccess()) return null
        val root = runCatching { http.json.parseToJsonElement(searchResp.bodyAsText()).jsonObject }.getOrNull() ?: return null
        val candidates = root["candidates"]?.jsonArray ?: return null
        val first = candidates.firstOrNull() as? JsonObject ?: return null
        val id = first["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val accessKey = first["accesskey"]?.jsonPrimitive?.contentOrNull ?: return null

        val dlResp = http.client.get("https://lyrics.kugou.com/download") {
            parameter("ver", 1)
            parameter("client", "pc")
            parameter("id", id)
            parameter("accesskey", accessKey)
            parameter("fmt", "lrc")
            parameter("charset", "utf8")
        }
        if (!dlResp.status.isSuccess()) return null
        val dlObj = runCatching { http.json.parseToJsonElement(dlResp.bodyAsText()).jsonObject }.getOrNull() ?: return null
        val encoded = dlObj["content"]?.jsonPrimitive?.contentOrNull ?: return null
        val decoded = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
        return buildCandidate(name, priorityOrder, decoded)
    }
}

private class SimpMusicProvider(private val http: LyricsHttpClientProvider) : MultiSourceLyricsProvider {
    override val name = "SimpMusic"
    override val priorityOrder = 4

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        if (track.id.isBlank()) return null
        val resp = http.client.get("https://api-lyrics.simpmusic.org/v1/${track.id}")
        if (!resp.status.isSuccess()) return null
        val root = runCatching { http.json.parseToJsonElement(resp.bodyAsText()).jsonObject }.getOrNull() ?: return null
        val dataArr = root["data"] as? JsonArray ?: return null
        val first = dataArr.firstOrNull() as? JsonObject ?: return null
        val raw = first["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: first["plainLyric"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        return buildCandidate(name, priorityOrder, raw)
    }
}

private class UnisonProvider(private val http: LyricsHttpClientProvider) : MultiSourceLyricsProvider {
    override val name = "Unison"
    override val priorityOrder = 5

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        val artist = track.artistNames.takeIf { it.isNotBlank() } ?: return null
        val resp = http.client.get("https://unison-lyrics.vercel.app/api/lyrics") {
            parameter("title", track.title)
            parameter("artist", artist)
        }
        if (!resp.status.isSuccess()) return null
        val obj = runCatching { http.json.parseToJsonElement(resp.bodyAsText()).jsonObject }.getOrNull() ?: return null
        val raw = obj["synced"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: obj["lyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        return buildCandidate(name, priorityOrder, raw)
    }
}

private class YouTubeMusicLyricsSource(
    private val delegate: LyricsProvider,
) : MultiSourceLyricsProvider {
    override val name = "YouTube Music"
    override val priorityOrder = 6

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        val lyrics = runCatching { delegate.lyrics(track.id) }.getOrNull() ?: return null
        if (lyrics.lines.isEmpty()) return null
        val raw = lyrics.lines.joinToString("\n") { line ->
            val ts = line.startMs
            if (ts != null) "${formatLrcBracket(ts)}${line.text}" else line.text
        }
        val quality = when {
            lyrics.isWordSynced -> LyricsQualityTier.WORD_SYNCED
            lyrics.isSynced -> LyricsQualityTier.LINE_SYNCED
            else -> LyricsQualityTier.PLAIN
        }
        return LyricsProviderCandidate(
            providerName = name,
            rawContent = raw,
            lyrics = lyrics,
            quality = quality,
            priorityOrder = priorityOrder,
        )
    }
}

private class YouTubeSubtitlesProvider(private val http: LyricsHttpClientProvider) : MultiSourceLyricsProvider {
    override val name = "YouTube Subtitles"
    override val priorityOrder = 7

    override suspend fun fetch(track: MusicTrack): LyricsProviderCandidate? {
        if (track.id.isBlank()) return null
        val resp = http.client.get("https://www.youtube.com/api/timedtext") {
            parameter("v", track.id)
            parameter("lang", "en")
            parameter("fmt", "json3")
        }
        if (!resp.status.isSuccess()) return null
        val obj = runCatching { http.json.parseToJsonElement(resp.bodyAsText()).jsonObject }.getOrNull() ?: return null
        val events = obj["events"]?.jsonArray ?: return null
        val lrc = StringBuilder()
        for (ev in events) {
            val eObj = ev as? JsonObject ?: continue
            val startMs = eObj["tStartMs"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: continue
            val segs = eObj["segs"]?.jsonArray ?: continue
            val text = segs.mapNotNull { (it as? JsonObject)?.get("utf8")?.jsonPrimitive?.contentOrNull }
                .joinToString("")
                .replace('\n', ' ')
                .trim()
            if (text.isNotEmpty() && !text.startsWith("[")) {
                lrc.append(formatLrcBracket(startMs)).append(text).append('\n')
            }
        }
        val raw = lrc.toString().trim()
        if (raw.isEmpty()) return null
        return buildCandidate(name, priorityOrder, raw)
    }
}

private fun formatLrcBracket(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val min = safe / 60_000L
    val sec = (safe % 60_000L) / 1_000L
    val cs = (safe % 1_000L) / 10L
    return "[%02d:%02d.%02d]".format(min, sec, cs)
}

private fun formatEnhancedWordTag(ms: Long, durationMs: Long? = null): String {
    val safe = ms.coerceAtLeast(0L)
    val min = safe / 60_000L
    val sec = (safe % 60_000L) / 1_000L
    val cs = (safe % 1_000L) / 10L
    return if (durationMs != null && durationMs > 0L) {
        "<%02d:%02d.%02d|%d>".format(min, sec, cs, durationMs)
    } else {
        "<%02d:%02d.%02d>".format(min, sec, cs)
    }
}
