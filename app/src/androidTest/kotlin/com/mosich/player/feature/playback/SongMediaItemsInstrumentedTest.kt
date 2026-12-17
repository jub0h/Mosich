package com.mosich.player.feature.playback

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mosich.player.core.data.repository.CoverRepository
import com.mosich.player.core.model.Song
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SongMediaItemsInstrumentedTest {

    @Test
    fun songConversion_preservesMediaIdUriAndMetadata() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val audioFile = File(context.cacheDir, "song-media-item-test.mp3").apply {
            writeBytes(byteArrayOf(0, 1, 2, 3))
        }

        try {
            val song = Song(
                id = 42L,
                title = "Instrumented title",
                artist = "Instrumented artist",
                album = "Instrumented album",
                albumArtist = null,
                genre = null,
                composer = null,
                lyrics = null,
                trackNumber = 1,
                discNumber = 1,
                year = 2026,
                duration = 1_000L,
                path = audioFile.absolutePath,
                bitrate = null,
                sampleRate = null,
                channels = null,
                dateAdded = 1L,
                dateModified = 1L
            )

            val mediaItem = song.toMediaItem(CoverRepository(context))

            assertEquals("42", mediaItem.mediaId)
            assertEquals(Uri.fromFile(audioFile), mediaItem.localConfiguration?.uri)
            assertEquals("Instrumented title", mediaItem.mediaMetadata.title.toString())
            assertEquals("Instrumented artist", mediaItem.mediaMetadata.artist.toString())
            assertEquals("Instrumented album", mediaItem.mediaMetadata.albumTitle.toString())
            assertNull(mediaItem.mediaMetadata.artworkUri)
        } finally {
            audioFile.delete()
        }
    }
}
