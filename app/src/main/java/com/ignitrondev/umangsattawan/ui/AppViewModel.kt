/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.umangsattawan.domain.player.PlayerController
import com.ignitrondev.umangsattawan.domain.update.AppInfo
import com.ignitrondev.umangsattawan.domain.update.AppRelease
import com.ignitrondev.umangsattawan.domain.update.AppUpdates
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Gives the app shell the player controller and automatic GitHub Releases update state. */
@HiltViewModel
class AppViewModel @Inject constructor(
    val player: PlayerController,
    private val updates: AppUpdates,
    appInfo: AppInfo,
) : ViewModel() {
    val installedVersion: String = appInfo.versionName
    val availableUpdate: StateFlow<AppRelease?> = updates.available
    val updatePromptVisible: StateFlow<Boolean> = updates.promptVisible

    init {
        viewModelScope.launch {
            updates.checkIfDue()
        }
    }

    fun dismissUpdatePrompt() {
        updates.dismissPromptForSession()
    }
}
