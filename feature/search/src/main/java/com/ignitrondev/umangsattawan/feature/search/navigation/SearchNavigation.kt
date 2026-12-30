/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.feature.search.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.ignitrondev.umangsattawan.core.ui.CatalogActions
import com.ignitrondev.umangsattawan.feature.search.SearchDestination
import kotlinx.serialization.Serializable

@Serializable
data object SearchRoute

fun NavController.navigateToSearch(navOptions: NavOptions? = null) = navigate(
    SearchRoute,
    navOptions ?: NavOptions.Builder().setLaunchSingleTop(true).build(),
)

fun NavGraphBuilder.searchScreen(actions: CatalogActions) {
    composable<SearchRoute> {
        SearchDestination(actions = actions)
    }
}
