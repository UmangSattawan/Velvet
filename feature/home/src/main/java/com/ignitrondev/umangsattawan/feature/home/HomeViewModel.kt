/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.umangsattawan.core.ui.CatalogUiState
import com.ignitrondev.umangsattawan.core.ui.catalogState
import com.ignitrondev.umangsattawan.domain.auth.AuthRepository
import com.ignitrondev.umangsattawan.domain.auth.AuthState
import com.ignitrondev.umangsattawan.domain.model.CatalogSection
import com.ignitrondev.umangsattawan.domain.model.HomeFeed
import com.ignitrondev.umangsattawan.domain.model.Mood
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.player.PlayerController
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The song the player has, for the "Continue listening" card. */
data class ContinueListening(val track: MusicTrack, val isPlaying: Boolean)

/** Dynamic personalized shelf generated from what the user is listening to (RAM-only, zero cache bloat). */
data class DynamicRecommendation(
    val seedTrackId: String,
    val seedTrackTitle: String,
    val seedArtistName: String?,
    val tracks: List<MusicTrack>,
)

data class HomeUiState(
    val feed: CatalogUiState<HomeFeed> = CatalogUiState.Loading,
    val moods: List<Mood> = emptyList(),
    val selectedMood: String? = null,
    val continueListening: ContinueListening? = null,
    val accountInitial: String? = null,
    val accountAvatarUrl: String? = null,
    val isSignedIn: Boolean = false,
    val isRefreshing: Boolean = false,
    val justRefreshed: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val recommendations: List<DynamicRecommendation> = emptyList(),
) {
    val recommendation: DynamicRecommendation? get() = recommendations.firstOrNull()
}

private data class HomePaginationState(
    val isRefreshing: Boolean = false,
    val justRefreshed: Boolean = false,
    val isLoadingMore: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val player: PlayerController,
    private val auth: AuthRepository,
) : ViewModel() {

    private val feed = MutableStateFlow<CatalogUiState<HomeFeed>>(CatalogUiState.Loading)
    private val moods = MutableStateFlow<List<Mood>>(emptyList())
    private val selectedMood = MutableStateFlow<String?>(null)
    private val pagination = MutableStateFlow(HomePaginationState())
    private val recommendations = MutableStateFlow<List<DynamicRecommendation>>(emptyList())

    private var loading: Job? = null
    private var loadingMoreJob: Job? = null
    private var recommendJob: Job? = null
    private var lastRecommendedTrackId: String? = null
    private var refreshedResetJob: Job? = null

    private val playing = player.state
        .map { state -> state.currentTrack?.let { ContinueListening(it, state.isPlaying) } }
        .distinctUntilChanged()

    private val headerAndFeed = combine(feed, moods, selectedMood, playing, auth.state) { feedState, moodList, selected, currentPlaying, account ->
        val signedIn = account as? AuthState.SignedIn
        val isSignedIn = signedIn != null
        val filteredFeed = if (!isSignedIn && feedState is CatalogUiState.Content) {
            val cleaned = feedState.data.sections.filterNot { isTrendingSection(it) }
            CatalogUiState.Content(feedState.data.copy(sections = cleaned))
        } else {
            feedState
        }
        HomeUiState(
            feed = filteredFeed,
            moods = moodList,
            selectedMood = selected,
            continueListening = currentPlaying,
            accountInitial = signedIn?.name?.firstOrNull { it.isLetterOrDigit() }?.uppercase(),
            accountAvatarUrl = signedIn?.avatarUrl,
            isSignedIn = isSignedIn,
            hasMore = (filteredFeed as? CatalogUiState.Content)?.data?.continuation != null,
        )
    }

    val state: StateFlow<HomeUiState> =
        combine(headerAndFeed, pagination, recommendations) { base, page, recs ->
            base.copy(
                isRefreshing = page.isRefreshing,
                justRefreshed = page.justRefreshed,
                isLoadingMore = page.isLoadingMore,
                recommendations = recs,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    init {
        observeAuthChanges()
        observePlayedTracksForRecommendations()
    }

    /**
     * Automatically loads and reloads the personalized YouTube Music home feed as soon as the
     * session finishes restoring on startup, and whenever the user signs in, switches accounts,
     * or signs out — matching the official YouTube Music app experience.
     */
    private fun observeAuthChanges() {
        viewModelScope.launch {
            var lastSignedIn: Boolean? = null
            var lastHandle: String? = null
            auth.state
                .filter { it !is AuthState.Restoring }
                .collect { state ->
                    val nowSignedIn = state is AuthState.SignedIn
                    val nowHandle = (state as? AuthState.SignedIn)?.handle?.takeIf { it.isNotBlank() }

                    val prevSignedIn = lastSignedIn
                    if (prevSignedIn == null) {
                        // First emission after startup: show instant disk snapshot if available, then refresh silently.
                        lastSignedIn = nowSignedIn
                        lastHandle = nowHandle
                        loadInitialWithInstantCache()
                        return@collect
                    }

                    val switchedBucket = prevSignedIn != nowSignedIn
                    val switchedAccount = nowSignedIn &&
                        lastHandle != null &&
                        nowHandle != null &&
                        lastHandle != nowHandle

                    lastSignedIn = nowSignedIn
                    if (nowHandle != null) lastHandle = nowHandle else if (!nowSignedIn) lastHandle = null

                    if (switchedBucket || switchedAccount) {
                        selectedMood.value = null
                        moods.value = emptyList()
                        load(forceRefresh = true)
                    }
                }
        }
    }

    private fun loadInitialWithInstantCache() {
        loading?.cancel()
        loadingMoreJob?.cancel()
        pagination.update { it.copy(isLoadingMore = false) }
        loading = viewModelScope.launch {
            val cached = runCatching { catalog.cachedHome() }.getOrNull()
            if (cached != null && cached.sections.isNotEmpty()) {
                feed.value = CatalogUiState.Content(cached)
                if (cached.moods.isNotEmpty()) {
                    moods.value = cached.moods
                }
            } else if (feed.value !is CatalogUiState.Content) {
                feed.value = CatalogUiState.Loading
            }

            val result = catalogState { catalog.home(null) }
            if (result is CatalogUiState.Content && result.data.sections.isNotEmpty()) {
                feed.value = result
                if (result.data.moods.isNotEmpty()) {
                    moods.value = result.data.moods
                }
            } else if (feed.value !is CatalogUiState.Content) {
                feed.value = result
            }
        }
    }

    /**
     * Watches every song the user plays and uses YouTube Music's real Radio algorithm to reshape
     * the Home feed in real time (strictly in lightweight RAM — max 2 shelves, zero disk cache).
     */
    private fun observePlayedTracksForRecommendations() {
        viewModelScope.launch {
            player.state
                .filter { it.isPlaying || it.isBuffering }
                .map { it.currentTrack }
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .collect { track ->
                    if (track == null || track.id == lastRecommendedTrackId) return@collect
                    lastRecommendedTrackId = track.id
                    recommendJob?.cancel()
                    recommendJob = launch {
                        val similar = runCatching { catalog.relatedTracks(track.id) }
                            .getOrDefault(emptyList())
                            .filter { it.id != track.id }
                            .distinctBy { it.id }
                            .take(14)
                        if (similar.isNotEmpty()) {
                            val newest = DynamicRecommendation(
                                seedTrackId = track.id,
                                seedTrackTitle = track.title,
                                seedArtistName = track.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() },
                                tracks = similar,
                            )
                            val newestIds = similar.map { it.id }.toSet()
                            recommendations.update { existing ->
                                val keptPrevious = existing
                                    .filterNot { it.seedTrackId == track.id }
                                    .mapNotNull { prev ->
                                        val deduped = prev.tracks.filterNot { it.id in newestIds }
                                        if (deduped.size >= 4) prev.copy(tracks = deduped) else null
                                    }
                                    .take(MAX_DYNAMIC_SHELVES - 1)
                                listOf(newest) + keptPrevious
                            }
                        }
                    }
                }
        }
    }

    fun retry() = load(forceRefresh = true)

    /** Triggered by the custom Velvet pull-to-refresh gesture. */
    fun refresh() {
        if (pagination.value.isRefreshing) return
        val mood = selectedMood.value
        loading?.cancel()
        loadingMoreJob?.cancel()
        pagination.update { it.copy(isRefreshing = true, justRefreshed = false, isLoadingMore = false) }
        loading = viewModelScope.launch {
            val previousTitles = (feed.value as? CatalogUiState.Content)?.data?.sections?.map { it.items.map { item -> item.id } }
            val result = catalogState { catalog.refreshHome(mood) }
            if (result is CatalogUiState.Content) {
                // Ensure Song Mixes & discovery shelves visibly refresh even when YouTube serves
                // a warm cache for the same session window.
                val refreshedSections = result.data.sections.mapIndexed { idx, section ->
                    val prevIds = previousTitles?.getOrNull(idx)
                    val sameOrder = prevIds != null && prevIds == section.items.map { it.id }
                    val isMixOrTrackShelf = section.items.size > 2 &&
                        (section.items.all { it is MusicTrack } || section.title.orEmpty().contains("mix", ignoreCase = true))
                    if (isMixOrTrackShelf && (sameOrder || section.items.size > 4)) {
                        section.copy(items = section.items.shuffled())
                    } else {
                        section
                    }
                }
                feed.value = CatalogUiState.Content(result.data.copy(sections = refreshedSections))
                if (mood == null && result.data.moods.isNotEmpty()) {
                    moods.value = result.data.moods
                }
            } else if (feed.value !is CatalogUiState.Content) {
                feed.value = result
            }

            // Also refresh the active personalized shelf so mixes feel fresh on pull-to-refresh.
            player.state.value.currentTrack?.let { currentTrack ->
                val freshRecs = runCatching { catalog.relatedTracks(currentTrack.id) }
                    .getOrDefault(emptyList())
                    .filter { it.id != currentTrack.id }
                    .distinctBy { it.id }
                    .shuffled()
                    .take(14)
                if (freshRecs.isNotEmpty()) {
                    val refreshed = DynamicRecommendation(
                        seedTrackId = currentTrack.id,
                        seedTrackTitle = currentTrack.title,
                        seedArtistName = currentTrack.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() },
                        tracks = freshRecs,
                    )
                    recommendations.update { existing ->
                        val tail = existing.filterNot { it.seedTrackId == currentTrack.id }.take(MAX_DYNAMIC_SHELVES - 1)
                        listOf(refreshed) + tail
                    }
                }
            }

            pagination.update { it.copy(isRefreshing = false, justRefreshed = true) }
            refreshedResetJob?.cancel()
            refreshedResetJob = launch {
                delay(1_150L)
                pagination.update { it.copy(justRefreshed = false) }
            }
        }
    }

    /** Lazily loads the next page of YouTube Music home shelves when scrolling near the bottom. */
    fun loadMore() {
        val current = (feed.value as? CatalogUiState.Content)?.data ?: return
        val token = current.continuation ?: return
        if (pagination.value.isLoadingMore || pagination.value.isRefreshing) return

        pagination.update { it.copy(isLoadingMore = true) }
        loadingMoreJob?.cancel()
        loadingMoreJob = viewModelScope.launch {
            val nextPage = runCatching { catalog.homeMore(token) }.getOrNull()
            if (nextPage != null) {
                val existingTitles = current.sections.mapNotNull { it.title }.toSet()
                val newSections = nextPage.sections.filter { section ->
                    section.items.isNotEmpty() && (section.title == null || section.title !in existingTitles)
                }
                val merged = current.copy(
                    sections = current.sections + newSections,
                    continuation = nextPage.continuation,
                )
                feed.value = CatalogUiState.Content(merged)
            } else {
                // Clear token on terminal failure to prevent tight retry loops
                feed.value = CatalogUiState.Content(current.copy(continuation = null))
            }
            pagination.update { it.copy(isLoadingMore = false) }
        }
    }

    fun selectMood(mood: Mood) {
        selectedMood.update { if (it == mood.id) null else mood.id }
        load(forceRefresh = false)
    }

    fun togglePlayPause() = player.togglePlayPause()

    private fun load(forceRefresh: Boolean) {
        val mood = selectedMood.value
        loading?.cancel()
        loadingMoreJob?.cancel()
        pagination.update { it.copy(isLoadingMore = false) }
        feed.value = CatalogUiState.Loading
        loading = viewModelScope.launch {
            val result = catalogState { if (forceRefresh) catalog.refreshHome(mood) else catalog.home(mood) }
            feed.value = result
            if (mood == null && result is CatalogUiState.Content) {
                moods.value = result.data.moods
            }
        }
    }

    private fun isTrendingSection(section: CatalogSection): Boolean {
        val title = section.title.orEmpty()
        return title.contains("trending", ignoreCase = true) ||
            title.contains("charts", ignoreCase = true) ||
            title.contains("top music videos", ignoreCase = true)
    }

    private companion object {
        const val MAX_DYNAMIC_SHELVES = 2
    }
}
