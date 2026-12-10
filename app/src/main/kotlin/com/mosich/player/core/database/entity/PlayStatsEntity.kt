package com.mosich.player.core.database.entity

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Room entity for the "play_stats" table.
 *
 * Stores per-song playback statistics: number of plays started,
 * number of plays completed, total time listened in milliseconds,
 * and the timestamp of the last playback.
 *
 * ## User activity data
 * Unlike "songs" and "artists" (rebuildable caches), this table holds
 * USER DATA (the activity history). It is preserved across app versions
 * by the real-migration policy (see AppDatabase).
 *
 * ## Field semantics
 * - [songId]: FK to "songs" with CASCADE on delete. If a song is removed
 *   from the library, its statistics are deleted automatically.
 * - [playCount]: number of times the song started playing (each playback
 *   start = +1).
 * - [completedCount]: number of times the song played to completion
 *   (only STATE_ENDED = +1).
 * - [playedMs]: accumulated milliseconds listened (complete or not).
 * - [lastPlayedAt]: epoch-MILLISECONDS timestamp of the last playback;
 *   used to order recents.
 */
@Entity(
    tableName = "play_stats",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["lastPlayedAt"])]
)
data class PlayStatsEntity(
    @PrimaryKey val songId: Long,
    val playCount: Int,
    val completedCount: Int,
    val playedMs: Long,
    val lastPlayedAt: Long
)