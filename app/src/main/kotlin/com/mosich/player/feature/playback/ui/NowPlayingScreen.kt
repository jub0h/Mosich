package com.mosich.player.feature.playback.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.playback.RepeatMode

/** Horizontal margin of cover / texts (density-independent). */
private val ContentHorizontalPadding = 28.dp

/** Fixed block of seek + transport + secondary actions from the bottom. */
private val ControlsBlockHeight = 250.dp

/** Seek bar thickness at rest. */
private val SeekBarRestThickness = 7.dp

/** Seek bar thickness while a finger is on it. */
private val SeekBarHeldThickness = 14.dp

/** Fixed canvas height: reserves room for the fully open bar plus its spring overshoot. */
private val SeekBarCanvasHeight = 16.dp

/** Touch / interaction height of the seek bar. */
private val SeekBarTouchHeight = 28.dp

/** One spring for the bar opening under the finger and everything that rides it. */
private val SeekBarExpandSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)

/** How far the time labels drop as the bar opens. */
private val SeekTimeDrop = 4.dp

/** Relative growth of the time labels as the bar opens. */
private const val SeekTimeGrow = 0.1f

/** Rest opacity of the time labels; they brighten to full as the bar opens. */
private const val SeekTimeRestAlpha = 0.85f

/** Artist text opacity relative to the title. */
private const val ArtistTextAlpha = 0.72f

/**
 * Now Playing screen (expanded panel).
 *
 * Layout:
 * - Flexible top zone: handle + cover slot + title/artist.
 * - Fixed bottom zone [ControlsBlockHeight] from the inner bottom: seekbar, transport
 *   (shuffle/prev/play/next/repeat) and the secondary actions row.
 * This way the transport does not shift down when the title or artist take 2 lines.
 *
 * The cover art is drawn by the shared layer in MainScreen, so the top zone only reserves its
 * space. The top zone is extracted into [NowPlayingTopZone] so [NowPlayingCoverSlotProbe] can
 * reproduce exactly the same geometry at full height while the panel is still collapsed.
 *
 * @param state Current playback state.
 * @param expandedPhase Animation phase from 0f (fully hidden) to 1f (fully visible).
 * @param enableBackHandler Whether the back button should close Now Playing.
 * @param onClose Called when the back button is pressed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    expandedPhase: Float,
    enableBackHandler: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = enableBackHandler, onBack = onClose)

    val titleColor = MosichTheme.colors.text.primary
    val metaColor = MosichTheme.colors.text.tertiary
    val accentColor = MosichTheme.colors.control.fill
    val subtitleColor = MosichTheme.colors.text.secondary
    val density = LocalDensity.current

    var scrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }
    var showQueue by remember { mutableStateOf(false) }
    var showAudioProcessing by remember { mutableStateOf(false) }

    val displayProgress = if (scrubbing) scrubProgress else state.progress

    // Horizontal offset for the expanded phase: content slides in from the right.
    val horizontalOffset = with(density) { ((1f - expandedPhase) * 40f).dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        NowPlayingTopZone(
            title = state.title,
            artist = state.artist,
            expandedPhase = expandedPhase,
            onCoverSlotBounds = null
        )

        // ——— Fixed block from the inner bottom (250.dp) ———
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(ControlsBlockHeight)
                .padding(horizontal = ContentHorizontalPadding)
                .graphicsLayer {
                    alpha = expandedPhase
                    translationX = horizontalOffset
                },
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Expanding capsule seekbar + times (Mochy-inspired presentation, Mosich seek logic).
            NowPlayingSeekBar(
                progress = displayProgress.coerceIn(0f, 1f),
                positionMs = if (scrubbing) {
                    (scrubProgress * state.durationMs).toLong()
                } else {
                    state.positionMs
                },
                durationMs = state.durationMs,
                activeColor = titleColor,
                inactiveColor = titleColor.copy(alpha = 0.28f),
                timeColor = metaColor,
                onScrub = { fraction ->
                    scrubbing = true
                    scrubProgress = fraction
                },
                onScrubFinished = { fraction ->
                    val duration = state.durationMs.coerceAtLeast(0L)
                    onSeek((fraction * duration).toLong())
                    scrubbing = false
                }
            )

            // Transport: shuffle · prev · play · next · repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_shuffle,
                    contentDescription = stringResource(R.string.cd_shuffle),
                    size = 26.dp,
                    onClick = onToggleShuffle,
                    active = state.shuffleEnabled,
                    activeColor = accentColor
                )
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_skip_previous_filled,
                    contentDescription = stringResource(R.string.cd_skip_previous),
                    size = 36.dp,
                    onClick = onSkipPrevious
                )
                NowPlayingIconButton(
                    iconRes = if (state.isPlaying) {
                        R.drawable.ic_pause_circle_filled
                    } else {
                        R.drawable.ic_play_circle_filled
                    },
                    contentDescription = stringResource(
                        if (state.isPlaying) R.string.cd_pause else R.string.cd_play
                    ),
                    size = 72.dp,
                    onClick = onPlayPause
                )
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_skip_next_filled,
                    contentDescription = stringResource(R.string.cd_skip_next),
                    size = 36.dp,
                    onClick = onSkipNext
                )
                NowPlayingRepeatButton(
                    repeatMode = state.repeatMode,
                    inactiveColor = titleColor,
                    activeColor = accentColor,
                    onClick = onCycleRepeat
                )
            }

            // Secondary actions (sketch)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_edit_audio,
                    contentDescription = stringResource(R.string.cd_edit_audio),
                    size = 24.dp,
                    onClick = { showAudioProcessing = true }
                )
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_lyrics_outline,
                    contentDescription = stringResource(R.string.cd_lyrics),
                    size = 24.dp,
                    onClick = { /* lyrics: next phase */ }
                )
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_favorite_outline,
                    contentDescription = stringResource(R.string.cd_favorite),
                    size = 24.dp,
                    onClick = { /* favorites: next phase */ }
                )
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_queue_music,
                    contentDescription = stringResource(R.string.cd_queue),
                    size = 24.dp,
                    onClick = { showQueue = true }
                )
                NowPlayingIconButton(
                    iconRes = R.drawable.ic_more_horiz,
                    contentDescription = stringResource(R.string.cd_more_options),
                    size = 24.dp,
                    onClick = { /* more: next phase */ }
                )
            }
        }
    }

    if (showQueue) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            sheetState = sheetState,
            containerColor = MosichTheme.colors.surface
        ) {
            Text(
                text = stringResource(R.string.cd_queue),
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                itemsIndexed(
                    items = state.queue,
                    key = { _, entry -> entry.mediaId }
                ) { index, entry ->
                    val isCurrent = entry.mediaId == state.currentMediaId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSkipToQueueIndex(index)
                                showQueue = false
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isCurrent) accentColor else titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.artist,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = subtitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAudioProcessing) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAudioProcessing = false },
            sheetState = sheetState,
            containerColor = MosichTheme.colors.surface
        ) {
            AudioProcessingSheet()
        }
    }
}

/**
 * Flexible top zone of Now Playing: handle, cover slot and track information.
 *
 * Shared by [NowPlayingScreen] and [NowPlayingCoverSlotProbe] so the measured destination of the
 * shared cover can never drift from the layout the screen actually uses. The cover slot draws
 * nothing: the shared layer in MainScreen owns the visual. Its size, weight and alignment are
 * unchanged so the geometry stays exactly as before.
 *
 * @param onCoverSlotBounds When non-null, reports the cover slot bounds in root coordinates.
 */
@Composable
private fun NowPlayingTopZone(
    title: String,
    artist: String,
    expandedPhase: Float,
    onCoverSlotBounds: ((Rect) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val titleColor = MosichTheme.colors.text.primary
    val density = LocalDensity.current
    val horizontalOffset = with(density) { ((1f - expandedPhase) * 40f).dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = ContentHorizontalPadding)
            .padding(bottom = ControlsBlockHeight)
            .graphicsLayer {
                alpha = expandedPhase
                translationX = horizontalOffset
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp, bottom = 25.dp)
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MosichTheme.colors.border.deco.surface)
        )

        // Cover slot: geometry only. Background, border and icon belong to the shared cover
        // layer; keeping a second copy here produced a visible duplicate behind the shared one.
        Box(
            modifier = Modifier
                .weight(1f, fill = true)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .then(
                        if (onCoverSlotBounds != null) {
                            Modifier.onGloballyPositioned { coordinates ->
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
                        } else {
                            Modifier
                        }
                    )
            )
        }

        // Title / artist: start-aligned like Mochy's song info, both lines sharing the same
        // start edge. No extra spacer between them: the Material line heights provide the
        // compact separation. A stable reserved height keeps long or short names from pushing
        // the bottom block; single line with ellipsis keeps the hierarchy clean on any width.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(top = 16.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title.ifBlank { "—" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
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
    }
}

/**
 * Invisible, non-interactive copy of the Now Playing top zone laid out at full window height.
 *
 * The real screen lives inside the panel while it grows, so its flexible zone is compressed and
 * the cover slot only reaches its final geometry once the panel is fully expanded. This probe
 * reproduces the same layout at full height from the moment a track exists, which lets MainScreen
 * know the exact destination of the shared cover before the transition starts and avoids any
 * correction mid-animation.
 *
 * It draws nothing, exposes no semantics and has no pointer input, so it cannot duplicate the
 * cover visually, be read by accessibility services or steal touches. Only the title and artist
 * are read, so playback position ticks do not recompose it.
 */
@Composable
fun NowPlayingCoverSlotProbe(
    title: String,
    artist: String,
    onCoverSlotBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .graphicsLayer { alpha = 0f }
            .clearAndSetSemantics {}
    ) {
        NowPlayingTopZone(
            title = title,
            artist = artist,
            expandedPhase = 1f,
            onCoverSlotBounds = onCoverSlotBounds
        )
    }
}

@Composable
private fun NowPlayingRepeatButton(
    repeatMode: RepeatMode,
    inactiveColor: Color,
    activeColor: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val active = repeatMode != RepeatMode.OFF
    val tint = if (active) activeColor else inactiveColor
    val iconRes = if (repeatMode == RepeatMode.ONE) {
        R.drawable.ic_repeat_one
    } else {
        R.drawable.ic_repeat
    }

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
            painter = painterResource(iconRes),
            contentDescription = stringResource(R.string.cd_repeat),
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun NowPlayingIconButton(
    iconRes: Int,
    contentDescription: String,
    size: Dp,
    onClick: () -> Unit,
    active: Boolean = false,
    activeColor: Color = Color.Unspecified
) {
    val interaction = remember { MutableInteractionSource() }
    val defaultTint = MosichTheme.colors.icon.active.bg
    val tint = if (active && activeColor != Color.Unspecified) activeColor else defaultTint
    Box(
        modifier = Modifier
            .size(size + 16.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

private fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/**
 * Expanding capsule seekbar.
 *
 * The seek behaviour is Mosich's own: tap and horizontal drag detectors compute a fraction and
 * call [onScrub] / [onScrubFinished]; the callbacks are read through [rememberUpdatedState] so a
 * track change never leaves a stale duration captured in the detectors.
 *
 * The presentation follows Mochy's default bar: a capsule drawn in a fixed-height [Canvas] whose
 * thickness springs from [SeekBarRestThickness] to [SeekBarHeldThickness] while a finger is on it.
 * A separate, non-consuming pointer observer only tracks whether the bar is held, so it never
 * interferes with the seek detectors. The time labels ride the same spring (drop, grow, brighten)
 * pinned to their outer edge. Because the canvas height and the touch height are fixed, opening
 * the bar only redraws and never relayouts, so the times and the controls below never shift.
 */
@Composable
private fun NowPlayingSeekBar(
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    activeColor: Color,
    inactiveColor: Color,
    timeColor: Color,
    onScrub: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var lastFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var interacting by remember { mutableStateOf(false) }
    val fraction = progress.coerceIn(0f, 1f)

    // The gesture detectors below run inside pointerInput(barWidthPx), which only restarts when
    // the measured width changes. Reading the callbacks through rememberUpdatedState always
    // invokes the latest lambda (with the current track's duration) without restarting them.
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnScrubFinished by rememberUpdatedState(onScrubFinished)

    // 0 at rest, 1 while held. Read only in the draw / graphicsLayer phases so the spring never
    // recomposes the seekbar.
    val expand = animateFloatAsState(
        targetValue = if (interacting) 1f else 0f,
        animationSpec = SeekBarExpandSpring,
        label = "nowPlayingSeekExpand"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SeekBarTouchHeight)
                .onSizeChanged { barWidthPx = it.width.toFloat() }
                .pointerInput(barWidthPx) {
                    detectTapGestures { offset ->
                        if (barWidthPx <= 0f) return@detectTapGestures
                        val f = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        lastFraction = f
                        currentOnScrub(f)
                        currentOnScrubFinished(f)
                    }
                }
                .pointerInput(barWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (barWidthPx <= 0f) return@detectHorizontalDragGestures
                            val f = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            lastFraction = f
                            currentOnScrub(f)
                        },
                        onHorizontalDrag = { change, _ ->
                            if (barWidthPx <= 0f) return@detectHorizontalDragGestures
                            change.consume()
                            val f = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                            lastFraction = f
                            currentOnScrub(f)
                        },
                        onDragEnd = { currentOnScrubFinished(lastFraction) },
                        onDragCancel = { currentOnScrubFinished(lastFraction) }
                    )
                }
                // Observer only: tracks whether a finger is on the bar to drive the expansion.
                // It watches the Initial pass and never consumes, so the tap and drag detectors
                // above keep receiving events exactly as before.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        interacting = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.all { !it.pressed }) break
                            }
                        } finally {
                            interacting = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SeekBarCanvasHeight)
            ) {
                val open = expand.value
                val thickness = (SeekBarRestThickness +
                    (SeekBarHeldThickness - SeekBarRestThickness) * open).toPx()
                val y = size.height / 2f
                val half = thickness / 2f
                drawLine(
                    color = inactiveColor,
                    start = Offset(half, y),
                    end = Offset(size.width - half, y),
                    strokeWidth = thickness,
                    cap = StrokeCap.Round
                )
                val end = (half + (size.width - thickness) * fraction).coerceAtLeast(half)
                drawLine(
                    color = activeColor,
                    start = Offset(half, y),
                    end = Offset(end, y),
                    strokeWidth = thickness,
                    cap = StrokeCap.Round
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatPlayerTime(positionMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = timeColor,
                modifier = Modifier.seekTimeLift(expand, pivotX = 0f)
            )
            Text(
                text = formatPlayerTime(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = timeColor,
                modifier = Modifier.seekTimeLift(expand, pivotX = 1f)
            )
        }
    }
}

/**
 * Times ride the bar opening: they drop a touch, grow a touch and brighten, pinned to their
 * outer edge so they never crowd the middle. Read in the draw phase only.
 */
private fun Modifier.seekTimeLift(expand: State<Float>, pivotX: Float): Modifier = graphicsLayer {
    val open = expand.value
    translationY = SeekTimeDrop.toPx() * open
    val scale = 1f + SeekTimeGrow * open
    scaleX = scale
    scaleY = scale
    alpha = SeekTimeRestAlpha + (1f - SeekTimeRestAlpha) * open
    transformOrigin = TransformOrigin(pivotX, 0.5f)
}