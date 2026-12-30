/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.recommendation

import com.ignitrondev.umangsattawan.core.database.entity.AlbumPlaySummary
import com.ignitrondev.umangsattawan.core.database.entity.ArtistEntity
import com.ignitrondev.umangsattawan.core.database.entity.SongEntity
import com.ignitrondev.umangsattawan.domain.model.AlbumRef
import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.ContentFilterConfig
import com.ignitrondev.umangsattawan.domain.model.MusicAlbum
import com.ignitrondev.umangsattawan.domain.model.MusicArtist
import com.ignitrondev.umangsattawan.domain.model.MusicPlaylist
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import java.util.Locale

private const val DEFAULT_SOURCE_ID = "youtube"

internal fun MusicTrack.toSongEntity(
    nowMs: Long = System.currentTimeMillis(),
    playDeltaMs: Long = 0L,
): SongEntity = SongEntity(
    id = id,
    title = title,
    durationSec = ((durationMs ?: 0L) / 1000L).toInt().coerceAtLeast(0),
    thumbnailUrl = artworkUri,
    albumId = album?.id,
    albumName = album?.title,
    artistText = artists.joinToString(", ") { it.name },
    artistIdsCsv = artists.joinToString(",") { it.id.orEmpty() },
    isExplicit = isExplicit,
    isVideo = isVideo,
    totalPlayTime = playDeltaMs,
    lastPlayedAt = nowMs,
)

internal fun MusicTrack.toArtistEntities(): List<ArtistEntity> =
    artists.mapNotNull { ref ->
        val artistId = ref.id?.takeIf { it.isNotBlank() }
            ?: "local_artist:${ref.name.trim().lowercase(Locale.ROOT)}"
        if (ref.name.isBlank()) null
        else ArtistEntity(id = artistId, name = ref.name.trim(), thumbnailUrl = artworkUri)
    }

internal fun SongEntity.toMusicTrack(): MusicTrack {
    val names = artistText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val ids = artistIdsCsv.split(",").map { it.trim().ifEmpty { null } }
    val refs = names.mapIndexed { idx, name ->
        ArtistRef(
            id = ids.getOrNull(idx)?.takeUnless { it.startsWith("local_artist:") },
            name = name,
        )
    }
    return MusicTrack(
        id = id,
        sourceId = DEFAULT_SOURCE_ID,
        title = title,
        artists = refs,
        album = albumName?.takeIf { it.isNotBlank() }?.let { AlbumRef(id = albumId, title = it) },
        durationMs = durationSec.takeIf { it > 0 }?.toLong()?.times(1000L),
        artworkUri = thumbnailUrl,
        isVideo = isVideo,
        isExplicit = isExplicit,
    )
}

internal fun ArtistEntity.toArtistSummary(): MusicArtist = MusicArtist(
    id = id,
    sourceId = DEFAULT_SOURCE_ID,
    name = name,
    artworkUri = thumbnailUrl,
    subtitle = null,
)

internal fun AlbumPlaySummary.toAlbumSummary(): MusicAlbum = MusicAlbum(
    id = albumId,
    sourceId = DEFAULT_SOURCE_ID,
    title = albumName,
    artists = artistText.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { ArtistRef(id = null, name = it) },
    year = null,
    artworkUri = thumbnailUrl,
)

internal fun MusicTrack.passesContentFilter(
    blockedArtistIds: Set<String>,
    filter: ContentFilterConfig,
    dislikedSongIds: Set<String> = emptySet(),
): Boolean {
    if (id in dislikedSongIds) return false
    if (filter.hideVideos && isVideo) return false
    if (filter.hideExplicit && isExplicit) return false
    if (blockedArtistIds.isNotEmpty()) {
        val blocked = artists.any { ref ->
            val id = ref.id?.takeIf { it.isNotBlank() }
                ?: "local_artist:${ref.name.trim().lowercase(Locale.ROOT)}"
            id in blockedArtistIds
        }
        if (blocked) return false
    }
    return true
}

internal fun CatalogItem.passesContentFilter(
    blockedArtistIds: Set<String>,
    filter: ContentFilterConfig,
    dislikedSongIds: Set<String> = emptySet(),
): Boolean = when (this) {
    is MusicTrack -> passesContentFilter(blockedArtistIds, filter, dislikedSongIds)
    is MusicArtist -> id !in blockedArtistIds
    is MusicAlbum -> {
        if (filter.hideExplicit && isExplicit) return false
        blockedArtistIds.isEmpty() || artists.none { ref ->
            val id = ref.id?.takeIf { it.isNotBlank() }
                ?: "local_artist:${ref.name.trim().lowercase(Locale.ROOT)}"
            id in blockedArtistIds
        }
    }
    is MusicPlaylist -> true
}
