/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassFill
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassPrismBorder
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassCard
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassIconButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassLayers
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import kotlinx.coroutines.delay
import com.ignitrondev.umangsattawan.core.ui.R as UiR

internal const val VELVET_TELEGRAM_URL = "https://t.me/+HaMHRr8n1844NmY1"
internal const val VELVET_UPI_ID = "notumang@fam"
internal const val VELVET_CREATOR_NAME = "Umang Sattawan"

/** Opens Telegram channel directly in Telegram app if installed, falling back to browser/Play Store. */
internal fun openTelegramUpdates(context: Context) {
    val uri = Uri.parse(VELVET_TELEGRAM_URL)
    val telegramPackages = listOf("org.telegram.messenger", "org.thunderdog.challegram", "org.telegram.messenger.web")
    for (pkg in telegramPackages) {
        if (context.packageManager.getLaunchIntentForPackage(pkg) != null) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
            }
        }
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        val storeUri = Uri.parse("market://details?id=org.telegram.messenger")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, storeUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** Launches any installed UPI payment app for Umang Sattawan (notumang@fam), with clipboard fallback. */
internal fun launchUpiDonation(context: Context) {
    val upiUri = Uri.Builder()
        .scheme("upi")
        .authority("pay")
        .appendQueryParameter("pa", VELVET_UPI_ID)
        .appendQueryParameter("pn", VELVET_CREATOR_NAME)
        .appendQueryParameter("tn", "Support Velvet Music")
        .appendQueryParameter("cu", "INR")
        .build()

    val baseIntent = Intent(Intent.ACTION_VIEW, upiUri).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    // First query visible UPI handlers; if multiple, show system chooser, if one, open directly.
    val resolved = runCatching {
        context.packageManager.queryIntentActivities(baseIntent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrDefault(emptyList())

    try {
        when {
            resolved.size == 1 -> {
                val target = resolved.first().activityInfo
                val direct = Intent(baseIntent).setClassName(target.packageName, target.name)
                context.startActivity(direct)
                return
            }
            resolved.size > 1 -> {
                val chooser = Intent.createChooser(baseIntent, "Pay with UPI").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                return
            }
            else -> {
                // Even if package visibility hides UPI apps from queryIntentActivities on some OEM ROMs,
                // firing the chooser directly lets the Android system resolver pick any installed UPI app.
                val chooser = Intent.createChooser(
                    Intent(Intent.ACTION_VIEW, upiUri),
                    "Pay with UPI",
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                return
            }
        }
    } catch (_: ActivityNotFoundException) {
        // Fall through to clipboard copy below when no UPI app is installed.
    } catch (_: SecurityException) {
    }
    copyUpiIdToClipboard(context)
}

internal fun copyUpiIdToClipboard(context: Context) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Velvet UPI ID", VELVET_UPI_ID))
    Toast.makeText(context, context.getString(R.string.feature_settings_upi_copied), Toast.LENGTH_SHORT).show()
}

/** Clean monochrome Velvet True Dark Liquid Glass UPI badge. */
@Composable
internal fun UpiLogoBadge(modifier: Modifier = Modifier) {
    val colors = AuralisTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(DarkLiquidGlassFill)
            .border(
                width = 0.8.dp,
                brush = DarkLiquidGlassPrismBorder,
                shape = RoundedCornerShape(11.dp),
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "UPI",
            style = AuralisTheme.typography.label.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
            ),
            color = colors.contentPrimary,
        )
        Canvas(modifier = Modifier.size(width = 16.dp, height = 14.dp)) {
            val w = size.width
            val h = size.height
            val firstChevron = Path().apply {
                moveTo(w * 0.08f, h * 0.10f)
                lineTo(w * 0.56f, h * 0.50f)
                lineTo(w * 0.08f, h * 0.90f)
                lineTo(w * 0.28f, h * 0.50f)
                close()
            }
            val secondChevron = Path().apply {
                moveTo(w * 0.44f, h * 0.10f)
                lineTo(w * 0.94f, h * 0.50f)
                lineTo(w * 0.44f, h * 0.90f)
                lineTo(w * 0.64f, h * 0.50f)
                close()
            }
            drawPath(firstChevron, colors.contentPrimary.copy(alpha = 0.88f))
            drawPath(secondChevron, colors.contentSecondary.copy(alpha = 0.68f))
        }
    }
}

/** Shared UPI support card used both in Settings and on the About screen. */
@Composable
internal fun UpiSupportCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm + 2.dp),
                ) {
                    UpiLogoBadge()
                    Column {
                        Text(
                            text = stringResource(R.string.feature_settings_support_title),
                            style = AuralisTheme.typography.itemTitle,
                            color = colors.contentPrimary,
                        )
                        Text(
                            text = VELVET_UPI_ID,
                            style = AuralisTheme.typography.labelSmall,
                            color = colors.contentSecondary,
                            modifier = Modifier.clickable { copyUpiIdToClipboard(context) },
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.feature_settings_support_desc),
                style = AuralisTheme.typography.bodySmall,
                color = colors.contentSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassButton(
                    text = stringResource(R.string.feature_settings_donate_upi),
                    icon = AuralisIcons.Liked,
                    onClick = { launchUpiDonation(context) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_upi_donate_button"),
                )
                GlassIconButton(
                    icon = AuralisIcons.Link,
                    contentDescription = stringResource(R.string.feature_settings_copy_upi),
                    onClick = { copyUpiIdToClipboard(context) },
                )
            }
        }
    }
}

/**
 * Animated Velvet Glass About screen honoring Umang Sattawan, Velvet branding, Telegram updates,
 * and direct UPI support (notumang@fam).
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var showHero by remember { mutableStateOf(false) }
    var showCreator by remember { mutableStateOf(false) }
    var showSupport by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        showHero = true
        delay(80)
        showCreator = true
        delay(80)
        showSupport = true
    }

    val cardEnter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
        slideInVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) { it / 4 }

    GlassLayers(
        modifier = Modifier.fillMaxSize(),
        overlay = {
            GlassIconButton(
                icon = AuralisIcons.Back,
                contentDescription = stringResource(UiR.string.core_ui_back),
                onClick = onBack,
                style = GlassStyle.Floating,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = top + spacing.md, start = spacing.screenGutter)
                    .testTag("about_back_button"),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = spacing.screenGutter,
                    end = spacing.screenGutter,
                    top = top + spacing.md,
                    bottom = LocalBottomChromePadding.current + spacing.xl,
                ),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            Row(
                modifier = Modifier.padding(start = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.feature_settings_about_title),
                    style = AuralisTheme.typography.screenTitle,
                    color = colors.contentPrimary,
                )
            }

        AnimatedVisibility(visible = showHero, enter = cardEnter) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.9f)),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(com.ignitrondev.umangsattawan.core.designsystem.theme.rememberActiveVelvetMarkRes()),
                            contentDescription = "Velvet logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Velvet",
                            style = AuralisTheme.typography.sectionTitle.copy(fontWeight = FontWeight.Bold),
                            color = colors.contentPrimary,
                        )
                        Box(
                            modifier = Modifier
                                .clip(AuralisTheme.shapes.capsule)
                                .background(colors.selection)
                                .border(1.dp, colors.borderSubtle, AuralisTheme.shapes.capsule)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "v${viewModel.installedVersion}",
                                style = AuralisTheme.typography.labelSmall,
                                color = colors.contentSecondary,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.feature_settings_about_tagline),
                        style = AuralisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                }
            }
        }

        AnimatedVisibility(visible = showCreator, enter = cardEnter) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.feature_settings_about_creator_label),
                            style = AuralisTheme.typography.labelSmall,
                            color = colors.contentTertiary,
                        )
                        Text(
                            text = stringResource(R.string.feature_settings_about_creator_name),
                            style = AuralisTheme.typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.contentPrimary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.feature_settings_about_creator_bio),
                        style = AuralisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                    GlassButton(
                        text = stringResource(R.string.feature_settings_join_telegram),
                        icon = AuralisIcons.Telegram,
                        onClick = { openTelegramUpdates(context) },
                    )
                }
            }
        }

        AnimatedVisibility(visible = showSupport, enter = cardEnter) {
            UpiSupportCard()
        }
    }
    }
}
