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
import com.ignitrondev.umangsattawan.domain.player.PlayerController
import com.ignitrondev.umangsattawan.domain.player.PlayerState
import com.ignitrondev.umangsattawan.domain.player.RepeatMode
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
) : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller = CompletableDeferred<MediaController>()
    private val tracks = mutableMapOf<String, MusicTrack>()
    private var ticker: Job? = null
    private var connecting = false

    private val _state = MutableStateFlow(PlayerState.Idle)
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    override val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    init {
        scope.launch { errors.current.collect { error -> _state.value = _state.value.copy(error = error) } }
        // Defer cold-start MediaSessionService / ExoPlayer startup slightly so the very first frames
        // of Home render smoothly without ExoPlayer codec init competing on the Main thread.
        // Any user play tap still calls connect() immediately via withController().
        scope.launch(Dispatchers.Main) {
            delay(STARTUP_CONNECT_DELAY_MS)
            connect()
        }
    }

    private fun withController(block: (MediaController) -> Unit) {
        connect()
        scope.launch { block(controller.await()) }
    }

    private fun connect() {
        if (connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val connected = future.get()
            connected.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = publish(player)
            })
            controller.complete(connected)
            publish(connected)
        }, ContextCompat.getMainExecutor(context))
    }

    override fun play(queue: List<MusicTrack>, startIndex: Int) {
        if (queue.isEmpty()) return
        queue.forEach { tracks[it.id] = it }
        errors.report(null)
        withController { player ->
            player.setMediaItems(queue.map(MediaItems::toMediaItem), startIndex.coerceIn(0, queue.lastIndex), 0L)
            player.prepare()
            player.play()
        }
    }

    override fun togglePlayPause() = withController { player ->
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    override fun next() = withController { it.seekToNextMediaItem() }

    override fun previous() = withController { it.seekToPrevious() }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _positionMs.value = clamped
        withController { it.seekTo(clamped) }
    }

    override fun skipTo(queueIndex: Int) = withController { player ->
        if (queueIndex in 0 until player.mediaItemCount) player.seekTo(queueIndex, 0L)
    }

    override fun setShuffle(enabled: Boolean) = withController { it.shuffleModeEnabled = enabled }

    override fun setRepeatMode(mode: RepeatMode) = withController { it.repeatMode = mode.toPlayer() }

    override fun retry() {
        errors.report(null)
        withController { player ->
            player.prepare()
            player.play()
        }
    }

    override fun stop() {
        errors.report(null)
        _positionMs.value = 0L
        withController { player ->
            player.stop()
            // An empty queue is saved as "no queue" by the service, so it is not restored later.
            player.clearMediaItems()
            tracks.clear()
        }
    }

    private fun publish(player: Player) {
        val queue = (0 until player.mediaItemCount).map { index ->
            val item = player.getMediaItemAt(index)
            tracks[item.mediaId] ?: MediaItems.toTrack(item)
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
    }
}
