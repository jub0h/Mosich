package com.mosich.player.feature.tabs.tracks.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.LocalAppFontFamily
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.core.model.SortCriterion
import com.mosich.player.core.model.SortDirection
import com.mosich.player.feature.tabs.home.components.heroBlurEffect

/**
 * Title slot metrics mirrored from HomeBrandHeader so the Tracks title lands in exactly the same
 * spot as the Home title that takes over from the isotype. Kept local instead of imported: they
 * belong to the Home feature and this screen must not depend on it.
 */
private val HeaderTopPadding = 14.dp
private val HeaderContentHeight = 40.dp
private val HeaderHorizontalPadding = 24.dp

/** Gap between the bottom of the title slot and the track count. */
private val CountTopPadding = 3.dp

/**
 * Space kept between the count and the first track row. It is also the tail of the scrim: the
 * fade runs from the bottom of the count to the bottom of the header, so rows dissolve into the
 * background instead of ending on a visible line.
 *
 * It doubles as the travel the list needs before the first row touches the count, because the count
 * sits exactly this far above the bottom edge of the header.
 */
private val HeaderBottomPadding = 21.dp

/** Scrim opacity at the very top of the window, where the status bar sits. */
private const val ScrimTopAlpha = 0.92f

/** Scrim opacity where the status bar ends and the title band begins. */
private const val ScrimStatusBarAlpha = 0.78f

/** Scrim opacity at the bottom of the count, where the fade tail starts. */
private const val ScrimContentAlpha = 0.42f

/** Horizontal breathing room between the title and the sort button on its right. */
private val TitleToSortButtonGap = 12.dp

/** Duration of the count handover, same as the Home brand header swap. */
private const val CountFadeMillis = 600

/** Softening of the count on its way out, same radius the Home header uses. */
private val CountBlur = 5.dp

/**
 * How much the count shrinks on its way out. Home shrinks the isotype by 0.25; a line of text reads
 * better with a lighter touch, so this is the one value that deliberately differs. Raise it to
 * 0.25f to match Home exactly.
 */
private const val CountShrink = 0.12f

/**
 * Static header of the Tracks tab: screen title, sort button and track count, drawn over the track
 * list.
 *
 * The title and the sort button never react to scroll: they keep their size and position whether
 * the list is at the top or at the end. The list scrolls underneath, so this header paints its own
 * scrim: a vertical gradient of the theme background that is nearly solid under the status bar,
 * loosens across the title and the count, and disappears at the end of the bottom padding. Rows
 * stay visible while they pass behind the letters and dissolve before they reach the status bar
 * icons.
 *
 * The gradient is anchored to the real status bar inset rather than to a fixed fraction of the
 * header, so it reads the same on tall notches, short bars and any font scale. It is a plain
 * gradient over an opaque background, not an alpha mask on the list: no offscreen buffer, no
 * RenderEffect, and the same result from API 27 up.
 *
 * **Count handover**: the count is the one piece that reacts. Once the list has travelled far enough
 * for the first row to reach it, it fades, softens and shrinks away in place, using the same
 * language as the Home brand header when the isotype hands over to the screen title: a threshold
 * plus a [CountFadeMillis] tween, not a value that follows the finger. Scrolling back above that
 * point brings it back with the reverse of the same animation.
 *
 * The trigger needs no threshold of its own: the count sits one [HeaderBottomPadding] above the
 * bottom edge of this header, and the list reserves this header's height as its top content padding,
 * so the first row touches the count after exactly that much travel.
 *
 * The count keeps its slot in the layout while it is invisible. Only its layer changes, so the
 * measured height of the header, and with it the content padding of the list, never moves and the
 * list never jumps. The blank band it leaves behind becomes a window where the rows show through.
 * It also stays in the accessibility tree: the number is still true information even when the eye
 * cannot see it.
 *
 * The softening reuses [heroBlurEffect], which returns null below Android 12, so on API 27 to 30 the
 * count fades and shrinks without blur, exactly like the Home header does on those versions.
 *
 * **Sort button**: [TracksSortMenu] sits at the end of the title row. The button is part of the
 * header (not of the list) so it stays pinned where it is and the popover always opens from that
 * anchor. It paints the solid surface token, so nothing behind it shows through. The selection it
 * shows is owned by the ViewModel and only passes through this header on its way to the popover,
 * together with the callbacks that report a change.
 *
 * **Insets**: the tab draws edge to edge, so this header takes the status bar inset itself. Its
 * title slot reproduces the Home brand header (24dp side padding, 14dp below the status bar, 40dp
 * slot, centered start), which puts both titles at the same height on screen.
 *
 * **Title slot height**: declared as a minimum instead of a fixed height. At the default font scale
 * the slot measures exactly 40dp, same as Home; when the user enlarges the system font it grows
 * with the text instead of clipping it.
 *
 * @param trackCount Number of tracks in the library.
 * @param selectedCriterion Criterion currently applied to the list.
 * @param direction Direction currently applied to the list.
 * @param onCriterionChange Invoked with the criterion the user tapped in the popover.
 * @param onDirectionChange Invoked with the direction the user tapped in the popover.
 * @param modifier Optional Compose modifier. The caller measures this header to reserve its height
 *   as the top content padding of the list.
 * @param listScrollOffsetPx How far the first row has risen from its rest position, in pixels, read
 *   at call time. Defaults to a list that never scrolls, which keeps the count permanently visible.
 */
@Composable
fun TracksHeader(
    trackCount: Int,
    selectedCriterion: SortCriterion,
    direction: SortDirection,
    onCriterionChange: (SortCriterion) -> Unit,
    onDirectionChange: (SortDirection) -> Unit,
    modifier: Modifier = Modifier,
    listScrollOffsetPx: () -> Int = { 0 }
) {
    val titleColor = MosichTheme.colors.text.primary
    val countColor = MosichTheme.colors.text.secondary
    val scrimColor = MosichTheme.colors.bg

    // Captured here, read inside the draw block: an inset change repaints the scrim without
    // recomposing the header. The top inset needs a Density, not a LayoutDirection, because it
    // does not flip with RTL. The padding below only consumes the inset for its children.
    val density = LocalDensity.current
    val statusBars = WindowInsets.statusBars
    val fadeTailPx = with(density) { HeaderBottomPadding.toPx() }

    // The shrink is anchored at the edge the text starts from, so it stays put in both directions.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // heroBlurEffect returns null below Android 12, so no version check is needed here.
    val countBlurPx = with(density) { CountBlur.toPx() }

    // Only the crossing recomposes the header; the fade itself is read inside the layer block.
    val countHidden by remember(listScrollOffsetPx, fadeTailPx) {
        derivedStateOf { listScrollOffsetPx() > fadeTailPx }
    }
    val countFade = animateFloatAsState(
        targetValue = if (countHidden) 1f else 0f,
        animationSpec = tween(
            durationMillis = CountFadeMillis,
            easing = FastOutSlowInEasing
        ),
        label = "tracksCountFade"
    )

    // Same style the Home brand header gives to its screen title.
    val titleStyle = TextStyle(
        fontFamily = LocalAppFontFamily.current,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.06).em
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            // Before statusBarsPadding on purpose: the scrim has to cover the status bar band too.
            .drawBehind {
                if (size.height <= 0f) return@drawBehind

                val statusBarTopPx = statusBars.getTop(density).toFloat()
                val tailStop = (1f - fadeTailPx / size.height).coerceIn(0f, 1f)
                val statusStop = (statusBarTopPx / size.height).coerceIn(0f, tailStop)

                val stops = buildList(4) {
                    add(0f to scrimColor.copy(alpha = ScrimTopAlpha))
                    // A window without a status bar inset would repeat the 0f stop.
                    if (statusStop > 0f) {
                        add(statusStop to scrimColor.copy(alpha = ScrimStatusBarAlpha))
                    }
                    add(tailStop to scrimColor.copy(alpha = ScrimContentAlpha))
                    // Same hue at zero alpha: fading to transparent black would grey the tail.
                    add(1f to scrimColor.copy(alpha = 0f))
                }

                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = stops.toTypedArray(),
                        startY = 0f,
                        endY = size.height
                    )
                )
            }
            .statusBarsPadding()
    ) {
        // Title slot: a row so the sort button stays horizontally aligned with the title and
        // shares the same vertical band. The title takes the spare space and the button keeps
        // its size at the end.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = HeaderHorizontalPadding,
                    end = HeaderHorizontalPadding,
                    top = HeaderTopPadding
                )
                .heightIn(min = HeaderContentHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tracks_screen_placeholder),
                style = titleStyle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(TitleToSortButtonGap))

            // The button is part of the header, not of the list, so it stays pinned here and the
            // popover always opens from this anchor.
            TracksSortMenu(
                selectedCriterion = selectedCriterion,
                direction = direction,
                onCriterionChange = onCriterionChange,
                onDirectionChange = onDirectionChange,
                fadeProgress = { countFade.value },
                isHidden = countHidden
            )
        }

        Text(
            text = stringResource(R.string.main_songs_count, trackCount),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = countColor,
            modifier = Modifier
                .padding(
                    start = HeaderHorizontalPadding,
                    end = HeaderHorizontalPadding,
                    top = CountTopPadding
                )
                // After the padding, so the layer covers the text only: the slot keeps its size
                // and the text fades in place instead of dragging its margins along.
                .graphicsLayer {
                    val t = countFade.value
                    alpha = 1f - t
                    val scale = 1f - CountShrink * t
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
                    renderEffect = heroBlurEffect(countBlurPx * t)
                }
        )

        Spacer(modifier = Modifier.height(HeaderBottomPadding))
    }
}