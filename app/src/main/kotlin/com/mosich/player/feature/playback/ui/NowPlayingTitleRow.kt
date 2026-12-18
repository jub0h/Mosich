package com.mosich.player.feature.playback.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.core.designsystem.theme.LocalAppFontFamily

/** Visual diameter of the circular info buttons (Mochy reference). */
private val TitleButtonCircleSize = 34.dp

/** Glyph size inside the circular buttons (Mochy reference). */
private val TitleButtonIconSize = 18.dp

/** Touch target of each button. Kept at the project's 44dp minimum, larger than the circle. */
private val TitleButtonTouchSize = 44.dp

/** Desired visual gap between the two circles (Mochy reference). */
private val TitleButtonVisualGap = 7.dp

/**
 * Spacing between the 44dp touch boxes so the 34dp circles end up [TitleButtonVisualGap] apart.
 * Each circle is inset (44 - 34) / 2 = 5dp inside its touch box, so the boxes overlap by 3dp.
 * The overlap only affects the empty rim between the buttons, never the circles themselves.
 */
private val TitleButtonTouchSpacing =
    TitleButtonVisualGap - (TitleButtonTouchSize - TitleButtonCircleSize)

/** Gap between the text block and the first circle. */
private val TitleTextToButtonsGap = 8.dp

/** Width of the soft fade at the title's trailing edge (Mochy reference: 10dp). Only shown while cut. */
private val TitleEdgeFadeWidth = 10.dp

/**
 * Pause before the title starts its first pass, and again between every later pass. Resetting the
 * [key] this title is scrolled under (track id, or whether the row is currently animating) makes
 * this delay start over from zero, instead of continuing a countdown left over from before.
 */
private const val TitleRestMillis = 4000

/** Constant scroll speed while the title is actually moving. */
private val TitleScrollVelocity = 40.dp

/** Artist text opacity relative to the title. */
private const val ArtistTextAlpha = 0.72f

/** Translucent circle background opacity. */
private const val TitleButtonContainerAlpha = 0.15f

/** Icon opacity over the translucent circle. */
private const val TitleButtonIconAlpha = 0.85f

/**
 * Title / artist row of Now Playing with two circular info actions at the end.
 *
 * The text block takes the remaining width and stops before the buttons; the title scrolls with
 * Compose's own marquee when it overflows (Mochy's technique), while the artist stays static. The
 * two circular buttons keep Mochy's proportions (34dp circle, 18dp glyph, 7dp visual gap) but
 * preserve a 44dp touch target, so the press area is never reduced to the visual circle.
 *
 * @param animate Whether the title marquee may run. The real screen passes true only while fully
 *   expanded; the cover-slot probe passes false so it never starts a second infinite animation.
 * @param mediaId Restarts the marquee's [TitleRestMillis] countdown when the track changes.
 */
@Composable
internal fun NowPlayingTitleRow(
    title: String,
    artist: String,
    mediaId: String?,
    animate: Boolean,
    onFavoriteClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleColor = MosichTheme.colors.text.primary
    val appFontFamily = LocalAppFontFamily.current

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.Start
        ) {
            // A fresh key per track, and whenever animate flips, gives the marquee a brand-new
            // node - its internal rest/scroll cycle restarts at 0 instead of picking up wherever
            // the previous title's countdown was.
            key(mediaId ?: title, animate) {
                MarqueeTitle(
                    text = title.ifBlank { "—" },
                    color = titleColor,
                    animate = animate,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = artist.ifBlank { "—" },
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = appFontFamily),
                fontWeight = FontWeight.SemiBold,
                color = titleColor.copy(alpha = ArtistTextAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.width(TitleTextToButtonsGap))

        Row(
            horizontalArrangement = Arrangement.spacedBy(TitleButtonTouchSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NowPlayingCircleButton(
                iconRes = R.drawable.ic_favorite_outlined,
                contentDescription = stringResource(R.string.cd_favorite),
                tint = titleColor,
                onClick = onFavoriteClick
            )
            NowPlayingCircleButton(
                iconRes = R.drawable.ic_more_vert,
                contentDescription = stringResource(R.string.cd_more_options),
                tint = titleColor,
                onClick = onMoreClick
            )
        }
    }
}

/**
 * Title line, Mochy-style: [basicMarquee] does the scrolling itself. It measures the text at its
 * full, unbounded width and compares that against the space it's actually given - if the text
 * fits, nothing happens and nothing is duplicated; only when it overflows does it wait
 * [TitleRestMillis], then slide left at [TitleScrollVelocity], the hidden text entering from the
 * right as the visible text exits left, pause again, and loop. This is also exactly why the old
 * hand-rolled version broke: it always laid out two copies of the text side by side with no check
 * for whether the text actually overflowed, and always scrolled the text's full width regardless
 * of how little of it was actually hidden.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MarqueeTitle(
    text: String,
    color: Color,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val textStyle = MaterialTheme.typography.titleLarge.copy(
        fontFamily = LocalAppFontFamily.current,
        fontWeight = FontWeight.Bold
    )

    // basicMarquee lays the text out at its full intrinsic width, which can be wider than what's
    // shown. Read in the draw phase so a new width just redraws the fade without recomposing.
    var fullWidth by remember { mutableIntStateOf(0) }

    Text(
        text = text,
        style = textStyle,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { fullWidth = it.size.width },
        modifier = modifier
            .trailingFade { shownWidth -> fullWidth > shownWidth + 0.5f }
            .then(
                if (animate) {
                    Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        animationMode = MarqueeAnimationMode.Immediately,
                        repeatDelayMillis = TitleRestMillis,
                        initialDelayMillis = TitleRestMillis,
                        velocity = TitleScrollVelocity
                    )
                } else {
                    Modifier
                }
            )
    )
}

/**
 * Soft fade at the trailing edge, applied only while [cut] says the text is actually overflowing
 * (so a short title that fits keeps a clean, un-faded edge).
 */
private fun Modifier.trailingFade(cut: (shownWidth: Float) -> Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val fadePx = TitleEdgeFadeWidth.toPx()
        val frac = if (size.width > 0f) (fadePx / size.width).coerceIn(0f, 1f) else 0f
        val fade = Brush.horizontalGradient(
            0f to Color.Black,
            (1f - frac) to Color.Black,
            1f to Color.Transparent
        )
        onDrawWithContent {
            drawContent()
            if (cut(size.width)) {
                drawRect(brush = fade, blendMode = BlendMode.DstIn)
            }
        }
    }

/**
 * Translucent circular info button. The 44dp touch box stays still while only the 34dp circle
 * scales on press, so a resting finger near the edge never reads as sliding off the target.
 */
@Composable
private fun NowPlayingCircleButton(
    iconRes: Int,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.54f, stiffness = 720f),
        label = "nowPlayingCirclePress"
    )
    Box(
        modifier = modifier
            .size(TitleButtonTouchSize)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(TitleButtonCircleSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(tint.copy(alpha = TitleButtonContainerAlpha)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = tint.copy(alpha = TitleButtonIconAlpha),
                modifier = Modifier.size(TitleButtonIconSize)
            )
        }
    }
}
