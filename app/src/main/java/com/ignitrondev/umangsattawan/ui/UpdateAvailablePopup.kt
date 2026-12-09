/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.ignitrondev.umangsattawan.R
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassFill
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassPrismBorder
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.domain.update.AppRelease
import com.ignitrondev.umangsattawan.domain.update.ReleaseMedia
import com.ignitrondev.umangsattawan.domain.update.ReleaseMediaType
import com.ignitrondev.umangsattawan.domain.update.isGitHubExtensionlessAttachment

/**
 * Floating Apple Liquid Glass "Update Available" popup shown over the app shell when a newer
 * release is published on GitHub Releases (`UmangSattawan/Velvet`).
 */
@Composable
internal fun UpdateAvailablePopup(
    visible: Boolean,
    installedVersion: String,
    release: AppRelease?,
    onDismiss: () -> Unit,
) {
    val showPopup = visible && release != null
    val context = LocalContext.current
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    var fullscreenImageUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showPopup) {
        if (!showPopup) {
            fullscreenImageUrl = null
        }
    }

    BackHandler(enabled = showPopup) {
        if (fullscreenImageUrl != null) {
            fullscreenImageUrl = null
        } else {
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = showPopup,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
    }

    AnimatedVisibility(
        visible = showPopup,
        enter = fadeIn(spring(dampingRatio = 0.88f, stiffness = 420f)) +
            scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 380f),
            ),
        exit = fadeOut(spring(stiffness = 460f)) +
            scaleOut(
                targetScale = 0.92f,
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 460f),
            ),
        modifier = Modifier.fillMaxSize(),
    ) {
        val currentRelease = release ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = spacing.lg),
            contentAlignment = Alignment.Center,
        ) {
            val popupShape = remember { RoundedCornerShape(30.dp) }
            val notesShape = remember { RoundedCornerShape(18.dp) }
            val laterInteraction = remember { MutableInteractionSource() }
            val updateInteraction = remember { MutableInteractionSource() }

            GlassSurface(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .testTag("update_available_popup")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = popupShape,
                style = GlassStyle.Floating,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkLiquidGlassFill)
                        .padding(spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    // Header: Luminous download emblem + title + version badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AuralisIcons.Download,
                                contentDescription = stringResource(R.string.update_available_title),
                                tint = Color(0xFF101012),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.update_available_title),
                                style = AuralisTheme.typography.sectionTitle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                ),
                                color = colors.contentPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val cleanInstalled = installedVersion.trim().removePrefix("v").removePrefix("V")
                            Box(
                                modifier = Modifier
                                    .clip(AuralisTheme.shapes.capsule)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(0.8.dp, DarkLiquidGlassPrismBorder, AuralisTheme.shapes.capsule)
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.update_version_transition,
                                        cleanInstalled.ifBlank { "1.0.0" },
                                        currentRelease.version.toString(),
                                    ),
                                    style = AuralisTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.3.sp,
                                    ),
                                    color = colors.contentPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Scrollable release notes + attached GitHub media card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(notesShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(0.8.dp, DarkLiquidGlassPrismBorder, notesShape)
                            .padding(horizontal = spacing.md, vertical = spacing.sm + 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.update_whats_new),
                            style = AuralisTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp,
                            ),
                            color = colors.contentSecondary,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (currentRelease.media.isNotEmpty()) {
                                currentRelease.media.forEachIndexed { index, item ->
                                    ReleaseMediaAttachment(
                                        media = item,
                                        index = index,
                                        onImageClick = { fullscreenImageUrl = it },
                                        onVideoClick = { openUpdateUrlInBrowser(context, it) },
                                    )
                                }
                            }

                            if (currentRelease.notes.isEmpty() && currentRelease.media.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.update_default_notes),
                                    style = AuralisTheme.typography.bodySmall,
                                    color = colors.contentSecondary,
                                )
                            } else if (currentRelease.notes.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    currentRelease.notes.forEach { note ->
                                        if (note.isHeading) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = note.text,
                                                style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                                                color = colors.contentPrimary,
                                            )
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 7.dp)
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.72f)),
                                                )
                                                Text(
                                                    text = note.text,
                                                    style = AuralisTheme.typography.bodySmall,
                                                    color = colors.contentSecondary,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Primary ("Update Now") & Secondary ("Later") Actions — minimum 48dp touch targets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(laterInteraction)
                                .clip(AuralisTheme.shapes.capsule)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(0.8.dp, DarkLiquidGlassPrismBorder, AuralisTheme.shapes.capsule)
                                .clickable(
                                    interactionSource = laterInteraction,
                                    indication = ripple(color = colors.contentPrimary, bounded = true),
                                    role = Role.Button,
                                    onClick = onDismiss,
                                )
                                .testTag("update_later_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.update_later_button),
                                style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.contentPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.35f)
                                .height(48.dp)
                                .pressScale(updateInteraction)
                                .clip(AuralisTheme.shapes.capsule)
                                .background(Color.White)
                                .clickable(
                                    interactionSource = updateInteraction,
                                    indication = ripple(color = Color(0xFF101012), bounded = true),
                                    role = Role.Button,
                                    onClick = {
                                        openUpdateUrlInBrowser(context, currentRelease.downloadUrl)
                                        onDismiss()
                                    },
                                )
                                .testTag("update_now_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp),
                            ) {
                                Icon(
                                    imageVector = AuralisIcons.Download,
                                    contentDescription = null,
                                    tint = Color(0xFF101012),
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.update_now_button),
                                    style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF101012),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen photo preview lightbox when the user taps an attached release screenshot
    AnimatedVisibility(
        visible = showPopup && fullscreenImageUrl != null,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val imageUrl = fullscreenImageUrl ?: return@AnimatedVisibility
        val dismissLightbox = { fullscreenImageUrl = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissLightbox,
                ),
        ) {
            AsyncImage(
                model = remember(imageUrl, context) {
                    ImageRequest.Builder(context)
                        .data(imageUrl)
                        .crossfade(true)
                        .build()
                },
                contentDescription = stringResource(R.string.update_media_image_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 64.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(0.8.dp, DarkLiquidGlassPrismBorder, CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClick = dismissLightbox,
                    )
                    .testTag("update_media_lightbox_close"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AuralisIcons.Close,
                    contentDescription = stringResource(R.string.update_media_close_preview),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ReleaseMediaAttachment(
    media: ReleaseMedia,
    index: Int,
    onImageClick: (String) -> Unit,
    onVideoClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = AuralisTheme.colors
    var imageFailed by remember(media.url) { mutableStateOf(false) }

    // GitHub's extensionless `user-attachments/assets/<uuid>` URLs can point to either a photo
    // or a video. If image decoding fails on an extensionless GitHub URL, seamlessly render it
    // as an interactive Video Preview card (never showing a broken frame or raw URL).
    val renderAsVideo = media.type == ReleaseMediaType.VIDEO ||
        (imageFailed && isGitHubExtensionlessAttachment(media.url))

    if (renderAsVideo) {
        ReleaseVideoPreviewCard(
            caption = media.caption,
            index = index,
            onClick = { onVideoClick(media.url) },
        )
        return
    }

    if (imageFailed) return

    val mediaShape = remember { RoundedCornerShape(14.dp) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 128.dp, max = 220.dp)
                .clip(mediaShape)
                .background(Color.White.copy(alpha = 0.05f))
                .border(0.8.dp, DarkLiquidGlassPrismBorder, mediaShape)
                .clickable(
                    role = Role.Image,
                    onClick = { onImageClick(media.url) },
                )
                .testTag("update_media_image_$index"),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = remember(media.url, context) {
                    ImageRequest.Builder(context)
                        .data(media.url)
                        .crossfade(true)
                        .build()
                },
                contentDescription = media.caption ?: stringResource(R.string.update_media_image_cd),
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 128.dp, max = 220.dp),
            )
        }
        val captionText = media.caption
        if (!captionText.isNullOrBlank()) {
            Text(
                text = captionText,
                style = AuralisTheme.typography.labelSmall,
                color = colors.contentSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ReleaseVideoPreviewCard(
    caption: String?,
    index: Int,
    onClick: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val cardShape = remember { RoundedCornerShape(14.dp) }
    val interaction = remember { MutableInteractionSource() }
    val gradient = remember {
        Brush.horizontalGradient(
            listOf(
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.04f),
            ),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .pressScale(interaction)
            .clip(cardShape)
            .background(gradient)
            .border(0.8.dp, DarkLiquidGlassPrismBorder, cardShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.contentPrimary, bounded = true),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("update_media_video_$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AuralisIcons.Play,
                contentDescription = caption ?: stringResource(R.string.update_media_video_title),
                tint = Color(0xFF101012),
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = caption?.takeIf { it.isNotBlank() } ?: stringResource(R.string.update_media_video_title),
                style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = colors.contentPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.update_media_video_subtitle),
                style = AuralisTheme.typography.labelSmall,
                color = colors.contentSecondary,
                maxLines = 1,
            )
        }
    }
}

private fun openUpdateUrlInBrowser(context: Context, url: String) {
    if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
