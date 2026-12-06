package com.mossich.player.feature.tabs.albums.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mossich.player.R
import com.mossich.player.core.model.Song
/**
 * Left edge of the track number relative to the row edge.
 * Equivalent to TrackRow's CoverLeftEdge (24dp) to keep visual
 * consistency between both rows.
 */
private val IndexLeftEdge = 24.dp

/** Width of the area reserved for the track number (equivalent to the cover width). */
private val IndexWidth = 52.dp

/**
 * Right edge of the more vert glyph relative to the right edge of the
 * row: 15dp of end padding of the Row + 10dp of centering of the 24dp
 * glyph inside its 44dp touch area (15 + 10 = 25dp).
 */
private val MoreGlyphRightEdgeFromEnd = 25.dp

/** Stroke thickness of the current-track indicator box. */
private val CurrentTrackBorderStroke = 2.dp

/**
 * Optical gap between the inner edge of the box stroke and the track
 * number (left side) or the more vert glyph (right side).
 */
private val CurrentTrackBorderGap = 4.dp

/** Outer corner radius of the indicator box. */
private val CurrentTrackBorderCorner = 12.dp

/**
 * Track row for the album detail.
 *
 * Keeps exactly the same geometry and spacing as
 * [com.mossich.player.core.designsystem.components.TrackRow] but
 * replaces the cover with a track number centered in the 52dp space.
 * Does NOT show the placeholder icon: only the number.
 *
 * ## Visual composition
 * - **Track number** (left, 52dp wide, 64dp tall): 13sp bold number,
 *   centered vertically and horizontally, color
 *   [MossichTheme.colors.text.secondary]. Replaces the cover space.
 * - **Texts** (center): title (16sp) 10dp from the top, artist (13sp)
 *   4dp below. Ellipsis clipping if they exceed the limit.
 * - **Duration** (right, 13sp): real duration in mm:ss format (or
 *   h:mm:ss), vertically centered.
 * - **More vert icon** (far right): 24dp glyph inside a 44×64dp touch
 *   area, 15dp from the right edge.
 *
 * ## Current track indicator
 * Identical to TrackRow: bordered box with `MossichTheme.colors.border.active`,
 * 2dp stroke, 12dp corners, 4dp gap.
 *
 * ## No ripple
 * `indication = null` on the whole row and on more vert.
 *
 * @param song Song to render.
 * @param trackIndex Track number (1-based) to show on the left.
 * @param isCurrentTrack true if this is the currently playing track.
 * @param onClick Callback when tapping any part of the row.
 * @param onMoreClick Callback when tapping the more vert icon.
 * @param modifier External modifier.
 */
@Composable
fun AlbumDetailTrackRow(
    song: Song,
    trackIndex: Int,
    isCurrentTrack: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val metaColor = MossichTheme.colors.text.tertiary
    val currentTrackBorderColor = MossichTheme.colors.border.active.surface
    val backgroundColor = MossichTheme.colors.bg

    val rowInteractionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(backgroundColor)
            .drawWithContent {
                drawContent()
                if (isCurrentTrack) {
                    val strokePx = CurrentTrackBorderStroke.toPx()
                    val halfPx = strokePx / 2f

                    val leftCenterPx =
                        (IndexLeftEdge - CurrentTrackBorderGap).toPx() - halfPx

                    val rightCenterPx =
                        size.width - ((MoreGlyphRightEdgeFromEnd - CurrentTrackBorderGap).toPx() - halfPx)

                    drawRoundRect(
                        color = currentTrackBorderColor,
                        topLeft = Offset(leftCenterPx, halfPx),
                        size = androidx.compose.ui.geometry.Size(
                            width = rightCenterPx - leftCenterPx,
                            height = size.height - strokePx
                        ),
                        cornerRadius = CornerRadius(
                            CurrentTrackBorderCorner.toPx() - halfPx
                        ),
                        style = Stroke(strokePx)
                    )
                }
            }
            .clickable(
                interactionSource = rowInteractionSource,
                indication = null,
                onClick = onClick
            )
            .padding(end = 15.dp)
    ) {
        // Track number (replaces the cover)
        Box(
            modifier = Modifier
                .padding(start = 24.dp)
                .width(IndexWidth)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = trackIndex.toString(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp
                ),
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = subtitleColor,
                textAlign = TextAlign.Center
            )
        }

        // Text block (identical to TrackRow)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 16.dp, end = 15.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp
                ),
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Duration
        Text(
            text = formatTrackDuration(song.duration),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 16.sp
            ),
            color = metaColor,
            maxLines = 1,
            modifier = Modifier.align(Alignment.CenterVertically)
        )

        Spacer(modifier = Modifier.width(6.dp))

        // More vert
        val moreInteractionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .width(44.dp)
                .fillMaxHeight()
                .clickable(
                    interactionSource = moreInteractionSource,
                    indication = null,
                    onClick = onMoreClick
                )
                .padding(vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.cd_more_options),
                tint = MossichTheme.colors.icon.inactive.bg,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Formats a duration as mm:ss (or h:mm:ss if >= 1 hour).
 */
private fun formatTrackDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    val mm = minutes.toString().padStart(2, '0')
    val ss = seconds.toString().padStart(2, '0')
    return if (hours > 0) "$hours:$mm:$ss" else "$minutes:$ss"
}