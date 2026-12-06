package com.mossich.player.feature.playback.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import com.mossich.player.R
import com.mossich.player.core.designsystem.theme.MossichTheme
import com.mossich.player.feature.playback.RepeatMode

/** Horizontal margin of cover / texts (density-independent). */
private val ContentHorizontalPadding = 28.dp

/** Corner radius of the full-screen cover. */
private val CoverCornerFull = 20.dp

/** Thickness of the cover's Path+Stroke border. */
private val CoverStrokeWidth = 1.5.dp

/** Fixed block of seek + transport + secondary actions from the bottom. */
private val ControlsBlockHeight = 250.dp

private val CloseDragThreshold = 120.dp


/**
 * Now Playing screen (expanded panel).
 *
 * Layout:
 * - Flexible top zone: handle + large cover + title/artist.
 * - Fixed bottom zone [ControlsBlockHeight] from the inner bottom:
 *   seekbar, transport (shuffle/prev/play/next/repeat) and actions row
 *   (edit / lyrics / favorite / queue / more).
 * This way the transport does not shift down when the title or artist
 * take 2 lines.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    expandProgress: Float = 1f,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = expandProgress > 0.85f, onBack = onClose)

    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val metaColor = MossichTheme.colors.text.tertiary
    val accentColor = MossichTheme.colors.control.fill
    val placeholderBg = MossichTheme.colors.e1
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1
    val density = LocalDensity.current
    val closeThresholdPx = with(density) { CloseDragThreshold.toPx() }

    var dragAccum by remember { mutableFloatStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }
    var showQueue by remember { mutableStateOf(false) }
    var showAudioProcessing by remember { mutableStateOf(false) }

    val displayProgress = if (scrubbing) scrubProgress else state.progress
    val progress = expandProgress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .pointerInput(expandProgress) {
                if (expandProgress < 0.85f) return@pointerInput
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount > 0f) dragAccum += dragAmount
                    },
                    onDragEnd = {
                        if (dragAccum >= closeThresholdPx) onClose()
                        dragAccum = 0f
                    },
                    onDragCancel = { dragAccum = 0f }
                )
            }
    ) {
        // ——— Top zone (flexible): handle + cover + texts ———
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = ContentHorizontalPadding)
                .padding(bottom = ControlsBlockHeight),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp, bottom = 25.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MossichTheme.colors.border.deco.surface)
                    .graphicsLayer {
                        alpha = ((progress - 0.4f) / 0.4f).coerceIn(0f, 1f)
                    }
            )

            // Cover: full width within the padding → scales with any DPI
            Box(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = ((progress - 0.15f) / 0.5f).coerceIn(0f, 1f)
                    },
                contentAlignment = Alignment.Center
            ) {
                val coverShape = RoundedCornerShape(CoverCornerFull)
                val strokeWidthPx = with(density) { CoverStrokeWidth.toPx() }
                val cornerRadiusPx = with(density) { CoverCornerFull.toPx() }
                val borderColor = titleColor.copy(alpha = 0.35f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(coverShape)
                        .background(placeholderBg)
                        .drawBehind {
                            val inset = strokeWidthPx / 2f
                            val path = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left = inset,
                                        right = size.width - inset,
                                        top = inset,
                                        bottom = size.height - inset,
                                        cornerRadius = CornerRadius(cornerRadiusPx - inset)
                                    )
                                )
                            }
                            drawPath(
                                path = path,
                                color = borderColor,
                                style = Stroke(
                                    width = strokeWidthPx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_music_note_filled),
                        contentDescription = null,
                        tint = placeholderIconColor,
                        modifier = Modifier.fillMaxWidth(0.28f)
                    )
                    val cover = state.coverFile
                    if (cover != null) {
                        val sidePx = with(density) {
                            // ~ screen width minus padding; Coil downsamples
                            (400.dp).roundToPx()
                        }
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(cover)
                                .size(CoilSize(sidePx, sidePx))
                                .build(),
                            contentDescription = state.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(coverShape)
                        )
                    }
                }
            }

            // Title / artist: minimum height of 2 lines → does not push the bottom block
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(top = 16.dp, bottom = 8.dp)
                    .graphicsLayer {
                        alpha = ((progress - 0.25f) / 0.45f).coerceIn(0f, 1f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = state.title.ifBlank { "—" },
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = state.artist.ifBlank { "—" },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // ——— Fixed block from the inner bottom (250.dp) ———
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(ControlsBlockHeight)
                .padding(horizontal = ContentHorizontalPadding)
                .graphicsLayer {
                    alpha = ((progress - 0.35f) / 0.45f).coerceIn(0f, 1f)
                },
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Thin seekbar + circular thumb + times (reference)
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
            containerColor = MossichTheme.colors.surface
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
            containerColor = MossichTheme.colors.surface
        ) {
            AudioProcessingSheet()
        }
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
    val defaultTint = MossichTheme.colors.icon.active.bg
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
 * Reference-style seekbar: thin track (~3.dp), circular thumb,
 * times below aligned to the edges.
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
    val trackHeight = 3.dp
    val thumbDiameter = 14.dp
    val touchHeight = 28.dp
    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var lastFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val density = LocalDensity.current
    val fraction = progress.coerceIn(0f, 1f)

    // The gesture detectors below run inside pointerInput(barWidthPx), which
    // only restarts when the measured width changes. Since the width is
    // constant, capturing the callbacks directly would permanently freeze the
    // PlayerUiState they close over: after a track change the committed seek
    // would still be computed with the previous track's duration, while the
    // scrub label (recomputed in the composable body) shows the correct time.
    // Reading them through rememberUpdatedState always invokes the latest
    // lambda without restarting the gesture detectors.
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnScrubFinished by rememberUpdatedState(onScrubFinished)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(touchHeight)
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
                },
            contentAlignment = Alignment.Center
        ) {
            // Background track (thin)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(inactiveColor)
            )
            // Active segment
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(fraction)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(activeColor)
            )
            // Circular thumb centered on the progress
            val thumbOffsetPx = if (barWidthPx > 0f) {
                val r = with(density) { (thumbDiameter / 2).toPx() }
                (fraction * barWidthPx - r).coerceIn(
                    0f,
                    (barWidthPx - 2 * r).coerceAtLeast(0f)
                )
            } else {
                0f
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(thumbOffsetPx.toInt(), 0) }
                    .size(thumbDiameter)
                    .clip(CircleShape)
                    .background(activeColor)
            )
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
                color = timeColor
            )
            Text(
                text = formatPlayerTime(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = timeColor
            )
        }
    }
}