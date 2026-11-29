/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.core.database.dao.PlaybackQueueDao
import com.ignitrondev.umangsattawan.core.database.entity.QueueItemEntity
import com.ignitrondev.umangsattawan.core.database.entity.QueueItemEntity.Companion.LIST_SEPARATOR
import com.ignitrondev.umangsattawan.core.database.entity.QueueStateEntity
import com.ignitrondev.umangsattawan.domain.model.AlbumRef
import com.ignitrondev.umangsattawan.domain.model.ArtistRef
import com.ignitrondev.umangsattawan.domain.model.MusicTrack
import com.ignitrondev.umangsattawan.domain.player.PlaybackSnapshot
import com.ignitrondev.umangsattawan.domain.player.RepeatMode
import com.ignitrondev.umangsattawan.domain.repository.PlaybackSnapshotRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class RoomPlaybackSnapshotRepository @Inject constructor(
    private val dao: PlaybackQueueDao,
) : PlaybackSnapshotRepository {

    override suspend fun load(): PlaybackSnapshot? = withContext(Dispatchers.IO) {
        val queue = dao.items().map { it.toTrack() }
        if (queue.isEmpty()) return@withContext null
        val state = dao.state()
        PlaybackSnapshot(
            queue = queue,
            currentIndex = (state?.currentIndex ?: 0).coerceIn(0, queue.lastIndex),
            positionMs = (state?.positionMs ?: 0L).coerceAtLeast(0L),
            shuffleEnabled = state?.shuffleEnabled ?: false,
            repeatMode = state?.repeatMode?.let { saved -> RepeatMode.entries.find { it.name == saved } } ?: RepeatMode.OFF,
        )
    }

    override suspend fun saveQueue(queue: List<MusicTrack>) = withContext(Dispatchers.IO) {
        dao.replaceItems(queue.mapIndexed { position, track -> track.toEntity(position) })
    }

    override suspend fun saveProgress(currentIndex: Int, positionMs: Long, shuffleEnabled: Boolean, repeatMode: RepeatMode) =
        withContext(Dispatchers.IO) {
            dao.upsertState(
                QueueStateEntity(
                    currentIndex = currentIndex,
                    positionMs = positionMs,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode.name,
                ),
            )
        }
}

internal fun MusicTrack.toEntity(position: Int) = QueueItemEntity(
    position = position,
    trackId = id,
    sourceId = sourceId,
    title = title,
    artistNames = artists.joinToString(LIST_SEPARATOR.toString()) { it.name },
    artistIds = artists.joinToString(LIST_SEPARATOR.toString()) { it.id.orEmpty() },
    albumId = album?.id,
    albumTitle = album?.title,
    durationMs = durationMs,
    artworkUri = artworkUri,
    isVideo = isVideo,
    isExplicit = isExplicit,
)

internal fun QueueItemEntity.toTrack(): MusicTrack {
    val names = if (artistNames.isEmpty()) emptyList() else artistNames.split(LIST_SEPARATOR)
    val ids = artistIds.split(LIST_SEPARATOR)
    return MusicTrack(
        id = trackId,
        sourceId = sourceId,
        title = title,
        artists = names.mapIndexed { index, name -> ArtistRef(ids.getOrNull(index)?.ifEmpty { null }, name) },
        album = albumTitle?.let { AlbumRef(albumId, it) },
        durationMs = durationMs,
        artworkUri = artworkUri,
        isVideo = isVideo,
        isExplicit = isExplicit,
    )
}
