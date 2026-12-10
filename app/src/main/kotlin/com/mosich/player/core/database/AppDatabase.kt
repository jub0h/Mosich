package com.mosich.player.core.database

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.mosich.player.core.database.dao.ArtistDao
import com.mosich.player.core.database.dao.PlayStatsDao
import com.mosich.player.core.database.dao.PlaylistDao
import com.mosich.player.core.database.dao.SongDao
import com.mosich.player.core.database.entity.ArtistEntity
import com.mosich.player.core.database.entity.PlayStatsEntity
import com.mosich.player.core.database.entity.PlaylistEntity
import com.mosich.player.core.database.entity.PlaylistSongEntity
import com.mosich.player.core.database.entity.SongEntity

/**
 * Mosich Room database.
 *
 * - version = 1: pre-release baseline. The previous seven-version
 *   migration history was squashed into this initial schema before the
 *   first public release, so there are no migrations to run yet.
 * - No destructive fallback: every future schema change MUST add a real
 *   Migration (v1 -> v2, ...) so user data (playlists, play stats) is
 *   preserved across updates. Without a required migration Room fails
 *   fast instead of silently wiping data.
 * - exportSchema = false: no schema export directory is required for the
 *   current use. Enabling it is recommended when the first real migration
 *   lands, to validate migrations against the exported schema.
 * - The single instance is managed by Hilt (see di/DatabaseModule).
 * - Room3 requires a SQLiteDriver: BundledSQLiteDriver is used.
 */
@Database(
    entities = [
        SongEntity::class,
        ArtistEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        PlayStatsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun songDao(): SongDao

    abstract fun artistDao(): ArtistDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun playStatsDao(): PlayStatsDao

    companion object {
        private const val DATABASE_NAME = "mosich.db"

        /**
         * Builds the database. Hilt calls it once (singleton), so a
         * `getInstance` is no longer needed.
         */
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME)
                .setDriver(BundledSQLiteDriver())
                .build()
    }
}