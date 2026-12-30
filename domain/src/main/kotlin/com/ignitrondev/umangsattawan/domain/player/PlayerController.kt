/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.domain.player

import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import kotlinx.coroutines.flow.StateFlow

/**
 * Controls the single playback engine (spec section 7). Screens call this and observe [state];
 * they never create a player themselves.
 */
interface PlayerController {
    val state: StateFlow<PlayerState>

    /**
     * Live playback position in milliseconds, isolated from [state] so frequent progress ticks
     * never trigger parent layout recompositions on Now Playing or the Mini-Player.
     */
    val positionMs: StateFlow<Long>

    /** Replaces the queue with [queue] and starts playing [queue][startIndex]. */
    fun play(queue: List<MusicTrack>, startIndex: Int = 0)

    fun togglePlayPause()

    fun next()

    fun previous()

    fun seekTo(positionMs: Long)

    fun skipTo(queueIndex: Int)

    fun setShuffle(enabled: Boolean)

    fun setRepeatMode(mode: RepeatMode)

    /** Retries after an error, keeping the position. */
    fun retry()

    /**
     * Stops playback and clears the queue, including the saved one: nothing is left to resume and
     * the media notification goes away.
     */
    fun stop()

    /**
     * Reloads the last persisted playback snapshot into the mini-player if nothing is currently
     * active and the user did not explicitly dismiss/close the session.
     */
    fun restoreLastSessionIfNeeded() = Unit
}
