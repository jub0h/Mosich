package com.mosich.player.feature.tabs.home.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** How far the artwork drifts inside its pinned page, as a share of the page width. */
private const val MediaTravel = 0.18f

/** Extra travel of the text over the artwork, so the two never read as one flat card. */
private const val TextTravel = 0.42f

/** Width of the soft seam, as a share of the page width. */
private const val WipeFeather = 0.55f

/** How far the outgoing fade trails the incoming edge, in feathers. */
private const val WipeTrail = 0.25f

/** Distance of the wipe circle's centre past the page edge, in widths, when fully curved. */
private const val CurveReach = 0.6f

/** Floor the curve eases down to, which makes the edge practically straight. */
private const val CurveFlat = 0.04f

/** Below this distance from settled the page is drawn plainly; at the far end it is hidden. */
private const val WipeSettled = 0.001f
private const val WipeHidden = 0.999f

/** Blur a page carries when it is a whole page away from settled. */
private val SwitchBlur = 18.dp

/** Smoothstep across the feather: a straight ramp shows a crease where it meets the flat parts. */
private val FeatherEase = floatArrayOf(0f, 0.104f, 0.352f, 0.648f, 0.896f, 1f)

/**
 * Blur effects keyed by whole pixels, shared by the page transition and the scroll-away effect.
 *
 * A swipe or a scroll changes the radius on every frame; without this each frame would allocate a
 * new native effect. Whole-pixel steps are far below what the eye can tell apart at these radii.
 */
private val BlurEffects = ConcurrentHashMap<Int, RenderEffect>()

/**
 * Cached blur for a radius in pixels, or null when there is nothing to soften: below Android 12 the
 * platform has no render effects, and half a pixel is invisible.
 */
internal fun heroBlurEffect(radius: Float): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radius <= 0.5f) return null
    val step = radius.roundToInt().coerceAtLeast(1)
    return BlurEffects.getOrPut(step) {
        BlurEffect(step.toFloat(), step.toFloat(), TileMode.Clamp)
    }
}

/**
 * Where the wipe's edge sits on one page, recomputed each frame it moves.
 *
 * The geometry is always worked out as if the layout ran left to right; a right-to-left layout
 * mirrors the finished mask instead, which keeps one set of numbers for both directions.
 */
private class WipeEdge {
    var incoming = false
    var centerX = 0f
    var centerY = 0f

    /** Incoming: opaque inside this radius. Outgoing: erased inside it. */
    var inner = 0f

    /** Incoming: erased outside this radius. Outgoing: untouched outside it. */
    var outer = 0f
    var blur = 0f

    /**
     * Updates the edge for a page [d] pages from settled and returns whether the wipe changes
     * anything about it: it erases part of the page, or blurs it by more than half a pixel. Outside
     * that the page looks exactly as it does untouched, so it can be drawn plainly.
     */
    fun update(d: Float, size: Size, curve: Float, blurPx: Float): Boolean {
        val distance = abs(d)
        if (distance < WipeSettled || distance >= WipeHidden) return false

        val width = size.width
        val feather = width * WipeFeather
        // Both pages of a pair agree on the edge: 0 to 1 as the following page takes over.
        val progress = if (d > 0f) 1f - d else -d
        val reach = width * CurveReach / curve.coerceIn(CurveFlat, 1f)
        centerX = width + reach
        centerY = size.height / 2f

        // From the feather just touching the far edge to the circle covering the far corner.
        val from = reach - feather
        val to = hypot(centerX, centerY)
        val radius = from + (to - from) * progress

        incoming = d > 0f
        if (incoming) {
            inner = radius
            outer = radius + feather
        } else {
            inner = radius - feather * WipeTrail
            outer = inner + feather
        }
        if (outer <= 0f) return false

        blur = distance * blurPx
        val erases = if (incoming) inner < to else outer > reach
        return erases || blur > 0.5f
    }
}

/**
 * The change between two hero cards: a feathered wipe with a little drift and blur.
 *
 * Pages are pinned to the viewport while this runs and the sliding happens inside them, because a
 * page's own border on screen showed as a hard line wherever it crossed the feather. The edge is
 * the rim of a circle growing in from the side the next card comes from: far enough off to be a
 * straight line when the carousel advances by itself, close enough to bow under a finger.
 *
 * A settled page draws itself with no buffer of its own. Only while the wipe has something to do
 * does the page get an offscreen layer, so the mask can erase from its own contents, and the blur
 * runs on the masked result.
 *
 * @param pageOffset Signed distance of this page from settled, read at draw time.
 * @param curve How bowed the edge is, from 0 (straight) to 1 (a swipe), read at draw time.
 * @param modifier Optional Compose modifier.
 * @param content The page: artwork, scrims and text.
 */
@Composable
internal fun HomeHeroWipe(
    pageOffset: () -> Float,
    curve: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sign = if (rtl) -1f else 1f
    val blurPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        with(LocalDensity.current) { SwitchBlur.toPx() }
    } else {
        0f
    }
    // Two independent edges: the layer block and the draw block each work out their own values, so
    // neither depends on the order the other runs in.
    val layerEdge = remember { WipeEdge() }
    val drawEdge = remember { WipeEdge() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val d = pageOffset()
                translationX = -d * size.width * sign
                // A whole page away the wipe has already let go of it; drawn plainly it would flash
                // over the settled page for the first frames of every advance.
                alpha = if (abs(d) >= WipeHidden) 0f else 1f
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    val active = layerEdge.update(pageOffset(), size, curve(), blurPx)
                    compositingStrategy = if (active) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                    renderEffect = if (active) heroBlurEffect(layerEdge.blur) else null
                }
                .drawWithContent {
                    drawContent()
                    if (!drawEdge.update(pageOffset(), size, curve(), blurPx)) return@drawWithContent

                    val start = (drawEdge.inner / drawEdge.outer).coerceIn(0f, 0.999f)
                    val inside = if (drawEdge.incoming) Color.Transparent else Color.Black
                    val outside = if (drawEdge.incoming) Color.Black else Color.Transparent
                    val stops = Array(FeatherEase.size) { index ->
                        val t = index / (FeatherEase.size - 1f)
                        (start + (1f - start) * t) to lerp(inside, outside, FeatherEase[index])
                    }
                    val mask = Brush.radialGradient(
                        *stops,
                        center = Offset(drawEdge.centerX, drawEdge.centerY),
                        radius = drawEdge.outer
                    )
                    if (rtl) {
                        // Mirror only the mask, never the page: the seam then sweeps in from the
                        // side the next card actually arrives from in a right-to-left layout.
                        scale(scaleX = -1f, scaleY = 1f, pivot = Offset(size.width / 2f, 0f)) {
                            drawRect(brush = mask, blendMode = BlendMode.DstOut)
                        }
                    } else {
                        drawRect(brush = mask, blendMode = BlendMode.DstOut)
                    }
                }
        ) {
            content()
        }
    }
}

/**
 * The slide itself, inside a pinned page: the artwork drifts and is zoomed by just enough to keep
 * its edges off screen, so it settles from a slight push-in.
 */
internal fun Modifier.heroMediaDrift(pageOffset: () -> Float, sign: Float): Modifier = graphicsLayer {
    val d = pageOffset().coerceIn(-1f, 1f)
    val scale = 1f + 2f * MediaTravel * abs(d)
    scaleX = scale
    scaleY = scale
    translationX = d * size.width * MediaTravel * sign
}

/**
 * The text drifts further than the artwork and is gone by half way, so an outgoing and an incoming
 * title never sit on top of each other.
 */
internal fun Modifier.heroTextDrift(pageOffset: () -> Float, sign: Float): Modifier = graphicsLayer {
    val d = pageOffset()
    translationX = d * size.width * (TextTravel + MediaTravel) * sign
    alpha = (1f - abs(d) * 1.9f).coerceIn(0f, 1f)
}