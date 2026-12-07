package com.mosich.player.feature.tabs.home.components

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Extra travel of the hero as a share of its height, on top of what the list already scrolls. */
private const val HeroFollow = 0.2f

/** How much the hero grows while it leaves. */
private const val HeroZoom = 0.22f

/** Pivot of that growth: centred across and above the middle, so the cover pushes towards the reader. */
private val HeroZoomOrigin = TransformOrigin(0.5f, 0.35f)

/** Range of progress over which the hero fades out. */
private const val HeroFadeFrom = 0.2f
private const val HeroFadeTo = 0.85f

/** Darkening added while leaving, on top of the permanent scrims. */
private const val HeroScrollDim = 0.22f

/** Progress at which the softening reaches its full radius. */
private const val HeroSoftenBy = 0.55f

/**
 * Full softening radius.
 *
 * The reference blurs by 30 raw pixels, about 10dp at the phone density it was tuned on. Declared in
 * dp so the effect reads the same on every screen instead of shrinking on high-density ones.
 */
private val HeroSoftenRadius = 10.dp

/** Bottom band already dissolved at the first pixel of scroll, and how much more opens up. */
private const val HeroDissolveBase = 0.1f
private const val HeroDissolveGain = 0.45f
private const val HeroDissolveBy = 0.8f

/** 0 up to [from], 1 from [to] on, an s-curve in between. */
internal fun heroSmoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * What the hero does as Home scrolls it away: it lags behind the list, grows, darkens, softens,
 * dissolves from the bottom and fades out.
 *
 * Everything is driven by [progress], the share of the hero's own height the list has scrolled, and
 * every value is read inside the layer and draw blocks so a scroll repaints the hero without
 * recomposing Home.
 *
 * At rest the hero costs nothing extra: no offscreen buffer, no mask and no blur. The buffer only
 * appears once there is progress, because the bottom dissolve has to erase from the hero's own
 * contents rather than from whatever the window already holds. The softening runs on that same
 * buffer, so the whole card softens together while it is already fading.
 *
 * @param progress How far the hero has scrolled away, from 0 to 1, read at draw time.
 */
@Composable
internal fun Modifier.heroScrollAway(progress: () -> Float): Modifier {
    val softRadiusPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        with(LocalDensity.current) { HeroSoftenRadius.toPx() }
    } else {
        0f
    }

    return this
        .graphicsLayer {
            val p = progress().coerceIn(0f, 1f)
            translationY = p * size.height * HeroFollow
            val zoom = 1f + p * HeroZoom
            scaleX = zoom
            scaleY = zoom
            transformOrigin = HeroZoomOrigin
            alpha = 1f - heroSmoothstep(HeroFadeFrom, HeroFadeTo, p)
            compositingStrategy = if (p > 0f) {
                CompositingStrategy.Offscreen
            } else {
                CompositingStrategy.Auto
            }
            renderEffect = if (p > HeroStillFrom) {
                heroBlurEffect(softRadiusPx * heroSmoothstep(HeroStillFrom, HeroSoftenBy, p))
            } else {
                null
            }
        }
        .drawWithContent {
            drawContent()
            val p = progress().coerceIn(0f, 1f)
            if (p <= 0f) return@drawWithContent

            drawRect(color = Color.Black.copy(alpha = HeroScrollDim * p))

            // Only the bottom band is drawn: above it a solid source under DstIn would change
            // nothing, so leaving it out keeps the rest of the card exactly as it was.
            val clear = HeroDissolveBase + HeroDissolveGain * heroSmoothstep(0f, HeroDissolveBy, p)
            val top = size.height * (1f - clear)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Black,
                    1f to Color.Transparent,
                    startY = top,
                    endY = size.height
                ),
                topLeft = Offset(0f, top),
                size = Size(size.width, size.height - top),
                blendMode = BlendMode.DstIn
            )
        }
}