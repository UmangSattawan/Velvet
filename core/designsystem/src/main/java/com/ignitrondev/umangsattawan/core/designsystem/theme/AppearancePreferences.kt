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

/**
 * Lightweight persisted appearance preference for Velvet's Liquid Glass mode.
 * Read off the main thread during startup; writes use async SharedPreferences.apply() so flipping
 * the toggle in Settings updates the UI live with zero main-thread I/O.
 */
object AppearancePreferences {
    private const val PREFS_NAME = "velvet_appearance_prefs"
    private const val KEY_LIQUID_GLASS = "liquid_glass_enabled"

    private val _liquidGlassEnabled = MutableStateFlow(true)
    val liquidGlassEnabled: StateFlow<Boolean> = _liquidGlassEnabled.asStateFlow()

    @Volatile
    private var loaded = false

    suspend fun load(context: Context) {
        if (loaded) return
        val appContext = context.applicationContext
        val saved = withContext(Dispatchers.IO) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_LIQUID_GLASS, true)
        }
        _liquidGlassEnabled.value = saved
        loaded = true
    }

    fun setLiquidGlassEnabled(context: Context, enabled: Boolean) {
        _liquidGlassEnabled.value = enabled
        loaded = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LIQUID_GLASS, enabled)
            .apply()
    }
}
