package com.mosich.player.feature.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.main.components.BottomNavigationPanel
import com.mosich.player.feature.playback.ui.MiniPlayer
import com.mosich.player.feature.playback.ui.NowPlayingCoverSlotProbe
import com.mosich.player.feature.playback.ui.NowPlayingScreen
import com.mosich.player.feature.playback.ui.PlayerViewModel
import com.mosich.player.feature.playback.ui.rememberNowPlayingTransitionController
import com.mosich.player.feature.search.SearchScreen
import com.mosich.player.feature.tabs.albums.AlbumsScreen
import com.mosich.player.feature.tabs.artists.ArtistsScreen
import com.mosich.player.feature.tabs.home.HomeScreen
import com.mosich.player.feature.tabs.playlist.PlaylistScreen
import com.mosich.player.feature.tabs.tracks.TracksScreen

private val BottomPanelTopCorner = 25.dp
private val BottomPanelTopBorder = 1.dp

/** Vertical travel that turns a drag into a trigger, in dp. */
private val SwipeTriggerDistance = 80.dp

/** Vertical speed that turns a short flick into a trigger, in dp per second. */
private val SwipeFlickThreshold = 500.dp

/** Corner radius of the cover in its compact (mini player) state. */
private val CoverCornerCompact = 8.dp

/** Corner radius of the cover in its expanded (Now Playing) state. */
private val CoverCornerExpanded = 20.dp

/** Size of the cover in its compact (mini player) state. */
private val CoverSizeCompact = 52.dp

/** Left margin of the compact cover. */
private val CoverLeftEdgeCompact = 24.dp

/** Vertical breathing room of the compact cover within the 72dp mini player. */
private val CoverTopCompact = 10.dp

/** Horizontal padding of the expanded cover. */
private val CoverPaddingExpanded = 28.dp

/** Height of the handle area above the expanded cover (8dp top + 4dp handle + 25dp bottom). */
private val HandleAreaHeight = 37.dp

/** Thickness of the cover border, matching the original Now Playing decoration. */
private val CoverStrokeWidth = 1.5.dp

/** Opacity of the cover border at the expanded end, matching the original decoration. */
private const val CoverBorderAlpha = 0.35f

/**
 * Main screen of Mosich.
 *
 * The unified bottom panel stretches up to Now Playing, driven by a single master progress:
 * height, corners, colour, the shared cover and both content layers all derive from it.
 *
 * **Shared cover**: one visual layer interpolates between the compact slot and the expanded slot.
 * Both rects are measured from the real layouts, so the cover lands exactly where Now Playing
 * reserves its space instead of on a hardcoded guess. The expanded slot is measured by
 * [NowPlayingCoverSlotProbe] at full window height, which makes the destination available before
 * the transition starts and removes any mid-flight correction. The compact slot is only sampled
 * at rest, because the mini player translates its content while fading out.
 *
 * **Image loading**: the Coil request is sized once to the largest side the cover will ever reach
 * and remembered, so the animation never issues a new request per frame.
 *
 * **Gestures**: taps and vertical swipes are triggers, never controllers. A tap or an upward swipe
 * starts the expansion and it runs to completion; a downward swipe closes Now Playing when it is
 * open, and dismisses the player when it is collapsed. Triggers are ignored while an animation is
 * running so a started transition always finishes. Buttons inside MiniPlayer and NowPlayingScreen
 * consume their own tap events.
 *
 * **Insets**: the shell draws edge to edge and does not inset itself. Each piece takes what it
 * needs, so Home can run its hero under the status bar and Tracks can put its pinned title at the
 * same height, while the remaining tabs, the search overlay and Now Playing keep their content
 * below it.
 */
@Composable
fun MainScreen(
    playerViewModel: PlayerViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableStateOf(NavTab.HOME) }

    // The redesign removed the top bar, which was the only trigger for search. The overlay and its
    // state are kept wired so the next phase only has to connect its new entry point.
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }

    val controller = rememberNowPlayingTransitionController()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val panelBorderColor = MosichTheme.colors.border.deco.surface
    val surfaceVariant = MosichTheme.colors.surface
    val backgroundColor = MosichTheme.colors.bg
    val coverBorderColor = MosichTheme.colors.text.primary
    val density = LocalDensity.current
    val context = LocalContext.current

    // Read inside the gesture lambdas so they always see the current visibility without having to
    // restart the detectors on every player state change.
    val isPlayerVisible by rememberUpdatedState(playerState.isVisible)

    // Collapse the panel when the player is no longer visible (e.g., after dismissAndStop).
    LaunchedEffect(playerState.isVisible) {
        if (!playerState.isVisible) {
            controller.collapse()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        val fullHeight = maxHeight
        val collapsedHeight = if (playerState.isVisible) 194.dp else 130.dp
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val statusBarsTop = WindowInsets.statusBars.getTop(density)

        // Measured cover slots, in root pixels. Invalidated when the window size changes so a
        // rotation or a resize never reuses stale geometry.
        var compactCoverRect by remember(screenWidth, screenHeight) {
            mutableStateOf<Rect?>(null)
        }
        var expandedCoverRect by remember(screenWidth, screenHeight) {
            mutableStateOf<Rect?>(null)
        }

        // Derive panel properties from the master progress.
        val progress = controller.progress
        val panelHeight = lerp(collapsedHeight, fullHeight, progress)
        val cornerRadius = lerp(BottomPanelTopCorner, 0.dp, progress)
        val panelColor = lerp(surfaceVariant, backgroundColor, progress)

        // List padding: always the collapsed one so the panel grows on top
        val listBottomPadding = collapsedHeight

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(animationSpec = tween(300)) togetherWith
                    fadeOut(animationSpec = tween(300))
            },
            label = "screenTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 0.dp, bottom = listBottomPadding)
        ) { tab ->
            if (tab == NavTab.HOME) {
                HomeScreen(isObscured = { controller.isOpen || isSearchOpen })
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Tracks takes its own status bar inset: its background has to reach the
                        // top of the window and its title has to land at the same height as the
                        // Home header title. Insetting it here would push it down twice.
                        .then(
                            if (tab == NavTab.TRACKS) Modifier
                            else Modifier.statusBarsPadding()
                        )
                ) {
                    when (tab) {
                        NavTab.TRACKS -> TracksScreen()
                        NavTab.ALBUMS -> AlbumsScreen()
                        NavTab.ARTISTS -> ArtistsScreen()
                        NavTab.PLAYLISTS -> PlaylistScreen()
                        // Handled above: its hero runs under the status bar.
                        NavTab.HOME -> Unit
                    }
                }
            }
        }

        // Geometry probe for the expanded cover slot. Invisible, silent and non-interactive; it
        // exists so the destination is measured before the first expansion instead of being
        // guessed and corrected mid-animation.
        if (playerState.isVisible) {
            NowPlayingCoverSlotProbe(
                title = playerState.title,
                artist = playerState.artist,
                onCoverSlotBounds = { bounds -> expandedCoverRect = bounds },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Single panel that stretches, driven by the transition controller.
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(panelHeight)
                .drawWithContent {
                    drawContent()
                    // The hairline fades over a short window instead of being cut at a threshold.
                    // Because closing runs the same curve backwards, it disappears and reappears
                    // at the same point of the animation.
                    val borderAlpha = 1f - controller.borderPhase
                    if (borderAlpha > 0f) {
                        val stroke = BottomPanelTopBorder.toPx()
                        val corner = cornerRadius.toPx().coerceAtLeast(0.1f)
                        val path = Path().apply {
                            moveTo(0f, corner)
                            arcTo(
                                rect = Rect(0f, 0f, corner * 2f, corner * 2f),
                                startAngleDegrees = 180f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false
                            )
                            lineTo(size.width - corner, 0f)
                            arcTo(
                                rect = Rect(
                                    size.width - corner * 2f,
                                    0f,
                                    size.width,
                                    corner * 2f
                                ),
                                startAngleDegrees = 270f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false
                            )
                        }
                        drawPath(
                            path = path,
                            color = panelBorderColor.copy(alpha = borderAlpha),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                // Tap trigger: expand when collapsed. Ignored while an animation is running so a
                // started transition always finishes on its own.
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (isPlayerVisible && !controller.isAnimating && !controller.isOpen) {
                                controller.expand()
                            }
                        }
                    )
                }
                // Swipe trigger: the gesture only decides whether to start an animation, it never
                // drives the progress. Up opens; down closes Now Playing when open and dismisses
                // the player when collapsed, which is the original mini player behaviour.
                .pointerInput(Unit) {
                    val distanceThresholdPx = SwipeTriggerDistance.toPx()
                    val flickThresholdPx = SwipeFlickThreshold.toPx()
                    var travelled = 0f
                    var velocity = 0f
                    var lastEventMs = 0L

                    detectVerticalDragGestures(
                        onDragStart = {
                            travelled = 0f
                            velocity = 0f
                            lastEventMs = System.currentTimeMillis()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            val nowMs = System.currentTimeMillis()
                            val deltaMs = (nowMs - lastEventMs).coerceAtLeast(1L)
                            velocity = (dragAmount / deltaMs) * 1000f
                            lastEventMs = nowMs
                            travelled += dragAmount
                            change.consume()
                        },
                        onDragEnd = {
                            val distance = travelled
                            val speed = velocity
                            travelled = 0f
                            velocity = 0f

                            if (isPlayerVisible && !controller.isAnimating) {
                                val swipeUp = distance <= -distanceThresholdPx ||
                                    speed <= -flickThresholdPx
                                val swipeDown = distance >= distanceThresholdPx ||
                                    speed >= flickThresholdPx
                                when {
                                    swipeUp -> if (!controller.isOpen) controller.expand()
                                    swipeDown -> if (controller.isOpen) {
                                        controller.collapse()
                                    } else {
                                        playerViewModel.dismissAndStop()
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            travelled = 0f
                            velocity = 0f
                        }
                    )
                },
            shape = RoundedCornerShape(
                topStart = cornerRadius,
                topEnd = cornerRadius
            ),
            color = panelColor
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Collapsed layer: mini + nav
                if (progress < 0.99f) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        AnimatedVisibility(
                            visible = playerState.isVisible,
                            enter = expandVertically(
                                animationSpec = tween(280),
                                expandFrom = Alignment.Bottom
                            ) + fadeIn(animationSpec = tween(280)),
                            exit = shrinkVertically(
                                animationSpec = tween(220),
                                shrinkTowards = Alignment.Bottom
                            ) + fadeOut(animationSpec = tween(220))
                        ) {
                            MiniPlayer(
                                state = playerState,
                                onPlayPause = playerViewModel::togglePlayPause,
                                onSkipPrevious = playerViewModel::skipToPrevious,
                                onSkipNext = playerViewModel::skipToNext,
                                compactPhase = controller.compactPhase,
                                onCoverSlotBounds = { bounds ->
                                    // Only sample at rest: the slot is translated down while the
                                    // compact content fades out, and positionInRoot includes that
                                    // translation, which would drag the cover's origin mid-flight.
                                    if (controller.progress == 0f) {
                                        compactCoverRect = bounds
                                    }
                                }
                            )
                        }
                        BottomNavigationPanel(
                            selectedTab = selectedTab,
                            onTabSelected = { selectedTab = it },
                            compactPhase = controller.compactPhase,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Expanded layer: Now Playing
                if (progress > 0.02f && playerState.isVisible) {
                    NowPlayingScreen(
                        state = playerState,
                        onPlayPause = playerViewModel::togglePlayPause,
                        onSkipPrevious = playerViewModel::skipToPrevious,
                        onSkipNext = playerViewModel::skipToNext,
                        onSeek = playerViewModel::seekTo,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeatMode,
                        onSkipToQueueIndex = playerViewModel::skipToQueueIndex,
                        expandedPhase = controller.expandedPhase,
                        enableBackHandler = progress > 0.85f,
                        onClose = { controller.collapse() },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Shared cover art layer: a single visual representation that interpolates between the
        // compact and expanded slots. Both ends come from measured geometry; the computed rects
        // below are only a first-frame fallback until the layout reports its real bounds.
        if (playerState.isVisible) {
            val fallbackCompactLeft = with(density) { CoverLeftEdgeCompact.toPx() }
            val fallbackCompactTop = with(density) {
                (screenHeight - collapsedHeight + CoverTopCompact).toPx()
            }
            val fallbackCompactSide = with(density) { CoverSizeCompact.toPx() }
            val fallbackCompact = Rect(
                left = fallbackCompactLeft,
                top = fallbackCompactTop,
                right = fallbackCompactLeft + fallbackCompactSide,
                bottom = fallbackCompactTop + fallbackCompactSide
            )

            val fallbackExpandedLeft = with(density) { CoverPaddingExpanded.toPx() }
            val fallbackExpandedTop = statusBarsTop + with(density) { HandleAreaHeight.toPx() }
            val fallbackExpandedSide = with(density) {
                (screenWidth - CoverPaddingExpanded * 2).toPx()
            }
            val fallbackExpanded = Rect(
                left = fallbackExpandedLeft,
                top = fallbackExpandedTop,
                right = fallbackExpandedLeft + fallbackExpandedSide,
                bottom = fallbackExpandedTop + fallbackExpandedSide
            )

            val compact = compactCoverRect ?: fallbackCompact
            val expanded = expandedCoverRect ?: fallbackExpanded
            val coverPhase = controller.coverPhase

            val coverLeftPx = androidx.compose.ui.util.lerp(compact.left, expanded.left, coverPhase)
            val coverTopPx = androidx.compose.ui.util.lerp(compact.top, expanded.top, coverPhase)
            val coverSidePx = androidx.compose.ui.util.lerp(
                compact.width,
                expanded.width,
                coverPhase
            )
            val coverSide = with(density) { coverSidePx.toDp() }
            val coverCorner = lerp(CoverCornerCompact, CoverCornerExpanded, coverPhase)

            // One request for the whole transition, sized to the largest side the cover reaches.
            // Rebuilding it with the animated size would change Coil's cache key on every frame
            // and re-decode the same file dozens of times, which is what caused the flicker.
            val coverRequestPx = with(density) {
                (screenWidth - CoverPaddingExpanded * 2).roundToPx()
            }
            val coverFile = playerState.coverFile
            val coverRequest = remember(coverFile, coverRequestPx) {
                coverFile?.let {
                    ImageRequest.Builder(context)
                        .data(it)
                        .size(CoilSize(coverRequestPx, coverRequestPx))
                        .build()
                }
            }

            Box(
                modifier = Modifier
                    .offset(
                        x = with(density) { coverLeftPx.toDp() },
                        y = with(density) { coverTopPx.toDp() }
                    )
                    .size(coverSide)
                    .clip(RoundedCornerShape(coverCorner))
                    .background(MosichTheme.colors.e1)
                    .drawBehind {
                        // Same decoration the Now Playing placeholder used to draw, faded in with
                        // the cover phase so the expanded end looks exactly as before. Drawn
                        // behind the content, matching the original ordering.
                        val borderAlpha = CoverBorderAlpha * coverPhase
                        if (borderAlpha > 0f) {
                            val stroke = CoverStrokeWidth.toPx()
                            val inset = stroke / 2f
                            val radius = (coverCorner.toPx() - inset).coerceAtLeast(0f)
                            val path = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left = inset,
                                        top = inset,
                                        right = size.width - inset,
                                        bottom = size.height - inset,
                                        cornerRadius = CornerRadius(radius, radius)
                                    )
                                )
                            }
                            drawPath(
                                path = path,
                                color = coverBorderColor.copy(alpha = borderAlpha),
                                style = Stroke(
                                    width = stroke,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // Placeholder icon (always drawn underneath)
                Icon(
                    painter = painterResource(R.drawable.ic_music_note_filled),
                    contentDescription = null,
                    tint = MosichTheme.colors.icon.deco.e1,
                    modifier = Modifier.fillMaxSize(0.28f)
                )
                if (coverRequest != null) {
                    AsyncImage(
                        model = coverRequest,
                        contentDescription = playerState.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (isSearchOpen) {
            SearchScreen(
                onClose = { isSearchOpen = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}