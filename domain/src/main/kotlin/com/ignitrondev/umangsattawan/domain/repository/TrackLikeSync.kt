/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.domain.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide reactive source of truth for track Like (Heart) state so the in-app Now Playing
 * screen and the MediaSession notification / Control Center Heart button stay synchronized in
 * real time in both directions.
 */
object TrackLikeSync {
    private val _states = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val states: StateFlow<Map<String, Boolean>> = _states.asStateFlow()

    fun get(trackId: String): Boolean? = _states.value[trackId]

    fun set(trackId: String, liked: Boolean) {
        if (trackId.isBlank()) return
        _states.update { current ->
            if (current[trackId] == liked) current else current + (trackId to liked)
        }
    }

    fun clear() {
        _states.value = emptyMap()
    }
}
