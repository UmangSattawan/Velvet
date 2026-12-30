/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.ignitrondev.umangsattawan.domain.auth.AuthRepository
import com.ignitrondev.umangsattawan.domain.auth.AuthState
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import com.ignitrondev.umangsattawan.domain.repository.LibraryRepository
import com.ignitrondev.umangsattawan.domain.repository.LyricsRepository
import com.ignitrondev.umangsattawan.domain.repository.PlaybackSnapshotRepository
import com.ignitrondev.umangsattawan.domain.repository.RecommendationRepository
import com.ignitrondev.umangsattawan.domain.repository.TrackLikeSync
import com.ignitrondev.umangsattawan.provider.api.StreamException
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Owns ExoPlayer and MediaSession for Velvet.
 * - Official Jetpack Media3 MediaSessionService + FOREGROUND_SERVICE_MEDIA_PLAYBACK for
 *   OriginOS Dynamic Island, status bar pill, Android System Media Controls, and lockscreen.
 * - Shows a Spotify-style Heart (Like / Unlike) button in the notification & Control Center
 *   whenever the user is signed in to their account.
 * - Completely clears the player, MediaSession, and notification when swiped away from Recents
 *   (`onTaskRemoved`), while continuing seamlessly in background when minimized.
 * - Runs YouTube Music Radio auto-queuing matching the active track's category & vibe.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject lateinit var resolver: StreamResolver
    @Inject lateinit var errors: PlaybackErrors
    @Inject lateinit var ui: PlaybackUi
    @Inject lateinit var snapshots: PlaybackSnapshotRepository
    @Inject lateinit var catalog: CatalogRepository
    @Inject lateinit var recommendations: RecommendationRepository
    @Inject lateinit var lyricsRepository: LyricsRepository
    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var libraryRepository: LibraryRepository

    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var persistence: QueuePersistence? = null
    private var retriedTrackId: String? = null
    private var lastRadioSeedTrackId: String? = null
    private var radioJob: Job? = null
    private var relatedGraphJob: Job? = null
    private var likeStatusJob: Job? = null
    private var likeToggleJob: Job? = null
    private var authObserveJob: Job? = null
    private var likeSyncJob: Job? = null
    private var activeTrackForTelemetry: MusicTrack? = null
    private var activeTrackPlayStartedAtMs: Long = 0L
    private var accumulatedPlayTimeMs: Long = 0L

    private var needsRestoreAfterTaskRemoved: Boolean = false
    private var isSignedIn: Boolean = false
    private var currentLikeTrackId: String? = null
    private var currentIsLiked: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackNotificationChannel()
        val defaultProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.playback_notification_channel)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_velvet_notification)
            }
        setMediaNotificationProvider(VelvetMediaNotificationProvider(defaultProvider))

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(streamDataSourceFactory()))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(PlayerEvents(player))
        persistence = QueuePersistence(player, snapshots).also {
            player.addListener(it)
            it.restore()
        }
        session = MediaSession.Builder(this, player)
            .setId("velvet_media_session")
            .setCallback(SessionCallback())
            .setSessionActivity(ui.sessionActivity())
            .setBitmapLoader(VelvetBitmapLoader(scope))
            .build()

        startObservers()
    }

    private fun startObservers() {
        if (authObserveJob?.isActive != true) {
            authObserveJob = scope.launch {
                authRepository.state.collectLatest { state ->
                    val signedIn = state is AuthState.SignedIn
                    isSignedIn = signedIn
                    if (!signedIn) {
                        likeStatusJob?.cancel()
                        likeToggleJob?.cancel()
                        currentIsLiked = null
                        TrackLikeSync.clear()
                        updateNotificationLikeButton()
                    } else {
                        refreshLikeStatusForCurrentTrack()
                    }
                }
            }
        }
        if (likeSyncJob?.isActive != true) {
            likeSyncJob = scope.launch {
                TrackLikeSync.states.collectLatest { map ->
                    if (!isSignedIn) return@collectLatest
                    val trackId = currentLikeTrackId ?: session?.player?.currentMediaItem?.mediaId ?: return@collectLatest
                    val synced = map[trackId] ?: return@collectLatest
                    if (currentIsLiked != synced || currentLikeTrackId != trackId) {
                        currentLikeTrackId = trackId
                        currentIsLiked = synced
                        updateNotificationLikeButton()
                    }
                }
            }
        }
    }

    private fun ensurePlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        // IMPORTANCE_DEFAULT with sound/vibration disabled stays 100% silent while allowing
        // OriginOS Dynamic Island (Origin Island), HyperOS, and Android 13+ SystemUI to display
        // the active media capsule and lockscreen mini-player reliably.
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.playback_notification_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            setSound(null, null)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        val activeSession = session ?: return null
        if (needsRestoreAfterTaskRemoved) {
            needsRestoreAfterTaskRemoved = false
            startObservers()
            val player = activeSession.player
            if (persistence == null) {
                persistence = QueuePersistence(player, snapshots).also {
                    player.addListener(it)
                    if (player.mediaItemCount == 0) {
                        it.restore()
                    }
                }
            } else if (player.mediaItemCount == 0) {
                persistence?.restore()
            }
        }
        return activeSession
    }

    /**
     * When the user swipes Velvet away from Recents (closes the minimized app completely):
     * 1. Save queue progress FIRST so reopening immediately or later restores the queue & history.
     * 2. Stop playback, clear media items, clear custom buttons, and dismiss the foreground
     *    notification immediately so SystemUI drops the media card cleanly.
     * 3. Keep `session` and `player` alive until `onDestroy()` so if the user reopens Velvet
     *    immediately inside the same process, `onGetSession()` returns a live controller and
     *    playback + queue restoration work immediately.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        flushPlayEventTelemetry()
        persistence?.flushBlocking()
        radioJob?.cancel()
        relatedGraphJob?.cancel()
        likeStatusJob?.cancel()
        likeToggleJob?.cancel()
        persistence?.release()
        persistence?.let { old -> session?.player?.removeListener(old) }
        persistence = null
        needsRestoreAfterTaskRemoved = true

        session?.let { activeSession ->
            runCatching {
                val player = activeSession.player
                player.playWhenReady = false
                player.pause()
                player.stop()
                player.clearMediaItems()
                activeSession.setCustomLayout(ImmutableList.of())
                onUpdateNotification(activeSession, /* startInForegroundRequired = */ false)
            }
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancelAll()
        }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        flushPlayEventTelemetry()
        radioJob?.cancel()
        relatedGraphJob?.cancel()
        likeStatusJob?.cancel()
        likeToggleJob?.cancel()
        authObserveJob?.cancel()
        likeSyncJob?.cancel()
        scope.cancel()
        // release() flushes active queue/progress, sets restored=false, and detaches the listener
        // BEFORE clearMediaItems() runs so teardown never wipes the saved queue in Room.
        persistence?.release()
        persistence?.let { old -> session?.player?.removeListener(old) }
        persistence = null
        session?.run {
            runCatching { player.clearMediaItems() }
            player.release()
            release()
        }
        session = null
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancelAll()
        }
        super.onDestroy()
    }

    private fun refreshLikeStatusForCurrentTrack() {
        val trackId = session?.player?.currentMediaItem?.mediaId
        currentLikeTrackId = trackId
        likeStatusJob?.cancel()
        if (!isSignedIn || trackId.isNullOrBlank()) {
            currentIsLiked = null
            updateNotificationLikeButton()
            return
        }
        // Show already-known synced state immediately, then confirm from the account in background.
        currentIsLiked = TrackLikeSync.get(trackId)
        updateNotificationLikeButton()
        likeStatusJob = scope.launch {
            val liked = withContext(Dispatchers.IO) {
                runCatching { libraryRepository.isTrackLiked(trackId) }.getOrNull()
            }
            if (currentLikeTrackId == trackId && isSignedIn && liked != null) {
                currentIsLiked = liked
                TrackLikeSync.set(trackId, liked)
                updateNotificationLikeButton()
            }
        }
    }

    private fun handleToggleLikeFromNotification() {
        if (!isSignedIn) return
        val trackId = currentLikeTrackId ?: session?.player?.currentMediaItem?.mediaId ?: return
        val previousLiked = currentIsLiked ?: TrackLikeSync.get(trackId) ?: return
        val targetLiked = !previousLiked
        currentLikeTrackId = trackId
        currentIsLiked = targetLiked
        TrackLikeSync.set(trackId, targetLiked)
        updateNotificationLikeButton()
        likeToggleJob?.cancel()
        likeToggleJob = scope.launch {
            val failed = withContext(Dispatchers.IO) {
                runCatching { libraryRepository.setTrackLiked(trackId, targetLiked) }.isFailure
            }
            if (failed && currentLikeTrackId == trackId && isSignedIn) {
                currentIsLiked = previousLiked
                TrackLikeSync.set(trackId, previousLiked)
                updateNotificationLikeButton()
            }
        }
    }

    private fun updateNotificationLikeButton() {
        val activeSession = session ?: return
        val liked = currentIsLiked
        val customLayout = if (isSignedIn && currentLikeTrackId != null && liked != null) {
            val iconRes = if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            val displayName = if (liked) "Remove like" else "Like"
            val iconType = if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
            val likeButton = CommandButton.Builder(iconType)
                .setCustomIconResId(iconRes)
                .setDisplayName(displayName)
                .setSessionCommand(TOGGLE_LIKE_COMMAND)
                .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
                .setEnabled(true)
                .build()
            ImmutableList.of(likeButton)
        } else {
            ImmutableList.of()
        }
        activeSession.setCustomLayout(customLayout)
    }

    private fun streamDataSourceFactory(): DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val chunked = DataSource.Factory { ChunkedDataSource(http.createDataSource()) }
        return ResolvingDataSource.Factory(chunked) { dataSpec -> resolve(dataSpec) }
    }

    private fun resolve(dataSpec: DataSpec): DataSpec {
        if (dataSpec.uri.scheme != MediaItems.SCHEME) return dataSpec
        val trackId = dataSpec.uri.lastPathSegment ?: throw IOException("no track id")
        val stream = try {
            resolver.resolveBlocking(trackId)
        } catch (error: StreamException) {
            throw IOException("stream unavailable", error)
        }
        return dataSpec.buildUpon()
            .setUri(stream.url.toUri())
            .setHttpRequestHeaders(dataSpec.httpRequestHeaders + stream.headers)
            .setCustomData(stream.chunkSizeBytes)
            .build()
    }

    /**
     * Invisibly fetches 15-20 similar tracks in the background when playing near the end of the queue.
     * Never preloads giant lists and keeps all network/parsing work strictly on Dispatchers.IO.
     */
    private fun maybeEnqueueAutoRadio(player: ExoPlayer) {
        if (!player.playWhenReady && !player.isPlaying) return
        if (player.mediaItemCount == 0 || player.repeatMode != Player.REPEAT_MODE_OFF) return
        val currentIndex = player.currentMediaItemIndex
        if (currentIndex == C.INDEX_UNSET) return
        val remaining = player.mediaItemCount - 1 - currentIndex
        if (remaining > AUTO_RADIO_THRESHOLD) return

        val seedId = player.currentMediaItem?.mediaId ?: return
        // If user just tapped a fresh single track, always fetch a fresh category-matched radio queue
        if (player.mediaItemCount > 1 && seedId == lastRadioSeedTrackId) return
        lastRadioSeedTrackId = seedId

        val existingIds = HashSet<String>(player.mediaItemCount)
        for (i in 0 until player.mediaItemCount) {
            existingIds.add(player.getMediaItemAt(i).mediaId)
        }

        radioJob?.cancel()
        radioJob = scope.launch {
            val seedTrack = player.currentMediaItem?.let(MediaItems::toTrack)
            val related = withContext(Dispatchers.IO) {
                val raw = runCatching { catalog.relatedTracks(seedId) }.getOrDefault(emptyList())
                val filtered = runCatching {
                    recommendations.filterCatalogItems(raw).filterIsInstance<MusicTrack>()
                }.getOrDefault(raw)
                if (filtered.isNotEmpty()) filtered
                else if (seedTrack != null) {
                    runCatching {
                        recommendations.buildLocalMixQueue(listOf(seedTrack), existingIds)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            val fresh = related
                .asSequence()
                .filter { it.id.isNotBlank() && it.id !in existingIds }
                .distinctBy { it.id }
                .take(AUTO_RADIO_BATCH_SIZE)
                .toList()
            if (fresh.isEmpty()) return@launch
            if (player.currentMediaItem?.mediaId != seedId && player.mediaItemCount - 1 - player.currentMediaItemIndex > AUTO_RADIO_THRESHOLD) {
                return@launch
            }
            val newItems = fresh.map(MediaItems::toMediaItem)
            player.addMediaItems(newItems)
            val nextIdx = player.nextMediaItemIndex
            if (nextIdx != C.INDEX_UNSET) {
                val nextId = player.getMediaItemAt(nextIdx).mediaId
                launch(Dispatchers.IO) { resolver.prefetch(nextId) }
            }
            preloadUpcomingLyrics(player)
        }
    }

    private fun flushPlayEventTelemetry() {
        val track = activeTrackForTelemetry ?: return
        if (activeTrackPlayStartedAtMs > 0L) {
            accumulatedPlayTimeMs += (System.currentTimeMillis() - activeTrackPlayStartedAtMs).coerceAtLeast(0L)
            activeTrackPlayStartedAtMs = 0L
        }
        val recordedMs = accumulatedPlayTimeMs
        accumulatedPlayTimeMs = 0L
        if (recordedMs >= MIN_PLAY_EVENT_MS) {
            scope.launch(Dispatchers.IO) {
                runCatching { recommendations.recordPlayEvent(track, recordedMs) }
            }
        }
    }

    private fun preloadUpcomingLyrics(player: ExoPlayer) {
        val currentIdx = player.currentMediaItemIndex
        if (currentIdx == C.INDEX_UNSET) return
        val upcoming = buildList {
            for (offset in 1..3) {
                val idx = currentIdx + offset
                if (idx in 0 until player.mediaItemCount) {
                    add(MediaItems.toTrack(player.getMediaItemAt(idx)))
                }
            }
        }
        if (upcoming.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                runCatching { lyricsRepository.preload(upcoming) }
            }
        }
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(TOGGLE_LIKE_COMMAND)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_TOGGLE_LIKE) {
                if (!isSignedIn) {
                    return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
                }
                handleToggleLikeFromNotification()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val result = SettableFuture.create<MediaItemsWithStartPosition>()
            scope.launch {
                val snapshot = persistence?.load()
                if (snapshot == null) {
                    result.setException(UnsupportedOperationException("no saved queue"))
                } else {
                    result.set(
                        MediaItemsWithStartPosition(
                            snapshot.queue.map(MediaItems::toMediaItem),
                            snapshot.currentIndex,
                            snapshot.positionMs,
                        ),
                    )
                }
            }
            return result
        }
    }

    private inner class PlayerEvents(private val player: ExoPlayer) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            flushPlayEventTelemetry()
            val nextTrack = mediaItem?.let(MediaItems::toTrack)
            activeTrackForTelemetry = nextTrack
            activeTrackPlayStartedAtMs = if (player.isPlaying) System.currentTimeMillis() else 0L
            accumulatedPlayTimeMs = 0L

            retriedTrackId = null
            errors.report(null)
            maybeEnqueueAutoRadio(player)
            refreshLikeStatusForCurrentTrack()
            relatedGraphJob?.cancel()
            if (nextTrack != null) {
                relatedGraphJob = scope.launch(Dispatchers.IO) {
                    delay(2_500L)
                    runCatching { recommendations.ensureRelatedGraphBuilt(nextTrack) }
                }
            }
            preloadUpcomingLyrics(player)
            val next = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: return
            val nextId = player.getMediaItemAt(next).mediaId
            scope.launch(Dispatchers.IO) { resolver.prefetch(nextId) }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (timeline.isEmpty) {
                flushPlayEventTelemetry()
                activeTrackForTelemetry = null
                radioJob?.cancel()
                relatedGraphJob?.cancel()
                likeStatusJob?.cancel()
                currentLikeTrackId = null
                currentIsLiked = null
                lastRadioSeedTrackId = null
                updateNotificationLikeButton()
                stopForeground(STOP_FOREGROUND_REMOVE)
                runCatching {
                    getSystemService(NotificationManager::class.java)?.cancelAll()
                }
                return
            }
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                if (needsRestoreAfterTaskRemoved || persistence == null) {
                    needsRestoreAfterTaskRemoved = false
                    startObservers()
                    if (persistence == null) {
                        persistence = QueuePersistence(player, snapshots).also {
                            player.addListener(it)
                            it.restore()
                        }
                    }
                }
                maybeEnqueueAutoRadio(player)
                preloadUpcomingLyrics(player)
                if (currentLikeTrackId == null) {
                    refreshLikeStatusForCurrentTrack()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                if (activeTrackForTelemetry == null) {
                    activeTrackForTelemetry = player.currentMediaItem?.let(MediaItems::toTrack)
                }
                if (activeTrackPlayStartedAtMs == 0L) {
                    activeTrackPlayStartedAtMs = System.currentTimeMillis()
                }
                errors.report(null)
                maybeEnqueueAutoRadio(player)
            } else if (activeTrackPlayStartedAtMs > 0L) {
                accumulatedPlayTimeMs += (System.currentTimeMillis() - activeTrackPlayStartedAtMs).coerceAtLeast(0L)
                activeTrackPlayStartedAtMs = 0L
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val trackId = player.currentMediaItem?.mediaId
            val expired = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode == 403
            if (expired && trackId != null && retriedTrackId != trackId) {
                retriedTrackId = trackId
                resolver.invalidate(trackId)
                player.prepare()
                player.play()
                return
            }
            errors.report(PlaybackErrors.classify(error))
        }
    }

    private companion object {
        const val NOTIFICATION_CHANNEL_ID = "velvet_media_playback_v2"
        const val ACTION_TOGGLE_LIKE = "com.ignitrondev.umangsattawan.playback.ACTION_TOGGLE_LIKE"
        val TOGGLE_LIKE_COMMAND = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
        const val AUTO_RADIO_THRESHOLD = 3
        const val AUTO_RADIO_BATCH_SIZE = 18
        const val MIN_PLAY_EVENT_MS = 5_000L
    }
}

/**
 * Off-thread artwork loader for MediaSession notifications, OriginOS Dynamic Island, status bar pill,
 * and lockscreen cover art. Decodes and scales bitmaps strictly on Dispatchers.IO with an LRU cache.
 */
@OptIn(UnstableApi::class)
private class VelvetBitmapLoader(
    private val scope: CoroutineScope,
) : BitmapLoader {
    private val cache = LruCache<String, Bitmap>(24)

    override fun supportsMimeType(mimeType: String): Boolean =
        mimeType.startsWith("image/", ignoreCase = true)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        scope.launch(Dispatchers.IO) {
            try {
                val bmp = decodeBounded(data) ?: throw IOException("Failed to decode artwork bytes")
                future.set(bmp)
            } catch (t: Throwable) {
                future.setException(t)
            }
        }
        return future
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val key = uri.toString()
        cache.get(key)?.let { cached ->
            if (!cached.isRecycled) {
                val safeCopy = cached.safeImmutableCopy()
                if (safeCopy != null && !safeCopy.isRecycled) {
                    return SettableFuture.create<Bitmap>().apply { set(safeCopy) }
                }
            }
            cache.remove(key)
        }
        val future = SettableFuture.create<Bitmap>()
        scope.launch(Dispatchers.IO) {
            var lastError: Throwable? = null
            repeat(2) { attempt ->
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL(key).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 8_000
                        readTimeout = 10_000
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        throw IOException("HTTP $code while loading artwork from $key")
                    }
                    val bytes = connection.inputStream.use { it.readBytes() }
                    if (bytes.isEmpty()) {
                        throw IOException("Empty artwork bytes from $key")
                    }
                    val bmp = decodeBounded(bytes) ?: throw IOException("Unable to decode bitmap from $key")
                    cache.put(key, bmp)
                    val deliverable = bmp.safeImmutableCopy() ?: bmp
                    future.set(deliverable)
                    return@launch
                } catch (t: Throwable) {
                    lastError = t
                    if (attempt == 0) delay(300L)
                } finally {
                    connection?.disconnect()
                }
            }
            future.setException(lastError ?: IOException("Failed to load artwork from $key"))
        }
        return future
    }

    private fun Bitmap.safeImmutableCopy(): Bitmap? =
        if (isRecycled) null else runCatching { copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()

    private fun decodeBounded(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / (sample * 2) >= MAX_NOTIFICATION_ART_PX) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val squared = if (decoded.width != decoded.height) {
            val side = min(decoded.width, decoded.height)
            val left = (decoded.width - side) / 2
            val top = (decoded.height - side) / 2
            val cropped = Bitmap.createBitmap(decoded, left, top, side, side)
            if (cropped !== decoded) decoded.recycle()
            cropped
        } else {
            decoded
        }
        val largest = max(squared.width, squared.height)
        if (largest <= MAX_NOTIFICATION_ART_PX) return squared
        val scale = MAX_NOTIFICATION_ART_PX.toFloat() / largest
        val scaled = Bitmap.createScaledBitmap(
            squared,
            (squared.width * scale).roundToInt().coerceAtLeast(1),
            (squared.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== squared) squared.recycle()
        return scaled
    }

    private companion object {
        const val MAX_NOTIFICATION_ART_PX = 512
    }
}

/**
 * Wraps Media3's [DefaultMediaNotificationProvider] so every notification (including async artwork
 * updates) consistently advertises standard Media3 transport semantics across OriginOS (Vivo/iQOO
 * Origin Island), HyperOS, OxygenOS, ColorOS, One UI, and stock Android SystemUI.
 */
@OptIn(UnstableApi::class)
private class VelvetMediaNotificationProvider(
    private val delegate: DefaultMediaNotificationProvider,
) : MediaNotification.Provider {

    private val isVivoOrIqoo: Boolean =
        Build.MANUFACTURER.contains("vivo", ignoreCase = true) ||
            Build.BRAND.contains("vivo", ignoreCase = true) ||
            Build.BRAND.contains("iqoo", ignoreCase = true)

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val wrappedCallback = MediaNotification.Provider.Callback { updated ->
            onNotificationChangedCallback.onNotificationChanged(enhance(mediaSession, updated))
        }
        val initial = delegate.createNotification(
            mediaSession,
            customLayout,
            actionFactory,
            wrappedCallback,
        )
        return enhance(mediaSession, initial)
    }

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(session, action, extras)

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        delegate.notificationChannelInfo

    private fun enhance(
        mediaSession: MediaSession,
        mediaNotification: MediaNotification,
    ): MediaNotification {
        val notification = mediaNotification.notification
        val player = mediaSession.player
        val isPlaying = player.isPlaying
        val isEmptyOrIdle = player.mediaItemCount == 0 || player.playbackState == Player.STATE_IDLE
        val metadata = player.mediaMetadata
        val trackTitle = metadata.title?.toString()?.trim().orEmpty()
        val trackArtist = metadata.artist?.toString()?.trim().orEmpty()

        notification.category = Notification.CATEGORY_TRANSPORT
        notification.visibility = Notification.VISIBILITY_PUBLIC
        if (isPlaying && !isEmptyOrIdle) {
            notification.flags = notification.flags or Notification.FLAG_ONGOING_EVENT
        } else {
            notification.flags = notification.flags and Notification.FLAG_ONGOING_EVENT.inv()
            notification.flags = notification.flags and Notification.FLAG_NO_CLEAR.inv()
        }

        val extras = notification.extras ?: Bundle().also { notification.extras = it }

        // Android 16 (API 36+) Live Updates / Promoted Ongoing notification metadata:
        // Adopted by OriginOS 6, One UI 8 Now Bar, HyperOS 3, and stock Android 16 SystemUI.
        if (Build.VERSION.SDK_INT >= 36) {
            extras.putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, isPlaying && !isEmptyOrIdle)
            if (trackTitle.isNotEmpty() && !isEmptyOrIdle) {
                extras.putCharSequence(EXTRA_SHORT_CRITICAL_TEXT, trackTitle.take(MAX_CRITICAL_TEXT_LEN))
            } else {
                extras.remove(EXTRA_SHORT_CRITICAL_TEXT)
            }
        }

        // Vivo / iQOO OriginOS SuperX media capsule hints.
        if (isVivoOrIqoo) {
            extras.putBoolean("vivo.notification.superx.enable", !isEmptyOrIdle)
            extras.putString("notification.superx.scene", "MUSIC")
            extras.putInt("notification.superx.operation", when {
                isEmptyOrIdle -> 3
                isPlaying -> 1
                else -> 2
            })
            if (trackTitle.isNotEmpty() && !isEmptyOrIdle) {
                extras.putString("notification.superx.title", trackTitle)
            }
            if (trackArtist.isNotEmpty() && !isEmptyOrIdle) {
                extras.putString("notification.superx.content", trackArtist)
            }
        }
        return mediaNotification
    }

    private companion object {
        const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
        const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"
        const val MAX_CRITICAL_TEXT_LEN = 22
    }
}
