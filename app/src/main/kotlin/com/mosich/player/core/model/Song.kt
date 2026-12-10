package com.mosich.player.core.model

/**
 * Domain model of a song in the library.
 *
 * Fields come from two sources during the scan:
 * - MediaStore: id, fallback title/artist, duration, path, dateAdded and
 *   dateModified.
 * - TagLib (propertyMap + audioProperties): descriptive, numbering and
 *   technical metadata.
 *
 * All optional metadata is nullable: if the file does not contain the
 * tag, the field simply stays null.
 */
data class Song(
    /** PrimaryKey, comes from MediaStore.Audio.Media._ID. */
    val id: Long,
    val title: String,
    val artist: String,
    // ===== Descriptive =====
    val album: String?,
    val albumArtist: String?,
    val genre: String?,
    val composer: String?,
    val lyrics: String?,
    // ===== Numbering =====
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    // ===== Technical / system =====
    /** Duration in milliseconds. */
    val duration: Long,
    val path: String,
    /** Bitrate in kb/s. */
    val bitrate: Int?,
    /** Sample rate in Hz. */
    val sampleRate: Int?,
    /** Number of channels (1 = mono, 2 = stereo). */
    val channels: Int?,
    /** Epoch-seconds timestamp of when the file was added (MediaStore DATE_ADDED). */
    val dateAdded: Long,
    /** Epoch-seconds timestamp of the file's last modification (MediaStore DATE_MODIFIED). */
    val dateModified: Long
)