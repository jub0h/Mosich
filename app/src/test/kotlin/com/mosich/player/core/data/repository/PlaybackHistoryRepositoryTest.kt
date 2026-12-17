package com.mosich.player.core.data.repository

import com.mosich.player.core.database.AppDatabase
import com.mosich.player.core.database.dao.PlayStatsDao
import com.mosich.player.core.database.dao.SongDao
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class PlaybackHistoryRepositoryTest {
    private val database = mockk<AppDatabase>()
    private val statsDao = mockk<PlayStatsDao>(relaxed = true)
    private val songDao = mockk<SongDao>()
    private lateinit var repository: PlaybackHistoryRepository

    @Before
    fun setUp() {
        every { database.playStatsDao() } returns statsDao
        every { database.songDao() } returns songDao
        every { statsDao.getTotalStats() } returns flowOf()
        every { statsDao.getTopTrackId() } returns flowOf(null)
        every { statsDao.getTopArtist() } returns flowOf(null)
        every { statsDao.getRecentlyPlayedIds(any()) } returns flowOf(emptyList())
        repository = PlaybackHistoryRepository(database)
    }

    @Test
    fun `recording playback start increments play count for song`() = runTest {
        repository.recordPlayStart(songId = 42L, startPositionMs = 120L)
        coVerify(exactly = 1) { statsDao.incrementPlayCount(42L, match { it > 0L }) }
    }

    @Test
    fun `recording completion increments completed count`() = runTest {
        repository.recordCompleted(42L)
        coVerify(exactly = 1) { statsDao.incrementCompletedCount(42L) }
    }

    @Test
    fun `flush adds only the positive position delta`() = runTest {
        repository.recordPlayStart(songId = 7L, startPositionMs = 100L)
        repository.flushSession(currentPositionMs = 450L)
        coVerify(exactly = 1) { statsDao.addPlayedMs(7L, 350L) }
    }

    @Test
    fun `flush without an active session does nothing`() = runTest {
        repository.flushSession(500L)
        coVerify(exactly = 0) { statsDao.addPlayedMs(any(), any()) }
    }

    @Test
    fun `flush clears the active session`() = runTest {
        repository.recordPlayStart(songId = 7L, startPositionMs = 100L)
        repository.flushSession(300L)
        repository.flushSession(500L)
        coVerify(exactly = 1) { statsDao.addPlayedMs(7L, 200L) }
    }

    @Test
    fun `flush ignores zero or negative listened delta`() = runTest {
        repository.recordPlayStart(songId = 7L, startPositionMs = 500L)
        repository.flushSession(500L)
        coVerify(exactly = 0) { statsDao.addPlayedMs(any(), any()) }
    }

    @Test
    fun `incremental accumulation ignores non-positive deltas`() = runTest {
        repository.accumulatePlayedMs(9L, 0L)
        repository.accumulatePlayedMs(9L, -10L)
        coVerify(exactly = 0) { statsDao.accumulatePlayedMs(any(), any()) }
    }

    @Test
    fun `incremental accumulation forwards positive delta`() = runTest {
        repository.accumulatePlayedMs(9L, 1_000L)
        coVerify(exactly = 1) { statsDao.accumulatePlayedMs(9L, 1_000L) }
    }
}
