package com.mosich.player.core.data.repository

import android.content.Context
import com.mosich.player.core.database.AppDatabase
import com.mosich.player.core.database.entity.ArtistEntity
import com.mosich.player.core.data.remote.DeezerClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Artist image repository: orchestrates the full pipeline
 * **Deezer (artist search + picture_big) -> disk download ->
 * Room (cache) -> Coil (UI)**, complying with Deezer's terms of use
 * (non-commercial use; content described in the app as for private
 * and family use).
 *
 * ## Cache policy and minimal requests
 * - **Cache-first**: an artist with a row in Room (positive or negative)
 *   is NEVER queried again on Deezer.
 * - A negative result (`deezerId = [NOT_FOUND_ID]`) is cached so
 *   nonexistent names are not retried on every visit.
 * - A network error on Deezer is NOT cached: it is retried on the next
 *   visit to the tab.
 * - If there is an `imageUrl` but the file is missing on disk (external
 *   deletion), it is re-downloaded DIRECTLY from the URL without touching
 *   the API.
 * - **Sequential searches with ~300ms between calls** (Deezer does not
 *   impose MusicBrainz's 1 req/s; the spacing is conservative to respect
 *   the usage monitoring in its terms).
 * - **Image downloads parallelized** with [DOWNLOAD_WORKERS] workers via
 *   [Semaphore]: the search stays sequential, only the byte transfer
 *   overlaps.
 * - A [Mutex] guarantees a single enrichment run at a time.
 *
 * ## Disk cache
 * Directory `filesDir/artist_images/`, filename MD5(name) + extension
 * detected from magic bytes (jpg/png/webp, fallback `.img`), same
 * criterion as [CoverRepository]. A [ConcurrentHashMap] avoids repeated
 * disk stats across recompositions.
 */
@Singleton
class ArtistImageRepository @Inject constructor(
    @ApplicationContext context: Context,
    appDatabase: AppDatabase
) {

    private val artistDao = appDatabase.artistDao()

    /** Persistent directory in filesDir (not cacheDir). */
    private val diskCacheDir: File = File(context.filesDir, "artist_images").apply {
        if (!exists()) mkdirs()
    }

    /** In-memory cache for `artistImageFile()` (thread-safe, non-null only). */
    private val fileCache = ConcurrentHashMap<String, File>()

    /** A single enrichment run at a time. */
    private val enrichMutex = Mutex()

    /** Limit of simultaneous image downloads. */
    private val downloadSemaphore = Semaphore(DOWNLOAD_WORKERS)

    /**
     * Reactive `name -> image File` map for the UI. Only includes artists
     * with an image present on disk. The mapping does disk stats on IO
     * (off the main thread).
     */
    val artistImages: Flow<Map<String, File>> = artistDao.getAll()
        .map { entities ->
            buildMap {
                for (entity in entities) {
                    val file = artistImageFile(entity.name)
                    if (file != null) put(entity.name, file)
                }
            }
        }
        .flowOn(Dispatchers.IO)

    /**
     * Returns the artist image [File] on disk if it exists, or `null` if
     * it has no image yet. Uses [fileCache] to avoid repeated stats.
     */
    fun artistImageFile(name: String): File? {
        fileCache[name]?.let { cached ->
            return if (cached.exists()) cached else null
        }
        val file = findOnDisk(name)
        if (file != null) fileCache[name] = file
        return file
    }

    /**
     * Sequential cache-first enrichment of [names] (distinct artist names
     * from the library). Safe to call from the UI when entering the tab:
     * the [Mutex] discards overlapping runs and each resolved artist
     * generates no requests.
     */
    suspend fun enrichArtists(names: List<String>) {
        if (names.isEmpty()) return
        enrichMutex.withLock {
            val cached = artistDao.getAllOnce().associateBy { it.name }
            val now = System.currentTimeMillis() / 1000
            val pendingDownloads = mutableListOf<Pair<String, String>>()

            for (name in names) {
                val entity = cached[name]

                // Already resolved on Deezer (positive or negative): not
                // queried again. The image is only re-downloaded if there
                // is a URL and the file is missing on disk.
                if (entity != null) {
                    val url = entity.imageUrl
                    if (url != null && artistImageFile(name) == null) {
                        pendingDownloads += name to url
                    }
                    continue
                }

                // Deezer search (1 request) with the 4-step algorithm
                when (val result = DeezerClient.searchArtist(name)) {
                    DeezerClient.DeezerResult.Error -> {
                        // Network down or HTTP != 200: not cached, retried
                        // on the next visit.
                        delay(SEARCH_SPACING_MS)
                        continue
                    }
                    DeezerClient.DeezerResult.NoResults -> {
                        // No reliable candidates: cacheable negative
                        artistDao.upsertAll(
                            listOf(
                                ArtistEntity(
                                    name = name,
                                    deezerId = NOT_FOUND_ID,
                                    imageUrl = null,
                                    updatedAt = now
                                )
                            )
                        )
                        delay(SEARCH_SPACING_MS)
                        continue
                    }
                    is DeezerClient.DeezerResult.Found -> {
                        delay(SEARCH_SPACING_MS)

                        // Persist the resolution in Room (identity + URL)
                        artistDao.upsertAll(
                            listOf(
                                ArtistEntity(
                                    name = name,
                                    deezerId = result.artist.id,
                                    imageUrl = result.artist.pictureBig,
                                    updatedAt = now
                                )
                            )
                        )

                        // Queue the image download (if there is a URL)
                        result.artist.pictureBig?.let { url ->
                            pendingDownloads += name to url
                        }
                    }
                }
            }

            // Parallelized downloads (at most DOWNLOAD_WORKERS at a time)
            if (pendingDownloads.isNotEmpty()) {
                coroutineScope {
                    pendingDownloads.forEach { (name, url) ->
                        launch { downloadAndSave(name, url) }
                    }
                }
            }
        }
    }

    // =========================================================================
    // Internals
    // =========================================================================

    /**
     * Downloads [url] and saves it to disk as MD5(name)+extension.
     * Idempotent and limited by [downloadSemaphore].
     */
    private suspend fun downloadAndSave(name: String, url: String): Boolean =
        withContext(Dispatchers.IO) {
            downloadSemaphore.withPermit {
                if (findOnDisk(name) != null) return@withContext true
                var connection: HttpURLConnection? = null
                try {
                    val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = DOWNLOAD_TIMEOUT_MS
                        readTimeout = DOWNLOAD_TIMEOUT_MS
                    }
                    connection = conn
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext false
                    val bytes = conn.inputStream.use { it.readBytes() }
                    if (bytes.isEmpty()) return@withContext false

                    val cacheKey = md5(name)
                    val target = File(diskCacheDir, "$cacheKey${detectExtension(bytes)}")
                    val temp = File(diskCacheDir, "$cacheKey.tmp")
                    FileOutputStream(temp).use { it.write(bytes) }
                    if (!temp.renameTo(target)) {
                        temp.delete()
                        false
                    } else {
                        fileCache[name] = target
                        true
                    }
                } catch (_: Exception) {
                    false
                } finally {
                    connection?.disconnect()
                }
            }
        }

    /** Looks for any existing extension variant for the name. */
    private fun findOnDisk(name: String): File? {
        val cacheKey = md5(name)
        for (ext in EXTENSIONS) {
            val candidate = File(diskCacheDir, "$cacheKey$ext")
            if (candidate.exists()) return candidate
        }
        return null
    }

    /** Detects the image format from magic bytes (without trusting the URL). */
    private fun detectExtension(bytes: ByteArray): String {
        if (bytes.size < 4) return ".img"
        val b0 = bytes[0]; val b1 = bytes[1]; val b2 = bytes[2]; val b3 = bytes[3]
        // JPEG: FF D8 FF
        if (b0 == 0xFF.toByte() && b1 == 0xD8.toByte() && b2 == 0xFF.toByte()) return ".jpg"
        // PNG: 89 50 4E 47
        if (b0 == 0x89.toByte() && b1 == 0x50.toByte() &&
            b2 == 0x4E.toByte() && b3 == 0x47.toByte()
        ) return ".png"
        // WebP: RIFF....WEBP
        if (bytes.size >= 12 &&
            b0 == 0x52.toByte() && b1 == 0x49.toByte() &&
            b2 == 0x46.toByte() && b3 == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() && bytes[11] == 0x50.toByte()
        ) return ".webp"
        return ".img"
    }

    /** MD5 of the string (the filename). */
    private fun md5(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** ~300ms between searches (conservative use, Deezer terms). */
        private const val SEARCH_SPACING_MS = 300L
        private const val DOWNLOAD_TIMEOUT_MS = 15_000

        /** Simultaneous image download workers. */
        private const val DOWNLOAD_WORKERS = 4

        /** deezerId sentinel: artist searched and NOT found (cacheable negative). */
        const val NOT_FOUND_ID = -1L

        private val EXTENSIONS = listOf(".jpg", ".png", ".webp", ".img")
    }
}