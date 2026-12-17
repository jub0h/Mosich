package com.mosich.player.core.data.repository

import com.mosich.player.core.database.AppDatabase
import com.mosich.player.core.database.dao.PlaylistDao
import com.mosich.player.core.database.dao.SongDao
import com.mosich.player.core.database.entity.PlaylistEntity
import com.mosich.player.core.database.entity.PlaylistSongEntity
import com.mosich.player.core.database.entity.SongEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class PlaylistRepositoryTest {
    private val database = mockk<AppDatabase>()
    private val playlistDao = mockk<PlaylistDao>(relaxed = true)
    private val songDao = mockk<SongDao>(relaxed = true)
    private lateinit var repository: PlaylistRepository

    @Before
    fun setUp() {
        every { database.playlistDao() } returns playlistDao
        every { database.songDao() } returns songDao
        every { playlistDao.getAllPlaylists() } returns flowOf(emptyList())
        every { playlistDao.getSongCounts() } returns flowOf(emptyList())
        repository = PlaylistRepository(database)
    }

    @Test
    fun `create trims name and inserts playlist`() = runTest {
        coEvery { playlistDao.existsByName("Favorites") } returns false
        coEvery { playlistDao.insertPlaylist(match { it.name == "Favorites" }) } returns 12L

        assertEquals(12L, repository.createPlaylist("  Favorites  "))
        coVerify(exactly = 1) { playlistDao.insertPlaylist(match { it.name == "Favorites" }) }
    }

    @Test
    fun `create rejects blank name`() = runTest {
        expectIllegalArgument { repository.createPlaylist("  ") }
        coVerify(exactly = 0) { playlistDao.insertPlaylist(any()) }
    }

    @Test
    fun `create rejects an existing name`() = runTest {
        coEvery { playlistDao.existsByName("Mix") } returns true
        expectIllegalArgument { repository.createPlaylist("Mix") }
        coVerify(exactly = 0) { playlistDao.insertPlaylist(any()) }
    }

    @Test
    fun `rename rejects missing playlist`() = runTest {
        coEvery { playlistDao.existsByNameExcluding("Renamed", 5L) } returns false
        coEvery { playlistDao.getPlaylistById(5L) } returns null
        expectIllegalArgument { repository.renamePlaylist(5L, "Renamed") }
    }

    @Test
    fun `add song appends at current song count`() = runTest {
        coEvery { playlistDao.containsSong(3L, 99L) } returns false
        coEvery { playlistDao.getSongIdsInPlaylist(3L) } returns listOf(10L, 20L)
        coEvery { playlistDao.getPlaylistById(3L) } returns playlistEntity(3L)

        repository.addSong(3L, 99L)

        coVerify(exactly = 1) {
            playlistDao.insertSongInPlaylist(PlaylistSongEntity(3L, 99L, 2))
        }
    }

    @Test
    fun `add song rejects duplicate relation`() = runTest {
        coEvery { playlistDao.containsSong(3L, 99L) } returns true
        expectIllegalArgument { repository.addSong(3L, 99L) }
        coVerify(exactly = 0) { playlistDao.insertSongInPlaylist(any()) }
    }

    @Test
    fun `remove song deletes it and closes position gap`() = runTest {
        coEvery { playlistDao.getSongIdsInPlaylist(3L) } returns listOf(10L, 20L, 30L)
        coEvery { playlistDao.getPlaylistById(3L) } returns playlistEntity(3L)

        repository.removeSong(3L, 20L)

        coVerify(exactly = 1) { playlistDao.removeSongFromPlaylist(3L, 20L) }
        coVerify(exactly = 1) { playlistDao.updateSongPosition(PlaylistSongEntity(3L, 30L, 1)) }
    }

    @Test
    fun `remove song absent from playlist does nothing`() = runTest {
        coEvery { playlistDao.getSongIdsInPlaylist(3L) } returns listOf(10L, 20L)
        repository.removeSong(3L, 99L)
        coVerify(exactly = 0) { playlistDao.removeSongFromPlaylist(any(), any()) }
    }

    @Test
    fun `reorder writes each requested position`() = runTest {
        coEvery { playlistDao.getSongIdsInPlaylist(3L) } returns listOf(10L, 20L, 30L)
        coEvery { playlistDao.getPlaylistById(3L) } returns playlistEntity(3L)

        repository.reorder(3L, listOf(30L, 10L, 20L))

        coVerify(exactly = 1) { playlistDao.updateSongPosition(PlaylistSongEntity(3L, 30L, 0)) }
        coVerify(exactly = 1) { playlistDao.updateSongPosition(PlaylistSongEntity(3L, 10L, 1)) }
        coVerify(exactly = 1) { playlistDao.updateSongPosition(PlaylistSongEntity(3L, 20L, 2)) }
    }

    @Test
    fun `reorder rejects a list with different song ids`() = runTest {
        coEvery { playlistDao.getSongIdsInPlaylist(3L) } returns listOf(10L, 20L)
        expectIllegalArgument { repository.reorder(3L, listOf(10L, 99L)) }
        coVerify(exactly = 0) { playlistDao.updateSongPosition(any()) }
    }

    @Test
    fun `get songs preserves playlist order even when DAO returns another order`() = runTest {
        coEvery { playlistDao.getSongIdsInPlaylist(3L) } returns listOf(20L, 10L)
        coEvery { songDao.getByIds(listOf(20L, 10L)) } returns listOf(songEntity(10L), songEntity(20L))

        val result = repository.getSongsInPlaylist(3L)

        assertEquals(listOf(20L, 10L), result.map { it.id })
    }

    private suspend fun expectIllegalArgument(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // Expected validation failure.
        }
    }

    private fun playlistEntity(id: Long) = PlaylistEntity(
        id = id, name = "Playlist", createdAt = 1L, updatedAt = 1L
    )

    private fun songEntity(id: Long) = SongEntity(
        id = id, title = "Track $id", artist = "Artist", album = null, albumArtist = null,
        genre = null, composer = null, lyrics = null, trackNumber = null, discNumber = null,
        year = null, duration = 120_000L, path = "/music/$id", bitrate = null,
        sampleRate = null, channels = null, dateAdded = 1L, dateModified = 1L
    )
}
