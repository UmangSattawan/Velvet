/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import com.ignitrondev.umangsattawan.provider.youtube.YouTubeMusicProvider
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class AuralisApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var youTubeMusicProvider: Provider<YouTubeMusicProvider>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Pre-warm Coil's image pipeline and load Appearance preferences off the main thread.
        appScope.launch {
            runCatching {
                com.ignitrondev.umangsattawan.core.designsystem.theme.AppearancePreferences.load(this@AuralisApplication)
            }
            runCatching { SingletonImageLoader.get(this@AuralisApplication) }
        }
        // Pre-warm InnerTube visitorData/session tokens strictly on Dispatchers.IO well after the
        // initial launch and Home feed settle so cold start stays completely lag-free.
        appScope.launch {
            delay(3_200L)
            runCatching { youTubeMusicProvider.get().warmUpSession() }
        }
        // Keep storage footprint minimal (~25–30 MB), deferred well after launch so disk I/O never
        // competes with app startup or initial scrolling.
        appScope.launch {
            delay(8_000L)
            purgeDirectoryChildren(cacheDir)
            externalCacheDir?.let(::purgeDirectoryChildren)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            // Keep all image fetching & decoding off the Main UI thread for 120Hz scrolling.
            .fetcherCoroutineContext(Dispatchers.IO)
            .decoderCoroutineContext(Dispatchers.IO)
            // Allow RAM cache hits across Player, Mini-Player, and Home cards regardless of exact dp size.
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("velvet_artwork_cache"))
                    .maxSizeBytes(32L * 1024 * 1024)
                    .build()
            }
            .crossfade(false)
            .build()

    private fun purgeDirectoryChildren(dir: File) {
        runCatching {
            dir.listFiles()?.forEach { child ->
                if (child.name == "velvet_artwork_cache" || child.name == "velvet_home_snapshot.json") return@forEach
                // Preserve Android WebView / chromium session cookies if present; remove temporary http/media caches.
                if (child.name.contains("http", ignoreCase = true) ||
                    child.name.contains("okhttp", ignoreCase = true) ||
                    child.name.contains("exo", ignoreCase = true) ||
                    child.name.contains("media", ignoreCase = true) ||
                    child.name.contains("ktor", ignoreCase = true) ||
                    child.isFile
                ) {
                    child.deleteRecursively()
                }
            }
        }
    }
}
