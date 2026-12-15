package com.mosich.player.feature.playback.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import kotlinx.coroutines.delay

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

/** Width of the soft fade at the title's edges. */
private val TitleEdgeFadeWidth = 16.dp

/** Separation between repeated title copies during the marquee pass. */
private val TitleMarqueeGap = 48.dp

/** Pause before each scroll pass, in milliseconds. Independent of the scroll duration. */
private const val TitleRestMillis = 4000L

/** Constant scroll speed, in dp per second. Comfortable for reading the whole title. */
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
 * The text block takes the remaining width and stops before the buttons; the title scrolls with a
 * custom constant-velocity marquee when it overflows, while the artist stays static. The two
 * circular buttons keep Mochy's proportions (34dp circle, 18dp glyph, 7dp visual gap) but preserve
 * a 44dp touch target, so the press area is never reduced to the visual circle.
 *
 * @param animate Whether the title marquee may run. The real screen passes true only while fully
 *   expanded; the cover-slot probe passes false so it never starts a second infinite animation.
 * @param mediaId Restarts the marquee cycle when the track changes.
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

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.Start
        ) {
            MarqueeTitle(
                text = title.ifBlank { "—" },
                color = titleColor,
                animate = animate,
                restartKey = mediaId ?: title,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = artist.ifBlank { "—" },
                style = MaterialTheme.typography.titleMedium,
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
 * Repeating marquee: two identical copies are placed consecutively. As the first exits left,
 * the second enters from the right. One pass moves the second copy into the original position,
 * making the reset seamless. The right fade is permanent while overflowing; the left fade is
 * enabled only during movement.
 */
@Composable
private fun MarqueeTitle(
    text: String,
    color: Color,
    animate: Boolean,
    restartKey: Any,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val velocityPx = with(density) { TitleScrollVelocity.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
    val textMeasurer = rememberTextMeasurer()
    val measuredTextWidth = textMeasurer.measure(
        text = text,
        style = textStyle,
        maxLines = 1,
        softWrap = false,
        constraints = Constraints()
    ).size.width.toFloat()

    var viewportPx by remember { mutableFloatStateOf(0f) }
    var isScrolling by remember { mutableStateOf(false) }
    val offset = remember { Animatable(0f) }
    val overflows = measuredTextWidth > viewportPx + 0.5f

    LaunchedEffect(restartKey, animate, measuredTextWidth, viewportPx, rtl) {
        isScrolling = false
        offset.snapTo(0f)
        if (!animate || viewportPx <= 0f || !overflows || velocityPx <= 0f) {
            return@LaunchedEffect
        }

        // Move two consecutive copies by exactly one text-plus-gap interval.
        // This lets the next copy enter from the right as the current one exits left.
        val gapPx = with(density) { TitleMarqueeGap.toPx() }
        val travelDistance = measuredTextWidth + gapPx
        val durationMs = ((travelDistance / velocityPx) * 1000f).toInt().coerceAtLeast(1)

        delay(TitleRestMillis)
        while (true) {
            isScrolling = true
            offset.animateTo(
                targetValue = if (rtl) travelDistance else -travelDistance,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
            isScrolling = false
            delay(TitleRestMillis)
            // The second copy is now at x=0; resetting is visually seamless.
            offset.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { viewportPx = it.width.toFloat() }
            .titleEdgeFade(
                isScrolling = { isScrolling },
                hasOverflow = { overflows }
            )
    ) {
        val textWidth = with(density) { measuredTextWidth.toDp() }
        Row(
            modifier = Modifier
                .width(textWidth * 2 + TitleMarqueeGap)
                .graphicsLayer { translationX = offset.value },
            verticalAlignment = Alignment.CenterVertically
        ) {
            MarqueeTextCopy(text, textStyle, color, textWidth)
            Spacer(modifier = Modifier.width(TitleMarqueeGap))
            MarqueeTextCopy(text, textStyle, color, textWidth)
        }
    }
}

@Composable
private fun MarqueeTextCopy(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    width: androidx.compose.ui.unit.Dp
) {
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = Modifier.width(width)
    )
}

/**
 * Keeps a permanent fade on the side nearest the action buttons. The left edge fades only
 * during the marquee pass, so the title has a clean resting appearance. A single DstIn mask is
 * used for both edges to avoid one mask accidentally replacing the alpha produced by the other.
 */
private fun Modifier.titleEdgeFade(
    isScrolling: () -> Boolean,
    hasOverflow: () -> Boolean
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val fade = TitleEdgeFadeWidth.toPx().coerceAtMost(size.width / 2f)
        val frac = if (size.width > 0f) (fade / size.width).coerceIn(0f, 0.5f) else 0f
        val rtl = layoutDirection == LayoutDirection.Rtl

        val trailingOnly = if (!rtl) {
            Brush.horizontalGradient(
                0f to Color.Black,
                (1f - frac) to Color.Black,
                1f to Color.Transparent
            )
        } else {
            Brush.horizontalGradient(
                0f to Color.Transparent,
                frac to Color.Black,
                1f to Color.Black
            )
        }
        val bothEdges = Brush.horizontalGradient(
            0f to Color.Transparent,
            frac to Color.Black,
            (1f - frac) to Color.Black,
            1f to Color.Transparent
        )
        onDrawWithContent {
            drawContent()
            if (hasOverflow()) {
                val mask = if (isScrolling()) bothEdges else trailingOnly
                drawRect(brush = mask, blendMode = BlendMode.DstIn)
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