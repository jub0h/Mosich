package com.mosich.player.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.mosich.player.core.database.entity.ArtistEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the "artists" table (rebuildable cache of the remote Deezer
 * enrichment). Limited to data access; orchestration lives in
 * [com.mosich.player.core.data.repository.ArtistImageRepository].
 */
@Dao
interface ArtistDao {

    /** Inserts or updates artists by name (REPLACE). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(artists: List<ArtistEntity>)

    /** One artist by name; null if it was never enriched. */
    @Query("SELECT * FROM artists WHERE name = :name")
    suspend fun getByName(name: String): ArtistEntity?

    /** All enriched artists (non-reactive), for the enrichment startup. */
    @Query("SELECT * FROM artists")
    suspend fun getAllOnce(): List<ArtistEntity>

    /** All enriched artists (reactive), for UI and disc mapping. */
    @Query("SELECT * FROM artists")
    fun getAll(): Flow<List<ArtistEntity>>
}