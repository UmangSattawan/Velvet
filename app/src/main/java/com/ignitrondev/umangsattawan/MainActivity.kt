/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalLiquidGlassEnabled
import com.ignitrondev.umangsattawan.core.designsystem.theme.AppearancePreferences
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.FestivalLogoManager
import com.ignitrondev.umangsattawan.ui.AuralisApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* System handles result */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        FestivalLogoManager.initialize(this)
        requestHighestDisplayRefreshRate()
        setContent {
            val liquidGlassEnabled by AppearancePreferences.liquidGlassEnabled.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalLiquidGlassEnabled provides liquidGlassEnabled) {
                AuralisTheme {
                    AuralisApp()
                }
            }
        }
        window.decorView.postDelayed({ requestNotificationPermissionIfNeeded() }, 800L)
    }

    /**
     * Unlocks 120Hz / 144Hz adaptive refresh rates on high-FPS Android devices (OriginOS, HyperOS,
     * OxygenOS, OneUI, Pixel) by selecting the highest refresh mode matching current resolution.
     */
    private fun requestHighestDisplayRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
            val currentMode = activeDisplay?.mode ?: return
            val bestMode = activeDisplay.supportedModes
                .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            window.attributes = window.attributes.apply {
                if (bestMode.modeId != currentMode.modeId) {
                    preferredDisplayModeId = bestMode.modeId
                }
                preferredRefreshRate = bestMode.refreshRate
            }
        }
    }

    /**
     * Requests POST_NOTIFICATIONS on Android 13+ so Media3 foreground playback controls appear
     * seamlessly in OriginOS Dynamic Island, status bar pill, and lockscreen.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
