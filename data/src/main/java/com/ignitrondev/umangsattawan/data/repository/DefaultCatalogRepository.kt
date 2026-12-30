/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import android.content.Context
import com.ignitrondev.umangsattawan.domain.model.AlbumDetail
import com.ignitrondev.umangsattawan.domain.model.AlbumRef
import com.ignitrondev.umangsattawan.domain.model.ArtistDetail
import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.CatalogSection
import com.ignitrondev.umangsattawan.domain.model.HomeFeed
import com.ignitrondev.umangsattawan.domain.model.Mood
import com.ignitrondev.umangsattawan.domain.model.MusicAlbum
import com.ignitrondev.umangsattawan.domain.model.MusicArtist
import com.ignitrondev.umangsattawan.domain.model.MusicPlaylist
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.PlaylistDetail
import com.ignitrondev.umangsattawan.domain.model.SearchResults
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import com.ignitrondev.umangsattawan.data.search.VelvetSearchEngine
import com.ignitrondev.umangsattawan.provider.api.CatalogProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Catalog backed by the music provider. Keeps the home feed in memory and persists a tiny
 * JSON snapshot in cacheDir so cold starts render Home immediately while refreshing silently.
 */
@Singleton
class DefaultCatalogRepository internal constructor(
    private val provider: CatalogProvider,
    private val clock: () -> Long,
    private val snapshotFile: File? = null,
    private val searchEngine: VelvetSearchEngine? = null,
) : CatalogRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        provider: CatalogProvider,
        searchEngine: VelvetSearchEngine,
    ) : this(
        provider = provider,
        clock = System::currentTimeMillis,
        snapshotFile = File(context.cacheDir, SNAPSHOT_FILE_NAME),
        searchEngine = searchEngine,
    )

    private val homeLock = Mutex()
    private var cachedHome: HomeFeed? = null
    private var cachedHomeAtMs = 0L

    override suspend fun cachedHome(): HomeFeed? {
        cachedHome?.let { return it }
        val file = snapshotFile ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists() || file.length() <= 0L || file.length() > MAX_SNAPSHOT_BYTES) return@runCatching null
                decodeHomeFeed(JSONObject(file.readText()))
            }.getOrNull()
        }
    }

    override suspend fun home(mood: String?): HomeFeed {
        if (mood != null) return provider.home(mood)
        return unfilteredHome()
    }

    private suspend fun unfilteredHome(): HomeFeed = homeLock.withLock {
        val cached = cachedHome
        if (cached != null && clock() - cachedHomeAtMs < HOME_TTL_MS) return cached
        provider.home().also { fresh ->
            cachedHome = fresh
            cachedHomeAtMs = clock()
            persistSnapshot(fresh)
        }
    }

    override suspend fun refreshHome(mood: String?): HomeFeed {
        if (mood != null) return provider.home(mood)
        homeLock.withLock { cachedHome = null }
        return unfilteredHome()
    }

    override suspend fun homeMore(continuation: String): HomeFeed = provider.homeMore(continuation)

    override suspend fun relatedTracks(trackId: String): List<MusicTrack> = provider.relatedTracks(trackId)

    override suspend fun search(query: String): SearchResults =
        searchEngine?.search(query) ?: provider.search(query)

    override suspend fun searchSuggestions(query: String): List<String> =
        searchEngine?.suggestions(query) ?: provider.searchSuggestions(query)

    override suspend fun album(id: String): AlbumDetail = provider.album(id)

    override suspend fun artist(id: String): ArtistDetail = provider.artist(id)

    override suspend fun playlist(id: String): PlaylistDetail = provider.playlist(id)

    private suspend fun persistSnapshot(feed: HomeFeed) {
        val file = snapshotFile ?: return
        if (feed.sections.isEmpty()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = encodeHomeFeed(feed).toString()
                if (payload.length <= MAX_SNAPSHOT_BYTES) {
                    val tmp = File(file.parentFile, "$SNAPSHOT_FILE_NAME.tmp")
                    tmp.writeText(payload)
                    if (!tmp.renameTo(file)) {
                        file.writeText(payload)
                        tmp.delete()
                    }
                }
            }
        }
    }

    private companion object {
        const val HOME_TTL_MS = 10 * 60 * 1000L
        const val SNAPSHOT_FILE_NAME = "velvet_home_snapshot.json"
        const val MAX_SNAPSHOT_BYTES = 256 * 1024
        const val MAX_CACHED_SECTIONS = 8
        const val MAX_CACHED_ITEMS_PER_SECTION = 12
    }

    private fun encodeHomeFeed(feed: HomeFeed): JSONObject = JSONObject().apply {
        put("moods", JSONArray().apply {
            feed.moods.forEach { mood ->
                put(JSONObject().put("id", mood.id).put("label", mood.label))
            }
        })
        put("sections", JSONArray().apply {
            feed.sections.take(MAX_CACHED_SECTIONS).forEach { section ->
                put(JSONObject().apply {
                    put("title", section.title ?: JSONObject.NULL)
                    put("items", JSONArray().apply {
                        section.items.take(MAX_CACHED_ITEMS_PER_SECTION).forEach { item ->
                            put(encodeItem(item))
                        }
                    })
                })
            }
        })
    }

    private fun encodeItem(item: CatalogItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("src", item.sourceId)
        when (item) {
            is MusicTrack -> {
                put("t", "tr")
                put("title", item.title)
                put("artists", encodeArtists(item.artists))
                item.album?.let { put("album", JSONObject().put("id", it.id ?: JSONObject.NULL).put("title", it.title)) }
                item.durationMs?.let { put("dur", it) }
                item.artworkUri?.let { put("art", it) }
                if (item.isVideo) put("vid", true)
                if (item.isExplicit) put("exp", true)
            }
            is MusicAlbum -> {
                put("t", "al")
                put("title", item.title)
                put("artists", encodeArtists(item.artists))
                item.year?.let { put("yr", it) }
                item.artworkUri?.let { put("art", it) }
                if (item.isExplicit) put("exp", true)
            }
            is MusicArtist -> {
                put("t", "ar")
                put("name", item.name)
                item.artworkUri?.let { put("art", it) }
                item.subtitle?.let { put("sub", it) }
            }
            is MusicPlaylist -> {
                put("t", "pl")
                put("title", item.title)
                item.author?.let { put("auth", it) }
                item.artworkUri?.let { put("art", it) }
                item.subtitle?.let { put("sub", it) }
            }
        }
    }

    private fun encodeArtists(artists: List<ArtistRef>): JSONArray = JSONArray().apply {
        artists.forEach { ref ->
            put(JSONObject().put("id", ref.id ?: JSONObject.NULL).put("name", ref.name))
        }
    }

    private fun decodeHomeFeed(root: JSONObject): HomeFeed {
        val moodsJson = root.optJSONArray("moods")
        val moods = buildList {
            if (moodsJson != null) {
                for (i in 0 until moodsJson.length()) {
                    val obj = moodsJson.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val label = obj.optString("label")
                    if (id.isNotBlank() && label.isNotBlank()) add(Mood(id, label))
                }
            }
        }
        val sectionsJson = root.optJSONArray("sections")
        val sections = buildList {
            if (sectionsJson != null) {
                for (i in 0 until sectionsJson.length()) {
                    val obj = sectionsJson.optJSONObject(i) ?: continue
                    val title = obj.optNullableString("title")
                    val itemsJson = obj.optJSONArray("items") ?: continue
                    val items = buildList {
                        for (j in 0 until itemsJson.length()) {
                            val itemObj = itemsJson.optJSONObject(j) ?: continue
                            decodeItem(itemObj)?.let(::add)
                        }
                    }
                    if (items.isNotEmpty()) add(CatalogSection(title = title, items = items))
                }
            }
        }
        return HomeFeed(sections = sections, moods = moods, continuation = null)
    }

    private fun decodeItem(obj: JSONObject): CatalogItem? {
        val id = obj.optString("id")
        val src = obj.optString("src")
        if (id.isBlank() || src.isBlank()) return null
        return when (obj.optString("t")) {
            "tr" -> MusicTrack(
                id = id,
                sourceId = src,
                title = obj.optString("title"),
                artists = decodeArtists(obj.optJSONArray("artists")),
                album = obj.optJSONObject("album")?.let {
                    AlbumRef(id = it.optNullableString("id"), title = it.optString("title"))
                },
                durationMs = if (obj.has("dur")) obj.optLong("dur") else null,
                artworkUri = obj.optNullableString("art"),
                isVideo = obj.optBoolean("vid", false),
                isExplicit = obj.optBoolean("exp", false),
            )
            "al" -> MusicAlbum(
                id = id,
                sourceId = src,
                title = obj.optString("title"),
                artists = decodeArtists(obj.optJSONArray("artists")),
                year = obj.optNullableString("yr"),
                artworkUri = obj.optNullableString("art"),
                isExplicit = obj.optBoolean("exp", false),
            )
            "ar" -> MusicArtist(
                id = id,
                sourceId = src,
                name = obj.optString("name"),
                artworkUri = obj.optNullableString("art"),
                subtitle = obj.optNullableString("sub"),
            )
            "pl" -> MusicPlaylist(
                id = id,
                sourceId = src,
                title = obj.optString("title"),
                author = obj.optNullableString("auth"),
                artworkUri = obj.optNullableString("art"),
                subtitle = obj.optNullableString("sub"),
            )
            else -> null
        }
    }

    private fun decodeArtists(arr: JSONArray?): List<ArtistRef> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(ArtistRef(id = obj.optNullableString("id"), name = obj.optString("name")))
            }
        }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
}
