/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.provider.youtube

import com.ignitrondev.umangsattawan.domain.model.AlbumDetail
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.MusicArtist
import com.ignitrondev.umangsattawan.domain.model.MusicPlaylist
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.model.ArtistDetail
import com.ignitrondev.umangsattawan.domain.model.HomeFeed
import com.ignitrondev.umangsattawan.domain.model.ListeningHistory
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.LibraryCollection
import com.ignitrondev.umangsattawan.domain.model.Page
import com.ignitrondev.umangsattawan.domain.model.PlaylistDetail
import com.ignitrondev.umangsattawan.domain.model.SearchResults
import com.ignitrondev.umangsattawan.domain.repository.CatalogException
import com.ignitrondev.umangsattawan.domain.repository.ShareLinks
import com.ignitrondev.umangsattawan.provider.api.AccountLibraryProvider
import com.ignitrondev.umangsattawan.provider.api.AccountSessionProvider
import com.ignitrondev.umangsattawan.provider.api.CatalogProvider
import com.ignitrondev.umangsattawan.provider.api.LyricsProvider
import com.ignitrondev.umangsattawan.provider.api.ProviderAccount
import com.ignitrondev.umangsattawan.provider.api.ProviderSession
import com.ignitrondev.umangsattawan.provider.api.PlayableStream
import com.ignitrondev.umangsattawan.provider.api.StreamException
import com.ignitrondev.umangsattawan.provider.api.StreamProvider
import com.ignitrondev.umangsattawan.provider.youtube.parser.AlbumParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.ArtistParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.FeedParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.HistoryParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.LibraryCollectionParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.LikeStatusParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.MoodParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.LyricsParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.PlaylistParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.PremiumStreamParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.RelatedTracksParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.SOURCE_ID
import com.ignitrondev.umangsattawan.provider.youtube.parser.SearchParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.SearchSuggestionsParser
import com.ignitrondev.umangsattawan.provider.youtube.parser.UnexpectedResponseException
import com.ignitrondev.umangsattawan.provider.youtube.parser.arr
import com.ignitrondev.umangsattawan.provider.youtube.parser.largestThumbnail
import com.ignitrondev.umangsattawan.provider.youtube.parser.obj
import com.ignitrondev.umangsattawan.provider.youtube.parser.path
import com.ignitrondev.umangsattawan.provider.youtube.parser.text
import com.metrolist.innertubex.InnerTubeHttpException
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.bodyAsTextLimited
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.IOException

/**
 * YouTube Music through InnerTube (spec section 6.1): the catalog and streams work signed out;
 * the account library needs a session. One instance per process: it owns an HTTP client.
 */
class YouTubeMusicProvider internal constructor(
    private val session: InnerTubeSession,
) : CatalogProvider, StreamProvider, AccountSessionProvider, AccountLibraryProvider, LyricsProvider, ShareLinks, AutoCloseable {

    /**
     * @param attestation Mints BotGuard tokens for signed-out playback. Without it the catalog
     * still works, but YouTube refuses most anonymous streams.
     * @param logger Receives redacted diagnostics from the integration.
     */
    constructor(
        attestation: AttestationProvider? = null,
        logger: ProviderLogger? = null,
    ) : this(
        InnerTubeSession(
            attestation = attestation,
            logger = logger?.toInnerTubeLogger() ?: InnerTubeLogger.NONE,
        ),
    )

    override val sourceId: String = SOURCE_ID

    @Volatile
    private var isPremiumAccount: Boolean = false

    /**
     * Home = the real YouTube Music home feed (`FEmusic_home`), including its continuation token
     * for endless lazy scrolling. When signed in, YouTube returns the user's full personalized
     * account feed; when signed out (or if home has very few shelves), explore shelves supplement it.
     */
    override suspend fun home(mood: String?): HomeFeed = request("home") {
        if (mood != null) {
            val filtered = browse(HOME_BROWSE_ID, params = mood)
            val (sections, continuation) = FeedParser.parsePage(filtered)
            return@request HomeFeed(sections = sections, continuation = continuation)
        }
        val signedIn = session.innerTube.hasSapCookieAuth()
        if (signedIn) {
            val homePage = browseHomeWithRetry()
            val (homeSections, continuation) = FeedParser.parsePage(homePage)
            val moods = MoodParser.parse(homePage)
            if (homeSections.size >= 3) {
                return@request HomeFeed(sections = homeSections, moods = moods, continuation = continuation)
            }
            val extra = withTimeoutOrNull(EXPLORE_SUPPLEMENT_TIMEOUT_MS) {
                runCatching { FeedParser.parse(browse(EXPLORE_BROWSE_ID)) }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    emptyList()
                }
            }.orEmpty()
            return@request HomeFeed(
                sections = (homeSections + extra).distinctBy { it.title },
                moods = moods,
                continuation = continuation,
            )
        }
        coroutineScope {
            val explore = async { runCatching { FeedParser.parse(browse(EXPLORE_BROWSE_ID)) } }
            val homePage = browseHomeWithRetry()
            val (home, continuation) = FeedParser.parsePage(homePage)
            val exploreWaitMs = if (home.size >= 4) 500L else EXPLORE_SUPPLEMENT_TIMEOUT_MS
            val extra = withTimeoutOrNull(exploreWaitMs) {
                explore.await().getOrElse { error ->
                    if (error is CancellationException) throw error
                    emptyList()
                }
            }.orEmpty()
            explore.cancel()
            val cleaned = (home + extra)
                .distinctBy { it.title }
                .filterNot { section ->
                    val title = section.title.orEmpty()
                    title.contains("trending", ignoreCase = true) ||
                        title.contains("charts", ignoreCase = true) ||
                        title.contains("top music videos", ignoreCase = true)
                }
            HomeFeed(
                sections = cleaned,
                moods = MoodParser.parse(homePage),
                continuation = continuation,
            )
        }
    }

    /** Retries the initial home browse once if cold-start TLS/visitorData fails transiently. */
    private suspend fun browseHomeWithRetry(): JsonObject = try {
        browse(HOME_BROWSE_ID)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        runCatching { session.innerTube.fetchFreshVisitorData() }
        browse(HOME_BROWSE_ID)
    }

    /** Loads the next batch of home shelves lazily when scrolling down. */
    override suspend fun homeMore(continuation: String): HomeFeed = request("home more") {
        val page = session.innerTube.browse(MUSIC_CLIENT, browseId = null, continuation = continuation).toJson("home more")
        val (sections, nextToken) = FeedParser.parsePage(page)
        HomeFeed(sections = sections, continuation = nextToken)
    }

    /**
     * Fetches official YouTube Music Radio / Up-Next recommendations matching the currently playing
     * song's category, genre, and vibe. Tries `RDAMVM<trackId>` (YouTube Music song radio) first
     * and falls back to `RD<trackId>` (standard mix radio) if needed, filtering Shorts out.
     */
    override suspend fun relatedTracks(trackId: String): List<MusicTrack> = request("related tracks") {
        val primary = runCatching {
            val response = session.innerTube.next(
                MUSIC_CLIENT,
                videoId = trackId,
                playlistId = "RDAMVM$trackId",
            ).toJson("related tracks")
            RelatedTracksParser.parse(response).filterNot { it.id == trackId }
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            emptyList()
        }
        if (primary.size >= 3) return@request primary

        val fallback = runCatching {
            val response = session.innerTube.next(
                MUSIC_CLIENT,
                videoId = trackId,
                playlistId = "RD$trackId",
            ).toJson("related tracks fallback")
            RelatedTracksParser.parse(response).filterNot { it.id == trackId }
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            emptyList()
        }
        (primary + fallback).distinctBy { it.id }
    }

    /**
     * Searches YouTube Music with parallel unfiltered + Songs-filtered queries and query-token
     * relevance ranking so exact song matches always appear at the top and unrelated noise is filtered.
     */
    override suspend fun search(query: String): SearchResults = request("search") {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@request SearchResults(trimmed, null, emptyList(), emptyList(), emptyList(), emptyList())
        }
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }

        coroutineScope {
            val baseJob = async {
                SearchParser.parse(
                    trimmed,
                    session.innerTube.search(MUSIC_CLIENT, query = trimmed).toJson("search"),
                )
            }
            val songsJob = async {
                runCatching {
                    SearchParser.parse(
                        trimmed,
                        session.innerTube.search(MUSIC_CLIENT, query = trimmed, params = SEARCH_FILTER_SONGS).toJson("search songs"),
                    ).tracks
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    emptyList()
                }
            }
            val videosJob = async {
                if (wordCount >= 3) {
                    runCatching {
                        SearchParser.parse(
                            trimmed,
                            session.innerTube.search(MUSIC_CLIENT, query = trimmed, params = SEARCH_FILTER_VIDEOS).toJson("search videos"),
                        ).tracks
                    }.getOrElse { error ->
                        if (error is CancellationException) throw error
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }

            val base = baseJob.await()
            val songTracks = songsJob.await()
            val videoTracks = videosJob.await()
            val topTrack = base.topResult as? MusicTrack
            val merged = (listOfNotNull(topTrack) + songTracks + base.tracks + videoTracks)
                .distinctBy { it.id }

            val ranked = rankAndFilterSearchTracks(merged, trimmed)
            val bestTopResult = when {
                base.topResult is MusicTrack && ranked.isNotEmpty() -> ranked.first()
                else -> base.topResult
            }
            val topId = (bestTopResult as? MusicTrack)?.id
            base.copy(
                topResult = bestTopResult,
                tracks = ranked.filterNot { it.id == topId },
            )
        }
    }

    private fun rankAndFilterSearchTracks(tracks: List<MusicTrack>, rawQuery: String): List<MusicTrack> {
        if (tracks.isEmpty() || rawQuery.isBlank()) return tracks
        val normQuery = normalizeSearchText(rawQuery)
        val queryTokens = normQuery.split(" ").filter { it.isNotBlank() }
        if (queryTokens.isEmpty()) return tracks

        val scored = tracks.mapIndexed { originalIndex, track ->
            val normTitle = normalizeSearchText(track.title)
            val normArtists = normalizeSearchText(track.artistNames)
            val normAlbum = normalizeSearchText(track.album?.title.orEmpty())
            val combinedMeta = "$normTitle $normArtists $normAlbum"

            var score = 0
            if (normTitle == normQuery) score += 130
            if ("$normTitle $normArtists" == normQuery || "$normArtists $normTitle" == normQuery) score += 150
            if (normTitle.startsWith(normQuery)) score += 75
            else if (normQuery in normTitle) score += 48

            val titleMatches = queryTokens.count { token -> token in normTitle }
            val metaMatches = queryTokens.count { token -> token in combinedMeta }

            if (metaMatches == queryTokens.size) score += 55
            score += (titleMatches * 30) / queryTokens.size
            score += (metaMatches * 24) / queryTokens.size
            if (!track.isVideo) score += 12

            val positionBonus = (tracks.size - originalIndex).coerceIn(0, 14)
            Triple(track, score + positionBonus, metaMatches)
        }

        val hasStrongMatches = scored.count { it.third > 0 } >= 3
        val filtered = if (hasStrongMatches) {
            scored.filter { it.third > 0 }
        } else {
            scored
        }
        return filtered
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun normalizeSearchText(text: String): String =
        text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Live YouTube Music autocomplete suggestions (supports titles, artists, and partial lyrics). */
    override suspend fun searchSuggestions(query: String): List<String> = request("search suggestions") {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@request emptyList()
        val response = session.innerTube.getSearchSuggestions(MUSIC_CLIENT, input = trimmed).toJson("search suggestions")
        SearchSuggestionsParser.parse(response)
    }

    override suspend fun album(id: String): AlbumDetail = request("album") {
        AlbumParser.parse(id, browse(id))
    }

    override suspend fun artist(id: String): ArtistDetail = request("artist") {
        ArtistParser.parse(id, browse(id))
    }

    override suspend fun playlist(id: String): PlaylistDetail = request("playlist") {
        // Browse ids for playlists carry a "VL" prefix; plain playlist ids are accepted too.
        val browseId = if (id.startsWith("VL")) id else "VL$id"
        PlaylistParser.parse(browseId, browse(browseId))
    }

    /** The account's listening history, as YouTube Music records it for this account on any device. */
    override suspend fun history(): ListeningHistory = request("history") {
        HistoryParser.parse(accountBrowse("history", HISTORY_BROWSE_ID))
    }

    override suspend fun collection(collection: LibraryCollection, pageToken: String?): Page<CatalogItem> =
        request("library ${collection.name.lowercase()}") {
            val browseId = when (collection) {
                LibraryCollection.PLAYLISTS -> PLAYLISTS_BROWSE_ID
                LibraryCollection.ALBUMS -> SAVED_ALBUMS_BROWSE_ID
                LibraryCollection.ARTISTS -> SUBSCRIBED_ARTISTS_BROWSE_ID
            }
            LibraryCollectionParser.parse(accountBrowse("library", browseId, continuation = pageToken), collection)
        }

    override suspend fun isTrackLiked(trackId: String): Boolean = request("like status") {
        requireSession("like status")
        val response = rejectedSessionAware("like status") { session.innerTube.next(MUSIC_CLIENT, videoId = trackId) }
        LikeStatusParser.isLiked(trackId, response.toJson("like status"))
    }

    override suspend fun setTrackLiked(trackId: String, liked: Boolean) = request("like") {
        requireSession("like")
        val response = rejectedSessionAware("like") {
            if (liked) session.innerTube.likeVideo(MUSIC_CLIENT, trackId) else session.innerTube.unlikeVideo(MUSIC_CLIENT, trackId)
        }
        response.requireSuccess("like")
    }

    override suspend fun setAlbumSaved(libraryPlaylistId: String, saved: Boolean) = request("save album") {
        requireSession("save album")
        // YouTube Music saves an album by liking the album's playlist.
        val response = rejectedSessionAware("save album") {
            if (saved) {
                session.innerTube.likePlaylist(MUSIC_CLIENT, libraryPlaylistId)
            } else {
                session.innerTube.unlikePlaylist(MUSIC_CLIENT, libraryPlaylistId)
            }
        }
        response.requireSuccess("save album")
    }

    private fun requireSession(operation: String) {
        if (!session.innerTube.hasSapCookieAuth()) {
            throw CatalogException(CatalogException.Reason.SignInRequired, "$operation: signed out")
        }
    }

    /** Runs an account call; a rejected session (401 or 403) becomes [CatalogException.Reason.SignInRequired]. */
    private suspend fun rejectedSessionAware(operation: String, call: suspend () -> HttpResponse): HttpResponse {
        val response = try {
            call()
        } catch (error: InnerTubeHttpException) {
            if (error.status.value in SESSION_REJECTED) {
                throw CatalogException(CatalogException.Reason.SignInRequired, "$operation: HTTP ${error.status.value}", error)
            }
            throw error
        }
        if (response.status.value in SESSION_REJECTED) {
            throw CatalogException(CatalogException.Reason.SignInRequired, "$operation: HTTP ${response.status.value}")
        }
        return response
    }

    private fun HttpResponse.requireSuccess(operation: String) {
        if (status.value !in 200..299) {
            throw CatalogException(CatalogException.Reason.Network, "$operation: HTTP ${status.value}")
        }
    }

    /**
     * Browses a page that belongs to the account. Refuses early when signed out, so no request is
     * sent without a session; a rejected session (401 or 403, as a response or an exception) is
     * reported as [CatalogException.Reason.SignInRequired].
     */
    private suspend fun accountBrowse(operation: String, browseId: String, continuation: String? = null): JsonObject {
        requireSession(operation)
        val response = rejectedSessionAware(operation) {
            // A continuation names the page by itself; the browse ID is only for the first page.
            if (continuation == null) {
                session.innerTube.browse(MUSIC_CLIENT, browseId = browseId)
            } else {
                session.innerTube.browse(MUSIC_CLIENT, browseId = null, continuation = continuation)
            }
        }
        return response.toJson(operation)
    }

    /**
     * Lyrics, timed when the source has timing. The lyrics page ID comes from the track's `next`
     * response. The iOS music client returns timed lines (`timedLyricsModel`); when it fails, the
     * web client still gives the plain text.
     */
    override suspend fun lyrics(trackId: String): Lyrics? = request("lyrics") {
        val next = session.innerTube.next(MUSIC_CLIENT, videoId = trackId).toJson("lyrics")
        val lyricsId = LyricsParser.lyricsBrowseId(next) ?: return@request null
        val timed = try {
            LyricsParser.parse(session.innerTube.browse(TIMED_LYRICS_CLIENT, browseId = lyricsId).toJson("lyrics"))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }
        timed ?: LyricsParser.parse(browse(lyricsId))
    }

    /**
     * Resolves a direct audio URL for [trackId] off the main thread. SABR and HLS are disabled so
     * playback streams fast, plain audio URLs in byte-range chunks when required, automatically
     * unlocking 256kbps+ audio for signed-in YouTube Premium accounts.
     */
    override suspend fun resolveStream(trackId: String): PlayableStream = withContext(Dispatchers.IO) {
        try {
            val hints = ContentHints().withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true)
            val stream = session.extractor.extract(
                videoId = trackId,
                hints = hints,
                excludedClients = emptySet(),
                audioQuality = AudioQuality.HIGH,
                clientPlaybackNonce = generateClientPlaybackNonce(),
            ) ?: throw StreamException(StreamException.Reason.NoStream, "no playable stream")

            val boundedChunkSize = stream.rangeChunkSizeBytes.takeIf { stream.requireBoundedRange || stream.useRangeChunks }
            var finalAudioUrl = stream.audioUrl
            var finalHeaders = stream.headers
            var finalMimeType = stream.mimeType
            var finalContentLength = stream.contentLengthBytes
            var finalLoudnessDb = stream.loudnessDb
            var finalBitrateBps = stream.bitrate?.takeIf { it > 0 }
            var finalIsPremiumQuality = (finalBitrateBps ?: 0) >= PremiumStreamParser.PREMIUM_BITRATE_THRESHOLD_BPS

            // When signed into a YouTube Premium account and the primary extractor selected a
            // standard <=160kbps stream (e.g., via an unauthenticated VR client), automatically
            // probe authenticated music clients to unlock 256kbps+ (itag 774 Opus / itag 141 AAC).
            if (session.innerTube.hasSapCookieAuth() && isPremiumAccount && !finalIsPremiumQuality) {
                val premiumAudio = resolvePremiumHighBitrateAudio(trackId)
                if (premiumAudio != null) {
                    finalAudioUrl = premiumAudio.url
                    finalHeaders = premiumAudio.headers
                    finalMimeType = premiumAudio.mimeType
                    finalContentLength = premiumAudio.contentLengthBytes ?: finalContentLength
                    finalLoudnessDb = premiumAudio.loudnessDb ?: finalLoudnessDb
                    finalBitrateBps = premiumAudio.bitrateBps
                    finalIsPremiumQuality = true
                }
            }
            if (finalIsPremiumQuality) {
                isPremiumAccount = true
            }

            PlayableStream(
                trackId = trackId,
                url = finalAudioUrl,
                headers = finalHeaders,
                mimeType = finalMimeType,
                contentLengthBytes = finalContentLength,
                chunkSizeBytes = boundedChunkSize,
                expiresAtMs = stream.expiresAt?.toEpochMilliseconds(),
                loudnessDb = finalLoudnessDb,
                bitrateBps = finalBitrateBps,
                isPremiumQuality = finalIsPremiumQuality,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: StreamException) {
            throw error
        } catch (error: StreamResolveException) {
            val reason = when (error.reason) {
                StreamResolveException.Reason.NETWORK -> StreamException.Reason.Network
                StreamResolveException.Reason.UNAVAILABLE,
                StreamResolveException.Reason.AGE_RESTRICTED,
                StreamResolveException.Reason.EXPLICIT_UNSUPPORTED,
                StreamResolveException.Reason.NO_MUSIC_VIDEO,
                -> StreamException.Reason.Unavailable
                // Signed out, "no playable stream" means YouTube refused anonymous playback
                // (LOGIN_REQUIRED for every client): signing in is the fix (spec 12.1).
                else -> if (session.innerTube.hasSapCookieAuth()) StreamException.Reason.NoStream else StreamException.Reason.Blocked
            }
            throw StreamException(reason, "stream: ${error.reason}", error)
        } catch (error: IOException) {
            throw StreamException(StreamException.Reason.Network, "stream: network", error)
        }
    }

    private suspend fun resolvePremiumHighBitrateAudio(trackId: String): PremiumStreamParser.HighBitrateAudio? {
        val authClients = listOf(
            YouTubeClient.IOS_MUSIC,
            YouTubeClient.ANDROID,
            YouTubeClient.IOS,
            YouTubeClient.WEB_REMIX,
        )
        for (client in authClients) {
            val found = withTimeoutOrNull(PREMIUM_STREAM_PROBE_TIMEOUT_MS) {
                runCatching {
                    val response = session.innerTube.player(client = client, videoId = trackId)
                    val json = response.toJson("premium audio")
                    val headers = mapOf("User-Agent" to client.userAgent)
                    PremiumStreamParser.parseHighBitrateAudio(json, headers)
                }.getOrNull()
            }
            if (found != null) return found
        }
        return null
    }

    /** Warms up InnerTube HTTP + visitorData off the main thread after startup settles. */
    suspend fun warmUpSession() = withContext(Dispatchers.IO) {
        runCatching { session.innerTube.fetchFreshVisitorData() }
    }

    override suspend fun applySession(session: ProviderSession?) {
        val innerTube = this.session.innerTube
        if (session == null) {
            isPremiumAccount = false
            innerTube.replaceSession(cookie = null, visitorData = null, dataSyncId = null, authUser = "0", useLoginForBrowse = false)
        } else {
            innerTube.replaceSession(
                cookie = session.cookie,
                visitorData = session.visitorData,
                // InnerTube expects only the account part of the data sync id ("<account>||").
                dataSyncId = session.dataSyncId?.substringBefore("||")?.ifBlank { null },
                authUser = session.authUser,
                useLoginForBrowse = true,
            )
        }
    }

    /**
     * Reads the active account and YouTube Premium subscription status from `accountMenu`
     * (falling back to `browse(SPunlimited)` when `accountMenu` is ambiguous).
     */
    override suspend fun currentAccount(): ProviderAccount? {
        if (!session.innerTube.hasSapCookieAuth()) {
            isPremiumAccount = false
            return null
        }
        return try {
            withContext(Dispatchers.Default) {
                val root = session.innerTube.accountMenu(MUSIC_CLIENT).toJson("account")
                val header = (root.arr("actions")?.firstOrNull() as? JsonObject)
                    .path("openPopupAction", "popup", "multiPageMenuRenderer", "header", "activeAccountHeaderRenderer")
                val name = header.obj("accountName").text() ?: return@withContext null

                val menuPremium = PremiumStreamParser.parsePremiumStatus(root)
                val resolvedPremium = menuPremium ?: withTimeoutOrNull(PREMIUM_CHECK_TIMEOUT_MS) {
                    runCatching {
                        val memberships = session.innerTube.browse(MUSIC_CLIENT, browseId = MEMBERSHIPS_BROWSE_ID)
                            .toJson("memberships")
                        PremiumStreamParser.parseMembershipsBrowse(memberships)
                    }.getOrDefault(false)
                } ?: false
                isPremiumAccount = resolvedPremium

                ProviderAccount(
                    name = name,
                    handle = header.obj("channelHandle").text(),
                    avatarUrl = header.obj("accountPhoto").largestThumbnail(),
                    isPremium = resolvedPremium,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }
    }

    /** music.youtube.com links, which open in the YouTube Music app or website. */
    override fun link(item: CatalogItem): String? = shareLink(item)

    override fun close() = session.close()

    private suspend fun browse(browseId: String, params: String? = null): JsonObject =
        session.innerTube.browse(MUSIC_CLIENT, browseId = browseId, params = params).toJson("browse")

    private suspend fun HttpResponse.toJson(operation: String): JsonObject {
        when (status.value) {
            in 200..299 -> Unit
            400, 404 -> throw CatalogException(CatalogException.Reason.NotFound, "$operation: HTTP ${status.value}")
            else -> throw CatalogException(CatalogException.Reason.Network, "$operation: HTTP ${status.value}")
        }
        return InnerTubeSession.json.parseToJsonElement(bodyAsTextLimited(InnerTubeSession.MAX_RESPONSE_BYTES)).jsonObject
    }

    /** Runs a catalog call and reports every failure as a [CatalogException] with a reason. */
    private suspend fun <T> request(operation: String, block: suspend () -> T): T =
        try {
            // Responses are large JSON documents: parse them off the caller's (often main) thread.
            withContext(Dispatchers.Default) { block() }
        } catch (error: CancellationException) {
            throw error
        } catch (error: CatalogException) {
            throw error
        } catch (error: InnerTubeHttpException) {
            val reason = if (error.status.value in listOf(400, 404)) CatalogException.Reason.NotFound else CatalogException.Reason.Network
            throw CatalogException(reason, "$operation failed (HTTP ${error.status.value})", error)
        } catch (error: IOException) {
            throw CatalogException(CatalogException.Reason.Network, "$operation failed: network", error)
        } catch (error: UnexpectedResponseException) {
            throw CatalogException(CatalogException.Reason.UnexpectedResponse, "$operation: ${error.message}", error)
        } catch (error: SerializationException) {
            throw CatalogException(CatalogException.Reason.UnexpectedResponse, "$operation: malformed response", error)
        } catch (error: IllegalArgumentException) {
            throw CatalogException(CatalogException.Reason.UnexpectedResponse, "$operation: malformed response", error)
        }

    private companion object {
        val MUSIC_CLIENT = YouTubeClient.WEB_REMIX
        val TIMED_LYRICS_CLIENT = YouTubeClient.IOS_MUSIC
        const val HOME_BROWSE_ID = "FEmusic_home"
        const val EXPLORE_BROWSE_ID = "FEmusic_explore"
        const val HISTORY_BROWSE_ID = "FEmusic_history"
        const val SAVED_ALBUMS_BROWSE_ID = "FEmusic_liked_albums"
        const val PLAYLISTS_BROWSE_ID = "FEmusic_liked_playlists"
        const val SUBSCRIBED_ARTISTS_BROWSE_ID = "FEmusic_library_corpus_artists"
        const val MEMBERSHIPS_BROWSE_ID = "SPunlimited"
        const val SEARCH_FILTER_SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        const val SEARCH_FILTER_VIDEOS = "EgWKAQIQAWoKEAkQBRAKEAMQBA%3D%3D"
        const val EXPLORE_SUPPLEMENT_TIMEOUT_MS = 2_000L
        const val PREMIUM_CHECK_TIMEOUT_MS = 3_500L
        const val PREMIUM_STREAM_PROBE_TIMEOUT_MS = 2_500L
        val SESSION_REJECTED = setOf(401, 403)
    }
}

/** The public YouTube Music link for [item], or null when it is not from YouTube Music. */
internal fun shareLink(item: CatalogItem): String? {
    if (item.sourceId != SOURCE_ID || item.id.isBlank()) return null
    val base = "https://music.youtube.com"
    return when (item) {
        is MusicTrack -> "$base/watch?v=${item.id}"
        is MusicPlaylist -> "$base/playlist?list=${item.id.removePrefix("VL")}"
        is MusicArtist -> "$base/channel/${item.id}"
        else -> "$base/browse/${item.id}"
    }
}
