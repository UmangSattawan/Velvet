/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.settings.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.ignitrondev.umangsattawan.feature.settings.AboutScreen
import com.ignitrondev.umangsattawan.feature.settings.SettingsScreen
import com.ignitrondev.umangsattawan.feature.settings.SignInScreen
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

@Serializable
data object SignInRoute

@Serializable
data object AboutRoute

fun NavController.navigateToSettings(navOptions: NavOptions? = null) = navigate(SettingsRoute, navOptions)

fun NavController.navigateToSignIn() = navigate(SignInRoute)

fun NavController.navigateToAbout() = navigate(AboutRoute)

fun NavGraphBuilder.settingsScreen(
    onSignIn: () -> Unit,
    onSignInDone: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit,
) {
    composable<SettingsRoute> { SettingsScreen(onSignIn = onSignIn, onOpenAbout = onOpenAbout) }
    composable<SignInRoute> { SignInScreen(onDone = onSignInDone) }
    composable<AboutRoute> { AboutScreen(onBack = onBack) }
}
