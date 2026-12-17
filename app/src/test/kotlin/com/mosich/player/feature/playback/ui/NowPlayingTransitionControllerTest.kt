package com.mosich.player.feature.playback.ui

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingTransitionControllerTest {

    @Test
    fun `controller starts fully collapsed`() = runTest {
        val controller = NowPlayingTransitionController(
            CoroutineScope(coroutineContext + ImmediateFrameClock())
        )

        assertEquals(0f, controller.progress, 0f)
        assertFalse(controller.isOpen)
        assertFalse(controller.isAnimating)
        assertEquals(0f, controller.coverPhase, 0f)
        assertEquals(0f, controller.compactPhase, 0f)
        assertEquals(0f, controller.expandedPhase, 0f)
    }

    @Test
    fun `expand reaches fully open state`() = runTest {
        val controller = NowPlayingTransitionController(
            CoroutineScope(coroutineContext + ImmediateFrameClock())
        )

        controller.expand()
        advanceUntilIdle()

        assertEquals(1f, controller.progress, 0f)
        assertTrue(controller.isOpen)
        assertFalse(controller.isAnimating)
    }

    @Test
    fun `collapse returns to fully closed state`() = runTest {
        val controller = NowPlayingTransitionController(
            CoroutineScope(coroutineContext + ImmediateFrameClock())
        )
        controller.expand()
        advanceUntilIdle()

        controller.collapse()
        advanceUntilIdle()

        assertEquals(0f, controller.progress, 0f)
        assertFalse(controller.isOpen)
        assertFalse(controller.isAnimating)
    }

    @Test
    fun `expanded transition completes all visual phases`() = runTest {
        val controller = NowPlayingTransitionController(
            CoroutineScope(coroutineContext + ImmediateFrameClock())
        )

        controller.expand()
        advanceUntilIdle()

        assertEquals(1f, controller.coverPhase, 0f)
        assertEquals(1f, controller.compactPhase, 0f)
        assertEquals(1f, controller.expandedPhase, 0f)
        assertEquals(1f, controller.borderPhase, 0f)
    }

    /** Supplies deterministic frame timestamps to Compose Animatable in a local unit test. */
    private class ImmediateFrameClock : MonotonicFrameClock {
        private var frameTimeNanos = 0L

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            frameTimeNanos += 16_666_667L
            return onFrame(frameTimeNanos)
        }
    }
}
