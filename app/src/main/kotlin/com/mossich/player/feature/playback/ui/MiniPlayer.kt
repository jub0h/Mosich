package com.mossich.player.feature.playback.ui

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import com.mossich.player.R

/** Height of the mini player (matches TrackRow). */
private val MiniPlayerHeight = 72.dp

/** Cover art size (square, matches TrackRow). */
private val CoverSize = 52.dp

/** Corner radius of the cover art. */
private val CoverCorner = 8.dp

/** Cover art to left screen edge (same margin as TrackRow). */
private val CoverLeftEdge = 24.dp

/** Vertical breathing room above/below the cover: (72 - 52) / 2 = 10dp. */
private val CoverVerticalPadding = (MiniPlayerHeight - CoverSize) / 2

/** Cover art to text block spacing. */
private val CoverToTextSpacing = 16.dp

/** Title to artist vertical separation. */
private val TitleToArtistSpacing = 4.dp

/** Placeholder icon size inside the cover. */
private val PlaceholderIconSize = 26.dp

/**
 * Height of the progress bar drawn at the bottom edge of the mini player.
 * 3dp tall, fully rounded ends (CircleShape).
 */
private val ProgressBarHeight = 3.dp

/** Swipe down threshold to dismiss (stops the stream). */
private val DismissDragThreshold = 80.dp

/** Swipe up threshold to expand (opens Now Playing). */
private val ExpandDragThreshold = 80.dp

/**
 * Mini player inside the unified panel.
 *
 * Renders a 72dp tall full-width row (edge to edge) with:
 * - **Cover art** (left, 52×52dp, 8dp corners): vertically centered
 *   with 10dp breathing room top/bottom. Falls back to a placeholder
 *   with `e1` background and music note icon when there is no cover.
 * - **Texts** (center): title (16sp) and artist (13sp) stacked with
 *   4dp separation. Both truncate with ellipsis if they exceed the
 *   available width. Blank tags fall back to the localized
 *   "Unknown Title" / "Unknown Artist" strings.
 * - **Transport buttons** (right): skip previous, play/pause, skip
 *   next. Each is a 44×72dp touch area (full container height) with
 *   the glyph vertically centered.
 * - **Progress bar** (bottom, edge-to-edge): a 3dp tall capsule
 *   composed of a track (inactive nav icon color, full width) and a
 *   foreground fill (control.fill, proportional to the playback
 *   progress). Both use CircleShape for fully rounded ends.
 *
 * ## Gestures
 * - Tap on cover/texts or swipe **up** → [onExpand] (Now Playing).
 * - Swipe **down** → [onDismiss] (stops the stream).
 * - The prev / play-pause / next buttons do not open Now Playing.
 * - The progress bar is strictly visual: no touch events, no seeking,
 *   no thumb. It updates reactively according to `state.progress`.
 *
 * ## Cover art memory optimization
 * The cover art is loaded via [ImageRequest] with a fixed 52dp size
 * (converted to pixels according to screen density). Coil performs
 * downsampling during decode (inSampleSize) instead of loading the
 * full image and scaling it, drastically reducing the memory peak
 * when the player is visible for long periods.
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onDismiss: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val progressFillColor = MossichTheme.colors.control.fill
    val progressTrackColor = MossichTheme.colors.icon.inactive.surface
    val placeholderBg = MossichTheme.colors.e1
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1
    val density = LocalDensity.current

    // Localized fallbacks for blank tags.
    val unknownTitle = stringResource(R.string.unknown_title)
    val unknownArtist = stringResource(R.string.unknown_artist)
    val titleText = state.title.ifBlank { unknownTitle }
    val artistText = state.artist.ifBlank { unknownArtist }

    // Thumbnail size in pixels for Coil, derived from the 52dp constant.
    // Coil performs downsampling during decode (inSampleSize) instead
    // of loading the full image, reducing the memory peak.
    val thumbnailPx = with(density) { CoverSize.roundToPx() }

    val dismissThresholdPx = with(density) { DismissDragThreshold.toPx() }
    val expandThresholdPx = with(density) { ExpandDragThreshold.toPx() }

    var dragAccum by remember { mutableFloatStateOf(0f) }
    val infoInteraction = remember { MutableInteractionSource() }

    // Guard against NaN/Infinity: if the state ever reports a non-finite
    // progress, treat it as 0 so the layout does not crash.
    val progressFraction =
        state.progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                    },
                    onDragEnd = {
                        when {
                            dragAccum >= dismissThresholdPx -> onDismiss()
                            dragAccum <= -expandThresholdPx -> onExpand()
                        }
                        dragAccum = 0f
                    },
                    onDragCancel = { dragAccum = 0f }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Info touch area → expand
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = infoInteraction,
                        indication = null,
                        onClick = onExpand
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Cover art (or placeholder if there is no cover).
                // Vertically centered: (72dp - 52dp) / 2 = 10dp top/bottom.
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

                    // Cover art on top of the placeholder (only if it exists).
                    if (state.coverFile != null) {
                        val request = ImageRequest.Builder(LocalContext.current)
                            .data(state.coverFile)
                            .size(CoilSize(thumbnailPx, thumbnailPx))
                            .build()
                        AsyncImage(
                            model = request,
                            contentDescription = titleText,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().fillMaxHeight()
                        )
                    }
                }

                // Text block: title + artist, vertically centered within
                // the cover's 52dp band.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .align(Alignment.CenterVertically)
                        .padding(start = CoverToTextSpacing, end = 8.dp)
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(TitleToArtistSpacing))
                    Text(
                        text = artistText,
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
            }

            // Transport buttons: skip previous, play/pause, skip next
            MiniPlayerIconButton(
                iconRes = R.drawable.ic_skip_previous_filled,
                contentDescription = stringResource(R.string.cd_skip_previous),
                onClick = onSkipPrevious
            )
            MiniPlayerIconButton(
                iconRes = if (state.isPlaying) {
                    R.drawable.ic_pause_filled
                } else {
                    R.drawable.ic_play_arrow_filled
                },
                contentDescription = stringResource(
                    if (state.isPlaying) R.string.cd_pause else R.string.cd_play
                ),
                onClick = onPlayPause
            )
            MiniPlayerIconButton(
                iconRes = R.drawable.ic_skip_next_filled,
                contentDescription = stringResource(R.string.cd_skip_next),
                onClick = onSkipNext
            )
        }

        // Progress bar (bottom, edge-to-edge, strictly visual).
        // Placed outside the Row so it does not inherit its end padding.
        // The parent Box has no horizontal padding of its own, so this
        // truly spans the full screen width.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ProgressBarHeight)
                .align(Alignment.BottomCenter)
                .clip(CircleShape)
                .background(progressTrackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progressFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(progressFillColor)
            )
        }
    }
}

/**
 * Transport button: 44×72dp touch area (full container height) with
 * the glyph vertically centered. No Material ripple.
 */
@Composable
private fun MiniPlayerIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val tint = MossichTheme.colors.icon.active.surface
    Box(
        modifier = Modifier
            .size(44.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
    }
}