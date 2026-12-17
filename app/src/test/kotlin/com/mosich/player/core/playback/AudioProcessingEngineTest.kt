package com.mosich.player.core.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioProcessingEngineTest {

    @Test
    fun `scaletempo2 has stable storage key`() {
        assertEquals("scaletempo2", AudioProcessingEngine.SCALETEMPO2.storageKey)
    }

    @Test
    fun `rubber band r3 has stable storage key`() {
        assertEquals("rubberband_r3", AudioProcessingEngine.RUBBERBAND_R3.storageKey)
    }

    @Test
    fun `known storage keys resolve to matching engines`() {
        assertEquals(AudioProcessingEngine.SCALETEMPO2, AudioProcessingEngine.fromStorageKey("scaletempo2"))
        assertEquals(AudioProcessingEngine.RUBBERBAND_R3, AudioProcessingEngine.fromStorageKey("rubberband_r3"))
    }

    @Test
    fun `null and unknown storage keys fall back to scaletempo2`() {
        assertEquals(AudioProcessingEngine.SCALETEMPO2, AudioProcessingEngine.fromStorageKey(null))
        assertEquals(AudioProcessingEngine.SCALETEMPO2, AudioProcessingEngine.fromStorageKey("unknown"))
        assertEquals(AudioProcessingEngine.SCALETEMPO2, AudioProcessingEngine.fromStorageKey("RUBBERBAND_R3"))
    }
}
