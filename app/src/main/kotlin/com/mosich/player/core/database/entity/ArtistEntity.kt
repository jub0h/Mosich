package com.mosich.player.core.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * Room entity for the "artists" table.
 *
 * Like "songs", this is a REBUILDABLE CACHE: it stores the result of
 * the remote enrichment (Deezer ID + image URL) so network requests
 * are not repeated. It holds no user-created data and is preserved
 * across updates by the real-migration policy (see AppDatabase).
 *
 * Semantics of [deezerId]:
 * - `[com.mosich.player.core.data.repository.ArtistImageRepository.NOT_FOUND_ID]`
 *   (-1) -> negative result: Deezer returned no reliable candidates
 *   (it is not queried again).
 * - > 0 -> real Deezer artist ID.
 *
 * [imageUrl] is the `picture_big` (500x500) URL of the candidate chosen
 * by DeezerClient's 4-step algorithm; `null` if the reliable candidate
 * had no image. The bytes are downloaded to `filesDir/artist_images/`
 * with an MD5(name) filename plus the extension detected from magic bytes.
 */
@Entity(tableName = "artists")
data class ArtistEntity(
    @PrimaryKey val name: String,
    val deezerId: Long,
    val imageUrl: String?,
    /** Epoch-seconds timestamp of the last remote resolution. */
    val updatedAt: Long
)