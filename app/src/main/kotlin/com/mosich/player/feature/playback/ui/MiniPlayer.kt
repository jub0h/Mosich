package com.mosich.player.feature.playback.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import kotlinx.coroutines.launch

/** Height of the mini player (matches TrackRow). */
private val MiniPlayerHeight = 72.dp

/** Cover art size (square, matches TrackRow). */
private val CoverSize = 52.dp

/** Cover art to left screen edge (same margin as TrackRow). */
private val CoverLeftEdge = 24.dp

/** Vertical breathing room above/below the cover: (72 - 52) / 2 = 10dp. */
private val CoverVerticalPadding = (MiniPlayerHeight - CoverSize) / 2

/** Cover art to text block spacing. */
private val CoverToTextSpacing = 16.dp

/** Title to artist vertical separation. */
private val TitleToArtistSpacing = 4.dp

/**
 * Height of the progress bar drawn at the bottom edge of the mini player.
 * 3dp tall, fully rounded ends (CircleShape).
 */
private val ProgressBarHeight = 3.dp

/**
 * How far a transport glyph contracts under the finger.
 *
 * The mini player bounce follows a two-phase press model: a stiff, critically damped
 * contraction while the finger is down, then an underdamped release that overshoots the
 * rest size once and settles. Quick taps force the contraction first so they never pass
 * unnoticed. Only the 28dp glyph scales; the 44dp touch box never moves.
 */
private const val ButtonPressScale = 0.86f

/** Damping of the press spring. Critically damped so the contraction lands without wobbling. */
private const val ButtonPressDamping = 1f

/** Stiffness of the press spring. High so the contraction is felt immediately. */
private const val ButtonPressStiffness = 1600f

/** Damping of the release spring. Below 1 so the glyph overshoots its rest size once. */
private const val ButtonReleaseDamping = 0.38f

/** Stiffness of the release spring. Softer than the press so the bounce reads as elastic. */
private const val ButtonReleaseStiffness = 520f

/**
 * Duration of the forced contraction for a tap released before the press ever showed,
 * in milliseconds.
 */
private const val ButtonQuickTapContractMillis = 70

/**
 * If the glyph is still this far above the pressed scale when the finger lifts, the
 * contraction never had time to show and the release forces it first.
 */
private const val ButtonPressShownDelta = 0.03f

/** Duration of the title/artist swap when the track changes, in milliseconds. */
private const val TrackTextSwapMillis = 220

/**
 * Mini player inside the unified panel.
 *
 * Renders a 72dp tall full-width row (edge to edge) with:
 * - **Cover slot** (left, 52x52dp): reserves the space only. The cover art itself is drawn by the
 *   shared layer in MainScreen so it can travel continuously to Now Playing. Drawing a placeholder
 *   here would duplicate that shared layer, so this slot is intentionally empty.
 * - **Texts** (center): title (16sp) and artist (13sp) stacked with 4dp separation, both in the
 *   Medium weight so the row reads exactly like TrackRow. Both truncate with ellipsis. Blank tags
 *   fall back to the localized unknown title/artist strings. On a track change the pair swaps with
 *   a short slide + fade keyed by media id; the block keeps a stable height so the controls never
 *   move.
 * - **Transport buttons** (right): skip previous, play/pause, skip next. Each is a 44dp square
 *   touch area with the glyph centered.
 * - **Progress bar** (bottom, edge-to-edge): a 3dp capsule with a track and a proportional fill.
 *
 * This component owns no gestures: taps and drags are handled by the parent.
 *
 * @param state Current playback state.
 * @param onPlayPause Called when the play/pause button is tapped.
 * @param onSkipPrevious Called when the skip previous button is tapped.
 * @param onSkipNext Called when the skip next button is tapped.
 * @param compactPhase Animation phase from 0f (fully visible) to 1f (fully hidden). Drives the
 *   vertical offset and opacity of the mini player content, progress bar included. It belongs to
 *   the Now Playing transition and is at rest (0f) while the mini player simply appears or leaves.
 * @param onCoverSlotBounds Reports the cover slot bounds in root coordinates. The caller must only
 *   accept this while the transition is at rest, because the slot is translated by [compactPhase]
 *   during the animation and that translation is included in the reported position.
 * @param modifier Optional Compose modifier. The parent sizes and reveals this row; the internal
 *   layout never moves on its own.
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    compactPhase: Float,
    onCoverSlotBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val titleColor = MosichTheme.colors.text.primary
    val subtitleColor = MosichTheme.colors.text.secondary
    val progressFillColor = MosichTheme.colors.control.fill
    val progressTrackColor = MosichTheme.colors.icon.inactive.surface
    val density = LocalDensity.current

    // Localized fallbacks for blank tags.
    val unknownTitle = stringResource(R.string.unknown_title)
    val unknownArtist = stringResource(R.string.unknown_artist)
    val titleText = state.title.ifBlank { unknownTitle }
    val artistText = state.artist.ifBlank { unknownArtist }

    // Snapshot of the texts for the current track. Carrying the strings inside the target keeps
    // the outgoing copy showing the OLD track's texts while it fades out, instead of reading the
    // live (already updated) state from the content lambda.
    val trackText = MiniPlayerTrackText(
        mediaId = state.currentMediaId,
        title = titleText,
        artist = artistText
    )

    // Guard against NaN/Infinity: if the state ever reports a non-finite
    // progress, treat it as 0 so the layout does not crash.
    val progressFraction =
        state.progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f

    // Vertical offset for the compact phase: content slides down as it fades out.
    val verticalOffset = with(density) { (compactPhase * 20f).dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = 8.dp)
                .graphicsLayer {
                    alpha = 1f - compactPhase
                    translationY = verticalOffset
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Cover slot: space only, no drawing. The shared cover layer in MainScreen owns the
            // visual, so painting a background or an icon here would show a second placeholder
            // sitting still while the shared one travels away.
            Box(
                modifier = Modifier
                    .padding(
                        start = CoverLeftEdge,
                        top = CoverVerticalPadding,
                        bottom = CoverVerticalPadding
                    )
                    .size(CoverSize)
                    .onGloballyPositioned { coordinates ->
                        val origin = coordinates.positionInRoot()
                        onCoverSlotBounds(
                            Rect(
                                left = origin.x,
                                top = origin.y,
                                right = origin.x + coordinates.size.width,
                                bottom = origin.y + coordinates.size.height
                            )
                        )
                    }
            )

            // Text block: title + artist, vertically centered within the cover's 52dp band.
            // The swap is keyed by media id, so progress ticks never retrigger it. Both copies
            // have the same single-line structure, and the size transform is disabled, so the
            // block height is stable and the transport buttons never shift.
            AnimatedContent(
                targetState = trackText,
                transitionSpec = {
                    // The player state can briefly pair a new media id with the previous track's
                    // texts while metadata resolves async. When the texts are identical there is
                    // nothing to animate, so snap instead of running a second, duplicate swap.
                    // Appearance and dismissal (null id on either side) also snap, preserving the
                    // current presence animation exactly.
                    val sameTexts = initialState.title == targetState.title &&
                        initialState.artist == targetState.artist
                    val animate = initialState.mediaId != null &&
                        targetState.mediaId != null && !sameTexts
                    (if (animate) {
                        // A quarter of the block height keeps the travel small and elegant.
                        (slideInVertically(
                            animationSpec = tween(durationMillis = TrackTextSwapMillis)
                        ) { height -> height / 4 } + fadeIn(
                            animationSpec = tween(durationMillis = TrackTextSwapMillis)
                        )) togetherWith (slideOutVertically(
                            animationSpec = tween(durationMillis = TrackTextSwapMillis)
                        ) { height -> -height / 4 } + fadeOut(
                            animationSpec = tween(durationMillis = TrackTextSwapMillis)
                        ))
                    } else {
                        fadeIn(animationSpec = snap()) togetherWith fadeOut(animationSpec = snap())
                    }) using null
                },
                label = "miniPlayerTrackText",
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically)
                    .padding(start = CoverToTextSpacing, end = 8.dp)
            ) { info ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = info.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(TitleToArtistSpacing))
                    Text(
                        text = info.artist,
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
        //
        // The layer must wrap the clip and the background, not follow them: a modifier placed
        // before graphicsLayer draws outside the layer, so its alpha would never be applied and
        // the track would stay opaque for the whole transition while only the fill faded.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ProgressBarHeight)
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    alpha = 1f - compactPhase
                }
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
 * Transport button: 44dp square touch area with the glyph centered. No Material ripple.
 *
 * The press response scales ONLY the 28dp glyph, never the touch box: Compose hit testing follows
 * graphicsLayer transformations, so scaling the box would shrink the touch area while the finger
 * is down. The scale is read in the draw phase, so the animation does not recompose the row.
 *
 * The bounce is driven by an [Animatable] over the raw press interactions instead of a single
 * target-value animation, so every phase is explicit:
 * - **Press**: a stiff, critically damped spring contracts the glyph immediately.
 * - **Release / cancel**: an underdamped spring returns it to rest with one small overshoot.
 * - **Quick tap**: press and release can arrive within the same frame, before the contraction
 *   ever showed. When the glyph is still near rest, the release first forces the contraction
 *   for [ButtonQuickTapContractMillis] so even the fastest tap reads, then springs back.
 *
 * A press counter keeps multi-touch coherent: the glyph only recovers when the last finger
 * leaves, and a new press mid-bounce simply retargets the contraction from the current scale
 * (Animatable's mutual exclusion cancels the in-flight animation cleanly).
 */
@Composable
private fun MiniPlayerIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interaction) {
        var pressed = 0
        interaction.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    pressed++
                    launch {
                        scale.animateTo(
                            targetValue = ButtonPressScale,
                            animationSpec = spring(
                                dampingRatio = ButtonPressDamping,
                                stiffness = ButtonPressStiffness
                            )
                        )
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    pressed = (pressed - 1).coerceAtLeast(0)
                    if (pressed == 0) {
                        launch {
                            // A quick tap releases before the contraction had time to show.
                            // Force it briefly so the tap is never invisible, then bounce back.
                            if (scale.value > ButtonPressScale + ButtonPressShownDelta) {
                                scale.animateTo(
                                    targetValue = ButtonPressScale,
                                    animationSpec = tween(
                                        durationMillis = ButtonQuickTapContractMillis
                                    )
                                )
                            }
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = ButtonReleaseDamping,
                                    stiffness = ButtonReleaseStiffness
                                )
                            )
                        }
                    }
                }
            }
        }
    }
    val tint = MosichTheme.colors.icon.active.surface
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
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    val currentScale = scale.value
                    scaleX = currentScale
                    scaleY = currentScale
                }
        )
    }
}

/**
 * Snapshot of the mini player texts for one track.
 *
 * [mediaId] keys the swap animation so progress ticks and unrelated recompositions never
 * retrigger it. The strings travel inside the target so the outgoing copy keeps the old
 * track's texts while it fades out.
 */
private data class MiniPlayerTrackText(
    val mediaId: String?,
    val title: String,
    val artist: String
)