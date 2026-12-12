package com.mosich.player.feature.playback.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Controls the transition between the mini player and the Now Playing screen.
 *
 * This controller owns a single progress value (0f = collapsed, 1f = expanded) and derives every
 * visual phase from it:
 *
 * - **Cover phase** (0 to 600 ms): the cover art transformation, spanning the whole transition.
 * - **Compact phase** (0 to 300 ms): the mini player content and the bottom navigation leaving.
 * - **Expanded phase** (300 to 600 ms): the Now Playing content entering.
 * - **Border phase** (short window centred on 200 ms): the panel hairline fading out.
 *
 * Gestures are triggers, not controllers: a tap or a swipe starts an animation that runs to
 * completion on its own. The finger never drives the progress, so the transition cannot be left
 * half-open by a gesture.
 *
 * All visual components read their state from this controller, ensuring a single source of truth
 * and preventing desynchronized animations.
 *
 * @param scope Coroutine scope for launching animations.
 */
@Stable
class NowPlayingTransitionController(
    private val scope: CoroutineScope
) {
    private val animatable = Animatable(0f)
    private var animationJob: Job? = null

    /** Current progress: 0f = fully collapsed, 1f = fully expanded. */
    val progress: Float
        get() = animatable.value

    /** Whether the panel is considered open (progress > 0.5). */
    val isOpen: Boolean by derivedStateOf { progress > 0.5f }

    /**
     * Whether an animation is currently running. Gesture handlers use it to ignore new triggers
     * so a started transition always finishes on its own. The system back button and the
     * player-visibility effect deliberately do not check it, so they can still interrupt.
     */
    val isAnimating: Boolean
        get() = animationJob?.isActive == true

    /**
     * Cover phase: 0f to 1f across the whole transition, so the cover reaches its final geometry
     * exactly when the panel finishes growing.
     */
    val coverPhase: Float by derivedStateOf {
        (progress / COVER_PHASE_END).coerceIn(0f, 1f)
    }

    /**
     * Compact phase: 0f to 1f, mapped from the global progress range [0, 300/600].
     * Drives the mini player content, its progress bar and the bottom navigation fade-out and
     * downward offset, all starting from the first millisecond.
     */
    val compactPhase: Float by derivedStateOf {
        val start = COMPACT_PHASE_START
        val end = COMPACT_PHASE_END
        ((progress - start) / (end - start)).coerceIn(0f, 1f)
    }

    /**
     * Expanded phase: 0f to 1f, mapped from the global progress range [300/600, 1.0].
     * Drives the Now Playing content fade-in and horizontal offset.
     */
    val expandedPhase: Float by derivedStateOf {
        val start = EXPANDED_PHASE_START
        ((progress - start) / (1f - start)).coerceIn(0f, 1f)
    }

    /**
     * Panel border phase: 0f = fully visible, 1f = fully hidden.
     *
     * The fade is a short window centred on the 200 ms mark of the forward transition. Because
     * closing runs the same curve backwards, that centre lands on 400 ms of the closing run: the
     * hairline disappears and reappears at the same point of the animation, with a smooth fade in
     * both directions instead of a hard cut.
     */
    val borderPhase: Float by derivedStateOf {
        ((progress - BORDER_FADE_START) / (BORDER_FADE_END - BORDER_FADE_START))
            .coerceIn(0f, 1f)
    }

    /**
     * Expands the panel. Duration is proportional to the remaining distance, so an interruption
     * does not cause a full 600 ms animation for a small delta.
     */
    fun expand() {
        if (animatable.value == 1f) return
        val remaining = 1f - animatable.value
        val duration = (TOTAL_ANIM_MS * remaining).toInt().coerceAtLeast(MIN_ANIM_MS)
        animateTo(1f, duration)
    }

    /**
     * Collapses the panel. Duration is proportional to the current progress, so an interruption
     * does not cause a full 600 ms animation for a small delta.
     */
    fun collapse() {
        if (animatable.value == 0f) return
        val duration = (TOTAL_ANIM_MS * animatable.value).toInt().coerceAtLeast(MIN_ANIM_MS)
        animateTo(0f, duration)
    }

    private fun animateTo(target: Float, durationMs: Int) {
        animationJob?.cancel()
        animationJob = scope.launch {
            animatable.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
            )
        }
    }

    companion object {
        private const val TOTAL_ANIM_MS = 600
        private const val MIN_ANIM_MS = 150

        /** The cover travels for the whole transition. */
        private const val COVER_PHASE_END = 1f

        /** Compact content starts leaving immediately and is gone at 300 ms. */
        private const val COMPACT_PHASE_START = 0f
        private const val COMPACT_PHASE_END = 300f / 600f

        /** Now Playing content enters from 300 ms onwards. */
        private const val EXPANDED_PHASE_START = 300f / 600f

        /** Centre of the border fade, in milliseconds of the forward transition. */
        private const val BORDER_FADE_CENTRE_MS = 200f

        /** Length of the border fade, in milliseconds of the forward transition. */
        private const val BORDER_FADE_DURATION_MS = 160f

        // Converted through the same easing the progress uses, so the window is centred on the
        // requested time mark rather than on an approximated progress value.
        private val BORDER_FADE_START = FastOutSlowInEasing.transform(
            ((BORDER_FADE_CENTRE_MS - BORDER_FADE_DURATION_MS / 2f) / TOTAL_ANIM_MS)
                .coerceIn(0f, 1f)
        )
        private val BORDER_FADE_END = FastOutSlowInEasing.transform(
            ((BORDER_FADE_CENTRE_MS + BORDER_FADE_DURATION_MS / 2f) / TOTAL_ANIM_MS)
                .coerceIn(0f, 1f)
        )
    }
}

/**
 * Creates and remembers a [NowPlayingTransitionController] scoped to the current composition.
 */
@Composable
fun rememberNowPlayingTransitionController(): NowPlayingTransitionController {
    val scope = rememberCoroutineScope()
    return remember { NowPlayingTransitionController(scope) }
}