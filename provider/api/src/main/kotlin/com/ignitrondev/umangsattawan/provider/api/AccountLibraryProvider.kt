/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.provider.api

import com.ignitrondev.umangsattawan.domain.model.ListeningHistory
import com.ignitrondev.umangsattawan.domain.model.CatalogItem
import com.ignitrondev.umangsattawan.domain.model.LibraryCollection
import com.ignitrondev.umangsattawan.domain.model.Page

/**
 * The signed-in account's library on a provider (spec section 12.2). The `set` calls change the
 * user's real account. Calls fail with
 * [com.ignitrondev.umangsattawan.domain.repository.CatalogException], with reason `SignInRequired`
 * when there is no working session.
 */
interface AccountLibraryProvider {
    suspend fun history(): ListeningHistory

    suspend fun collection(collection: LibraryCollection, pageToken: String? = null): Page<CatalogItem>

    suspend fun isTrackLiked(trackId: String): Boolean

    suspend fun setTrackLiked(trackId: String, liked: Boolean)

    suspend fun setAlbumSaved(libraryPlaylistId: String, saved: Boolean)
}
