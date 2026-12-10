package com.mosich.player.core.database.entity

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.mosich.player.core.model.Song

/**
 * Room entity for the "songs" table.
 *
 * This is a REBUILDABLE CACHE of the MediaStore + TagLib scan, not
 * user-created data. The database no longer relies on destructive
 * migration: every schema change ships a real migration (see
 * AppDatabase), so this table is preserved across updates like any
 * other and is only rebuilt by the scanner itself.
 *
 * Index on [title] because the library is sorted by title.
 */
@Entity(
    tableName = "songs",
    indices = [Index(value = ["title"])]
)
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val albumArtist: String?,
    val genre: String?,
    val composer: String?,
    val lyrics: String?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    val duration: Long,
    val path: String,
    val bitrate: Int?,
    val sampleRate: Int?,
    val channels: Int?,
    /** Epoch-seconds timestamp of when the file was added (MediaStore DATE_ADDED). */
    val dateAdded: Long
) {

    /** Maps the database entity to the domain model. */
    fun toSong(): Song = Song(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        genre = genre,
        composer = composer,
        lyrics = lyrics,
        trackNumber = trackNumber,
        discNumber = discNumber,
        year = year,
        duration = duration,
        path = path,
        bitrate = bitrate,
        sampleRate = sampleRate,
        channels = channels,
        dateAdded = dateAdded
    )
}