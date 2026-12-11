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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Controls the interactive transition between the mini player and the Now Playing screen.
 *
 * This controller owns a single progress value (0f = collapsed, 1f = expanded) and derives all
 * visual phases from it:
 *
 * - **Cover phase** (0.0 to 500/600): the cover art transformation.
 * - **Compact phase** (100/600 to 300/600): the mini player content fading out.
 * - **Expanded phase** (300/600 to 1.0): the Now Playing content fading in.
 *
 * The transition can be driven by:
 * - **Tap**: animates to the opposite state over 600ms (or proportionally if interrupted).
 * - **Drag**: progress follows the finger in real time, then settles based on velocity and threshold.
 *
 * All visual components read their state from this controller, ensuring a single source of truth
 * and preventing desynchronized animations.
 *
 * @param scope Coroutine scope for launching animations.
 * @param dragRangePx The drag distance in pixels that corresponds to a full progress change (0 to 1).
 */
@Stable
class NowPlayingTransitionController(
    private val scope: CoroutineScope,
    private val dragRangePx: Float
) {
    private val animatable = Animatable(0f)
    private var animationJob: Job? = null

    /** Current progress: 0f = fully collapsed, 1f = fully expanded. */
    val progress: Float
        get() = animatable.value

    /** Whether the panel is considered open (progress > 0.5). */
    val isOpen: Boolean by derivedStateOf { progress > 0.5f }

    /**
     * Cover phase: 0f to 1f, mapped from the global progress range [0.0, 500/600].
     * Drives the cover art position, size and corner radius interpolation.
     */
    val coverPhase: Float by derivedStateOf {
        (progress / COVER_PHASE_END).coerceIn(0f, 1f)
    }

    /**
     * Compact phase: 0f to 1f, mapped from the global progress range [100/600, 300/600].
     * Drives the mini player content fade-out and vertical offset.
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
     * Expands the panel with an animation. Duration is proportional to the remaining distance,
     * so an interruption does not cause a full 600ms animation for a small delta.
     */
    fun expand() {
        val remaining = 1f - animatable.value
        val duration = (TOTAL_ANIM_MS * remaining).toInt().coerceAtLeast(MIN_ANIM_MS)
        animateTo(1f, duration)
    }

    /**
     * Collapses the panel with an animation. Duration is proportional to the current progress,
     * so an interruption does not cause a full 600ms animation for a small delta.
     */
    fun collapse() {
        val duration = (TOTAL_ANIM_MS * animatable.value).toInt().coerceAtLeast(MIN_ANIM_MS)
        animateTo(0f, duration)
    }

    /**
     * Updates the progress in real time during a drag gesture.
     * Positive [deltaY] means the finger moved down (progress decreases).
     */
    fun onDrag(deltaY: Float) {
        animationJob?.cancel()
        val delta = -deltaY / dragRangePx
        val newProgress = (animatable.value + delta).coerceIn(0f, 1f)
        scope.launch { animatable.snapTo(newProgress) }
    }

    /**
     * Ends a drag gesture and settles to the final state based on progress and velocity.
     * [velocityY] is positive when the finger moved down, in pixels per second.
     */
    fun onDragEnd(velocityY: Float) {
        val thresholdProgress = 0.5f
        val thresholdVelocity = 500f * (dragRangePx / 400f)
        val target = when {
            abs(velocityY) > thresholdVelocity -> if (velocityY < 0) 1f else 0f
            progress > thresholdProgress -> 1f
            else -> 0f
        }
        val remaining = if (target == 1f) 1f - progress else progress
        val duration = (TOTAL_ANIM_MS * remaining).toInt().coerceAtLeast(MIN_ANIM_MS)
        animateTo(target, duration)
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
        private const val COVER_PHASE_END = 500f / 600f
        private const val COMPACT_PHASE_START = 100f / 600f
        private const val COMPACT_PHASE_END = 300f / 600f
        private const val EXPANDED_PHASE_START = 300f / 600f
    }
}

/**
 * Creates and remembers a [NowPlayingTransitionController] scoped to the current composition.
 * The drag range is set to 400dp, converted to pixels using the current density.
 */
@Composable
fun rememberNowPlayingTransitionController(): NowPlayingTransitionController {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dragRangePx = with(density) { 400.dp.toPx() }
    return remember { NowPlayingTransitionController(scope, dragRangePx) }
}