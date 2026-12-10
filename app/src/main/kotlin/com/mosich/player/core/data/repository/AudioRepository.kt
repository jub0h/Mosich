package com.mosich.player.core.data.repository

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import com.mosich.player.core.datastore.AppPreferences
import com.mosich.player.core.database.AppDatabase
import com.mosich.player.core.database.entity.SongEntity
import com.simplecityapps.ktaglib.KTagLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import com.mosich.player.core.util.FileDescriptorHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates scanning and synchronization of the music library.
 *
 * ## Data sources
 * - **MediaStore**: discovers audio files on the device
 *   (`IS_MUSIC != 0`). It is the primary source of `id`, `path`,
 *   `duration`, `dateAdded`, `dateModified` and fallback values for
 *   `title`/`artist`. The `MediaStore.UNKNOWN_STRING` sentinel
 *   (`"<unknown>"`) is normalized to blank here (see [orBlankIfUnknown]),
 *   so tracks without tags reach the UI layer with blank title and
 *   artist, where the localized fallback labels are applied. Its `YEAR`
 *   column is the fallback for the year when KTagLib has no `DATE` tag.
 * - **KTagLib**: user metadata extraction (title, artist, album, etc.)
 *   with TagLib 2.3.2. Takes priority over MediaStore; when it returns
 *   no value, the already-normalized MediaStore value is used. It is
 *   not a format validator: files whose tags cannot be read are still
 *   indexed using the MediaStore fallbacks.
 * - **CoverRepository**: embedded cover extraction and storage in the
 *   same pipeline as the metadata.
 * - **Room**: rebuildable cache (see AppDatabase).
 * - **DataStore (AppPreferences)**: last-scan timestamp
 *   (`last_scan_seconds`), used by the incremental mechanism.
 *
 * There is no container/codec allowlist: any file MediaStore
 * classifies as music is eligible regardless of its format. The only
 * content gate is the minimum duration ([minDurationMs]), measured
 * from the MediaStore `DURATION` column; files whose duration is
 * reported as 0 are excluded by that gate.
 *
 * ## Synchronization mechanisms
 *
 * 1. **Startup load** (`initialLoadFlow`): decides which scan to run
 *    for the onboarding Loading phase:
 *    - If Room is empty (first launch or after reinstall), runs the
 *      full scan once.
 *    - Otherwise, runs an incremental scan to catch tracks added or
 *      modified while the app was closed.
 *    Emits batches while inserting and completes when done. Always
 *    updates the last-scan timestamp, so MainActivity's throttled
 *    `incrementalScanIfDue()` will not re-scan immediately.
 *
 * 2. **Incremental re-scan on return to foreground**
 *    (`incrementalScanIfDue`): reads the stored timestamp and queries
 *    MediaStore filtering by `DATE_ADDED > ts` (new files) **and**
 *    `DATE_MODIFIED > ts` (already indexed files whose tags changed).
 *    After processing, the timestamp is updated to the current time.
 *    Throttled by [incrementalScanMinIntervalMs] (30s) to avoid
 *    frequent re-scans when the user switches apps rapidly.
 *
 * 3. **ContentObserver with 1.5s debounce**: registered on
 *    `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI`. On a burst of
 *    notifications (e.g. several songs downloaded in a row), the
 *    pending incremental re-scan is cancelled and rescheduled so it
 *    runs **once** after the burst ends. Covers music added while the
 *    app is open. **Unthrottled** because the observer already applies
 *    its own debounce and detecting hot changes is critical.
 *
 * ## External deletion detection
 *
 * At the end of every sync, a snapshot of the table is taken and rows
 * whose `path` no longer exists on disk are deleted in batches
 * (`File(path).exists() == false`). **Each row's cover file is also
 * removed** through `CoverRepository`, so no orphan images remain.
 *
 * ## Per-file pipeline (strict order)
 *
 * 1. Ghost filter: null path or missing `File(path)`.
 * 2. Minimum duration: 5,000 ms (discards ringtones and notifications).
 * 3. KTagLib extraction via FileDescriptor (user metadata only).
 *    - If KTagLib cannot read tags, the normalized MediaStore values
 *      are used.
 * 4. Cover extraction and storage (idempotent):
 *    `CoverRepository.extractAndSaveCover(path)`. If the file already
 *    exists on disk, nothing is done.
 * 5. [SongEntity] construction.
 * 6. Emission in batches of 300 (never accumulate the whole library
 *    in memory before inserting).
 *
 * All work runs at BACKGROUND priority on `Dispatchers.IO`.
 */
@Singleton
class AudioRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val preferences: AppPreferences,
    /** Shared singleton cover repository: inline extraction and cleanup. */
    private val coverRepository: CoverRepository
) {

    /** Reactive list of songs ordered by title (domain layer). */
    val songs: Flow<List<com.mosich.player.core.model.Song>> =
        database.songDao().getAll().map { entities -> entities.map { it.toSong() } }

    private val songDao = database.songDao()
    private val contentResolver: ContentResolver = context.contentResolver
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Dedicated scope for the observer and long-lived background work. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Cancelable debounce job for the ContentObserver. */
    private var debounceJob: Job? = null

    /** Debounce in milliseconds before reacting to a MediaStore change. */
    private val debounceMillis = 1500L

    /**
     * Minimum accepted track duration in milliseconds (discards
     * ringtones/notifications). Fixed default for now; a future
     * settings feature will make it user-configurable.
     */
    private val minDurationMs = 5_000L

    /** Room insertion batch size. */
    private val batchSize = 300

    /**
     * Minimum interval in milliseconds between two consecutive
     * [incrementalScanIfDue] calls. Prevents rapid app switches (e.g.
     * returning to the app after 5s) from triggering unnecessary
     * re-scans. The ContentObserver stays unthrottled so hot changes
     * are not missed.
     */
    private val incrementalScanMinIntervalMs = 30_000L

    /** System-clock timestamp (ms) of the last executed incrementalScan. */
    private var lastIncrementalScanTimeMs: Long = 0L

    /** KTagLib instance for user metadata extraction. */
    private val kTagLib = KTagLib()

    // =========================================================================
    // Public API
    // =========================================================================

    /**
     * Reactive song search by partial match on title, artist or album.
     * Used by the global search screen.
     *
     * @param query Search text (no wildcards; they are added here).
     * @return Reactive flow that re-emits when the query changes or
     *         when the songs table changes (new tracks, etc.).
     */
    fun searchSongs(query: String): Flow<List<com.mosich.player.core.model.Song>> {
        val pattern = "%${query.trim()}%"
        return songDao.searchSongs(pattern).map { entities -> entities.map { it.toSong() } }
    }

    /**
     * Scan flow for the onboarding Loading phase.
     *
     * Decides internally which scan to run based on Room state:
     * - If the library is empty (first install or after reinstall),
     *   executes a full scan.
     * - Otherwise executes an incremental scan (unthrottled, because
     *   the onboarding only triggers it once per cold start).
     *
     * Emits batches of [SongEntity] as they are inserted, so the UI
     * can display real progress. Completes when the scan finishes.
     *
     * Always updates the last-scan timestamp at the end. This is the
     * dedup mechanism with MainActivity: when the user enters the main
     * app, `incrementalScanIfDue()` sees a fresh timestamp and skips
     * the 30s throttle window, so no second scan fires immediately.
     */
    fun initialLoadFlow(): Flow<List<SongEntity>> = flow {
        val currentCount = songDao.count()
        if (currentCount == 0) {
            observeSongBatches(isFull = true).collect { batch ->
                songDao.insertBatch(batch)
                emit(batch)
            }
            preferences.setLastScanSeconds(epochSecondsNow())
            cleanDeletedFiles()
        } else {
            val lastScan = preferences.lastScanSeconds.first() ?: 0L
            observeSongBatches(isFull = false, sinceSeconds = lastScan).collect { batch ->
                songDao.insertBatch(batch)
                emit(batch)
            }
            preferences.setLastScanSeconds(epochSecondsNow())
            lastIncrementalScanTimeMs = System.currentTimeMillis()
            cleanDeletedFiles()
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Incremental scan: new (`DATE_ADDED`) and modified
     * (`DATE_MODIFIED`) files since the last timestamp. Called from
     * the ContentObserver with a 1.5s debounce to cover hot changes.
     * **Unthrottled** because the observer already groups bursts.
     */
    suspend fun incrementalScan() {
        val lastScan = preferences.lastScanSeconds.first() ?: 0L
        observeSongBatches(isFull = false, sinceSeconds = lastScan).collect { batch ->
            songDao.insertBatch(batch)
        }
        preferences.setLastScanSeconds(epochSecondsNow())
        lastIncrementalScanTimeMs = System.currentTimeMillis()
        cleanDeletedFiles()
    }

    /**
     * Incremental scan throttled by [incrementalScanMinIntervalMs]
     * (30s). If not enough time has passed since the last
     * incrementalScan, returns immediately without doing anything.
     * Designed for [MainActivity.onStart], where the app returns to
     * the foreground frequently and we do not want to scan on every
     * rapid app switch.
     *
     * If the user added music with the app closed, the scan runs the
     * next time the interval elapses. If music was added with the app
     * open, the ContentObserver detects it immediately (uses
     * [incrementalScan] without throttling).
     */
    suspend fun incrementalScanIfDue() {
        val now = System.currentTimeMillis()
        val elapsed = now - lastIncrementalScanTimeMs
        if (lastIncrementalScanTimeMs > 0 && elapsed < incrementalScanMinIntervalMs) {
            // Within the interval: do nothing
            return
        }
        incrementalScan()
    }

    /**
     * Registers the ContentObserver on MediaStore. Call from the main
     * Activity's onCreate (or wherever real-time change detection is
     * desired).
     */
    fun registerContentObserver() {
        contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            mediaStoreObserver
        )
    }

    /**
     * Unregisters the ContentObserver. Call from the main Activity's
     * onDestroy.
     */
    fun unregisterContentObserver() {
        debounceJob?.cancel()
        contentResolver.unregisterContentObserver(mediaStoreObserver)
    }

    // =========================================================================
    // Scan core
    // =========================================================================

    /**
     * Flow of song batches obtained from MediaStore, enriched with
     * KTagLib (tags) and cover extraction. No format filtering is
     * applied: any audio file MediaStore reports as music is eligible
     * as long as it meets the minimum duration.
     *
     * @param isFull true = full scan (no time filters).
     * @param sinceSeconds epoch timestamp in seconds; only used when
     *        [isFull] is false.
     */
    private fun observeSongBatches(
        isFull: Boolean,
        sinceSeconds: Long = 0L
    ): Flow<List<SongEntity>> = flow {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)

        val (selection, selectionArgs) = if (isFull) {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0" to emptyArray<String>()
        } else {
            ("${MediaStore.Audio.Media.IS_MUSIC} != 0 AND " +
                "(${MediaStore.Audio.Media.DATE_ADDED} > ? OR " +
                "${MediaStore.Audio.Media.DATE_MODIFIED} > ?)") to
                arrayOf(sinceSeconds.toString(), sinceSeconds.toString())
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.YEAR
        )

        val batch = ArrayList<SongEntity>(batchSize)

        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Audio.Media.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val displayNameIndex =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val dateAddedIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val dateModifiedIndex =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
            val yearIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val path = cursor.getString(dataIndex).orEmpty()

                // Normalized MediaStore fallback values:
                // - title/artist: blank values or the
                //   MediaStore.UNKNOWN_STRING sentinel ("<unknown>")
                //   become empty strings so the UI layer applies its
                //   localized fallbacks.
                // - title: does NOT fall back to DISPLAY_NAME, so a
                //   missing tag is shown as the localized unknown-track
                //   fallback; the real file name is only queried on the
                //   track's extended info screen.
                val mediaStoreTitle = cursor.getString(titleIndex).orEmpty().orBlankIfUnknown()
                val mediaStoreArtist = cursor.getString(artistIndex).orEmpty().orBlankIfUnknown()
                val mediaStoreAlbum = cursor.getString(albumIndex).orEmpty()
                val durationMs = cursor.getLong(durationIndex)
                val dateAdded = cursor.getLong(dateAddedIndex)
                val dateModified = cursor.getLong(dateModifiedIndex)
                // MediaStore YEAR is the year fallback when KTagLib has no
                // DATE tag; validated against the same 1900-2100 range as
                // parseYear() so an unknown (0) or out-of-range value stays null.
                val mediaStoreYear = cursor.getInt(yearIndex)

                // 1. Ghost filter
                if (path.isEmpty() || !File(path).exists()) continue

                // 2. Minimum duration
                if (durationMs < minDurationMs) continue

                // 3. KTagLib extraction (user metadata only)
                val metadata = FileDescriptorHelper.useFd(path) { fd ->
                    kTagLib.getMetadata(fd, File(path).name)
                }

                val propertyMap = metadata?.propertyMap
                val title = propertyMap?.get("TITLE")?.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: mediaStoreTitle
                val artist = propertyMap?.get("ARTIST")?.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: mediaStoreArtist

                // 4. Inline cover extraction and storage (idempotent).
                coverRepository.extractAndSaveCover(path)

                // 5. Build SongEntity
                val entity = SongEntity(
                    id = id,
                    title = title,
                    artist = artist,
                    album = propertyMap?.get("ALBUM")?.firstOrNull()?.takeIf { it.isNotBlank() }
                        ?: mediaStoreAlbum.takeIf { it.isNotBlank() },
                    albumArtist = propertyMap?.get("ALBUMARTIST")?.firstOrNull()
                        ?.takeIf { it.isNotBlank() },
                    genre = propertyMap?.get("GENRE")?.firstOrNull()?.takeIf { it.isNotBlank() },
                    composer = propertyMap?.get("COMPOSER")?.firstOrNull()
                        ?.takeIf { it.isNotBlank() },
                    lyrics = propertyMap?.get("LYRICS")?.firstOrNull()?.takeIf { it.isNotBlank() },
                    trackNumber = propertyMap?.get("TRACKNUMBER")?.firstOrNull()?.parseSlashFirst(),
                    discNumber = propertyMap?.get("DISCNUMBER")?.firstOrNull()?.parseSlashFirst(),
                    year = propertyMap?.get("DATE")?.firstOrNull()?.parseYear()
                        ?: mediaStoreYear.takeIf { it in 1900..2100 },
                    duration = durationMs,
                    path = path,
                    bitrate = metadata?.audioProperties?.bitrate,
                    sampleRate = metadata?.audioProperties?.sampleRate,
                    channels = metadata?.audioProperties?.channelCount,
                    dateAdded = dateAdded,
                    dateModified = dateModified
                )

                batch += entity

                // 6. Emit the batch once it reaches the configured size
                if (batch.size >= batchSize) {
                    emit(ArrayList(batch))
                    batch.clear()
                }
            }

            // Emit the final partial batch if anything is pending
            if (batch.isNotEmpty()) {
                emit(ArrayList(batch))
                batch.clear()
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Deletes from Room the rows whose path no longer exists on disk
     * and also removes their associated cover files. Detects songs
     * deleted by another app or by the user from a file explorer.
     */
    private suspend fun cleanDeletedFiles() {
        val snapshot = songDao.getAll().first()
        val toDelete = snapshot.filter {
            it.path.isEmpty() || !File(it.path).exists()
        }
        if (toDelete.isEmpty()) return

        // Delete associated covers before the rows
        toDelete.forEach { coverRepository.deleteCover(it.path) }

        // Delete rows in chunks to stay within SQLite limits
        toDelete.map { it.id }.chunked(500).forEach { chunk ->
            songDao.deleteByIds(chunk)
        }
    }

    // =========================================================================
    // ContentObserver with debounce
    // =========================================================================

    private val mediaStoreObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            onChange(selfChange, null)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            // Cancel any previously scheduled re-scan and schedule a
            // new one 1.5s later. This way a burst of changes (e.g.
            // several songs downloaded) resolves into a single
            // incremental scan at the end.
            // **Unthrottled**: the observer is critical for detecting
            // hot changes while the app is open.
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(debounceMillis)
                runCatching { incrementalScan() }
            }
        }
    }

    // =========================================================================
    // Utilities
    // =========================================================================

    private fun epochSecondsNow(): Long = System.currentTimeMillis() / 1000L
}

/**
 * Extracts the numeric part before the "/" in strings like "3/12"
 * (TRACKNUMBER or DISCNUMBER). If there is no "/", parses the whole
 * string. Returns null when not parseable.
 */
private fun String.parseSlashFirst(): Int? =
    substringBefore("/").trim().toIntOrNull()

/**
 * Extracts the first 4 valid digits of the string as a year,
 * restricted to the 1900-2100 range.
 */
private fun String.parseYear(): Int? {
    val digits = filter { it.isDigit() }
    if (digits.length < 4) return null
    val year = digits.take(4).toIntOrNull() ?: return null
    return if (year in 1900..2100) year else null
}

/**
 * Normalizes the `MediaStore.UNKNOWN_STRING` sentinel (`"<unknown>"`)
 * to blank. Also converts any blank string to blank.
 *
 * MediaStore fills the `TITLE` and `ARTIST` columns with `"<unknown>"`
 * when the file has no such tags. By normalizing it here, the domain
 * model reaches the UI layer with empty strings, where TrackRow and
 * other components apply their localized fallbacks without needing
 * to know this specific sentinel.
 *
 * The comparison is case-insensitive to cover occasional scanner
 * variants.
 */
private fun String.orBlankIfUnknown(): String =
    if (this.isBlank() || this.equals("<unknown>", ignoreCase = true)) "" else this