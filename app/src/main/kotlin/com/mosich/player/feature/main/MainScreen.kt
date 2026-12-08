package com.mosich.player.feature.main

import com.mosich.player.core.designsystem.theme.MosichTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mosich.player.feature.main.components.BottomNavigationPanel
import com.mosich.player.feature.playback.ui.MiniPlayer
import com.mosich.player.feature.playback.ui.NowPlayingScreen
import com.mosich.player.feature.playback.ui.PlayerViewModel
import com.mosich.player.feature.search.SearchScreen
import com.mosich.player.feature.tabs.albums.AlbumsScreen
import com.mosich.player.feature.tabs.artists.ArtistsScreen
import com.mosich.player.feature.tabs.home.HomeScreen
import com.mosich.player.feature.tabs.playlist.PlaylistScreen
import com.mosich.player.feature.tabs.tracks.TracksScreen

private val BottomPanelTopCorner = 25.dp
private val BottomPanelTopBorder = 1.dp
private val PanelAnimMs = 420

/**
 * Main screen of Mosich.
 *
 * The unified bottom panel **stretches** up to Now Playing:
 * - Same Surface: height, corners and color animate together.
 * - Mini + nav fade out; Now Playing content appears.
 * - It's not a separate overlay: it's the panel that grows.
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
    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }

    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val panelBorderColor = MosichTheme.colors.border.deco.surface
    val surfaceVariant = MosichTheme.colors.surface
    val backgroundColor = MosichTheme.colors.bg

    LaunchedEffect(playerState.isVisible) {
        if (!playerState.isVisible) isNowPlayingOpen = false
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        val fullHeight = maxHeight
        val collapsedHeight = if (playerState.isVisible) 194.dp else 130.dp
        val targetHeight =
            if (isNowPlayingOpen && playerState.isVisible) fullHeight else collapsedHeight

        val animatedHeight by animateDpAsState(
            targetValue = targetHeight,
            animationSpec = tween(PanelAnimMs, easing = FastOutSlowInEasing),
            label = "panelHeight"
        )

        val expandFraction = if (fullHeight > collapsedHeight) {
            ((animatedHeight - collapsedHeight) / (fullHeight - collapsedHeight))
                .coerceIn(0f, 1f)
        } else {
            0f
        }

        val cornerRadius by animateDpAsState(
            targetValue = if (isNowPlayingOpen) 0.dp else BottomPanelTopCorner,
            animationSpec = tween(PanelAnimMs, easing = FastOutSlowInEasing),
            label = "panelCorner"
        )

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
                HomeScreen(isObscured = { isNowPlayingOpen || isSearchOpen })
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

        // Single panel that stretches
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(animatedHeight)
                .drawWithContent {
                    drawContent()
                    // Top border only while not full screen
                    if (expandFraction < 0.92f) {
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
                },
            shape = RoundedCornerShape(
                topStart = cornerRadius,
                topEnd = cornerRadius
            ),
            // surfaceVariant → background (#000 in dark) when expanding
            color = androidx.compose.ui.graphics.lerp(
                surfaceVariant,
                backgroundColor,
                expandFraction
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Collapsed layer: mini + nav (fades when going up)
                if (expandFraction < 0.99f) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .graphicsLayer {
                                alpha = (1f - expandFraction * 1.4f).coerceIn(0f, 1f)
                            }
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
                                onDismiss = playerViewModel::dismissAndStop,
                                onExpand = { isNowPlayingOpen = true }
                            )
                        }
                        BottomNavigationPanel(
                            selectedTab = selectedTab,
                            onTabSelected = { selectedTab = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Expanded layer: Now Playing (appears with the stretch)
                if (expandFraction > 0.02f && playerState.isVisible) {
                    NowPlayingScreen(
                        state = playerState,
                        onClose = { isNowPlayingOpen = false },
                        onPlayPause = playerViewModel::togglePlayPause,
                        onSkipPrevious = playerViewModel::skipToPrevious,
                        onSkipNext = playerViewModel::skipToNext,
                        onSeek = playerViewModel::seekTo,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeatMode,
                        onSkipToQueueIndex = playerViewModel::skipToQueueIndex,
                        expandProgress = expandFraction,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = ((expandFraction - 0.15f) / 0.55f).coerceIn(0f, 1f)
                            }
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