/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.umangsattawan.domain.auth.AuthRepository
import com.ignitrondev.umangsattawan.domain.auth.AuthState
import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.Lyrics
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.player.PlayerController
import com.ignitrondev.umangsattawan.domain.player.PlayerState
import com.ignitrondev.umangsattawan.domain.player.RepeatMode
import com.ignitrondev.umangsattawan.domain.repository.CatalogException
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import com.ignitrondev.umangsattawan.domain.repository.LibraryRepository
import com.ignitrondev.umangsattawan.domain.repository.LyricsRepository
import com.ignitrondev.umangsattawan.domain.repository.ShareLinks
import com.ignitrondev.umangsattawan.domain.repository.TrackLikeSync
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The like button of the current track. Shown only when signed in and once the account's status
 * is known, so it never looks like a control that does nothing.
 *
 * @property failed The last change was rejected; the button is back to the account's state.
 */
data class LikeUiState(
    val trackId: String? = null,
    val liked: Boolean? = null,
    val pending: Boolean = false,
    val failed: Boolean = false,
) {
    val visible: Boolean get() = trackId != null && liked != null
}

/** The lyrics panel of Now Playing. */
sealed interface LyricsUiState {
    data object Loading : LyricsUiState

    /** The source has no lyrics for this track. */
    data object Unavailable : LyricsUiState

    data object Failed : LyricsUiState

    data class Shown(val lyrics: Lyrics) : LyricsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    private val player: PlayerController,
    auth: AuthRepository,
    private val library: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val catalog: CatalogRepository,
    private val shareLinks: ShareLinks,
) : ViewModel() {
    val state: StateFlow<PlayerState> = player.state

    /** Isolated high-frequency playback position stream so seekbar ticks never recompose the player root. */
    val positionMs: StateFlow<Long> = player.positionMs

    private val _like = MutableStateFlow(LikeUiState())
    val like: StateFlow<LikeUiState> = _like.asStateFlow()
    private val likeRefreshes = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            combine(
                auth.state,
                player.state.map { it.currentTrack?.id }.distinctUntilChanged(),
                likeRefreshes,
            ) { account, trackId, refresh ->
                trackId.takeIf { account is AuthState.SignedIn } to refresh
            }.distinctUntilChanged().collectLatest { (trackId, _) ->
                if (trackId == null) {
                    _like.value = LikeUiState()
                    return@collectLatest
                }
                val known = TrackLikeSync.get(trackId)
                _like.value = LikeUiState(trackId = trackId, liked = known)
                val liked = try {
                    library.isTrackLiked(trackId)
                } catch (error: CatalogException) {
                    null // Unknown: keep existing state or hidden rather than guessing.
                }
                if (liked != null) {
                    TrackLikeSync.set(trackId, liked)
                }
                _like.update { state ->
                    when {
                        state.trackId != trackId -> state
                        state.pending -> state
                        liked != null -> state.copy(liked = liked)
                        else -> state
                    }
                }
            }
        }
        viewModelScope.launch {
            TrackLikeSync.states.collectLatest { syncedMap ->
                val current = _like.value
                val trackId = current.trackId ?: return@collectLatest
                val synced = syncedMap[trackId] ?: return@collectLatest
                if (current.liked != synced && !current.pending) {
                    _like.update { state ->
                        if (state.trackId == trackId && !state.pending && state.liked != synced) {
                            state.copy(liked = synced, failed = false)
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    private val lyricsRetries = MutableStateFlow(0)

    /**
     * Lyrics of the current track. They load while Now Playing is on screen (the flow is shared
     * only while collected), not for every track that plays in the background: the lyrics page
     * is a large response.
     */
    val lyrics: StateFlow<LyricsUiState> =
        combine(
            player.state.map { it.currentTrack }.distinctUntilChanged { a, b -> a?.id == b?.id },
            lyricsRetries,
        ) { track, _ -> track }
            .flatMapLatest<MusicTrack?, LyricsUiState> { track ->
                if (track == null) {
                    flowOf(LyricsUiState.Loading)
                } else {
                    flow {
                        emit(LyricsUiState.Loading)
                        emit(
                            try {
                                lyricsRepository.lyrics(track)?.let(LyricsUiState::Shown) ?: LyricsUiState.Unavailable
                            } catch (error: CatalogException) {
                                LyricsUiState.Failed
                            },
                        )
                    }
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LyricsUiState.Loading)

    fun retryLyrics() = lyricsRetries.update { it + 1 }

    suspend fun romanize(text: String): String? = lyricsRepository.romanize(text)

    /** Reads the like status from the account again, for example when Now Playing opens. */
    fun refreshLike() = likeRefreshes.update { it + 1 }

    /** The public link of [track], shared with its card; null when it cannot be linked to. */
    fun shareLink(track: MusicTrack): String? = shareLinks.link(track)

    /** Changes the like right away and reverts it if the account rejects the change. */
    fun toggleLike() {
        val current = _like.value
        val trackId = current.trackId ?: return
        val liked = current.liked ?: return
        if (current.pending) return
        val targetLiked = !liked
        _like.value = current.copy(liked = targetLiked, pending = true, failed = false)
        TrackLikeSync.set(trackId, targetLiked)
        viewModelScope.launch {
            val failed = try {
                library.setTrackLiked(trackId, targetLiked)
                false
            } catch (error: CatalogException) {
                true
            }
            if (failed) {
                TrackLikeSync.set(trackId, liked)
            }
            _like.update { state ->
                when {
                    state.trackId != trackId -> state
                    failed -> state.copy(liked = liked, pending = false, failed = true)
                    else -> state.copy(pending = false)
                }
            }
        }
    }

    fun togglePlayPause() = player.togglePlayPause()

    fun next() = player.next()

    fun previous() = player.previous()

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    fun skipTo(index: Int) = player.skipTo(index)

    /** Opens an artist by browse ID immediately, or resolves by name via YouTube Music search if ID is absent. */
    fun resolveArtist(artist: ArtistRef, onResolved: (String) -> Unit) {
        val directId = artist.id?.takeIf { it.isNotBlank() }
        if (directId != null) {
            onResolved(directId)
            return
        }
        val query = artist.name.trim()
        if (query.isEmpty()) return
        viewModelScope.launch {
            val foundId = runCatching {
                val results = catalog.search(query)
                val exact = results.artists.firstOrNull { it.name.equals(query, ignoreCase = true) }
                exact?.id ?: results.artists.firstOrNull()?.id
            }.getOrNull()
            if (!foundId.isNullOrBlank()) {
                onResolved(foundId)
            }
        }
    }

    fun toggleShuffle() = player.setShuffle(!state.value.shuffleEnabled)

    /** Off, then all, then one, then off again. */
    fun cycleRepeat() = player.setRepeatMode(
        when (state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        },
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
