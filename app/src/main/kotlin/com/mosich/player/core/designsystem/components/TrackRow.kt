package com.mosich.player.core.designsystem.components

import com.mosich.player.core.designsystem.theme.MosichTheme
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import coil3.request.crossfade
import com.mosich.player.R
import com.mosich.player.core.model.Song
import java.io.File

/** Height of the full row. */
private val RowHeight = 72.dp

/** Cover art size (square). */
private val CoverSize = 52.dp

/** Corner radius of the cover art. */
private val CoverCorner = 8.dp

/** Cover art to left screen edge (same margin as the tab title and count). */
private val CoverLeftEdge = 24.dp

/** Vertical breathing room above/below the cover: (72 - 52) / 2 = 10dp. */
private val CoverVerticalPadding = (RowHeight - CoverSize) / 2

/** Cover art to text block spacing. */
private val CoverToTextSpacing = 16.dp

/** Text block end padding (truncation limit before the more vert area). */
private val TextEndPadding = 15.dp

/** Title to second line vertical separation. */
private val TitleToSubtitleSpacing = 4.dp

/** Placeholder icon size inside the cover. */
private val PlaceholderIconSize = 26.dp

/** More vert touch area width. */
private val MoreTouchWidth = 44.dp

/** More vert glyph size. */
private val MoreGlyphSize = 24.dp

/** More vert touch area right edge from the screen edge. */
private val MoreRightEdge = 15.dp

/** Vertical padding to center the more glyph: (72 - 24) / 2 = 24dp. */
private val MoreGlyphVerticalPadding = (RowHeight - MoreGlyphSize) / 2

/** Thickness of the left vertical bar for the current track indicator. */
private val CurrentTrackAccentWidth = 3.dp

/** Duration of the row appearance animation. */
private const val RowAppearDurationMillis = 200

/** Vertical offset for the row appearance animation. */
private val RowAppearOffsetY = 8.dp

/** Scale for the row appearance animation. */
private const val RowAppearScale = 0.98f

/**
 * Individual track row for playback lists.
 *
 * Renders a 72dp tall full-width row (edge to edge), with touch area across the entire
 * surface to start playback when tapping any part of the row.
 *
 * **Cardless design**: no card background, no separators. The row is transparent and shows
 * only its content (cover, text, duration, more button).
 *
 * **Appearance animation**: each row fades in with a subtle vertical offset and scale when
 * it first enters composition during a session. The animation runs only once per row per
 * session, not on every recomposition.
 *
 * ## Visual composition
 * - **Cover art** (left, 52×52dp, 8dp corners): loaded via Coil from the cover file
 *   extracted by TagLib during scanning. If the song has no cover, a placeholder with the
 *   `surface` background and the [R.drawable.ic_music_note_filled] icon centered (26dp) is
 *   shown. When a cover becomes available it fades in over the placeholder via Coil's
 *   crossfade. The cover is vertically centered: (72 - 52) / 2 = 10dp top/bottom.
 * - **Texts** (center): title (16sp) and a second line (13sp) with the duration and the
 *   artist joined by a middle dot (·), e.g. "08:45 · Artist". Both lines use the Medium
 *   weight of the app font family, so the whole second line, duration included, carries it.
 *   The block is vertically centered within the cover's 52dp band. Both lines truncate with
 *   ellipsis if they exceed the available width. Blank tags fall back to the localized
 *   "Unknown Track" / "Unknown Artist" strings.
 * - **More icon** (far right): 24dp glyph inside a 44×72dp touch area located 15dp from
 *   the right edge. Vertically centered by construction. Independent [onMoreClick] callback
 *   from the row's playback tap.
 *
 * ## Current track indicator
 * When [isCurrentTrack] is true and [showCurrentTrackIndicator] is enabled, a left vertical bar of
 * [CurrentTrackAccentWidth] (3dp) is drawn along the full height of the row, as a purely visual
 * overlay (does not alter the layout or displace cover art or texts). The color comes from
 * [MosichTheme.colors.border.active] (maximum contrast of the active theme).
 *
 * Screens that animate a single bar across the whole list turn this per row bar off and draw their
 * own, so the indicator can travel from one row to the next instead of blinking into place.
 *
 * ## No Material ripple
 * The ripple effect on tap is disabled across the entire row and the more button, using
 * `indication = null` with a custom InteractionSource. The click remains functional but
 * without visual touch feedback.
 *
 * ## Cover art memory optimization
 * The cover art is loaded via an [ImageRequest] remembered per cover file and thumbnail size,
 * so recompositions never rebuild the request or restart the load. The request targets a fixed
 * 52dp size (converted to pixels according to screen density): Coil performs downsampling during
 * decode (inSampleSize) instead of loading the full image and scaling it, drastically reducing
 * the memory peak when scrolling long lists.
 *
 * @param song Song to render (domain model).
 * @param coverFile Cover file on disk (null if the song has no extracted cover).
 * @param isCurrentTrack true if this song is currently playing in the player.
 * @param onClick Callback invoked when tapping any part of the row. The playback logic
 *   lives in the parent screen.
 * @param onMoreClick Callback invoked when tapping the more icon. No associated
 *   functionality yet (future track options menu).
 * @param showCurrentTrackIndicator Whether this row draws its own current track bar. Defaults to
 *   true; list screens that draw a single travelling bar for the whole list pass false.
 */
@Composable
fun TrackRow(
    song: Song,
    coverFile: File?,
    isCurrentTrack: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    showCurrentTrackIndicator: Boolean = true
) {
    val titleColor = MosichTheme.colors.text.primary
    val subtitleColor = MosichTheme.colors.text.secondary
    val placeholderBg = MosichTheme.colors.surface
    val placeholderIconColor = MosichTheme.colors.icon.deco.surface
    val currentTrackAccentColor = MosichTheme.colors.border.active.surface
    val density = LocalDensity.current
    val context = LocalContext.current

    // Localized fallbacks for blank tags.
    val unknownTrack = stringResource(R.string.unknown_title)
    val unknownArtist = stringResource(R.string.unknown_artist)
    val titleText = song.title.ifBlank { unknownTrack }
    val artistText = song.artist.ifBlank { unknownArtist }

    // Appearance animation: runs only once per row per session
    var hasAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        hasAppeared = true
    }
    val appearProgress by animateFloatAsState(
        targetValue = if (hasAppeared) 1f else 0f,
        animationSpec = tween(
            durationMillis = RowAppearDurationMillis,
            easing = FastOutSlowInEasing
        ),
        label = "rowAppear"
    )

    // Custom InteractionSource to disable Material ripple
    val rowInteractionSource = remember { MutableInteractionSource() }

    // Thumbnail size in pixels for Coil, derived from the 52dp constant.
    val thumbnailPx = with(density) { CoverSize.roundToPx() }

    val offsetY = RowAppearOffsetY * (1f - appearProgress)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeight)
            .graphicsLayer {
                alpha = appearProgress
                translationY = with(density) { offsetY.toPx() }
                val scale = RowAppearScale + (1f - RowAppearScale) * appearProgress
                scaleX = scale
                scaleY = scale
            }
            // Left vertical bar: current track indicator.
            // Drawn AFTER the content; does not displace layout.
            .drawWithContent {
                drawContent()
                if (isCurrentTrack && showCurrentTrackIndicator) {
                    val barWidthPx = CurrentTrackAccentWidth.toPx()
                    drawRect(
                        color = currentTrackAccentColor,
                        topLeft = Offset(0f, 0f),
                        size = Size(barWidthPx, size.height)
                    )
                }
            }
            .clickable(
                interactionSource = rowInteractionSource,
                indication = null,
                onClick = onClick
            )
            .padding(end = MoreRightEdge) // Right margin of the more touch area
    ) {
        // Cover art (or placeholder if there is no cover).
        Box(
            modifier = Modifier
                .padding(
                    start = CoverLeftEdge,
                    top = CoverVerticalPadding,
                    bottom = CoverVerticalPadding
                )
                .size(CoverSize)
                .clip(RoundedCornerShape(CoverCorner))
                .background(placeholderBg),
            contentAlignment = Alignment.Center
        ) {
            // Placeholder icon (always drawn underneath)
            Icon(
                painter = painterResource(id = R.drawable.ic_music_note_filled),
                contentDescription = null,
                tint = placeholderIconColor,
                modifier = Modifier.size(PlaceholderIconSize)
            )

            // Cover art on top of the placeholder (only if it exists). The request is remembered
            // per file and size so recompositions never rebuild it or restart the load, and the
            // crossfade lets a cover that arrives later fade in over the placeholder.
            if (coverFile != null) {
                val request = remember(coverFile, thumbnailPx) {
                    ImageRequest.Builder(context)
                        .data(coverFile)
                        .size(CoilSize(thumbnailPx, thumbnailPx))
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = titleText,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight()
                )
            }
        }

        // Text block: title + second line (duration · artist), vertically centered.
        Column(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically)
                .padding(start = CoverToTextSpacing, end = TextEndPadding)
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(TitleToSubtitleSpacing))

            Text(
                text = stringResource(
                    R.string.track_duration_artist,
                    formatDuration(song.duration),
                    artistText
                ),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Custom InteractionSource for more (no ripple)
        val moreInteractionSource = remember { MutableInteractionSource() }

        // More icon: 44×72dp touch area, 24dp glyph centered.
        Box(
            modifier = Modifier
                .width(MoreTouchWidth)
                .fillMaxHeight()
                .clickable(
                    interactionSource = moreInteractionSource,
                    indication = null,
                    onClick = onMoreClick
                )
                .padding(vertical = MoreGlyphVerticalPadding),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_more_horiz),
                contentDescription = stringResource(R.string.cd_more_options),
                tint = MosichTheme.colors.icon.inactive.bg,
                modifier = Modifier.size(MoreGlyphSize)
            )
        }
    }
}

/**
 * Formats a duration in milliseconds as visual mm:ss text (or h:mm:ss if it exceeds one hour).
 * It is only for presentation: it does not modify the actual song data.
 */
private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    val mm = minutes.toString().padStart(2, '0')
    val ss = seconds.toString().padStart(2, '0')
    return if (hours > 0) "$hours:$mm:$ss" else "$minutes:$ss"
}