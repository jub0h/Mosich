package com.mosich.player.core.database.dao

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.mosich.player.core.database.entity.PlaylistEntity
import com.mosich.player.core.database.entity.PlaylistSongEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the "playlists" and "playlist_songs" tables.
 *
 * Works with [PlaylistEntity] and [PlaylistSongEntity]; mapping to the
 * domain model [com.mosich.player.core.model.Playlist] is done by the
 * repository (upper layer), keeping the DAO limited to data access.
 *
 * ## User data
 * Every operation here acts on user-created data. The repository handles
 * validation (unique names, no duplicate songs) before calling these
 * methods.
 */
@Dao
interface PlaylistDao {

    // ===== Playlists =====

    /** Inserts a new playlist and returns its autoincrement id. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    /** Updates an existing playlist (name, updatedAt). */
    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    /** Deletes a playlist; playlist_songs rows are removed by CASCADE. */
    @Delete
    suspend fun deletePlaylist(playlist: PlaylistEntity)

    /** All playlists ordered by creation date descending (reactive). */
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun getAllPlaylists(): Flow<List<PlaylistEntity>>

    /** One playlist by its id; null if it does not exist. */
    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getPlaylistById(id: Long): PlaylistEntity?

    /**
     * Playlist search by partial match (LIKE) on the name.
     * Case-insensitive by default in SQLite. Used by the global search
     * screen.
     *
     * @param query Search pattern with wildcards (%query%).
     */
    @Query(
        """
        SELECT * FROM playlists 
        WHERE name LIKE :query
        ORDER BY createdAt DESC
        LIMIT 20
        """
    )
    fun searchPlaylists(query: String): Flow<List<PlaylistEntity>>

    /** Checks whether a playlist with the given name exists. */
    @Query("SELECT EXISTS(SELECT 1 FROM playlists WHERE name = :name)")
    suspend fun existsByName(name: String): Boolean

    /** Checks whether a playlist with the given name exists, excluding a specific id (for renaming). */
    @Query("SELECT EXISTS(SELECT 1 FROM playlists WHERE name = :name AND id != :excludeId)")
    suspend fun existsByNameExcluding(name: String, excludeId: Long): Boolean

    /** Counts songs inside a playlist (for the UI counter). */
    @Query("SELECT COUNT(*) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun countSongsInPlaylist(playlistId: Long): Int

    /**
     * Reactive playlistId -> song-count map. Re-evaluated whenever
     * playlist_songs changes (add, remove, reorder).
     */
    @Query("SELECT playlistId, COUNT(*) AS count FROM playlist_songs GROUP BY playlistId")
    fun getSongCounts(): Flow<List<PlaylistSongCount>>

    // ===== Songs inside playlists =====

    /** Inserts a song into a playlist at the given position. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSongInPlaylist(row: PlaylistSongEntity)

    /** Removes a specific song from a playlist. */
    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long)

    /** Removes all songs from a playlist (does not delete the playlist). */
    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun clearPlaylistSongs(playlistId: Long)

    /** Replaces the position of a playlist-song relation (for reordering). */
    @Update
    suspend fun updateSongPosition(row: PlaylistSongEntity)

    /**
     * Song ids of a playlist ordered by position. The repository resolves
     * each id to [com.mosich.player.core.model.Song] using [SongDao.getByIds].
     */
    @Query("SELECT songId FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getSongIdsInPlaylist(playlistId: Long): List<Long>

    /** Checks whether a song is already in a given playlist. */
    @Query("SELECT EXISTS(SELECT 1 FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId)")
    suspend fun containsSong(playlistId: Long, songId: Long): Boolean
}

/**
 * Room DTO for the per-playlist song count (result of
 * [PlaylistDao.getSongCounts]).
 */
data class PlaylistSongCount(
    val playlistId: Long,
    val count: Int
)