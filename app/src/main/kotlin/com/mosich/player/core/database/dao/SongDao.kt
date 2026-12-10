package com.mosich.player.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.mosich.player.core.database.entity.SongEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the "songs" table.
 *
 * Works with [SongEntity]; mapping to the domain model
 * [com.mosich.player.core.model.Song] is done by the repository (upper
 * layer), keeping the DAO limited to data access.
 */
@Dao
interface SongDao {

    /**
     * Inserts a batch of songs. With REPLACE, a re-scan updates existing
     * rows by id without duplicating them.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(songs: List<SongEntity>)

    /** All songs ordered by title (reactive). */
    @Query("SELECT * FROM songs ORDER BY title ASC")
    fun getAll(): Flow<List<SongEntity>>

    /** All songs ordered by date added descending (reactive). */
    @Query("SELECT * FROM songs ORDER BY dateAdded DESC")
    fun getAllByDateAdded(): Flow<List<SongEntity>>

    /** One song by its MediaStore id; null if it does not exist. */
    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun getById(id: Long): SongEntity?

    /**
     * Several songs by their MediaStore ids. Used by
     * [com.mosich.player.core.data.repository.PlaylistRepository] to
     * resolve a playlist's songs. The response order is NOT guaranteed;
     * ordering by position is done by the repository.
     */
    @Query("SELECT * FROM songs WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<SongEntity>

    /**
     * Song search by partial match (LIKE) on title, artist or album.
     * Case-insensitive by default in SQLite. Used by the global search
     * screen.
     *
     * @param query Search pattern with wildcards (%query%).
     */
    @Query(
        """
        SELECT * FROM songs 
        WHERE title LIKE :query 
           OR artist LIKE :query 
           OR album LIKE :query
        ORDER BY title ASC
        LIMIT 50
        """
    )
    fun searchSongs(query: String): Flow<List<SongEntity>>

    /** Number of songs; used to detect an "empty Room". */
    @Query("SELECT COUNT(*) FROM songs")
    suspend fun count(): Int

    /** Empties the table (full cache rebuild). */
    @Query("DELETE FROM songs")
    suspend fun deleteAll()

    /**
     * Deletes songs by their ids. Used by the repository to remove from
     * the cache the rows whose file no longer exists on disk (external
     * deletion detection).
     */
    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}