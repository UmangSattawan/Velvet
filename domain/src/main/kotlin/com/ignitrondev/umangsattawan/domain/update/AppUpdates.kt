/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.domain.update

import kotlinx.coroutines.flow.StateFlow

/** The installed app, as the update check needs it. */
data class AppInfo(val versionName: String)

/**
 * A published release of Auralis.
 *
 * @property pageUrl The release page, with notes.
 * @property apkUrl The APK to download, or null when the release has none attached yet.
 * @property notes What changed (see [parseReleaseNotes]).
 * @property media Attached preview photos or videos parsed from the release body or assets.
 * @property publishedAt When it was published, an ISO 8601 instant such as `2026-11-14T19:31:38Z`.
 */
data class AppRelease(
    val version: AppVersion,
    val pageUrl: String,
    val apkUrl: String?,
    val notes: List<ReleaseNote> = emptyList(),
    val media: List<ReleaseMedia> = emptyList(),
    val publishedAt: String? = null,
) {
    /** Direct APK asset download when attached, falling back to the GitHub Release page. */
    val downloadUrl: String get() = apkUrl?.takeIf { it.isNotBlank() } ?: pageUrl
}

/**
 * Keeps track of whether a newer Velvet release is available on GitHub Releases, powering both
 * the automatic startup popup and the manual "Check for Updates" action in Settings.
 */
interface AppUpdates {
    /** The newest available update found during this session, or null when up to date. */
    val available: StateFlow<AppRelease?>

    /** Whether the Update Available popup should currently be displayed over the app shell. */
    val promptVisible: StateFlow<Boolean>

    /** Checks now, for the Settings button. Returns the update, or null when up to date. Throws when the check fails. */
    suspend fun checkNow(): AppRelease?

    /** Checks once per app launch in the background. Network errors and API rate limits are ignored silently. */
    suspend fun checkIfDue()

    /** Hides the update popup for the remainder of the current session (reminds again on next launch). */
    fun dismissPromptForSession()

    /** Re-opens the update popup if a newer release is already known. */
    fun showPrompt()
}

/** Where Velvet releases are published. Calls fail with an exception when they cannot be read. */
interface AppReleaseRepository {
    suspend fun releases(): List<AppRelease>
}

/**
 * The release to offer as an update, or null when [installed] is already the newest. A beta
 * install is offered betas and releases; a release install is offered releases only, so nobody
 * moves to a beta without choosing it. Releases without an APK are skipped.
 */
fun findUpdate(installed: AppVersion, releases: List<AppRelease>): AppRelease? =
    releases
        .filter { it.apkUrl != null }
        .filter { installed.isPreRelease || !it.version.isPreRelease }
        .maxByOrNull { it.version }
        ?.takeIf { it.version > installed }

/**
 * Same SemVer comparison as [findUpdate], but allows releases without an attached `.apk` asset
 * so the app can still open the GitHub Release webpage (`html_url`) as a fallback.
 */
fun findUpdateAllowingWebFallback(installed: AppVersion, releases: List<AppRelease>): AppRelease? =
    releases
        .filter { it.downloadUrl.isNotBlank() }
        .filter { installed.isPreRelease || !it.version.isPreRelease }
        .maxByOrNull { it.version }
        ?.takeIf { it.version > installed }
