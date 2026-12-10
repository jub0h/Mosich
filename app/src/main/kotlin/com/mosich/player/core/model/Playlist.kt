package com.mosich.player.core.model

import com.mosich.player.core.database.entity.PlaylistEntity

/**
 * Domain model of a playlist.
 *
 * Joins the data persisted in [PlaylistEntity] with the list of [Song]
 * resolved from [com.mosich.player.core.database.dao.SongDao] (through
 * the "playlist_songs" relations).
 *
 * Mapping from [PlaylistEntity] to this model is done by
 * [com.mosich.player.core.data.repository.PlaylistRepository], keeping
 * the DAO free of domain logic.
 *
 * @param songCount Number of songs in the playlist. Does not depend on
 *                  the [songs] list being loaded (useful for the UI when
 *                  counters are shown without loading every song of each
 *                  playlist).
 */
data class Playlist(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val songCount: Int,
    val songs: List<Song> = emptyList()
) {
    /** Maps a database entity to the domain model. */
    companion object {
        fun fromEntity(entity: PlaylistEntity, songCount: Int): Playlist = Playlist(
            id = entity.id,
            name = entity.name,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            songCount = songCount
        )
    }
}