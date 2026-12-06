/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ignitrondev.umangsattawan.core.designsystem.component.Artwork
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassFill
import com.ignitrondev.umangsattawan.core.designsystem.component.DarkLiquidGlassPrismBorder
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassButton
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassStyle
import com.ignitrondev.umangsattawan.core.designsystem.component.GlassSurface
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.motion.pressScale
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme
import com.ignitrondev.umangsattawan.core.ui.formatDuration
import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.player.AudioStreamInfo
import com.ignitrondev.umangsattawan.domain.player.PlayerState
import java.util.Locale

/**
 * Interactive Liquid Glass Up Next / Queue overlay:
 * - Zero X close button and zero white handle bar (tap anywhere outside or press Back to dismiss).
 * - Silky spring slide-up + scale animation with bright Apple liquid-glass surface.
 */
@Composable
internal fun QueueOverlaySheet(
    visible: Boolean,
    state: PlayerState,
    onSelectTrack: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 360f),
        ) { it } +
            scaleIn(
                initialScale = 0.92f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 360f),
            ) +
            fadeIn(spring(dampingRatio = 0.90f, stiffness = 420f)),
        exit = slideOutVertically(
            animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
        ) { it } +
            scaleOut(targetScale = 0.94f, animationSpec = spring(stiffness = 460f)) +
            fadeOut(spring(stiffness = 460f)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = spacing.sm)
                .padding(bottom = bottomInset + spacing.sm),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val listState = rememberLazyListState()
            LaunchedEffect(visible, state.currentIndex) {
                if (visible && state.currentIndex in state.queue.indices) {
                    listState.scrollToItem(state.currentIndex.coerceAtLeast(0))
                }
            }

            val sheetShape = remember { RoundedCornerShape(30.dp) }
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.68f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = sheetShape,
                style = GlassStyle.Floating,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DarkLiquidGlassFill)
                        .padding(top = spacing.lg),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.lg, vertical = spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.feature_player_up_next),
                            style = AuralisTheme.typography.sectionTitle.copy(fontWeight = FontWeight.Bold),
                            color = colors.contentPrimary,
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .clip(AuralisTheme.shapes.capsule)
                                .background(Color.White.copy(alpha = 0.07f))
                                .border(0.8.dp, DarkLiquidGlassPrismBorder, AuralisTheme.shapes.capsule)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.feature_player_queue_count, state.queue.size),
                                style = AuralisTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.contentSecondary,
                                maxLines = 1,
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = spacing.md,
                            end = spacing.md,
                            top = spacing.sm,
                            bottom = spacing.lg,
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        itemsIndexed(
                            items = state.queue,
                            key = { index, item -> "${index}_${item.id}" },
                            contentType = { _, _ -> "queue_track_row" },
                        ) { index, item ->
                            QueueTrackRow(
                                track = item,
                                isCurrent = index == state.currentIndex,
                                onClick = { onSelectTrack(index) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueTrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val rowShape = AuralisTheme.shapes.medium
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(rowShape)
            .background(if (isCurrent) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .then(
                if (isCurrent) Modifier.border(0.8.dp, DarkLiquidGlassPrismBorder, rowShape) else Modifier,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = spacing.sm, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Artwork(
            uri = track.artworkUri,
            contentDescription = null,
            shape = AuralisTheme.shapes.small,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = AuralisTheme.typography.itemTitle.copy(
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                ),
                color = colors.contentPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artistNames.ifBlank { "Velvet" },
                style = AuralisTheme.typography.itemSubtitle,
                color = colors.contentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .clip(AuralisTheme.shapes.capsule)
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.feature_player_queue_playing),
                    style = AuralisTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF101012),
                )
            }
        } else {
            track.durationMs?.takeIf { it > 0L }?.let { ms ->
                Text(
                    text = formatDuration(ms),
                    style = AuralisTheme.typography.timestamp,
                    color = colors.contentTertiary,
                )
            }
        }
    }
}

/**
 * Floating iOS Liquid-Glass Track Details popup triggered by the 3-dot More button:
 * - Full backdrop behind blurs smoothly; tapping outside dismisses cleanly.
 * - Shows track identity (with single-line ellipsis), live YouTube Music high-quality audio
 *   stream telemetry (codec, bitrate kbps, sample rate, channels, size, loudness), artist shortcuts,
 *   and quick Share / Copy Link actions.
 */
@Composable
internal fun TrackDetailsGlassPopup(
    visible: Boolean,
    track: MusicTrack,
    streamInfo: AudioStreamInfo?,
    shareLink: String?,
    onArtistClick: (ArtistRef) -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val copiedMsg = stringResource(R.string.feature_player_link_copied)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.44f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(dampingRatio = 0.88f, stiffness = 420f)) +
            scaleIn(
                initialScale = 0.86f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
            ),
        exit = fadeOut(spring(stiffness = 460f)) +
            scaleOut(
                targetScale = 0.90f,
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 460f),
            ),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = spacing.lg),
            contentAlignment = Alignment.Center,
        ) {
            val popupShape = remember { RoundedCornerShape(30.dp) }
            val telemetryShape = remember { RoundedCornerShape(18.dp) }
            GlassSurface(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .testTag("player_more_popup")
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
                    // Header: Artwork + Ellipsized Title + Artists + Quality Tag
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Artwork(
                            uri = track.artworkUri,
                            contentDescription = null,
                            shape = AuralisTheme.shapes.medium,
                            modifier = Modifier.size(56.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = track.title,
                                style = AuralisTheme.typography.itemTitle.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                                color = colors.contentPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artistNames.ifBlank { "Velvet" },
                                style = AuralisTheme.typography.itemSubtitle,
                                color = colors.contentSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val isPremiumStream = streamInfo?.isPremiumQuality == true || (streamInfo?.bitrateKbps ?: 0) >= 200
                            Text(
                                text = stringResource(
                                    if (isPremiumStream) {
                                        R.string.feature_player_audio_quality_premium
                                    } else {
                                        R.string.feature_player_audio_quality
                                    },
                                ),
                                style = AuralisTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (isPremiumStream) colors.contentPrimary else colors.contentTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Live YouTube Music High-Quality Audio Telemetry Grid
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(telemetryShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(0.8.dp, DarkLiquidGlassPrismBorder, telemetryShape)
                            .padding(horizontal = spacing.md, vertical = spacing.sm + 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.feature_player_track_details),
                            style = AuralisTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp,
                            ),
                            color = colors.contentSecondary,
                        )
                        val codecText = streamInfo?.codec ?: "OPUS / AAC"
                        val bitrateText = streamInfo?.bitrateKbps?.let { "$it kbps" } ?: "High (Max available)"
                        val sampleRateText = streamInfo?.sampleRateHz?.let { hz ->
                            String.format(Locale.US, "%.1f kHz", hz / 1000.0)
                        } ?: "48.0 kHz"
                        val channelText = when (streamInfo?.channelCount) {
                            1 -> stringResource(R.string.feature_player_mono)
                            else -> stringResource(R.string.feature_player_stereo)
                        }
                        val sizeText = streamInfo?.contentLengthBytes?.takeIf { it > 0L }?.let { bytes ->
                            val mb = bytes / (1024.0 * 1024.0)
                            String.format(Locale.US, "%.2f MB", mb)
                        }
                        val loudnessText = streamInfo?.loudnessDb?.let { db ->
                            String.format(Locale.US, "%.1f dB", db)
                        }

                        DetailMetricRow(stringResource(R.string.feature_player_codec), codecText)
                        DetailMetricRow(stringResource(R.string.feature_player_bitrate), bitrateText)
                        DetailMetricRow(stringResource(R.string.feature_player_sample_rate), "$sampleRateText • $channelText")
                        if (sizeText != null) {
                            DetailMetricRow(stringResource(R.string.feature_player_size), sizeText)
                        }
                        if (loudnessText != null) {
                            DetailMetricRow(stringResource(R.string.feature_player_loudness), loudnessText)
                        }
                    }

                    // Individual Artist Quick-Jump Rows
                    if (track.artists.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            track.artists.forEach { artist ->
                                val artistInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(artistInteraction)
                                        .clip(AuralisTheme.shapes.medium)
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .border(0.8.dp, DarkLiquidGlassPrismBorder, AuralisTheme.shapes.medium)
                                        .clickable(
                                            interactionSource = artistInteraction,
                                            indication = null,
                                        ) {
                                            onDismiss()
                                            onArtistClick(artist)
                                        }
                                        .padding(horizontal = spacing.md, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.feature_player_view_artist, artist.name),
                                        style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.Medium),
                                        color = colors.contentPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = AuralisIcons.Forward,
                                        contentDescription = null,
                                        tint = colors.contentSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Quick Action Row: Share + Copy Link
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        GlassButton(
                            text = stringResource(R.string.feature_player_share),
                            icon = AuralisIcons.Share,
                            onClick = {
                                onDismiss()
                                onShare()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (!shareLink.isNullOrBlank()) {
                            GlassButton(
                                text = stringResource(R.string.feature_player_copy_link),
                                icon = AuralisIcons.Link,
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText(track.title, shareLink))
                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = AuralisTheme.typography.itemSubtitle,
            color = AuralisTheme.colors.contentSecondary,
        )
        Text(
            text = value,
            style = AuralisTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
            color = AuralisTheme.colors.contentPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
