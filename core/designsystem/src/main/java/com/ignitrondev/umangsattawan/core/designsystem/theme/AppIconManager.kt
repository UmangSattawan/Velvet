/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User-selectable Velvet app icons shown inside the Icon Picker and on the Home screen. */
enum class VelvetAppIcon(
    val displayName: String,
    val subtitle: String,
    @param:DrawableRes val markResId: Int,
    val launcherAliasSuffix: String,
) {
    DEFAULT(
        displayName = "Velvet Classic",
        subtitle = "Original minimal mark",
        markResId = R.drawable.ic_velvet_mark,
        launcherAliasSuffix = ".LauncherDefault",
    ),
    SORCERER(
        displayName = "Infinity",
        subtitle = "Cool blindfold vibe",
        markResId = R.drawable.ic_velvet_mark_sorcerer,
        launcherAliasSuffix = ".LauncherSorcerer",
    ),
    SHINOBI(
        displayName = "Shinobi",
        subtitle = "Spiky energy spirit",
        markResId = R.drawable.ic_velvet_mark_shinobi,
        launcherAliasSuffix = ".LauncherShinobi",
    ),
    KAWAII(
        displayName = "Pastel Neko",
        subtitle = "Cute anime DP",
        markResId = R.drawable.ic_velvet_mark_kawaii,
        launcherAliasSuffix = ".LauncherKawaii",
    ),
    CARTOON_DJ(
        displayName = "Derpy DJ",
        subtitle = "Funny cartoon cat",
        markResId = R.drawable.ic_velvet_mark_cartoon_dj,
        launcherAliasSuffix = ".LauncherCartoonDj",
    ),
    CYBER(
        displayName = "Cyber",
        subtitle = "Neon visor phantom",
        markResId = R.drawable.ic_velvet_mark_cyber,
        launcherAliasSuffix = ".LauncherCyber",
    ),
}

/**
 * Manages manual user-selected Velvet app icons with a single source of truth shared across:
 * - Android Home-screen `<activity-alias>` launcher icon (using [ALIAS_NAMESPACE], not `applicationId`)
 * - Settings header icon & About screen branding mark
 */
object AppIconManager {
    private const val TAG = "AppIconManager"
    private const val ALIAS_NAMESPACE = "com.ignitrondev.umangsattawan"
    private const val PREFS_NAME = "velvet_app_icon_prefs"
    private const val KEY_SELECTED_ICON = "selected_app_icon_v1"

    private val _selectedIcon = MutableStateFlow(VelvetAppIcon.DEFAULT)
    val selectedIcon: StateFlow<VelvetAppIcon> = _selectedIcon.asStateFlow()

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedName = prefs.getString(KEY_SELECTED_ICON, VelvetAppIcon.DEFAULT.name)
        val icon = VelvetAppIcon.entries.firstOrNull { it.name == savedName } ?: VelvetAppIcon.DEFAULT
        _selectedIcon.value = icon
        syncLauncherAliasIfNeeded(appContext, icon)
    }

    fun selectIcon(context: Context, icon: VelvetAppIcon) {
        val appContext = context.applicationContext
        _selectedIcon.value = icon
        initialized = true
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_ICON, icon.name)
            .apply()
        syncLauncherAliasIfNeeded(appContext, icon)
    }

    private fun syncLauncherAliasIfNeeded(context: Context, target: VelvetAppIcon) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val targetSuffix = target.launcherAliasSuffix
            val targetComponent = ComponentName(pkg, "$ALIAS_NAMESPACE$targetSuffix")
            val currentTargetState = pm.getComponentEnabledSetting(targetComponent)
            val isTargetAlreadyEnabled = currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && target == VelvetAppIcon.DEFAULT)

            if (isTargetAlreadyEnabled && areAllOtherAliasesDisabled(pm, pkg, target)) return

            for (entry in VelvetAppIcon.entries) {
                val component = ComponentName(pkg, "$ALIAS_NAMESPACE${entry.launcherAliasSuffix}")
                val desiredState = if (entry == target) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                if (pm.getComponentEnabledSetting(component) != desiredState) {
                    pm.setComponentEnabledSetting(
                        component,
                        desiredState,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to switch launcher icon alias to $target", t)
        }
    }

    private fun areAllOtherAliasesDisabled(
        pm: PackageManager,
        pkg: String,
        target: VelvetAppIcon,
    ): Boolean = VelvetAppIcon.entries.all { entry ->
        if (entry == target) return@all true
        val state = pm.getComponentEnabledSetting(ComponentName(pkg, "$ALIAS_NAMESPACE${entry.launcherAliasSuffix}"))
        state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && entry != VelvetAppIcon.DEFAULT)
    }
}

/**
 * Single source of truth for the active Velvet icon drawable inside the app UI so Settings,
 * About, and the Home-screen launcher icon always match.
 */
@Composable
@DrawableRes
fun rememberActiveVelvetMarkRes(): Int {
    val context = LocalContext.current
    LaunchedEffect(context) {
        AppIconManager.initialize(context)
    }
    val icon by AppIconManager.selectedIcon.collectAsStateWithLifecycle()
    return icon.markResId
}
