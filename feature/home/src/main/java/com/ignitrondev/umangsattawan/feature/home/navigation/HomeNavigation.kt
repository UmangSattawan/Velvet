/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.feature.home.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.ignitrondev.umangsattawan.core.ui.CatalogActions
import com.ignitrondev.umangsattawan.feature.home.HomeDestination
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavController.navigateToHome(navOptions: NavOptions? = null) = navigate(HomeRoute, navOptions)

fun NavGraphBuilder.homeScreen(actions: CatalogActions, onOpenSettings: () -> Unit) {
    composable<HomeRoute> {
        HomeDestination(actions = actions, onOpenSettings = onOpenSettings)
    }
}
