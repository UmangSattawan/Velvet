/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.player.AudioStreamInfo
import com.ignitrondev.umangsattawan.domain.player.PlaybackSnapshot
import com.ignitrondev.umangsattawan.domain.player.PlayerController
import com.ignitrondev.umangsattawan.domain.player.PlayerState
import com.ignitrondev.umangsattawan.domain.player.RepeatMode
import com.ignitrondev.umangsattawan.domain.repository.PlaybackSnapshotRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PlayerController] backed by a Media3 [MediaController] connected to [PlaybackService]. Commands
 * issued before the connection is ready run once it is. Position is refreshed every
 * [POSITION_INTERVAL_MS] while playing (spec 7.3: no per-frame updates).
 */
@Singleton
class MediaPlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val errors: PlaybackErrors,
    private val resolver: StreamResolver,
    private val snapshots: PlaybackSnapshotRepository,
) : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val snapshotWrites = Dispatchers.IO.limitedParallelism(1)
    private var controllerRef: MediaController? = null
    private var pendingDeferred: CompletableDeferred<MediaController>? = null
    private val tracks = mutableMapOf<String, MusicTrack>()
    private var ticker: Job? = null
    private var restoreJob: Job? = null
    private var connecting = false
    private var restoredPreview: PlaybackSnapshot? = null
    private var explicitlyStopped = false

    private val _state = MutableStateFlow(PlayerState.Idle)
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    override val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    init {
        scope.launch { errors.current.collect { error -> _state.value = _state.value.copy(error = error) } }
        // Immediately restore the last saved track so the mini-player appears as soon as the app
        // opens, without waiting for ExoPlayer / MediaSessionService cold-start.
        restoreLastSessionIfNeeded(connectDelayMs = STARTUP_CONNECT_DELAY_MS)
    }

    override fun restoreLastSessionIfNeeded() {
        restoreLastSessionIfNeeded(connectDelayMs = WARM_RECONNECT_DELAY_MS)
    }

    private fun restoreLastSessionIfNeeded(connectDelayMs: Long) {
        if (explicitlyStopped) return
        if (_state.value.currentTrack == null && restoreJob?.isActive != true) {
            restoreJob = scope.launch {
                val saved = withContext(snapshotWrites) { runCatching { snapshots.load() }.getOrNull() }
                if (saved != null && saved.queue.isNotEmpty() && !explicitlyStopped && _state.value.currentTrack == null) {
                    restoredPreview = saved
                    saved.queue.forEach { tracks[it.id] = it }
                    val index = saved.currentIndex.coerceIn(0, saved.queue.lastIndex)
                    val current = saved.queue[index]
                    _positionMs.value = saved.positionMs.coerceAtLeast(0L)
                    _state.value = PlayerState(
                        currentTrack = current,
                        isPlaying = false,
                        positionMs = saved.positionMs.coerceAtLeast(0L),
                        durationMs = current.durationMs ?: 0L,
                        queue = saved.queue,
                        currentIndex = index,
                        shuffleEnabled = saved.shuffleEnabled,
                        repeatMode = saved.repeatMode,
                        isBuffering = false,
                        error = errors.current.value,
                    )
                }
            }
        }
        // Defer cold-start MediaSessionService / ExoPlayer startup slightly so the very first frames
        // of Home render smoothly without ExoPlayer codec init competing on the Main thread.
        // Any user play tap still calls connect() immediately via withController().
        if (controllerRef?.isConnected != true && !connecting) {
            scope.launch(Dispatchers.Main) {
                if (connectDelayMs > 0L) delay(connectDelayMs)
                if (!explicitlyStopped && controllerRef?.isConnected != true && !connecting) {
                    connect()
                }
            }
        }
    }

    private fun withController(block: (MediaController) -> Unit) {
        val live = controllerRef
        if (live != null && live.isConnected) {
            block(live)
            return
        }
        scope.launch {
            var lastError: Throwable? = null
            repeat(2) { attempt ->
                val connected = runCatching {
                    val deferred = connect()
                    deferred.await()
                }.getOrElse { error ->
                    lastError = error
                    null
                }
                if (connected != null && connected.isConnected) {
                    block(connected)
                    return@launch
                }
                // Service may have just stopped during swipe-away; wait briefly and reconnect.
                controllerRef = null
                connecting = false
                if (attempt == 0) delay(RECONNECT_RETRY_DELAY_MS)
            }
            if (lastError != null) {
                errors.report(null)
            }
        }
    }

    private fun connect(): CompletableDeferred<MediaController> {
        controllerRef?.takeIf { it.isConnected }?.let { live ->
            return CompletableDeferred(live)
        }
        if (connecting) {
            pendingDeferred?.let { return it }
        }
        connecting = true
        val deferred = CompletableDeferred<MediaController>()
        pendingDeferred = deferred

        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (controllerRef === controller) {
                        controllerRef = null
                        ticker?.cancel()
                        ticker = null
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
                    }
                    connecting = false
                    if (pendingDeferred === deferred) pendingDeferred = null
                }
            })
            .buildAsync()
        future.addListener({
            val connected = runCatching { future.get() }.getOrElse { error ->
                connecting = false
                if (pendingDeferred === deferred) pendingDeferred = null
                deferred.completeExceptionally(error)
                return@addListener
            }
            if (!connected.isConnected) {
                connecting = false
                if (pendingDeferred === deferred) pendingDeferred = null
                deferred.completeExceptionally(IllegalStateException("MediaController disconnected immediately"))
                return@addListener
            }
            controllerRef = connected
            connecting = false
            if (pendingDeferred === deferred) pendingDeferred = null
            connected.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = publish(player)
            })
            deferred.complete(connected)
            publish(connected)
        }, ContextCompat.getMainExecutor(context))
        return deferred
    }

    override fun play(queue: List<MusicTrack>, startIndex: Int) {
        if (queue.isEmpty()) return
        explicitlyStopped = false
        restoredPreview = null
        restoreJob?.cancel()
        val safeStart = startIndex.coerceIn(0, queue.lastIndex)
        val shuffle = _state.value.shuffleEnabled
        val repeat = _state.value.repeatMode
        queue.forEach { tracks[it.id] = it }
        errors.report(null)
        resolver.prefetchQueueWindow(queue.map { it.id }, safeStart)
        // Persist immediately so even an instant swipe-away / force-close keeps the last track.
        scope.launch(snapshotWrites) {
            runCatching {
                snapshots.saveQueue(queue)
                snapshots.saveProgress(safeStart, 0L, shuffle, repeat)
            }
        }
        withController { player ->
            player.setMediaItems(queue.map(MediaItems::toMediaItem), safeStart, 0L)
            player.prepare()
            player.play()
        }
    }

    private fun hydrateFromPreviewIfEmpty(player: MediaController): Boolean {
        val preview = restoredPreview ?: return false
        if (player.mediaItemCount > 0 || preview.queue.isEmpty()) return false
        explicitlyStopped = false
        val idx = preview.currentIndex.coerceIn(0, preview.queue.lastIndex)
        resolver.prefetchQueueWindow(preview.queue.map { it.id }, idx)
        player.setMediaItems(preview.queue.map(MediaItems::toMediaItem), idx, preview.positionMs.coerceAtLeast(0L))
        player.shuffleModeEnabled = preview.shuffleEnabled
        player.repeatMode = preview.repeatMode.toPlayer()
        restoredPreview = null
        return true
    }

    override fun togglePlayPause() = withController { player ->
        if (player.isPlaying) {
            player.pause()
        } else {
            hydrateFromPreviewIfEmpty(player)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    override fun next() = withController { player ->
        hydrateFromPreviewIfEmpty(player)
        player.seekToNextMediaItem()
    }

    override fun previous() = withController { player ->
        hydrateFromPreviewIfEmpty(player)
        player.seekToPrevious()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _positionMs.value = clamped
        withController { player ->
            hydrateFromPreviewIfEmpty(player)
            player.seekTo(clamped)
        }
    }

    override fun skipTo(queueIndex: Int) = withController { player ->
        hydrateFromPreviewIfEmpty(player)
        if (queueIndex in 0 until player.mediaItemCount) player.seekTo(queueIndex, 0L)
    }

    override fun setShuffle(enabled: Boolean) = withController { it.shuffleModeEnabled = enabled }

    override fun setRepeatMode(mode: RepeatMode) = withController { it.repeatMode = mode.toPlayer() }

    override fun retry() {
        errors.report(null)
        withController { player ->
            hydrateFromPreviewIfEmpty(player)
            player.prepare()
            player.play()
        }
    }

    override fun stop() {
        explicitlyStopped = true
        restoredPreview = null
        restoreJob?.cancel()
        errors.report(null)
        tracks.clear()
        _positionMs.value = 0L
        _state.value = PlayerState.Idle
        // Explicitly clear the saved queue in Room so dismissing or holding -> Close session
        // keeps the mini-player hidden on future launches.
        scope.launch(snapshotWrites) { runCatching { snapshots.saveQueue(emptyList()) } }
        withController { player ->
            player.stop()
            player.clearMediaItems()
        }
    }

    private fun publish(player: Player) {
        val queue = (0 until player.mediaItemCount).map { index ->
            val item = player.getMediaItemAt(index)
            tracks[item.mediaId] ?: MediaItems.toTrack(item)
        }
        // Keep the saved mini-player preview visible while PlaybackService finishes restoring its
        // ExoPlayer queue on cold start (unless the user explicitly stopped/dismissed it).
        if (queue.isEmpty() && !explicitlyStopped && (restoredPreview != null || restoreJob?.isActive == true)) {
            return
        }
        if (queue.isNotEmpty()) {
            explicitlyStopped = false
            restoredPreview = null
        }
        val index = if (queue.isEmpty()) -1 else player.currentMediaItemIndex
        val currentTrack = queue.getOrNull(index)
        val durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: currentTrack?.durationMs ?: 0L
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        _positionMs.value = currentPos

        _state.value = PlayerState(
            currentTrack = currentTrack,
            isPlaying = player.isPlaying,
            positionMs = currentPos,
            durationMs = durationMs,
            queue = queue,
            currentIndex = index,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode.toRepeatMode(),
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            error = errors.current.value,
            streamInfo = currentTrack?.let { extractStreamInfo(player, it.id, durationMs) },
        )
        updateTicker(player)
    }

    private fun extractStreamInfo(player: Player, trackId: String, durationMs: Long): AudioStreamInfo? {
        val selectedFormat = player.currentTracks.groups
            .asSequence()
            .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            .flatMap { group ->
                (0 until group.length)
                    .asSequence()
                    .filter { group.isTrackSelected(it) }
                    .map { group.getTrackFormat(it) }
            }
            .firstOrNull()

        val cached = resolver.peekCached(trackId)
        if (selectedFormat == null && cached == null) return null

        val mime = selectedFormat?.sampleMimeType ?: cached?.mimeType
        val codec = formatCodecLabel(selectedFormat?.codecs, mime)
        val rawBitrate = selectedFormat?.bitrate?.takeIf { it != Format.NO_VALUE && it > 0 }
            ?: selectedFormat?.averageBitrate?.takeIf { it != Format.NO_VALUE && it > 0 }
            ?: cached?.bitrateBps?.takeIf { it > 0 }
        val estimatedBitrateKbps = when {
            rawBitrate != null -> (rawBitrate / 1000).coerceAtLeast(1)
            cached?.contentLengthBytes != null && durationMs > 1_000L ->
                ((cached.contentLengthBytes!! * 8L) / durationMs).toInt().coerceAtLeast(1)
            else -> null
        }
        val sampleRate = selectedFormat?.sampleRate?.takeIf { it != Format.NO_VALUE && it > 0 }
        val channels = selectedFormat?.channelCount?.takeIf { it != Format.NO_VALUE && it > 0 }
        val isPremiumQuality = (cached?.isPremiumQuality == true) || ((estimatedBitrateKbps ?: 0) >= 200)

        return AudioStreamInfo(
            codec = codec,
            bitrateKbps = estimatedBitrateKbps,
            sampleRateHz = sampleRate,
            channelCount = channels,
            contentLengthBytes = cached?.contentLengthBytes,
            loudnessDb = cached?.loudnessDb,
            isPremiumQuality = isPremiumQuality,
        )
    }

    private fun formatCodecLabel(codecs: String?, mime: String?): String {
        val raw = (codecs ?: mime).orEmpty().lowercase()
        return when {
            "opus" in raw -> "OPUS"
            "mp4a" in raw || "aac" in raw -> "AAC"
            "flac" in raw -> "FLAC"
            "vorbis" in raw -> "VORBIS"
            "mp3" in raw || "mpeg" in raw -> "MP3"
            "webm" in raw -> "OPUS (WebM)"
            "mp4" in raw || "m4a" in raw -> "AAC (M4A)"
            else -> "High Quality Audio"
        }
    }

    private fun updateTicker(player: Player) {
        if (player.isPlaying && ticker?.isActive != true) {
            ticker = scope.launch {
                while (isActive) {
                    delay(POSITION_INTERVAL_MS)
                    // Emit ONLY onto _positionMs so parent layouts, glass surfaces, and artwork
                    // never recompose while the seekbar ticks.
                    _positionMs.value = player.currentPosition.coerceAtLeast(0L)
                }
            }
        } else if (!player.isPlaying) {
            ticker?.cancel()
            ticker = null
        }
    }

    private companion object {
        const val POSITION_INTERVAL_MS = 250L
        const val STARTUP_CONNECT_DELAY_MS = 1_800L
        const val WARM_RECONNECT_DELAY_MS = 350L
        const val RECONNECT_RETRY_DELAY_MS = 180L
    }
}
