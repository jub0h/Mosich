package com.mosich.player.core.data.repository

import com.mosich.player.core.database.AppDatabase
import com.mosich.player.core.database.dao.PlaylistDao
import com.mosich.player.core.database.entity.PlaylistEntity
import com.mosich.player.core.database.entity.PlaylistSongEntity
import com.mosich.player.core.database.dao.SongDao
import com.mosich.player.core.model.Playlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * User playlist repository: orchestrates data access through [PlaylistDao]
 * and [SongDao], applies integrity validations and exposes a reactive Flow
 * of [Playlist] ready to consume from the UI.
 *
 * ## User data
 * Playlists are USER DATA (not a rebuildable cache). The repository is the
 * layer responsible for:
 * - Validating unique names before inserting or renaming.
 * - Validating that a song is not twice in the same playlist.
 * - Keeping the order of songs inside each playlist through the `position`
 *   field of [PlaylistSongEntity].
 * - Updating the `updatedAt` timestamp on every modification.
 *
 * ## Reactive playlist Flow
 * [playlists] combines:
 * - `PlaylistDao.getAllPlaylists()` — the playlist list.
 * - `PlaylistDao.getSongCounts()` — counts per playlistId.
 *
 * Any change to playlists or their songs triggers a new Flow emission, so
 * the UI does not need to refresh manually.
 *
 * ## Operations
 * - [createPlaylist]: inserts a new playlist (validates unique name).
 * - [renamePlaylist]: changes the name (validates unique name excluding the
 *   current id).
 * - [deletePlaylist]: deletes the playlist (CASCADE removes playlist_songs).
 * - [addSong]: adds a song at the end (validates duplicates).
 * - [removeSong]: removes a song and renumbers positions.
 * - [reorder]: reorganizes the full song list according to the given id
 *   order (useful for drag & drop).
 *
 * All operations are suspend and throw [IllegalArgumentException] if
 * validation fails (duplicate name, song already present, etc.); the UI
 * must catch them and show the corresponding message.
 */
@Singleton
class PlaylistRepository @Inject constructor(
    private val appDatabase: AppDatabase
) {
    private val playlistDao: PlaylistDao = appDatabase.playlistDao()
    private val songDao: SongDao = appDatabase.songDao()

    /**
     * Reactive Flow of all playlists with their song count, ordered by
     * creation date descending.
     *
     * Re-emitted automatically when:
     * - A playlist is created, renamed or deleted.
     * - A song is added, removed or reordered inside any playlist.
     */
    val playlists: Flow<List<Playlist>> = combine(
        playlistDao.getAllPlaylists(),
        playlistDao.getSongCounts()
    ) { entities, counts ->
        val countMap = counts.associate { it.playlistId to it.count }
        entities.map { entity ->
            Playlist.fromEntity(entity, countMap[entity.id] ?: 0)
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Reactive playlist search by partial match on the name. Used by the
     * global search screen.
     *
     * @param query Search text (no wildcards; they are added here).
     * @return Reactive Flow that re-emits when the query changes or when
     *         the playlists table changes.
     */
    fun searchPlaylists(query: String): Flow<List<Playlist>> {
        val pattern = "%${query.trim()}%"
        return combine(
            playlistDao.searchPlaylists(pattern),
            playlistDao.getSongCounts()
        ) { entities, counts ->
            val countMap = counts.associate { it.playlistId to it.count }
            entities.map { entity ->
                Playlist.fromEntity(entity, countMap[entity.id] ?: 0)
            }
        }.flowOn(Dispatchers.IO)
    }

    /**
     * Creates a new playlist with the given name.
     *
     * @throws IllegalArgumentException if a playlist with the same name
     *         already exists (validation reinforced by the UNIQUE
     *         constraint of the "playlists" table).
     */
    suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "El nombre de la playlist no puede estar vacío" }
        require(!playlistDao.existsByName(trimmed)) {
            "Ya existe una playlist con el nombre '$trimmed'"
        }
        val now = System.currentTimeMillis() / 1000
        val entity = PlaylistEntity(
            name = trimmed,
            createdAt = now,
            updatedAt = now
        )
        playlistDao.insertPlaylist(entity)
    }

    /**
     * Renames an existing playlist.
     *
     * @throws IllegalArgumentException if the new name already exists in
     *         another playlist.
     */
    suspend fun renamePlaylist(id: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "El nombre de la playlist no puede estar vacío" }
        require(!playlistDao.existsByNameExcluding(trimmed, id)) {
            "Ya existe una playlist con el nombre '$trimmed'"
        }
        val current = playlistDao.getPlaylistById(id)
            ?: throw IllegalArgumentException("La playlist con id=$id no existe")
        val now = System.currentTimeMillis() / 1000
        playlistDao.updatePlaylist(
            current.copy(name = trimmed, updatedAt = now)
        )
    }

    /** Deletes a playlist; its songs are removed by CASCADE. */
    suspend fun deletePlaylist(id: Long) = withContext(Dispatchers.IO) {
        val current = playlistDao.getPlaylistById(id) ?: return@withContext
        playlistDao.deletePlaylist(current)
    }

    /**
     * Adds a song at the end of the playlist.
     *
     * @throws IllegalArgumentException if the song is already in the
     *         playlist (validation reinforced by the composite PK).
     */
    suspend fun addSong(playlistId: Long, songId: Long) = withContext(Dispatchers.IO) {
        require(!playlistDao.containsSong(playlistId, songId)) {
            "La canción ya está en esta playlist"
        }
        val currentIds = playlistDao.getSongIdsInPlaylist(playlistId)
        val nextPosition = currentIds.size
        playlistDao.insertSongInPlaylist(
            PlaylistSongEntity(playlistId, songId, nextPosition)
        )
        // Update the playlist's updatedAt
        val current = playlistDao.getPlaylistById(playlistId)
        if (current != null) {
            val now = System.currentTimeMillis() / 1000
            playlistDao.updatePlaylist(current.copy(updatedAt = now))
        }
    }

    /**
     * Removes a song from the playlist and renumbers the following
     * positions to keep continuity (no gaps).
     */
    suspend fun removeSong(playlistId: Long, songId: Long) = withContext(Dispatchers.IO) {
        // Get the current position before deleting in order to renumber
        val currentIds = playlistDao.getSongIdsInPlaylist(playlistId)
        val index = currentIds.indexOf(songId)
        if (index < 0) return@withContext
        playlistDao.removeSongFromPlaylist(playlistId, songId)
        // Renumber the following positions
        for (i in (index + 1) until currentIds.size) {
            val sid = currentIds[i]
            playlistDao.updateSongPosition(
                PlaylistSongEntity(playlistId, sid, i - 1)
            )
        }
        // Update updatedAt
        val current = playlistDao.getPlaylistById(playlistId)
        if (current != null) {
            val now = System.currentTimeMillis() / 1000
            playlistDao.updatePlaylist(current.copy(updatedAt = now))
        }
    }

    /**
     * Reorders the playlist's songs according to the given id order.
     * Useful for drag & drop from the UI: the UI sends the id list in the
     * new order and the repository updates each row's `position`.
     *
     * @param orderedSongIds List of song ids in the desired order. Must
     *                       contain exactly the songs currently in the
     *                       playlist.
     * @throws IllegalArgumentException if the list does not match the
     *         playlist's current songs.
     */
    suspend fun reorder(playlistId: Long, orderedSongIds: List<Long>) =
        withContext(Dispatchers.IO) {
            val currentIds = playlistDao.getSongIdsInPlaylist(playlistId).toSet()
            require(orderedSongIds.toSet() == currentIds) {
                "La lista de ids no coincide con las canciones actuales de la playlist"
            }
            orderedSongIds.forEachIndexed { newIndex, songId ->
                playlistDao.updateSongPosition(
                    PlaylistSongEntity(playlistId, songId, newIndex)
                )
            }
            // Update updatedAt
            val current = playlistDao.getPlaylistById(playlistId)
            if (current != null) {
                val now = System.currentTimeMillis() / 1000
                playlistDao.updatePlaylist(current.copy(updatedAt = now))
            }
        }

    /**
     * Returns the playlist's songs ordered by position, already resolved
     * to [com.mosich.player.core.model.Song]. If a song was removed from
     * the library (FK CASCADE removed it from playlist_songs), it simply
     * does not appear.
     */
    suspend fun getSongsInPlaylist(playlistId: Long): List<com.mosich.player.core.model.Song> =
        withContext(Dispatchers.IO) {
            val songIds = playlistDao.getSongIdsInPlaylist(playlistId)
            if (songIds.isEmpty()) return@withContext emptyList()
            val entities = songDao.getByIds(songIds)
            // Preserve the playlist order (getByIds does not guarantee it)
            val byId = entities.associateBy { it.id }
            songIds.mapNotNull { id -> byId[id]?.toSong() }
        }
}