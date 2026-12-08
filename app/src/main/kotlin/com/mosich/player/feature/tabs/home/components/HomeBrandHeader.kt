package com.mosich.player.feature.tabs.home.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.LocalAppFontFamily
import com.mosich.player.core.designsystem.theme.MosichTheme

/** Share of the hero's travel at which the mark hands over to the screen title. */
private const val HeaderSwapAt = 0.5f

/** Duration of that handover. */
private const val HeaderSwapMillis = 600

/** How much the mark shrinks on its way out, so it leaves towards its own start edge. */
private const val HeaderMarkShrink = 0.25f

private val HeaderMarkSize = 34.dp
private val HeaderContentHeight = 40.dp
private val HeaderTopPadding = 14.dp
private val HeaderBottomPadding = 16.dp
private val HeaderHorizontalPadding = 24.dp

/**
 * Softening of whichever of the two is on its way out.
 *
 * The reference blurs by 15 raw pixels, about 5dp at the density it was tuned on; declared in dp so
 * it reads the same on every screen.
 */
private val HeaderBlur = 5.dp

/** Height the header occupies below the status bar, used by Home to clear it when there is no hero. */
internal val HomeHeaderHeight = HeaderTopPadding + HeaderContentHeight + HeaderBottomPadding

/**
 * Brand header of Home: the Mosich isotype at rest, the screen title once the hero has scrolled away.
 *
 * Both live in the same spot and cross over, so the top of the screen is never empty and never
 * carries two titles at once. The swap is driven by a threshold on [progress], not by the raw
 * fraction, so a small scroll around the middle never leaves the two half drawn.
 *
 * Only the threshold is read during composition; the crossfade and the scrim read their values
 * inside the layer and draw blocks, so scrolling repaints the header without recomposing Home.
 *
 * The scrim behind it is tinted with the theme background rather than with black: on a dark theme it
 * behaves like the reference, and on a light one it clears the top of the screen so the title stays
 * readable over the artwork instead of sitting dark on dark.
 *
 * @param progress How far the hero has scrolled away, from 0 to 1, read at call time.
 * @param overArtwork Whether the header sits on the hero artwork, where the mark has to be white
 *   regardless of the theme. When Home has no hero it sits on the background and follows the theme.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun HomeBrandHeader(
    progress: () -> Float,
    overArtwork: Boolean,
    modifier: Modifier = Modifier
) {
    val scrimColor = MosichTheme.colors.bg
    val titleColor = MosichTheme.colors.text.primary
    val markColor = if (overArtwork) Color.White else MosichTheme.colors.icon.active.bg
    val fontFamily = LocalAppFontFamily.current
    val blurPx = with(LocalDensity.current) { HeaderBlur.toPx() }

    val isScrolled by remember(progress) { derivedStateOf { progress() > HeaderSwapAt } }
    val swap = animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(HeaderSwapMillis, easing = FastOutSlowInEasing),
        label = "homeHeaderSwap"
    )

    val titleStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.06).em
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val p = progress().coerceIn(0f, 1f)
                if (p <= 0f) return@drawBehind
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to scrimColor.copy(alpha = 0.9f),
                        0.3f to scrimColor.copy(alpha = 0.6f),
                        0.6f to scrimColor.copy(alpha = 0.3f),
                        1f to scrimColor.copy(alpha = 0f)
                    ),
                    alpha = p
                )
            }
    ) {
        Box(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .padding(
                    start = HeaderHorizontalPadding,
                    end = HeaderHorizontalPadding,
                    top = HeaderTopPadding,
                    bottom = HeaderBottomPadding
                )
                .height(HeaderContentHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            Image(
                painter = painterResource(R.drawable.ic_mosich_isotype),
                // Once the title has taken over, the mark is decoration on its way out.
                contentDescription = if (isScrolled) null else stringResource(R.string.app_name),
                colorFilter = ColorFilter.tint(markColor),
                modifier = Modifier
                    .size(HeaderMarkSize)
                    .graphicsLayer {
                        val t = swap.value
                        alpha = 1f - t
                        val scale = 1f - HeaderMarkShrink * t
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        renderEffect = heroBlurEffect(blurPx * t)
                    }
            )
            Text(
                text = stringResource(R.string.home_screen_placeholder),
                style = titleStyle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .graphicsLayer {
                        val t = swap.value
                        alpha = t
                        renderEffect = heroBlurEffect(blurPx * (1f - t))
                    }
                    // Invisible to accessibility until it is the one actually on screen.
                    .then(if (isScrolled) Modifier else Modifier.clearAndSetSemantics {})
            )
        }
    }
}