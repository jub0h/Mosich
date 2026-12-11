package com.mosich.player.feature.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.main.components.BottomNavigationPanel
import com.mosich.player.feature.playback.ui.MiniPlayer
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

/**
 * Main screen of Mosich.
 *
 * The unified bottom panel **stretches** up to Now Playing:
 * - Same Surface: height, corners and color are driven by the transition controller's progress.
 * - Mini + nav fade out; Now Playing content appears.
 * - It's not a separate overlay: it's the panel that grows.
 * - A shared cover art layer interpolates between the compact and expanded positions, ensuring
 *   a continuous visual transition without crossfading between two separate images.
 *
 * **Gestures**: a single centralized gesture system on the Surface handles taps and vertical
 * drags. Buttons inside MiniPlayer and NowPlayingScreen consume their own tap events, so they
 * do not trigger the expand/collapse transition.
 *
 * **Insets**: the shell draws edge to edge and does not inset itself. Each piece takes what it
 * needs, so Home can run its hero under the status bar and Tracks can put its pinned title at the
 * same height, while the remaining tabs, the search overlay and Now Playing keep their content
 * below it. Now Playing applies its own status and navigation bar insets, so the expanded panel
 * covers the whole window without pushing its content up.
 *
 * **Top bar**: removed by the redesign. Home carries its own brand header and Tracks its own pinned
 * header; the remaining tabs show their title inside their own scroll.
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
    val density = LocalDensity.current

    // Collapse the panel when the player is no longer visible (e.g., after dismissAndStop).
    LaunchedEffect(playerState.isVisible) {
        if (!playerState.isVisible) {
            controller.collapse()
        }
    }

    // Gesture state for velocity calculation during drags.
    var lastDragTime by remember { mutableLongStateOf(0L) }
    var lastVelocityY by remember { mutableFloatStateOf(0f) }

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

        // Single panel that stretches, driven by the transition controller.
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(panelHeight)
                .drawWithContent {
                    drawContent()
                    // Top border only while not full screen
                    if (progress < 0.92f) {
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
                            color = panelBorderColor,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                // Tap gesture: expand when collapsed.
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (controller.progress < 0.5f && playerState.isVisible) {
                                controller.expand()
                            }
                        }
                    )
                }
                // Drag gesture: follow the finger and settle on release.
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { _ ->
                            lastDragTime = System.currentTimeMillis()
                            lastVelocityY = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                            val currentTime = System.currentTimeMillis()
                            val deltaTime = (currentTime - lastDragTime).coerceAtLeast(1L)
                            lastVelocityY = (dragAmount / deltaTime) * 1000f
                            lastDragTime = currentTime
                            controller.onDrag(dragAmount)
                        },
                        onDragEnd = {
                            controller.onDragEnd(lastVelocityY)
                        },
                        onDragCancel = {
                            controller.onDragEnd(0f)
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
                                compactPhase = controller.compactPhase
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

        // Shared cover art layer: a single visual representation that interpolates between
        // the compact (mini player) and expanded (Now Playing) positions. This ensures a
        // continuous transition without crossfading between two separate images.
        if (playerState.isVisible) {
            // Compact rect: 52x52dp at the mini player's cover position.
            val compactLeft = CoverLeftEdgeCompact
            val compactTop = screenHeight - collapsedHeight + CoverTopCompact
            val compactSize = CoverSizeCompact

            // Expanded rect: full-width square in the Now Playing top zone.
            val expandedLeft = CoverPaddingExpanded
            val expandedTop = with(density) { statusBarsTop.toDp() } + HandleAreaHeight
            val expandedSize = screenWidth - (CoverPaddingExpanded * 2)

            // Interpolate based on cover phase.
            val coverLeft = lerp(compactLeft, expandedLeft, controller.coverPhase)
            val coverTop = lerp(compactTop, expandedTop, controller.coverPhase)
            val coverSize = lerp(compactSize, expandedSize, controller.coverPhase)
            val coverCorner = lerp(CoverCornerCompact, CoverCornerExpanded, controller.coverPhase)

            Box(
                modifier = Modifier
                    .padding(start = coverLeft, top = coverTop)
                    .size(coverSize)
                    .clip(RoundedCornerShape(coverCorner))
                    .background(MosichTheme.colors.e1),
                contentAlignment = Alignment.Center
            ) {
                // Placeholder icon (always drawn underneath)
                Icon(
                    painter = painterResource(R.drawable.ic_music_note_filled),
                    contentDescription = null,
                    tint = MosichTheme.colors.icon.deco.e1,
                    modifier = Modifier.fillMaxSize(0.28f)
                )
                // Cover image
                if (playerState.coverFile != null) {
                    val coverSizePx = with(density) { coverSize.roundToPx() }
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(playerState.coverFile)
                            .size(CoilSize(coverSizePx, coverSizePx))
                            .build(),
                        contentDescription = playerState.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(coverCorner))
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