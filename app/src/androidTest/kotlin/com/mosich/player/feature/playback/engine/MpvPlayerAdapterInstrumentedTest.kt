package com.mosich.player.feature.playback.engine

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mosich.player.core.playback.AudioProcessingEngine
import `is`.xyz.mpv.MPVLib
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented integration tests for the real libmpv JNI player.
 *
 * These tests intentionally instantiate MpvPlayerAdapter and load real local
 * audio files. They do not mock MPVLib or replace the playback implementation.
 */
@RunWith(AndroidJUnit4::class)
class MpvPlayerAdapterInstrumentedTest {

    private lateinit var context: Context
    private lateinit var audioFile: File
    private lateinit var player: MpvPlayerAdapter

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        audioFile = createSilentWav(context.cacheDir, "mpv-instrumented-test.wav", 20)
        onMain {
            player = MpvPlayerAdapter(context, Looper.getMainLooper())
        }
    }

    @After
    fun tearDown() {
        if (::player.isInitialized) {
            onMain { player.release() }
        }
        if (::audioFile.isInitialized) audioFile.delete()
    }

    @Test
    fun nativeEngine_initializesAndExposesAnEmptyPlayer() {
        onMain {
            assertEquals(0, player.mediaItemCount)
            assertEquals(Player.STATE_IDLE, player.playbackState)
            assertEquals(false, player.playWhenReady)
        }
    }

    @Test
    fun realMediaItems_keepMedia3QueueAndCurrentIndexInSync() {
        val items = listOf(
            mediaItem("track-a"),
            mediaItem("track-b"),
            mediaItem("track-c")
        )

        onMain {
            player.setMediaItems(items)
            assertEquals(3, player.mediaItemCount)
            assertEquals(0, player.currentMediaItemIndex)
            assertEquals("track-a", player.currentMediaItem?.mediaId)

            // Move the first item behind the second. The adapter must preserve
            // the identity of the current item while updating its index.
            player.moveMediaItems(0, 1, 1)
            assertEquals(3, player.mediaItemCount)
            assertEquals(1, player.currentMediaItemIndex)
            assertEquals("track-a", player.currentMediaItem?.mediaId)

            // Removing the item before the current item must shift its index,
            // not change the current media item.
            player.removeMediaItems(0, 1)
            assertEquals(2, player.mediaItemCount)
            assertEquals(0, player.currentMediaItemIndex)
            assertEquals("track-a", player.currentMediaItem?.mediaId)
        }
    }

    @Test
    fun selectingAnotherQueueItem_updatesTheCurrentMediaItem() {
        onMain {
            player.setMediaItems(
                listOf(mediaItem("first"), mediaItem("second"))
            )

            player.seekTo(1, 0L)

            assertEquals(1, player.currentMediaItemIndex)
            assertEquals("second", player.currentMediaItem?.mediaId)
        }
    }

    @Test
    fun seekingWithinLoadedTrack_updatesTheNativeTimelinePosition() {
        onMain {
            player.setMediaItems(listOf(mediaItem("seek-track")))
            player.prepare()
        }

        awaitMainCondition("libmpv should load the test audio") {
            val duration = MPVLib.getPropertyDouble("duration")
            duration != null && duration > 10.0
        }

        onMain {
            player.pause()
        }

        awaitMainCondition("mpv should be paused before seeking") {
            MPVLib.getPropertyBoolean("pause") == true
        }

        onMain {
            player.seekTo(0, 4_500L)
        }

        awaitMainCondition("the native playback position should reach the seek target") {
            val position = MPVLib.getPropertyDouble("time-pos")
            position != null && position in 4.2..5.5
        }
    }

    @Test
    fun playPauseAndAudioProcessing_reachTheNativeMpvInstance() {
        onMain {
            player.setMediaItems(listOf(mediaItem("audio-track")))
            player.prepare()

            player.play()
        }

        awaitMainCondition("mpv should receive the play command") {
            MPVLib.getPropertyBoolean("pause") == false
        }

        onMain { player.pause() }

        awaitMainCondition("mpv should receive the pause command") {
            MPVLib.getPropertyBoolean("pause") == true
        }

        onMain {
            player.setAudioProcessing(
                tempo = 1.25,
                pitchSemitones = 12.0,
                vinylMode = false,
                engine = AudioProcessingEngine.SCALETEMPO2
            )
        }

        awaitMainCondition("tempo should be applied to libmpv") {
            val speed = MPVLib.getPropertyDouble("speed")
            speed != null && kotlin.math.abs(speed - 1.25) < 0.01
        }

        onMain {
            val speed = MPVLib.getPropertyDouble("speed")
            val pitch = MPVLib.getPropertyDouble("pitch")
            val correction = MPVLib.getPropertyBoolean("audio-pitch-correction")

            assertNotNull(speed)
            assertNotNull(pitch)
            assertTrue(kotlin.math.abs(speed!! - 1.25) < 0.01)
            assertTrue(kotlin.math.abs(pitch!! - 2.0) < 0.02)
            assertEquals(true, correction)

            // Vinyl mode couples pitch to speed and disables pitch correction.
            player.setAudioProcessing(
                tempo = 1.10,
                pitchSemitones = 7.0,
                vinylMode = true,
                engine = AudioProcessingEngine.RUBBERBAND_R3
            )
        }

        awaitMainCondition("vinyl mode should update native audio properties") {
            val correction = MPVLib.getPropertyBoolean("audio-pitch-correction")
            val pitch = MPVLib.getPropertyDouble("pitch")
            correction == false && pitch != null && kotlin.math.abs(pitch - 1.0) < 0.01
        }
    }

    @Test
    fun realAudioAssets_decodeAndActuallyAdvancePlaybackForEveryFormat() {
        // These files live in the androidTest APK, not in the app's production assets.
        // Copy each one to the app cache because libmpv opens ordinary filesystem paths.
        val audioAssets = listOf(
            "synthetic-dreams.wav",
            "synthetic-dreams.flac",
            "synthetic-dreams.mp3",
            "synthetic-dreams.ogg",
            "floating-lights.wav",
            "floating-lights.flac",
            "floating-lights.mp3",
            "floating-lights.ogg"
        )

        audioAssets.forEach { assetName ->
            val localFile = copyAudioAssetToCache(assetName)
            try {
                onMain {
                    player.stop()
                    player.setMediaItems(listOf(mediaItem(assetName, localFile)))
                    player.prepare()
                }

                awaitMainCondition("$assetName should be opened and expose a valid duration") {
                    val duration = MPVLib.getPropertyDouble("duration")
                    duration != null && duration > 10.0
                }

                onMain { player.play() }

                awaitMainCondition("$assetName should produce advancing playback position") {
                    val position = MPVLib.getPropertyDouble("time-pos")
                    position != null && position > 0.25
                }

                onMain { player.pause() }
                awaitMainCondition("$assetName should pause in the native MPV instance") {
                    MPVLib.getPropertyBoolean("pause") == true
                }

                onMain { player.seekTo(0, 5_000L) }
                awaitMainCondition("$assetName should seek to approximately five seconds") {
                    val position = MPVLib.getPropertyDouble("time-pos")
                    position != null && position in 4.5..5.8
                }
            } finally {
                localFile.delete()
            }
        }
    }

    private fun copyAudioAssetToCache(assetName: String): File {
        val destination = File(context.cacheDir, "android-test-$assetName")
        InstrumentationRegistry.getInstrumentation().context.assets
            .open("audio/$assetName")
            .use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        assertTrue("Test audio asset $assetName must not be empty", destination.length() > 0L)
        return destination
    }

    private fun mediaItem(id: String, file: File = audioFile): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.fromFile(file))
            .build()

    private fun onMain(block: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    }

    private fun awaitMainCondition(
        description: String,
        timeoutMs: Long = 8_000L,
        condition: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var satisfied = false
        while (System.currentTimeMillis() < deadline) {
            onMain { satisfied = condition() }
            if (satisfied) return
            Thread.sleep(50L)
        }
        onMain { assertTrue(description, condition()) }
    }

    /**
     * Creates a valid PCM WAV containing silence. A real local file is used so
     * libmpv exercises file loading, demuxing and its JNI/native playback path.
     */
    private fun createSilentWav(
        directory: File,
        name: String,
        durationSeconds: Int
    ): File {
        val sampleRate = 44_100
        val channels = 2
        val bitsPerSample = 16
        val bytesPerSample = bitsPerSample / 8
        val dataSize = sampleRate * channels * bytesPerSample * durationSeconds
        val file = File(directory, name)

        DataOutputStream(FileOutputStream(file)).use { output ->
            fun writeAscii(value: String) {
                output.write(value.toByteArray(Charsets.US_ASCII))
            }
            fun writeLeInt(value: Int) {
                output.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
            }
            fun writeLeShort(value: Int) {
                output.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array())
            }

            writeAscii("RIFF")
            writeLeInt(36 + dataSize)
            writeAscii("WAVE")
            writeAscii("fmt ")
            writeLeInt(16)
            writeLeShort(1) // PCM
            writeLeShort(channels)
            writeLeInt(sampleRate)
            writeLeInt(sampleRate * channels * bytesPerSample)
            writeLeShort(channels * bytesPerSample)
            writeLeShort(bitsPerSample)
            writeAscii("data")
            writeLeInt(dataSize)

            val silence = ByteArray(16 * 1024)
            var remaining = dataSize
            while (remaining > 0) {
                val count = minOf(remaining, silence.size)
                output.write(silence, 0, count)
                remaining -= count
            }
        }
        return file
    }
}
