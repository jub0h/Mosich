package com.mosich.player.feature.tabs.home.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Share of the hero the top band covers, where the brand header sits. */
private const val TopBandHeight = 0.46f

/** Share of the hero the bottom band covers, where the title and the pill sit. */
private const val BottomBandHeight = 0.5f

/**
 * Softening of each band.
 *
 * The reference blurs by 22 and 30 raw pixels, about 7dp and 10dp at the density it was tuned on;
 * declared in dp so they read the same on every screen.
 */
private val TopBandRadius = 7.dp
private val BottomBandRadius = 10.dp

/** Below this radius the detail still shows, so the band keeps full resolution. */
private const val DownscaleThresholdPx = 16f

/**
 * The hero artwork drawn again, softened, over its top and bottom bands.
 *
 * This is separate from the scrims: the scrims darken so the text reads, these soften so the
 * artwork stops competing with it. The middle of the hero stays sharp.
 *
 * Both bands replay the same recording of the artwork rather than loading it again, translated so
 * each shows exactly the rows the sharp artwork shows underneath. Re-cropping the image into a
 * shorter box would not line up.
 *
 * @param mediaLayer Recording of the artwork box, made by the caller before these bands draw.
 */
@Composable
internal fun BoxScope.HeroBlurBands(mediaLayer: GraphicsLayer) {
    val density = LocalDensity.current
    HeroBlurBand(
        mediaLayer = mediaLayer,
        atTop = true,
        heightFraction = TopBandHeight,
        radiusPx = with(density) { TopBandRadius.toPx() }
    )
    HeroBlurBand(
        mediaLayer = mediaLayer,
        atTop = false,
        heightFraction = BottomBandHeight,
        radiusPx = with(density) { BottomBandRadius.toPx() }
    )
}

/**
 * One band: the recording, faded by its mask and blurred.
 *
 * The mask runs in the band's own buffer before the blur, so the softened copy fades into the sharp
 * artwork instead of ending on a visible line. A wide blur removes everything full resolution adds
 * here, so the band is laid out at half size and scaled back up, blurring by half the radius: the
 * same picture for a quarter of the pixels.
 */
@Composable
private fun BoxScope.HeroBlurBand(
    mediaLayer: GraphicsLayer,
    atTop: Boolean,
    heightFraction: Float,
    radiusPx: Float
) {
    val downscale = if (radiusPx >= DownscaleThresholdPx) 2 else 1
    val blur = heroBlurEffect(radiusPx / downscale)
    val mask = remember(atTop) {
        if (atTop) {
            Brush.verticalGradient(
                0f to Color.Black,
                0.35f to Color.Black.copy(alpha = 0.85f),
                1f to Color.Transparent
            )
        } else {
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.55f to Color.Black.copy(alpha = 0.85f),
                1f to Color.Black
            )
        }
    }

    Spacer(
        modifier = Modifier
            .align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
            .fillMaxWidth()
            .fillMaxHeight(heightFraction)
            .clipToBounds()
            .downscaledLayout(downscale)
            .graphicsLayer {
                val k = downscale.toFloat()
                scaleX = k
                scaleY = k
                transformOrigin = TransformOrigin(0f, 0f)
                compositingStrategy = CompositingStrategy.Offscreen
                renderEffect = blur
            }
            .drawBehind {
                val k = downscale.toFloat()
                scale(1f / k, 1f / k, pivot = Offset.Zero) {
                    // The bottom band shows the foot of the artwork, not its head.
                    val dy = if (atTop) 0f else size.height * k - mediaLayer.size.height
                    translate(top = dy) { drawLayer(mediaLayer) }
                }
                drawRect(brush = mask, blendMode = BlendMode.DstIn)
            }
    )
}

/** Lays its content out at 1/[downscale] of the space it takes, from the top start corner. */
private fun Modifier.downscaledLayout(downscale: Int): Modifier = layout { measurable, constraints ->
    val k = downscale.coerceAtLeast(1)
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
    val placeable = measurable.measure(
        Constraints.fixed((width + k - 1) / k, (height + k - 1) / k)
    )
    layout(width, height) { placeable.place(0, 0) }
}