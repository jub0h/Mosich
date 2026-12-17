package com.mosich.player.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackSortTest {

    @Test
    fun `empty input returns empty list`() {
        assertEquals(emptyList<Song>(), sortSongs(emptyList(), SortCriterion.NAME, SortDirection.ASCENDING, "en"))
    }

    @Test
    fun `duration ascending sorts shortest first`() {
        val result = sortSongs(
            listOf(song(1, "Long", duration = 300), song(2, "Short", duration = 100)),
            SortCriterion.DURATION, SortDirection.ASCENDING, "en"
        )
        assertEquals(listOf(2L, 1L), result.map { it.id })
    }

    @Test
    fun `duration descending sorts longest first`() {
        val result = sortSongs(
            listOf(song(1, "Short", duration = 100), song(2, "Long", duration = 300)),
            SortCriterion.DURATION, SortDirection.DESCENDING, "en"
        )
        assertEquals(listOf(2L, 1L), result.map { it.id })
    }

    @Test
    fun `year ascending sorts older first`() {
        val result = sortSongs(
            listOf(song(1, "New", year = 2024), song(2, "Old", year = 1990)),
            SortCriterion.YEAR, SortDirection.ASCENDING, "en"
        )
        assertEquals(listOf(2L, 1L), result.map { it.id })
    }

    @Test
    fun `missing criterion values stay at the end in both directions`() {
        val songs = listOf(song(1, "Unknown", duration = 0), song(2, "Known", duration = 100))
        listOf(SortDirection.ASCENDING, SortDirection.DESCENDING).forEach { direction ->
            val result = sortSongs(songs, SortCriterion.DURATION, direction, "en")
            assertEquals(2L, result.first().id)
            assertEquals(1L, result.last().id)
        }
    }

    @Test
    fun `added descending puts newest first`() {
        val result = sortSongs(
            listOf(song(1, "Old", dateAdded = 10), song(2, "New", dateAdded = 20)),
            SortCriterion.ADDED, SortDirection.DESCENDING, "en"
        )
        assertEquals(listOf(2L, 1L), result.map { it.id })
    }

    @Test
    fun `modified ascending puts oldest first`() {
        val result = sortSongs(
            listOf(song(1, "New", dateModified = 20), song(2, "Old", dateModified = 10)),
            SortCriterion.MODIFIED, SortDirection.ASCENDING, "en"
        )
        assertEquals(listOf(2L, 1L), result.map { it.id })
    }

    @Test
    fun `name sorting keeps digits before letters and symbols in both directions`() {
        val songs = listOf(song(1, "!Symbol"), song(2, "Beta"), song(3, "2 Track"), song(4, "Alpha"))
        listOf(SortDirection.ASCENDING, SortDirection.DESCENDING).forEach { direction ->
            val result = sortSongs(songs, SortCriterion.NAME, direction, "en")
            assertEquals(3L, result.first().id)
            assertEquals(1L, result.last().id)
        }
    }

    @Test
    fun `unknown storage keys use defaults`() {
        assertEquals(SortCriterion.DEFAULT, SortCriterion.fromStorageKey("not-a-sort"))
        assertEquals(SortCriterion.DEFAULT, SortCriterion.fromStorageKey(null))
        assertEquals(SortDirection.DEFAULT, SortDirection.fromStorageKey("not-a-direction"))
        assertEquals(SortDirection.DEFAULT, SortDirection.fromStorageKey(null))
    }

    private fun song(
        id: Long,
        title: String,
        year: Int? = 2020,
        duration: Long = 100,
        dateAdded: Long = 10,
        dateModified: Long = 10
    ) = Song(
        id = id, title = title, artist = "Artist", album = null, albumArtist = null,
        genre = null, composer = null, lyrics = null, trackNumber = null, discNumber = null,
        year = year, duration = duration, path = "/music/$id", bitrate = null,
        sampleRate = null, channels = null, dateAdded = dateAdded, dateModified = dateModified
    )
}
