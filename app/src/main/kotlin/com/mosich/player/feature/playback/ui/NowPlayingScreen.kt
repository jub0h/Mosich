package com.mosich.player.feature.playback.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme

/** Horizontal margin of cover / texts (density-independent). */
private val ContentHorizontalPadding = 28.dp

/** Fixed block of seek + transport + secondary actions from the bottom. */
private val ControlsBlockHeight = 286.dp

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

/**
 * Now Playing screen (expanded panel).
 *
 * Layout:
 * - Flexible top zone: handle + cover slot + title/artist.
 * - Fixed bottom zone [ControlsBlockHeight] from the inner bottom: seekbar, transport
 *   (shuffle/prev/play/next/repeat) and the secondary-actions capsule.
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
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Long) -> Unit,
    expandedPhase: Float,
    enableBackHandler: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = enableBackHandler, onBack = onClose)

    val titleColor = MosichTheme.colors.text.primary
    val metaColor = MosichTheme.colors.text.tertiary
    val density = LocalDensity.current
    val context = LocalContext.current

    var scrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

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
            mediaId = state.currentMediaId,
            expandedPhase = expandedPhase,
            animateTitle = true,
            onFavoriteClick = { /* favorites: next phase */ },
            onMoreClick = { /* more: next phase */ },
            onCoverSlotBounds = null
        )

        // Fixed lower control area. Its height is shared with the invisible cover probe so the
        // artwork reaches the same final position during the transition.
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

            // Main transport controls. Shuffle and repeat are intentionally hidden for this design.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    NowPlayingIconButton(
                        iconRes = R.drawable.ic_player_previous,
                        contentDescription = stringResource(R.string.cd_skip_previous),
                        iconWidth = 42.dp,
                        iconHeight = 30.dp,
                        touchWidth = 58.dp,
                        touchHeight = 46.dp,
                        onClick = onSkipPrevious
                    )
                }
                Spacer(Modifier.width(8.dp))
                NowPlayingIconButton(
                    iconRes = if (state.isPlaying) R.drawable.ic_player_pause
                    else R.drawable.ic_player_play,
                    contentDescription = stringResource(
                        if (state.isPlaying) R.string.cd_pause else R.string.cd_play
                    ),
                    iconWidth = 44.dp,
                    iconHeight = 44.dp,
                    touchWidth = 56.dp,
                    touchHeight = 56.dp,
                    onClick = onPlayPause
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    NowPlayingIconButton(
                        iconRes = R.drawable.ic_player_next,
                        contentDescription = stringResource(R.string.cd_skip_next),
                        iconWidth = 42.dp,
                        iconHeight = 30.dp,
                        touchWidth = 58.dp,
                        touchHeight = 46.dp,
                        onClick = onSkipNext
                    )
                }
            }

            SystemVolumeSlider(
                context = context,
                activeColor = titleColor,
                inactiveColor = titleColor.copy(alpha = 0.28f),
                iconColor = metaColor
            )

            // Visual-only secondary actions for the first Now Playing design iteration.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NowPlayingVisualAction(R.drawable.ic_queue_music, stringResource(R.string.cd_queue))
                NowPlayingVisualAction(R.drawable.ic_edit_audio, stringResource(R.string.cd_edit_audio))
                NowPlayingVisualAction(R.drawable.ic_lyrics_filled, stringResource(R.string.cd_lyrics))
            }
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
 * @param mediaId Restarts the title marquee when the track changes. Null in the probe.
 * @param animateTitle Whether the title marquee may run. The probe keeps the default false so it
 *   never starts a second infinite animation; only the real screen enables it while expanded.
 * @param onCoverSlotBounds When non-null, reports the cover slot bounds in root coordinates.
 */
@Composable
private fun NowPlayingTopZone(
    title: String,
    artist: String,
    expandedPhase: Float,
    onCoverSlotBounds: ((Rect) -> Unit)?,
    modifier: Modifier = Modifier,
    mediaId: String? = null,
    animateTitle: Boolean = false,
    onFavoriteClick: () -> Unit = {},
    onMoreClick: () -> Unit = {}
) {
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

        // Title / artist row with the two circular info actions. A stable reserved height keeps
        // long or short names from pushing the bottom block, so the cover slot geometry is unchanged.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Keep the same 88dp reserved footprint, but bias the row upward to match VIVI.
                // This preserves the cover slot's measured geometry while correcting the title row.
                .height(88.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center
        ) {
            NowPlayingTitleRow(
                title = title,
                artist = artist,
                mediaId = mediaId,
                animate = animateTitle && expandedPhase >= 0.99f,
                onFavoriteClick = onFavoriteClick,
                onMoreClick = onMoreClick,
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
 * are read, so playback position ticks do not recompose it. The title marquee stays disabled here
 * (animateTitle defaults to false), so the probe never runs a second infinite animation.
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

/** System media-volume control, independent from the player's seek position. */
@Composable
private fun SystemVolumeSlider(
    context: Context,
    activeColor: Color,
    inactiveColor: Color,
    iconColor: Color,
    modifier: Modifier = Modifier
) {
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volume by remember(audioManager) {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
        )
    }
    var trackWidth by remember { mutableFloatStateOf(0f) }

    DisposableEffect(audioManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    fun applyVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        volume = clamped
        val target = (clamped * maxVolume).toInt().coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_volume_down),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(19.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .padding(horizontal = 12.dp)
                .onSizeChanged { trackWidth = it.width.toFloat() }
                .pointerInput(trackWidth, maxVolume) {
                    detectTapGestures { offset ->
                        if (trackWidth > 0f) applyVolume(offset.x / trackWidth)
                    }
                }
                .pointerInput(trackWidth, maxVolume) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (trackWidth > 0f) applyVolume(offset.x / trackWidth)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (trackWidth > 0f) applyVolume(change.position.x / trackWidth)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val stroke = 7.dp.toPx()
                val centerY = size.height / 2f
                val startX = stroke / 2f
                val endX = size.width - stroke / 2f
                drawLine(inactiveColor, Offset(startX, centerY), Offset(endX, centerY), stroke, StrokeCap.Round)
                drawLine(
                    activeColor, Offset(startX, centerY),
                    Offset(startX + (endX - startX) * volume, centerY),
                    stroke, StrokeCap.Round
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_volume_up),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(21.dp)
        )
    }
}

/** Non-interactive secondary action glyph used until their actions are implemented. */
@Composable
private fun NowPlayingVisualAction(iconRes: Int, contentDescription: String) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = MosichTheme.colors.icon.active.surface,
            modifier = Modifier.size(27.dp)
        )
    }
}

@Composable
private fun NowPlayingIconButton(
    iconRes: Int,
    contentDescription: String,
    iconWidth: Dp,
    iconHeight: Dp,
    touchWidth: Dp,
    touchHeight: Dp,
    onClick: () -> Unit,
    active: Boolean = false,
    activeColor: Color = Color.Unspecified
) {
    val interaction = remember { MutableInteractionSource() }
    val defaultTint = MosichTheme.colors.icon.active.bg
    val tint = if (active && activeColor != Color.Unspecified) activeColor else defaultTint
    Box(
        modifier = Modifier
            .size(width = touchWidth, height = touchHeight)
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
            modifier = Modifier.size(width = iconWidth, height = iconHeight)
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