/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.auth.SignInWebView
import com.ignitrondev.umangsattawan.core.designsystem.component.Artwork
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassPrismBorder
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassCard
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassIconButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassLayers
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetGooSwitch
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetSegmentPosition
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetSegmentedGroup
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetSegmentedPreferenceRow
import com.ignitrondev.umangsattawan.core.designsystem.component.VelvetSegmentedSelectionDialog
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.theme.AppearancePreferences
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.designsystem.theme.HomeAmbientPreset
import com.ignitrondev.umangsattawan.core.designsystem.theme.QuickPicksPreference
import com.ignitrondev.umangsattawan.core.ui.LoadingState
import com.ignitrondev.umangsattawan.core.ui.MessageState
import com.ignitrondev.umangsattawan.domain.auth.AuthState
import com.ignitrondev.umangsattawan.domain.update.AppRelease
import com.ignitrondev.umangsattawan.core.ui.R as UiR

@Composable
fun SettingsScreen(
    onSignIn: () -> Unit,
    onOpenAbout: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.authState.collectAsStateWithLifecycle()
    val isCheckingSubscription by viewModel.isCheckingSubscription.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val context = LocalContext.current
    val motion = AuralisTheme.motion
    var activePopupCount by remember { mutableIntStateOf(0) }
    var showIconPicker by remember { mutableStateOf(false) }
    val selectedIcon by com.ignitrondev.umangsattawan.core.designsystem.theme.AppIconManager.selectedIcon.collectAsStateWithLifecycle()
    val popupBlurDp by animateDpAsState(
        targetValue = if (activePopupCount > 0) 16.dp else 0.dp,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "settingsPopupBackdropBlur",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && popupBlurDp > 0.5.dp) {
                    Modifier.blur(popupBlurDp)
                } else {
                    Modifier
                },
            )
            .verticalScroll(rememberScrollState())
            .padding(
                start = spacing.screenGutter,
                end = spacing.screenGutter,
                top = top + spacing.xl,
                bottom = LocalBottomChromePadding.current + spacing.xl,
            ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Change app icon",
                        onClick = {
                            if (!showIconPicker) {
                                showIconPicker = true
                                activePopupCount += 1
                            }
                        },
                    )
                    .testTag("settings_app_icon_button"),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(com.ignitrondev.umangsattawan.core.designsystem.theme.rememberActiveVelvetMarkRes()),
                    contentDescription = "Change Velvet app icon",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(13.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.feature_settings_title),
                    style = AuralisTheme.typography.screenTitle,
                    color = colors.contentPrimary,
                )
                Text(
                    text = stringResource(R.string.feature_settings_installed_version, viewModel.installedVersion) + " · Tap icon to switch",
                    style = AuralisTheme.typography.labelSmall,
                    color = colors.contentSecondary,
                )
            }
        }

        if (showIconPicker) {
            AppIconPickerDialog(
                selectedIcon = selectedIcon,
                onSelect = { icon ->
                    com.ignitrondev.umangsattawan.core.designsystem.theme.AppIconManager.selectIcon(context, icon)
                },
                onDismiss = {
                    if (showIconPicker) {
                        showIconPicker = false
                        activePopupCount = (activePopupCount - 1).coerceAtLeast(0)
                    }
                },
            )
        }

        NowPlayingCard(
            onPopupVisibilityChanged = { visible ->
                activePopupCount = (activePopupCount + if (visible) 1 else -1).coerceAtLeast(0)
            },
        )

        AppearanceSection(
            onDialogVisibilityChanged = { visible ->
                activePopupCount = (activePopupCount + if (visible) 1 else -1).coerceAtLeast(0)
            },
        )

        DiscoveryAndLyricsSection(
            onDialogVisibilityChanged = { visible ->
                activePopupCount = (activePopupCount + if (visible) 1 else -1).coerceAtLeast(0)
            },
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.feature_settings_account),
                style = AuralisTheme.typography.sectionTitle,
                color = colors.contentPrimary,
            )
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                AccountContent(
                    state = state,
                    isCheckingSubscription = isCheckingSubscription,
                    onSignIn = onSignIn,
                    onCheckSubscription = viewModel::checkSubscription,
                    onSignOut = viewModel::signOut,
                )
            }
        }

        AppUpdatesSection(
            installedVersion = viewModel.installedVersion,
            availableUpdate = availableUpdate,
            checkState = updateCheckState,
            onCheckForUpdates = viewModel::checkForUpdates,
            onOpenUpdate = viewModel::openAvailableUpdate,
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.feature_settings_updates),
                style = AuralisTheme.typography.sectionTitle,
                color = colors.contentPrimary,
            )
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                CommunityAndAboutContent(onOpenAbout = onOpenAbout)
            }
        }

        UpiSupportCard()

        Text(
            text = stringResource(R.string.feature_settings_privacy),
            style = AuralisTheme.typography.bodySmall,
            color = colors.contentTertiary,
            modifier = Modifier.padding(top = spacing.xs),
        )
    }
}

@Composable
private fun AppearanceSection(
    onDialogVisibilityChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val liquidGlassEnabled by AppearancePreferences.liquidGlassEnabled.collectAsStateWithLifecycle()
    val homeAmbientPreset by AppearancePreferences.homeAmbientPreset.collectAsStateWithLifecycle()
    val animationsDisabled by AppearancePreferences.animationsDisabled.collectAsStateWithLifecycle()
    var showAmbientDialog by remember { mutableStateOf(false) }

    VelvetSegmentedGroup(title = stringResource(R.string.feature_settings_appearance)) {
        VelvetSegmentedPreferenceRow(
            title = stringResource(R.string.feature_settings_liquid_glass_title),
            subtitle = stringResource(
                if (liquidGlassEnabled) {
                    R.string.feature_settings_liquid_glass_on_desc
                } else {
                    R.string.feature_settings_liquid_glass_off_desc
                },
            ),
            icon = AuralisIcons.Expand,
            badgeIndex = 0,
            position = VelvetSegmentPosition.First,
            onClick = { AppearancePreferences.setLiquidGlassEnabled(context, !liquidGlassEnabled) },
            modifier = Modifier.testTag("settings_liquid_glass_toggle"),
            trailing = {
                VelvetGooSwitch(
                    checked = liquidGlassEnabled,
                    onCheckedChange = { enabled ->
                        AppearancePreferences.setLiquidGlassEnabled(context, enabled)
                    },
                    modifier = Modifier.testTag("settings_liquid_glass_switch"),
                )
            },
        )

        VelvetSegmentedPreferenceRow(
            title = "Home ambient backdrop",
            subtitle = homeAmbientPreset.label,
            icon = AuralisIcons.Home,
            badgeIndex = 1,
            position = VelvetSegmentPosition.Middle,
            onClick = {
                if (!showAmbientDialog) {
                    showAmbientDialog = true
                    onDialogVisibilityChanged(true)
                }
            },
            modifier = Modifier.testTag("settings_home_ambient_row"),
            trailing = {
                Icon(
                    imageVector = AuralisIcons.Forward,
                    contentDescription = null,
                    tint = AuralisTheme.colors.contentSecondary,
                    modifier = Modifier.size(18.dp),
                )
            },
        )

        VelvetSegmentedPreferenceRow(
            title = "Reduce animations",
            subtitle = if (animationsDisabled) {
                "Instant transitions and static backdrops"
            } else {
                "Elastic springs, goo switches, and live AGSL shaders"
            },
            icon = AuralisIcons.Settings,
            badgeIndex = 2,
            position = VelvetSegmentPosition.Last,
            onClick = { AppearancePreferences.setAnimationsDisabled(context, !animationsDisabled) },
            modifier = Modifier.testTag("settings_reduce_animations_row"),
            trailing = {
                VelvetGooSwitch(
                    checked = animationsDisabled,
                    onCheckedChange = { disabled ->
                        AppearancePreferences.setAnimationsDisabled(context, disabled)
                    },
                    modifier = Modifier.testTag("settings_reduce_animations_switch"),
                )
            },
        )
    }

    if (showAmbientDialog) {
        VelvetSegmentedSelectionDialog(
            title = "Home ambient backdrop",
            options = HomeAmbientPreset.entries,
            selectedOption = homeAmbientPreset,
            optionLabel = { it.label },
            onSelect = { preset -> AppearancePreferences.setHomeAmbientPreset(context, preset) },
            onDismiss = {
                if (showAmbientDialog) {
                    showAmbientDialog = false
                    onDialogVisibilityChanged(false)
                }
            },
        )
    }
}

@Composable
private fun DiscoveryAndLyricsSection(
    onDialogVisibilityChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val quickPicksMode by AppearancePreferences.quickPicksMode.collectAsStateWithLifecycle()
    val romanizeLyrics by AppearancePreferences.romanizeLyricsEnabled.collectAsStateWithLifecycle()
    val hideExplicit by AppearancePreferences.hideExplicit.collectAsStateWithLifecycle()
    val hideVideos by AppearancePreferences.hideVideos.collectAsStateWithLifecycle()
    var showQuickPicksDialog by remember { mutableStateOf(false) }

    VelvetSegmentedGroup(title = "Discovery & Lyrics") {
        VelvetSegmentedPreferenceRow(
            title = "Quick picks mode",
            subtitle = quickPicksMode.label,
            icon = AuralisIcons.Shuffle,
            badgeIndex = 3,
            position = VelvetSegmentPosition.First,
            onClick = {
                if (!showQuickPicksDialog) {
                    showQuickPicksDialog = true
                    onDialogVisibilityChanged(true)
                }
            },
            modifier = Modifier.testTag("settings_quick_picks_mode_row"),
            trailing = {
                Icon(
                    imageVector = AuralisIcons.Forward,
                    contentDescription = null,
                    tint = AuralisTheme.colors.contentSecondary,
                    modifier = Modifier.size(18.dp),
                )
            },
        )

        VelvetSegmentedPreferenceRow(
            title = "Lyrics romanization",
            subtitle = if (romanizeLyrics) {
                "Show phonetic pronunciation below non-Latin lyrics"
            } else {
                "Original lyric script only"
            },
            icon = AuralisIcons.Lyrics,
            badgeIndex = 0,
            position = VelvetSegmentPosition.Middle,
            onClick = { AppearancePreferences.setRomanizeLyricsEnabled(context, !romanizeLyrics) },
            modifier = Modifier.testTag("settings_romanize_lyrics_row"),
            trailing = {
                VelvetGooSwitch(
                    checked = romanizeLyrics,
                    onCheckedChange = { enabled ->
                        AppearancePreferences.setRomanizeLyricsEnabled(context, enabled)
                    },
                    modifier = Modifier.testTag("settings_romanize_lyrics_switch"),
                )
            },
        )

        VelvetSegmentedPreferenceRow(
            title = "Hide explicit tracks",
            subtitle = "Filter explicit songs from mixes and recommendations",
            icon = AuralisIcons.Close,
            badgeIndex = 1,
            position = VelvetSegmentPosition.Middle,
            onClick = { AppearancePreferences.setHideExplicit(context, !hideExplicit) },
            modifier = Modifier.testTag("settings_hide_explicit_row"),
            trailing = {
                VelvetGooSwitch(
                    checked = hideExplicit,
                    onCheckedChange = { hide -> AppearancePreferences.setHideExplicit(context, hide) },
                    modifier = Modifier.testTag("settings_hide_explicit_switch"),
                )
            },
        )

        VelvetSegmentedPreferenceRow(
            title = "Hide music videos",
            subtitle = "Prefer audio tracks in discovery and auto-mix",
            icon = AuralisIcons.Queue,
            badgeIndex = 2,
            position = VelvetSegmentPosition.Last,
            onClick = { AppearancePreferences.setHideVideos(context, !hideVideos) },
            modifier = Modifier.testTag("settings_hide_videos_row"),
            trailing = {
                VelvetGooSwitch(
                    checked = hideVideos,
                    onCheckedChange = { hide -> AppearancePreferences.setHideVideos(context, hide) },
                    modifier = Modifier.testTag("settings_hide_videos_switch"),
                )
            },
        )
    }

    if (showQuickPicksDialog) {
        VelvetSegmentedSelectionDialog(
            title = "Quick picks mode",
            options = QuickPicksPreference.entries,
            selectedOption = quickPicksMode,
            optionLabel = { it.label },
            onSelect = { mode -> AppearancePreferences.setQuickPicksMode(context, mode) },
            onDismiss = {
                if (showQuickPicksDialog) {
                    showQuickPicksDialog = false
                    onDialogVisibilityChanged(false)
                }
            },
        )
    }
}

@Composable
private fun AccountContent(
    state: AuthState,
    isCheckingSubscription: Boolean,
    onSignIn: () -> Unit,
    onCheckSubscription: () -> Unit,
    onSignOut: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    when (state) {
        AuthState.Restoring -> Text(
            text = stringResource(R.string.feature_settings_checking_account),
            style = AuralisTheme.typography.bodySmall,
            color = colors.contentSecondary,
        )
        AuthState.SignedOut, AuthState.SessionExpired -> Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(
                text = stringResource(
                    if (state == AuthState.SignedOut) R.string.feature_settings_signed_out
                    else R.string.feature_settings_session_expired,
                ),
                style = AuralisTheme.typography.bodySmall,
                color = colors.contentSecondary,
            )
            GlassButton(
                text = stringResource(
                    if (state == AuthState.SignedOut) R.string.feature_settings_sign_in
                    else R.string.feature_settings_sign_in_again,
                ),
                onClick = onSignIn,
                modifier = Modifier.testTag("settings_sign_in_button"),
            )
        }
        is AuthState.SignedIn -> Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Artwork(uri = state.avatarUrl, contentDescription = null, shape = CircleShape, modifier = Modifier.size(44.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.name,
                        style = AuralisTheme.typography.itemTitle,
                        color = colors.contentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    state.handle?.let {
                        Text(
                            text = it,
                            style = AuralisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Monochrome True Dark Liquid Glass YouTube Premium Subscription & Audio Quality Status
            val badgeShape = RoundedCornerShape(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(badgeShape)
                    .background(Color.White.copy(alpha = if (state.isPremium) 0.10f else 0.05f))
                    .border(0.8.dp, DarkLiquidGlassPrismBorder, badgeShape)
                    .padding(horizontal = spacing.md, vertical = spacing.sm + 2.dp)
                    .testTag("settings_subscription_status_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                if (state.isPremium) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AuralisIcons.Saved,
                            contentDescription = stringResource(R.string.feature_settings_premium_active),
                            tint = Color(0xFF101012),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(
                            if (state.isPremium) R.string.feature_settings_premium_active
                            else R.string.feature_settings_standard_account,
                        ),
                        style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.contentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            if (state.isPremium) R.string.feature_settings_premium_quality_unlocked
                            else R.string.feature_settings_standard_quality_note,
                        ),
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                GlassButton(
                    text = stringResource(
                        if (isCheckingSubscription) R.string.feature_settings_checking_subscription
                        else R.string.feature_settings_check_subscription,
                    ),
                    icon = AuralisIcons.Retry,
                    enabled = !isCheckingSubscription,
                    onClick = onCheckSubscription,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_check_subscription_button"),
                )
                GlassButton(
                    text = stringResource(R.string.feature_settings_sign_out),
                    onClick = onSignOut,
                    modifier = Modifier.testTag("settings_sign_out_button"),
                )
            }
        }
    }
}

@Composable
private fun AppUpdatesSection(
    installedVersion: String,
    availableUpdate: AppRelease?,
    checkState: UpdateCheckUiState,
    onCheckForUpdates: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val isChecking = checkState is UpdateCheckUiState.Checking
    val cleanInstalled = installedVersion.trim().removePrefix("v").removePrefix("V")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.feature_settings_app_updates_section),
            style = AuralisTheme.typography.sectionTitle,
            color = colors.contentPrimary,
        )
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                val statusText = when {
                    availableUpdate != null -> stringResource(
                        R.string.feature_settings_update_found,
                        availableUpdate.version.toString(),
                    )
                    checkState is UpdateCheckUiState.UpToDate -> stringResource(
                        R.string.feature_settings_up_to_date,
                        cleanInstalled,
                    )
                    checkState is UpdateCheckUiState.Unavailable -> stringResource(
                        R.string.feature_settings_update_check_failed,
                    )
                    else -> stringResource(R.string.feature_settings_updates_idle_desc)
                }

                Text(
                    text = statusText,
                    style = AuralisTheme.typography.bodySmall,
                    color = if (availableUpdate != null) colors.contentPrimary else colors.contentSecondary,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (availableUpdate != null) {
                        GlassButton(
                            text = stringResource(
                                R.string.feature_settings_view_update,
                                availableUpdate.version.toString(),
                            ),
                            icon = AuralisIcons.Download,
                            onClick = onOpenUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_view_update_button"),
                        )
                        GlassIconButton(
                            icon = AuralisIcons.Retry,
                            contentDescription = stringResource(R.string.feature_settings_check_updates),
                            enabled = !isChecking,
                            onClick = onCheckForUpdates,
                            size = 48.dp,
                            style = GlassStyle.Floating,
                            modifier = Modifier.testTag("settings_recheck_updates_button"),
                        )
                    } else {
                        GlassButton(
                            text = stringResource(
                                if (isChecking) R.string.feature_settings_checking_updates
                                else R.string.feature_settings_check_updates,
                            ),
                            icon = AuralisIcons.Retry,
                            enabled = !isChecking,
                            onClick = onCheckForUpdates,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_check_updates_button"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityAndAboutContent(onOpenAbout: () -> Unit) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Text(
            text = stringResource(R.string.feature_settings_telegram_desc),
            style = AuralisTheme.typography.bodySmall,
            color = colors.contentSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            GlassButton(
                text = stringResource(R.string.feature_settings_join_telegram),
                icon = AuralisIcons.Telegram,
                onClick = { openTelegramUpdates(context) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_telegram_button"),
            )
            GlassButton(
                text = stringResource(R.string.feature_settings_about_button),
                icon = AuralisIcons.Forward,
                onClick = onOpenAbout,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_about_button"),
            )
        }
    }
}

/**
 * Sign-in: Google's own page inside a glass sheet, under a header that says what is happening.
 * It leaves as soon as the session is confirmed.
 */
@Composable
fun SignInScreen(
    onDone: () -> Unit,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { if (state == SignInState.Done) onDone() }
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    var progress by remember { mutableFloatStateOf(0f) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    GlassLayers(
        modifier = Modifier.fillMaxSize(),
        overlay = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = spacing.screenGutter, vertical = spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                GlassIconButton(
                    icon = AuralisIcons.Back,
                    contentDescription = stringResource(UiR.string.core_ui_back),
                    onClick = onDone,
                    style = GlassStyle.Floating,
                    modifier = Modifier.testTag("sign_in_back_button"),
                )
                Column {
                    Text(
                        stringResource(R.string.feature_settings_sign_in_title),
                        style = AuralisTheme.typography.itemTitle,
                        color = colors.contentPrimary,
                    )
                    Text(
                        stringResource(R.string.feature_settings_sign_in_note),
                        style = AuralisTheme.typography.itemSubtitle,
                        color = colors.contentSecondary,
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = spacing.screenGutter)
                .padding(top = 68.dp, bottom = LocalBottomChromePadding.current + spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            GlassSurface(modifier = Modifier.weight(1f).fillMaxWidth(), shape = AuralisTheme.shapes.extraLarge) {
                when {
                    state == SignInState.Failed -> MessageState(stringResource(R.string.feature_settings_sign_in_failed)) {
                        GlassButton(text = stringResource(R.string.feature_settings_sign_in_again), onClick = viewModel::retry)
                    }
                    state != SignInState.Browsing -> LoadingState()
                    loadFailed -> MessageState(stringResource(R.string.feature_settings_sign_in_offline)) {
                        GlassButton(
                            text = stringResource(UiR.string.core_ui_retry),
                            onClick = {
                                loadFailed = false
                                progress = 0f
                                attempt++
                            },
                        )
                    }
                    else -> {
                        key(attempt) {
                            SignInWebView(
                                onSession = viewModel::onSession,
                                dark = colors.isDark,
                                onProgress = { progress = it },
                                onLoadFailed = { loadFailed = true },
                                modifier = Modifier.fillMaxSize().clip(AuralisTheme.shapes.extraLarge),
                            )
                        }
                        if (progress < 1f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .drawBehind { drawRect(colors.contentPrimary, size = size.copy(width = size.width * progress)) },
                            )
                        }
                    }
                }
            }
        }
    }
}
