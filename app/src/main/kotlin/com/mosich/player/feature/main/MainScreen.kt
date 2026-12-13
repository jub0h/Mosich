package com.mosich.player.feature.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import coil3.request.crossfade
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
import java.io.File

private val BottomPanelTopCorner = 25.dp
private val BottomPanelTopBorder = 1.dp

/** Height of the bottom navigation panel, navigation-bar insets included. Never compressed. */
private val NavigationPanelHeight = 130.dp

/** Height of the mini player row (matches TrackRow). */
private val MiniPlayerRowHeight = 72.dp

/** Duration of the mini player presence expansion and contraction, in milliseconds. */
private const val PresenceAnimMillis = 250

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

/** Duration of the crossfade between cover images on a track change, in milliseconds. */
private const val CoverCrossfadeMillis = 200

/**
 * Main screen of Mosich.
 *
 * The unified bottom panel stretches up to Now Playing, driven by a single master progress:
 * height, corners, colour, the shared cover and both content layers all derive from it.
 *
 * **Mini player presence**: a second, independent value (0 = navigation only, 1 = navigation plus
 * mini player) animates over 250 ms in both directions. The bottom surface grows by exactly the
 * mini player height, so it reads as the navigation bar stretching rather than a card landing on
 * top of it. The navigation is a bottom-anchored sibling with its full height always available, so
 * it is never compressed and never moves. The mini player row is composed at its full 72dp and
 * anchored to its final position: only the clip edge and the opacity change, so nothing inside it
 * slides or jumps when the animation ends. Retargeting an in-flight animation starts from the
 * current value, so an interrupted appearance never restarts.
 *
 * This presence is orthogonal to the Now Playing transition: `compactPhase` is 0 while the panel
 * is at rest, and the two opacities multiply instead of fighting.
 *
 * **Shared cover**: one visual layer interpolates between the compact slot and the expanded slot.
 * Both rects are measured from the real layouts, so the cover lands exactly where Now Playing
 * reserves its space instead of on a hardcoded guess. The expanded slot is measured by
 * [NowPlayingCoverSlotProbe] at full window height, which makes the destination available before
 * the transition starts and removes any mid-flight correction. The compact slot is only sampled
 * at rest, because the mini player translates its content while fading out. The layer also fades
 * with the mini player presence so it never pops in or out of the growing surface.
 *
 * **Image loading**: each cover file gets one Coil request sized to the largest side the cover
 * will ever reach, remembered per file, so the animation never issues a new request per frame.
 * On a track change the image content crossfades inside the shared layer (the old image fades
 * out while the new one fades in once decoded) without touching the layer's geometry, phases or
 * controller. The last artwork is latched only while the player is dismissing; an active track
 * without a cover always clears the latch so it never inherits the previous song's image.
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

    // Presence of the mini player, independent from the Now Playing progress.
    val presence = remember { Animatable(0f) }

    // Collapse the panel when the player is no longer visible (e.g., after dismissAndStop).
    LaunchedEffect(playerState.isVisible) {
        if (!playerState.isVisible) {
            controller.collapse()
        }
    }

    // Animate the surface towards the new visibility. Cancelling this effect leaves the Animatable
    // at its current value, so reversing mid-flight continues from there instead of snapping.
    LaunchedEffect(playerState.isVisible) {
        presence.animateTo(
            targetValue = if (playerState.isVisible) 1f else 0f,
            animationSpec = tween(
                durationMillis = PresenceAnimMillis,
                easing = FastOutSlowInEasing
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        val fullHeight = maxHeight
        val presenceFraction = presence.value
        val miniRegionHeight = MiniPlayerRowHeight * presenceFraction
        val collapsedHeight = NavigationPanelHeight + miniRegionHeight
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

        // List padding follows the same presence value, so the tab content never jumps when the
        // mini player appears or leaves. The panel still grows on top of it while expanding.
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
                // Collapsed layer: mini + nav, as two bottom-anchored siblings. A Column would
                // hand the navigation the leftover height and squeeze it while the mini player
                // grows or shrinks, which is what used to move the nav icons.
                if (progress < 0.99f) {
                    // Mini player region: only its clip edge moves. The row inside keeps its full
                    // 72dp composition height and its final position, so the cover, texts and
                    // controls never slide and never jump when the animation finishes.
                    if (presenceFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(bottom = NavigationPanelHeight)
                                .height(miniRegionHeight)
                                // The layer must wrap the clip, not follow it, or the fade would
                                // not apply to the clipped content.
                                .graphicsLayer { alpha = presenceFraction }
                                .clipToBounds()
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
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .requiredHeight(MiniPlayerRowHeight)
                            )
                        }
                    }

                    // Navigation: bottom-anchored and last, so it always has its full height
                    // available and keeps receiving touches on its own area.
                    BottomNavigationPanel(
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it },
                        compactPhase = controller.compactPhase,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    )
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
        //
        // It stays composed while the surface contracts, fading with the same presence value, so
        // the artwork never disappears before the panel that contains it.
        if (presenceFraction > 0f) {
            // The compact slot sits at a fixed distance from the bottom (navigation height plus
            // the mini player row), independent of the presence animation, so the fallback uses
            // the full height rather than the animated one.
            val fallbackCompactLeft = with(density) { CoverLeftEdgeCompact.toPx() }
            val fallbackCompactTop = with(density) {
                (screenHeight - NavigationPanelHeight - MiniPlayerRowHeight + CoverTopCompact).toPx()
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

            // The player state clears its metadata as soon as playback stops, which happens before
            // the contraction finishes. Latching the last artwork keeps the cover intact while it
            // fades instead of dropping the image and leaving the bare placeholder.
            //
            // The latch is only valid while NO track is active (currentMediaId == null, i.e. the
            // player is dismissing). When a track IS active and its cover is null, the latch is
            // cleared: a new song without artwork must show the placeholder, never the previous
            // song's cover, and a cover that is still resolving async must not flash the old image
            // either. Because this state lives inside the presence gate, it is also forgotten as
            // soon as the exit animation completes.
            var retainedCoverFile by remember { mutableStateOf<File?>(null) }
            if (playerState.coverFile != null) {
                retainedCoverFile = playerState.coverFile
            } else if (playerState.currentMediaId != null) {
                retainedCoverFile = null
            }
            val coverFile = playerState.coverFile ?: retainedCoverFile

            // One request per cover file for the whole transition, sized to the largest side the
            // cover reaches. Rebuilding it with the animated size would change Coil's cache key on
            // every frame and re-decode the same file dozens of times, which is what caused the
            // flicker.
            val coverRequestPx = with(density) {
                (screenWidth - CoverPaddingExpanded * 2).roundToPx()
            }

            Box(
                modifier = Modifier
                    .offset(
                        x = with(density) { coverLeftPx.toDp() },
                        y = with(density) { coverTopPx.toDp() }
                    )
                    .size(coverSide)
                    .graphicsLayer { alpha = presenceFraction }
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
                // Placeholder icon (always drawn underneath). Half the cover side, so it measures
                // exactly 26dp in the compact state like TrackRow and keeps scaling with the morph.
                Icon(
                    painter = painterResource(R.drawable.ic_music_note_filled),
                    contentDescription = null,
                    tint = MosichTheme.colors.icon.deco.e1,
                    modifier = Modifier.fillMaxSize(0.5f)
                )

                // Crossfade confined to the image content. The outer Box keeps owning the shared
                // geometry (position, size, corner, border), so the MiniPlayer <-> NowPlaying morph
                // is untouched: the target only changes when the cover FILE changes, never during
                // the morph. AnimatedContent keeps the previous image composed while it fades out,
                // and Coil's own crossfade fades the new one in once decoded, so a slow first
                // decode fades in smoothly instead of popping. The size transform is disabled so
                // this container can never resize mid-morph.
                AnimatedContent(
                    targetState = coverFile,
                    transitionSpec = {
                        (fadeIn(
                            animationSpec = tween(durationMillis = CoverCrossfadeMillis)
                        ) togetherWith fadeOut(
                            animationSpec = tween(durationMillis = CoverCrossfadeMillis)
                        )) using null
                    },
                    contentAlignment = Alignment.Center,
                    label = "coverCrossfade",
                    modifier = Modifier.fillMaxSize()
                ) { file ->
                    val coverRequest = remember(file, coverRequestPx) {
                        file?.let {
                            ImageRequest.Builder(context)
                                .data(it)
                                .size(CoilSize(coverRequestPx, coverRequestPx))
                                .crossfade(CoverCrossfadeMillis)
                                .build()
                        }
                    }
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
        }

        if (isSearchOpen) {
            SearchScreen(
                onClose = { isSearchOpen = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}