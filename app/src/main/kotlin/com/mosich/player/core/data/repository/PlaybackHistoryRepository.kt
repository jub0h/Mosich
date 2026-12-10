package com.mosich.player.core.data.repository

import com.mosich.player.core.database.AppDatabase
import com.mosich.player.core.database.dao.PlayStatsDao
import com.mosich.player.core.database.dao.SongDao
import com.mosich.player.core.database.dao.TotalStats
import com.mosich.player.core.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Playback history repository: orchestrates the recording of playback
 * events and exposes reactive Flows of aggregate statistics, top
 * artist/track and recent songs.
 *
 * ## User activity data
 * Playback statistics are USER DATA (not a rebuildable cache). They are
 * preserved across app versions by the real-migration policy (see
 * AppDatabase).
 *
 * ## Session logic
 * The repository keeps an in-memory session (songId + start position +
 * start timestamp) to compute the listened-time delta. On pause, seek,
 * track change or playback end, the delta is computed and accumulated
 * into playedMs.
 *
 * ## Real-time tracking
 * [accumulatePlayedMs] lets the playback service add small deltas (e.g.
 * every 1 second) directly to playedMs, ensuring the listened time updates
 * in real time in the UI without waiting for the user to pause or change
 * track.
 *
 * ## Reactive Flows
 * - [totalStats]: sum of playCount, completedCount and playedMs.
 * - [topTrack]: song with the highest playCount.
 * - [topArtist]: artist with the highest accumulated playCount.
 * - [getRecentlyPlayed]: last N songs played.
 *
 * All Flows re-emit automatically when play_stats changes, so the UI does
 * not need to refresh manually.
 */
@Singleton
class PlaybackHistoryRepository @Inject constructor(
    private val appDatabase: AppDatabase
) {
    private val playStatsDao: PlayStatsDao = appDatabase.playStatsDao()
    private val songDao: SongDao = appDatabase.songDao()

    // =========================================================================
    // In-memory session
    // =========================================================================

    /** Active session: songId, position at start, start timestamp. */
    private var currentSession: PlaybackSession? = null

    private data class PlaybackSession(
        val songId: Long,
        val startPositionMs: Long,
        val startTimeMs: Long
    )

    // =========================================================================
    // Public API: event recording
    // =========================================================================

    /**
     * Records the start of playback of a song. Increments playCount by 1
     * and updates lastPlayedAt. Starts a new session for time tracking.
     *
     * Called when Media3 reports a MediaItem transition (after the engine
     * confirmed the media load).
     *
     * @param songId Song ID (MediaStore._ID).
     * @param startPositionMs Start position in milliseconds (normally 0,
     *        but can be > 0 when resuming).
     */
    suspend fun recordPlayStart(songId: Long, startPositionMs: Long = 0L) {
        val now = System.currentTimeMillis()
        playStatsDao.incrementPlayCount(songId, now)
        currentSession = PlaybackSession(songId, startPositionMs, now)
    }

    /**
     * Records that the song played to completion. Increments
     * completedCount by 1.
     *
     * Must only be called when the song ends naturally (without seeking
     * to the end) and at least 90% of its duration was played. The
     * playback service is responsible for this validation.
     *
     * @param songId Song ID.
     */
    suspend fun recordCompleted(songId: Long) {
        playStatsDao.incrementCompletedCount(songId)
    }

    /**
     * Ends the current session and accumulates the listened-time delta
     * into playedMs. Called on pause, seek, track change or playback end.
     *
     * @param currentPositionMs Current playback position in milliseconds
     *        (from the start of the song).
     */
    suspend fun flushSession(currentPositionMs: Long) {
        val session = currentSession ?: return
        val deltaMs = currentPositionMs - session.startPositionMs
        if (deltaMs > 0) {
            playStatsDao.addPlayedMs(session.songId, deltaMs)
        }
        currentSession = null
    }

    /**
     * Accumulates deltaMs of listened time into playedMs incrementally.
     * Designed to be called periodically by the playback service (e.g.
     * every 1 second) to keep the statistics updated in real time.
     *
     * Unlike [flushSession], it does NOT reset the session and can be
     * called multiple times while the song keeps playing.
     *
     * @param songId ID of the song being played.
     * @param deltaMs Milliseconds to accumulate (delta since the last reading).
     */
    suspend fun accumulatePlayedMs(songId: Long, deltaMs: Long) {
        if (deltaMs <= 0) return
        playStatsDao.accumulatePlayedMs(songId, deltaMs)
    }

    // =========================================================================
    // Public API: reactive Flows
    // =========================================================================

    /**
     * Total aggregate statistics: sum of playCount, completedCount and
     * playedMs across all songs. Re-emitted when play_stats changes.
     */
    val totalStats: Flow<TotalStats> = playStatsDao.getTotalStats()
        .flowOn(Dispatchers.IO)

    /**
     * Most played song (by playCount), resolved to [Song]. Emits null if
     * there are no statistics.
     */
    val topTrack: Flow<Song?> = playStatsDao.getTopTrackId()
        .map { songId ->
            songId?.let { songDao.getById(it)?.toSong() }
        }
        .flowOn(Dispatchers.IO)

    /**
     * Most played artist (by the sum of playCount of its songs). Emits
     * null if there are no statistics.
     */
    val topArtist: Flow<String?> = playStatsDao.getTopArtist()
        .flowOn(Dispatchers.IO)

    /**
     * Last [limit] songs played, ordered by lastPlayedAt descending. Emits
     * an empty list if there are no statistics.
     */
    fun getRecentlyPlayed(limit: Int = 5): Flow<List<Song>> =
        playStatsDao.getRecentlyPlayedIds(limit)
            .map { ids ->
                if (ids.isEmpty()) return@map emptyList()
                val entities = songDao.getByIds(ids)
                val byId = entities.associateBy { it.id }
                ids.mapNotNull { byId[it]?.toSong() }
            }
            .flowOn(Dispatchers.IO)
}