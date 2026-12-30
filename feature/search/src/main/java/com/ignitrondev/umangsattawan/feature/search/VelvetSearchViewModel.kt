/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.umangsattawan.core.ui.CatalogUiState
import com.ignitrondev.umangsattawan.core.ui.catalogState
import com.ignitrondev.umangsattawan.domain.model.SearchResults
import com.ignitrondev.umangsattawan.domain.repository.CatalogRepository
import com.ignitrondev.umangsattawan.domain.repository.SearchHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Results for the current query. [Idle] means the query is blank: show recent searches instead. */
sealed interface SearchResultsState {
    data object Idle : SearchResultsState

    data class Query(val query: String, val state: CatalogUiState<SearchResults>) : SearchResultsState
}

data class SearchUiState(
    val query: String = "",
    val recentSearches: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val results: SearchResultsState = SearchResultsState.Idle,
)

/**
 * Velvet search ViewModel using `debounce` + `flatMapLatest` so rapid typing cancels stale
 * in-flight requests cleanly and replaces active search results in-place.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class VelvetSearchViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val history: SearchHistoryRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val submittedQuery = MutableStateFlow<String?>(null)
    private val immediateSearch = MutableStateFlow<Pair<Int, String>>(0 to "")
    private val retries = MutableStateFlow(0)

    /** Fast YouTube Music autocomplete suggestions while actively typing. */
    private val suggestions = query
        .debounce(SUGGESTIONS_DEBOUNCE_MS)
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { q ->
            if (q.length < 2) {
                flowOf(emptyList())
            } else {
                flow {
                    val list = runCatching { catalog.searchSuggestions(q) }
                        .getOrDefault(emptyList())
                        .filterNot { it.equals(q, ignoreCase = true) }
                        .take(5)
                    emit(list)
                }
            }
        }

    /** Debounced while typing, immediate when the user taps Search or picks a suggestion. */
    private val debouncedQuery = query
        .debounce(DEBOUNCE_MS)
        .map { it.trim() }

    private val results = combine(
        merge(
            debouncedQuery,
            immediateSearch.map { it.second },
        ).distinctUntilChanged(),
        retries,
    ) { q, _ -> q }
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flowOf<SearchResultsState>(SearchResultsState.Idle)
            } else {
                flow<SearchResultsState> {
                    emit(SearchResultsState.Query(q, CatalogUiState.Loading))
                    emit(SearchResultsState.Query(q, catalogState { catalog.search(q) }))
                }
            }
        }

    val state: StateFlow<SearchUiState> = combine(
        query,
        submittedQuery,
        history.recentSearches(),
        suggestions,
        results,
    ) { q, submitted, recent, sugg, res ->
        val trimmed = q.trim()
        val showSuggestions = trimmed.isNotEmpty() && !trimmed.equals(submitted, ignoreCase = true)
        SearchUiState(
            query = q,
            recentSearches = recent,
            suggestions = if (showSuggestions) sugg else emptyList(),
            results = if (trimmed.isEmpty()) SearchResultsState.Idle else res,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(value: String) {
        submittedQuery.value = null
        query.value = value
    }

    /** Keyboard search action or tapped recent search / suggestion: hide suggestions and search immediately. */
    fun onSearch(value: String) {
        val trimmed = value.trim()
        submittedQuery.value = trimmed.takeIf { it.isNotEmpty() }
        query.value = value
        if (trimmed.isNotEmpty()) {
            immediateSearch.value = (immediateSearch.value.first + 1) to trimmed
            viewModelScope.launch { history.add(trimmed) }
        }
    }

    /** Remembers the query when the user opens one of its results. */
    fun onResultOpened() {
        val current = query.value.trim()
        if (current.isNotEmpty()) {
            submittedQuery.value = current
            viewModelScope.launch { history.add(current) }
        }
    }

    fun onRemoveRecent(value: String) {
        viewModelScope.launch { history.remove(value) }
    }

    fun retry() {
        retries.value++
    }

    private companion object {
        const val SUGGESTIONS_DEBOUNCE_MS = 180L
        const val DEBOUNCE_MS = 350L
    }
}
