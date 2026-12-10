package com.mosich.player.core.database.entity

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Room entity for the "playlists" table.
 *
 * Unlike "songs" and "artists", this table holds USER-CREATED DATA
 * explicitly; it is not a rebuildable cache. Future migrations over
 * this table must preserve the user's data (see AppDatabase).
 *
 * ## Field semantics
 * - [id]: autoincrement, stable Room PK.
 * - [name]: visible playlist name; the UNIQUE index guarantees that no
 *   two playlists share a name (schema-level validation, also enforced
 *   in [com.mosich.player.core.data.repository.PlaylistRepository]).
 * - [createdAt]: epoch-seconds creation timestamp.
 * - [updatedAt]: epoch-seconds timestamp of the last modification
 *   (rename, reorder, song addition/removal).
 *
 * The order of songs inside a playlist does NOT live here: it is kept
 * in [PlaylistSongEntity.position].
 */
@Entity(
    tableName = "playlists",
    indices = [Index(value = ["name"], unique = true)]
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long
)