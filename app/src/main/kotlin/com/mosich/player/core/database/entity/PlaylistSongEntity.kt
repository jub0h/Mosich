package com.mosich.player.core.database.entity

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

/**
 * Room entity for the "playlist_songs" relation table.
 *
 * Maps the N:M relationship between playlists and songs with a
 * [position] field that keeps the insertion order (or the user's
 * manual reordering).
 *
 * ## Keys and indices
 * - **Composite PK** `(playlistId, songId)`: guarantees the same song
 *   is not twice in the same playlist (schema-level validation, also
 *   enforced in [com.mosich.player.core.data.repository.PlaylistRepository]).
 * - **FK to "playlists"** with CASCADE on delete: deleting a playlist
 *   automatically removes its relation rows.
 * - **FK to "songs" with CASCADE on delete**: if a song is removed from
 *   the library (file deleted from disk), it is also removed from every
 *   playlist that contained it (no playlists with broken references).
 * - **Index on (playlistId, position)**: lets a playlist's songs be
 *   ordered by position in a single query.
 *
 * ## User data
 * Like [PlaylistEntity], this table holds user-created data. Future
 * migrations must preserve its content.
 */
@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlistId", "position"]),
        Index(value = ["songId"])
    ]
)
data class PlaylistSongEntity(
    val playlistId: Long,
    val songId: Long,
    val position: Int
)