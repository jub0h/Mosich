package com.mosich.player.core.util

import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File

/**
 * Helper for opening file descriptors from file paths.
 *
 * KTagLib requires a file descriptor (Int) rather than a path (String). This helper acts as an
 * adapter between the current pipeline (which works with paths) and the KTagLib API.
 *
 * KTagLib 3.x ownership model: KTagLib calls `dup()` on the descriptor passed in and closes only
 * the duplicate. The original descriptor is therefore the caller's responsibility, and must be
 * closed by the caller. Using [ParcelFileDescriptor.use] achieves this: the block receives
 * `pfd.fd` (the Int, without transferring ownership), and the PFD is closed automatically when
 * the block ends — whether it returns normally or throws.
 *
 * Do not call `pfd.detachFd()` here: under KTagLib 3.x that would leak the original descriptor,
 * because KTagLib no longer closes it and nothing else would.
 *
 * Usage:
 * ```kotlin
 * val metadata = FileDescriptorHelper.useFd(path) { fd ->
 *     KTagLib().getMetadata(fd, File(path).name)
 * }
 * ```
 *
 * Responsibilities:
 * - Open a [ParcelFileDescriptor] from the path.
 * - Pass `pfd.fd` (without detaching) into the usage block.
 * - Close the PFD automatically via [ParcelFileDescriptor.use].
 * - Handle exceptions and return null if the file cannot be opened.
 */
object FileDescriptorHelper {

    private const val LOG_TAG = "FileDescriptorHelper"

    /**
     * Opens a file descriptor, runs the provided block with it, and closes the descriptor
     * automatically when the block ends.
     *
     * @param path Absolute path of the file.
     * @param block Function that receives the file descriptor as an Int. KTagLib is expected to
     *   use this fd inside the block; the caller remains responsible for the original descriptor,
     *   which [ParcelFileDescriptor.use] closes when the block returns.
     * @return The result of the block, or null if the file does not exist or cannot be opened.
     */
    fun <T> useFd(path: String, block: (Int) -> T): T? {
        val file = File(path)
        if (!file.exists()) {
            Log.w(LOG_TAG, "File does not exist: $path")
            return null
        }

        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                // Pass pfd.fd (not detachFd): KTagLib 3.x dups and closes only its copy, and this
                // use{} closes the original PFD when the block ends, preventing fd leaks.
                block(pfd.fd)
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Error processing $path: ${e.message}")
            null
        }
    }
}