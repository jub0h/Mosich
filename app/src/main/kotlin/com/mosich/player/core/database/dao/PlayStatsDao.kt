package com.mosich.player.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.mosich.player.core.database.entity.PlayStatsEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the "play_stats" table.
 *
 * Provides atomic update operations (INSERT OR UPDATE with increments)
 * and aggregation queries for the playback history repository.
 */
@Dao
interface PlayStatsDao {

    /** Inserts or replaces a full statistics row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: PlayStatsEntity)

    /**
     * Increments playCount by 1 and updates lastPlayedAt.
     * If the row does not exist, creates it with playCount=1 and the rest at 0.
     */
    @Query(
        """
        INSERT INTO play_stats (songId, playCount, completedCount, playedMs, lastPlayedAt)
        VALUES (:songId, 1, 0, 0, :timestamp)
        ON CONFLICT(songId) DO UPDATE SET
            playCount = playCount + 1,
            lastPlayedAt = :timestamp
        """
    )
    suspend fun incrementPlayCount(songId: Long, timestamp: Long)

    /**
     * Increments completedCount by 1.
     * If the row does not exist, creates it with completedCount=1 and the rest at 0.
     */
    @Query(
        """
        INSERT INTO play_stats (songId, playCount, completedCount, playedMs, lastPlayedAt)
        VALUES (:songId, 0, 1, 0, 0)
        ON CONFLICT(songId) DO UPDATE SET
            completedCount = completedCount + 1
        """
    )
    suspend fun incrementCompletedCount(songId: Long)

    /**
     * Adds deltaMs to playedMs.
     * If the row does not exist, creates it with playedMs=deltaMs and the rest at 0.
     *
     * Usage: flush on pause/track change/track end (large delta).
     */
    @Query(
        """
        INSERT INTO play_stats (songId, playCount, completedCount, playedMs, lastPlayedAt)
        VALUES (:songId, 0, 0, :deltaMs, 0)
        ON CONFLICT(songId) DO UPDATE SET
            playedMs = playedMs + :deltaMs
        """
    )
    suspend fun addPlayedMs(songId: Long, deltaMs: Long)

    /**
     * Accumulates deltaMs into playedMs incrementally.
     * If the row does not exist, creates it with playedMs=deltaMs and the rest at 0.
     *
     * Usage: real-time tracking polling (small delta, e.g. 1000ms).
     * Difference from [addPlayedMs]: "progressive accumulation" semantics
     * for the tracking polling that runs every second.
     */
    @Query(
        """
        INSERT INTO play_stats (songId, playCount, completedCount, playedMs, lastPlayedAt)
        VALUES (:songId, 0, 0, :deltaMs, 0)
        ON CONFLICT(songId) DO UPDATE SET
            playedMs = playedMs + :deltaMs
        """
    )
    suspend fun accumulatePlayedMs(songId: Long, deltaMs: Long)

    /**
     * Total aggregate statistics: sum of playCount, completedCount and
     * playedMs across all songs.
     */
    @Query(
        """
        SELECT
            COALESCE(SUM(playCount), 0) AS totalPlays,
            COALESCE(SUM(completedCount), 0) AS totalCompleted,
            COALESCE(SUM(playedMs), 0) AS totalPlayedMs
        FROM play_stats
        """
    )
    fun getTotalStats(): Flow<TotalStats>

    /** Most played song (by playCount). */
    @Query(
        """
        SELECT songId FROM play_stats
        ORDER BY playCount DESC
        LIMIT 1
        """
    )
    fun getTopTrackId(): Flow<Long?>

    /**
     * Most played artist: JOIN with songs, GROUP BY artist,
     * ORDER BY SUM(playCount) DESC.
     */
    @Query(
        """
        SELECT s.artist
        FROM play_stats ps
        INNER JOIN songs s ON ps.songId = s.id
        GROUP BY s.artist
        ORDER BY SUM(ps.playCount) DESC
        LIMIT 1
        """
    )
    fun getTopArtist(): Flow<String?>

    /**
     * Last N songs played, ordered by lastPlayedAt descending. Returns only
     * songIds; the repository resolves each id to a Song using SongDao.getByIds.
     */
    @Query(
        """
        SELECT songId FROM play_stats
        WHERE lastPlayedAt > 0
        ORDER BY lastPlayedAt DESC
        LIMIT :limit
        """
    )
    fun getRecentlyPlayedIds(limit: Int): Flow<List<Long>>
}

/**
 * Room DTO for total aggregate statistics (result of
 * [PlayStatsDao.getTotalStats]).
 */
data class TotalStats(
    val totalPlays: Int,
    val totalCompleted: Int,
    val totalPlayedMs: Long
)