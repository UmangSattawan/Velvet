/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.ui

import androidx.lifecycle.ViewModel
import com.ignitrondev.umangsattawan.domain.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Gives the app shell the single player controller (mini player and track taps). */
@HiltViewModel
class AppViewModel @Inject constructor(
    val player: PlayerController,
) : ViewModel()
