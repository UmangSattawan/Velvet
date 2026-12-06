/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.domain.update.AppInfo
import com.ignitrondev.umangsattawan.domain.update.AppRelease
import com.ignitrondev.umangsattawan.domain.update.AppReleaseRepository
import com.ignitrondev.umangsattawan.domain.update.AppUpdates
import com.ignitrondev.umangsattawan.domain.update.AppVersion
import com.ignitrondev.umangsattawan.domain.update.findUpdateAllowingWebFallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates startup and manual update checks against GitHub Releases:
 * - Startup check runs once per process launch and swallows all network/rate-limit errors silently.
 * - Tapping "Later" dismisses the popup for the current session only, reminding again on next launch.
 * - Manual check from Settings re-queries GitHub and opens the popup immediately when a newer release exists.
 */
@Singleton
internal class DefaultAppUpdates @Inject constructor(
    private val appInfo: AppInfo,
    private val repository: AppReleaseRepository,
) : AppUpdates {

    private val _available = MutableStateFlow<AppRelease?>(null)
    override val available: StateFlow<AppRelease?> = _available.asStateFlow()

    private val _promptVisible = MutableStateFlow(false)
    override val promptVisible: StateFlow<Boolean> = _promptVisible.asStateFlow()

    private val startupChecked = AtomicBoolean(false)

    @Volatile
    private var dismissedForSession = false

    override suspend fun checkIfDue() {
        if (!startupChecked.compareAndSet(false, true)) return
        try {
            val update = fetchUpdateOrNull()
            _available.value = update
            if (update != null && !dismissedForSession) {
                _promptVisible.value = true
            }
        } catch (ce: CancellationException) {
            startupChecked.set(false)
            throw ce
        } catch (_: Throwable) {
            // Silent failure on startup: offline, timeout, or GitHub API rate limit never blocks the user.
        }
    }

    override suspend fun checkNow(): AppRelease? {
        val update = fetchUpdateOrNull()
        _available.value = update
        if (update != null) {
            dismissedForSession = false
            _promptVisible.value = true
        } else {
            _promptVisible.value = false
        }
        return update
    }

    override fun dismissPromptForSession() {
        dismissedForSession = true
        _promptVisible.value = false
    }

    override fun showPrompt() {
        if (_available.value != null) {
            dismissedForSession = false
            _promptVisible.value = true
        }
    }

    private suspend fun fetchUpdateOrNull(): AppRelease? {
        val installed = AppVersion.parse(appInfo.versionName) ?: return null
        val releases = repository.releases()
        return findUpdateAllowingWebFallback(installed = installed, releases = releases)
    }
}
