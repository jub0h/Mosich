package com.mosich.player.feature.onboarding.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.LocalAppFontFamily
import com.mosich.player.core.designsystem.theme.MosichTheme
import kotlin.math.ceil

/** Word height as a fraction of the screen height. Bigger value = fewer rows. */
private const val FONT_HEIGHT_FRACTION = 0.16f

/** Horizontal gap between repetitions, as a fraction of the word height. */
private const val WORD_GAP_FRACTION = 0.45f

/**
 * Opacity of the words over the background.
 *
 * The words are FILLED, not outlined: on Android, DrawScope.drawText with
 * TextStyle(drawStyle = Stroke) ignores the color and renders opaque black
 * (Google issue 521929394, still open). A low-alpha fill gives the same quiet
 * watermark effect with reliable APIs. Tune this single value on device.
 */
private const val WORD_ALPHA = 0.06f

/** Base horizontal speed, density independent. */
private const val BASE_SPEED_DP_PER_SECOND = 16f

/** Per-row speed variation, so the rows do not move as a rigid block. */
private const val ROW_SPEED_VARIATION = 0.18f

/**
 * Shared frame clock of the backdrop.
 *
 * Create it with [rememberBackdropClock] ABOVE the theme host, and pass the
 * same instance to every [OnboardingBackdrop]. The theme reveal composes its
 * content twice while animating: a clock owned by the backdrop itself would
 * restart from zero in the revealed layer and show the words at a different
 * offset inside the circle, and two drivers writing one clock would double the
 * speed. Hoisting it keeps a single driver and identical frames in both layers.
 */
class BackdropClock internal constructor() {

    private val elapsed = mutableLongStateOf(0L)

    /**
     * Accumulated animation time in milliseconds. Read it in the draw phase so
     * a frame advances drawing without recomposing.
     */
    val elapsedMs: Long
        get() = elapsed.longValue

    internal fun advanceBy(deltaMs: Long) {
        elapsed.longValue += deltaMs
    }
}

/**
 * Creates the backdrop clock and owns its frame loop.
 *
 * The clock stops on ON_PAUSE and resumes on ON_RESUME, accumulating elapsed
 * time so returning to the app does not jump the words.
 */
@Composable
fun rememberBackdropClock(): BackdropClock {
    val clock = remember { BackdropClock() }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(resumed) {
        if (!resumed) return@LaunchedEffect
        var previousFrameNanos = withFrameNanos { it }
        while (true) {
            val frameNanos = withFrameNanos { it }
            clock.advanceBy((frameNanos - previousFrameNanos) / 1_000_000L)
            previousFrameNanos = frameNanos
        }
    }

    return clock
}

/** One measured, tiled row of the backdrop. Built once per size/theme change. */
private class BackdropRow(
    val layout: TextLayoutResult,
    val segmentWidth: Float,
    val speedPxPerSecond: Float,
    val top: Float
)

/**
 * Persistent animated typography backdrop of the onboarding flow.
 *
 * Giant words from [R.array.onboarding_backdrop_words] drift horizontally in
 * alternate directions, tiling seamlessly so the loop never shows a cut.
 *
 * Performance contract:
 * - ONE shared frame clock drives every row; there is no per-row animation.
 * - Text is measured inside [drawWithCache], so measurement happens only when
 *   the size, theme, language or word list changes, never per frame.
 * - The clock state is read only inside the draw lambda, so a frame advances
 *   the draw phase without recomposing the tree.
 *
 * The row layout is deterministic (word list order and row index decide the
 * direction and speed), so two layers drawn with the same [clock] produce
 * identical geometry and differ only in color.
 *
 * The words use [LocalAppFontFamily], so Arabic renders with IBM Plex Sans
 * Arabic instead of falling back to a system font.
 *
 * @param clock shared clock created with [rememberBackdropClock] above the
 *   theme host.
 */
@Composable
fun OnboardingBackdrop(
    clock: BackdropClock,
    modifier: Modifier = Modifier
) {
    val words = stringArrayResource(R.array.onboarding_backdrop_words)
    val backgroundColor = MosichTheme.colors.bg
    val wordColor = MosichTheme.colors.text.primary.copy(alpha = WORD_ALPHA)
    val fontFamily = LocalAppFontFamily.current
    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .clipToBounds()
            .drawWithCache {
                if (words.isEmpty() || size.width <= 0f || size.height <= 0f) {
                    return@drawWithCache onDrawBehind { }
                }

                val fontPx = size.height * FONT_HEIGHT_FRACTION
                val style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = with(density) { fontPx.toSp() },
                    color = wordColor
                )

                // Measured once: its height defines the row pitch for every row.
                val reference = textMeasurer.measure(
                    text = AnnotatedString(words.first()),
                    style = style,
                    softWrap = false,
                    maxLines = 1
                )
                val rowHeight = reference.size.height.toFloat().coerceAtLeast(1f)
                val rowCount = ceil(size.height / rowHeight).toInt() + 1
                val gapPx = fontPx * WORD_GAP_FRACTION
                val baseSpeedPx = with(density) { BASE_SPEED_DP_PER_SECOND.dp.toPx() }

                val rows = ArrayList<BackdropRow>(rowCount)
                for (index in 0 until rowCount) {
                    val layout = if (index == 0) {
                        reference
                    } else {
                        textMeasurer.measure(
                            text = AnnotatedString(words[index % words.size]),
                            style = style,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                    val segment = layout.size.width.toFloat() + gapPx
                    if (segment <= 0f) continue

                    val direction = if (index % 2 == 0) -1f else 1f
                    val speed = baseSpeedPx *
                        (1f + (index % 3) * ROW_SPEED_VARIATION) * direction

                    rows += BackdropRow(
                        layout = layout,
                        segmentWidth = segment,
                        speedPxPerSecond = speed,
                        top = index * rowHeight
                    )
                }

                onDrawBehind {
                    val seconds = clock.elapsedMs / 1000f
                    for (row in rows) {
                        // Modulo over one segment keeps the tiling seamless in
                        // both directions: every repetition is identical.
                        var shift = (seconds * row.speedPxPerSecond) % row.segmentWidth
                        if (shift < 0f) shift += row.segmentWidth

                        var x = shift - row.segmentWidth
                        while (x < size.width) {
                            drawText(
                                textLayoutResult = row.layout,
                                topLeft = Offset(x, row.top)
                            )
                            x += row.segmentWidth
                        }
                    }
                }
            }
    )
}