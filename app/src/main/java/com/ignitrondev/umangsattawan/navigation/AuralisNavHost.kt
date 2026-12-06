/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.navigation

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.navOptions
import com.ignitrondev.umangsattawan.core.ui.CatalogActions
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.player.PlayerController
import com.ignitrondev.umangsattawan.feature.browse.navigation.browseScreens
import com.ignitrondev.umangsattawan.feature.browse.navigation.navigateToAlbum
import com.ignitrondev.umangsattawan.feature.browse.navigation.navigateToArtist
import com.ignitrondev.umangsattawan.feature.browse.navigation.navigateToPlaylist
import com.ignitrondev.umangsattawan.feature.home.navigation.HomeRoute
import com.ignitrondev.umangsattawan.feature.home.navigation.homeScreen
import com.ignitrondev.umangsattawan.feature.library.navigation.navigateToLibraryCollection
import com.ignitrondev.umangsattawan.feature.library.navigation.libraryScreen
import com.ignitrondev.umangsattawan.feature.search.navigation.searchScreen
import com.ignitrondev.umangsattawan.feature.settings.navigation.navigateToAbout
import com.ignitrondev.umangsattawan.feature.settings.navigation.navigateToSettings
import com.ignitrondev.umangsattawan.feature.settings.navigation.navigateToSignIn
import com.ignitrondev.umangsattawan.feature.settings.navigation.settingsScreen

@Composable
fun AuralisNavHost(
    navController: NavHostController,
    player: PlayerController,
    modifier: Modifier = Modifier,
) {
    // Feature modules never depend on each other: the app tells them where items lead.
    val actions = remember(navController, player) {
        CatalogActions(
            openAlbum = navController::navigateToAlbum,
            openArtist = navController::navigateToArtist,
            openPlaylist = navController::navigateToPlaylist,
            playTrack = { track, queue -> player.play(queueStartingAt(track, queue)) },
        )
    }
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
        // Latest Apple iOS-style fluid spring transitions: subtle scale+crossfade on tabs,
        // and parallax depth slide + scale-back when pushing/popping detail pages.
        enterTransition = {
            if (targetState.destination.isTopLevel()) {
                fadeIn(tween(TAB_FADE_MS)) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                )
            } else {
                fadeIn(tween(DETAIL_FADE_MS)) + slideInHorizontally(
                    animationSpec = DETAIL_SLIDE_SPRING,
                    initialOffsetX = { (it * 0.24f).toInt() },
                )
            }
        },
        exitTransition = {
            if (targetState.destination.isTopLevel()) {
                fadeOut(tween(TAB_EXIT_MS)) + scaleOut(
                    targetScale = 0.97f,
                    animationSpec = tween(TAB_EXIT_MS),
                )
            } else {
                fadeOut(tween(DETAIL_EXIT_MS)) +
                    scaleOut(targetScale = 0.95f, animationSpec = DETAIL_SCALE_SPRING) +
                    slideOutHorizontally(
                        animationSpec = DETAIL_SLIDE_SPRING,
                        targetOffsetX = { -(it * 0.10f).toInt() },
                    )
            }
        },
        popEnterTransition = {
            if (initialState.destination.isTopLevel()) {
                fadeIn(tween(TAB_FADE_MS)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                )
            } else {
                fadeIn(tween(DETAIL_FADE_MS)) +
                    scaleIn(initialScale = 0.95f, animationSpec = DETAIL_SCALE_SPRING) +
                    slideInHorizontally(
                        animationSpec = DETAIL_SLIDE_SPRING,
                        initialOffsetX = { -(it * 0.10f).toInt() },
                    )
            }
        },
        popExitTransition = {
            if (initialState.destination.isTopLevel()) {
                fadeOut(tween(TAB_EXIT_MS))
            } else {
                fadeOut(tween(DETAIL_EXIT_MS)) + slideOutHorizontally(
                    animationSpec = DETAIL_SLIDE_SPRING,
                    targetOffsetX = { (it * 0.24f).toInt() },
                )
            }
        },
    ) {
        homeScreen(
            actions,
            onOpenSettings = {
                // Same as tapping the Settings tab: one copy of each tab, state saved and restored.
                navController.navigateToSettings(
                    navOptions {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    },
                )
            },
        )
        searchScreen(actions)
        libraryScreen(
            actions,
            onSignIn = navController::navigateToSignIn,
            onOpenCollection = navController::navigateToLibraryCollection,
            onBack = { navController.popBackStack() },
        )
        settingsScreen(
            onSignIn = navController::navigateToSignIn,
            onSignInDone = { navController.popBackStack() },
            onOpenAbout = navController::navigateToAbout,
            onBack = { navController.popBackStack() },
        )
        browseScreens(actions, onBack = { navController.popBackStack() })
    }
}

private fun NavDestination.isTopLevel(): Boolean =
    TopLevelDestination.entries.any { hasRoute(it.route::class) }

/**
 * A tapped track plays with the list it was in as the queue. A track that is not in that list
 * (the search top result is shown apart from the songs) goes first, so the tapped track is
 * always the one that plays.
 */
internal fun queueStartingAt(track: MusicTrack, queue: List<MusicTrack>): Pair<List<MusicTrack>, Int> {
    val index = queue.indexOfFirst { it.id == track.id && it.sourceId == track.sourceId }
    return if (index >= 0) queue to index else (listOf(track) + queue) to 0
}

private fun PlayerController.play(start: Pair<List<MusicTrack>, Int>) = play(start.first, start.second)

private val DETAIL_SLIDE_SPRING = spring<IntOffset>(dampingRatio = 0.84f, stiffness = 400f)
private val DETAIL_SCALE_SPRING = spring<Float>(dampingRatio = 0.84f, stiffness = 400f)
private const val TAB_FADE_MS = 190
private const val TAB_EXIT_MS = 140
private const val DETAIL_FADE_MS = 210
private const val DETAIL_EXIT_MS = 150
