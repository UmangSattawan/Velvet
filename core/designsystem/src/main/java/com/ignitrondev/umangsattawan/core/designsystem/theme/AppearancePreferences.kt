/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.theme

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Ambient Canvas backdrop presets rendered behind the Home screen. */
enum class HomeAmbientPreset(val label: String) {
    AURORA_FIELD("Aurora Field"),
    PIXEL_SNOW("Pixel Snow"),
    AURORA_SNOW("Aurora Snow"),
    SIGNAL_FLOW("Signal Flow"),
    DOT_GRID("Dot Grid"),
    NONE("Off"),
}

/** Quick Picks shelf mode persisted in preferences (mirrors domain QuickPicksMode). */
enum class QuickPicksPreference(val label: String) {
    QUICK_PICKS("Quick Picks"),
    LAST_LISTEN("Based on Last Listen"),
    DONT_SHOW("Hidden"),
}

/**
 * Persisted YDS 2.2 appearance, motion, lyrics, and discovery filter preferences.
 * Loaded off-main-thread during startup; writes use async `apply()` for instant live updates.
 */
object AppearancePreferences {
    private const val PREFS_NAME = "velvet_appearance_prefs"
    private const val KEY_LIQUID_GLASS = "liquid_glass_enabled"
    private const val KEY_DISABLE_ANIMATIONS = "disable_animations"
    private const val KEY_ROMANIZE_LYRICS = "romanize_lyrics"
    private const val KEY_HOME_AMBIENT = "home_ambient_preset"
    private const val KEY_QUICK_PICKS_MODE = "quick_picks_mode"
    private const val KEY_HIDE_EXPLICIT = "hide_explicit"
    private const val KEY_HIDE_VIDEOS = "hide_videos"

    private val _liquidGlassEnabled = MutableStateFlow(true)
    val liquidGlassEnabled: StateFlow<Boolean> = _liquidGlassEnabled.asStateFlow()

    private val _animationsDisabled = MutableStateFlow(false)
    val animationsDisabled: StateFlow<Boolean> = _animationsDisabled.asStateFlow()

    private val _romanizeLyricsEnabled = MutableStateFlow(true)
    val romanizeLyricsEnabled: StateFlow<Boolean> = _romanizeLyricsEnabled.asStateFlow()

    private val _homeAmbientPreset = MutableStateFlow(HomeAmbientPreset.AURORA_FIELD)
    val homeAmbientPreset: StateFlow<HomeAmbientPreset> = _homeAmbientPreset.asStateFlow()

    private val _quickPicksMode = MutableStateFlow(QuickPicksPreference.QUICK_PICKS)
    val quickPicksMode: StateFlow<QuickPicksPreference> = _quickPicksMode.asStateFlow()

    private val _hideExplicit = MutableStateFlow(false)
    val hideExplicit: StateFlow<Boolean> = _hideExplicit.asStateFlow()

    private val _hideVideos = MutableStateFlow(false)
    val hideVideos: StateFlow<Boolean> = _hideVideos.asStateFlow()

    @Volatile
    private var loaded = false

    suspend fun load(context: Context) {
        if (loaded) return
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _liquidGlassEnabled.value = prefs.getBoolean(KEY_LIQUID_GLASS, true)
            _animationsDisabled.value = prefs.getBoolean(KEY_DISABLE_ANIMATIONS, false)
            _romanizeLyricsEnabled.value = prefs.getBoolean(KEY_ROMANIZE_LYRICS, true)
            _hideExplicit.value = prefs.getBoolean(KEY_HIDE_EXPLICIT, false)
            _hideVideos.value = prefs.getBoolean(KEY_HIDE_VIDEOS, false)
            val ambientName = prefs.getString(KEY_HOME_AMBIENT, HomeAmbientPreset.AURORA_FIELD.name)
            _homeAmbientPreset.value = HomeAmbientPreset.entries.firstOrNull { it.name == ambientName }
                ?: HomeAmbientPreset.AURORA_FIELD
            val qpName = prefs.getString(KEY_QUICK_PICKS_MODE, QuickPicksPreference.QUICK_PICKS.name)
            _quickPicksMode.value = QuickPicksPreference.entries.firstOrNull { it.name == qpName }
                ?: QuickPicksPreference.QUICK_PICKS
        }
        loaded = true
    }

    fun setLiquidGlassEnabled(context: Context, enabled: Boolean) {
        _liquidGlassEnabled.value = enabled
        loaded = true
        prefs(context).edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
    }

    fun setAnimationsDisabled(context: Context, disabled: Boolean) {
        _animationsDisabled.value = disabled
        loaded = true
        prefs(context).edit().putBoolean(KEY_DISABLE_ANIMATIONS, disabled).apply()
    }

    fun setRomanizeLyricsEnabled(context: Context, enabled: Boolean) {
        _romanizeLyricsEnabled.value = enabled
        loaded = true
        prefs(context).edit().putBoolean(KEY_ROMANIZE_LYRICS, enabled).apply()
    }

    fun setHomeAmbientPreset(context: Context, preset: HomeAmbientPreset) {
        _homeAmbientPreset.value = preset
        loaded = true
        prefs(context).edit().putString(KEY_HOME_AMBIENT, preset.name).apply()
    }

    fun setQuickPicksMode(context: Context, mode: QuickPicksPreference) {
        _quickPicksMode.value = mode
        loaded = true
        prefs(context).edit().putString(KEY_QUICK_PICKS_MODE, mode.name).apply()
    }

    fun setHideExplicit(context: Context, hide: Boolean) {
        _hideExplicit.value = hide
        loaded = true
        prefs(context).edit().putBoolean(KEY_HIDE_EXPLICIT, hide).apply()
    }

    fun setHideVideos(context: Context, hide: Boolean) {
        _hideVideos.value = hide
        loaded = true
        prefs(context).edit().putBoolean(KEY_HIDE_VIDEOS, hide).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
