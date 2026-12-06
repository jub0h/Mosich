package com.mossich.player.feature.main

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import com.mossich.player.feature.main.components.BottomNavigationPanel
import com.mossich.player.feature.main.components.TopActionBar
import com.mossich.player.feature.playback.ui.MiniPlayer
import com.mossich.player.feature.playback.ui.NowPlayingScreen
import com.mossich.player.feature.playback.ui.PlayerViewModel
import com.mossich.player.feature.search.SearchScreen
import com.mossich.player.feature.tabs.albums.AlbumsScreen
import com.mossich.player.feature.tabs.artists.ArtistsScreen
import com.mossich.player.feature.tabs.home.HomeScreen
import com.mossich.player.feature.tabs.playlist.PlaylistScreen
import com.mossich.player.feature.tabs.tracks.TracksScreen

private val BottomPanelTopCorner = 25.dp
private val BottomPanelTopBorder = 1.dp
private val PanelAnimMs = 420

/**
 * Main screen of Mossich.
 *
 * The unified bottom panel **stretches** up to Now Playing:
 * - Same Surface: height, corners and color animate together.
 * - Mini + nav fade out; Now Playing content appears.
 * - It's not a separate overlay: it's the panel that grows (as in the reference video).
 */
@Composable
fun MainScreen(
    playerViewModel: PlayerViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableStateOf(NavTab.HOME) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }

    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val panelBorderColor = MossichTheme.colors.border.deco.surface
    val surfaceVariant = MossichTheme.colors.surface
    val backgroundColor = MossichTheme.colors.bg

    LaunchedEffect(playerState.isVisible) {
        if (!playerState.isVisible) isNowPlayingOpen = false
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .statusBarsPadding()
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
            when (tab) {
                NavTab.HOME -> HomeScreen()
                NavTab.TRACKS -> TracksScreen()
                NavTab.ALBUMS -> AlbumsScreen()
                NavTab.ARTISTS -> ArtistsScreen()
                NavTab.PLAYLISTS -> PlaylistScreen()
            }
        }

        val topBarAlpha by animateFloatAsState(
            targetValue = if (expandFraction > 0.25f) 0f else 1f,
            animationSpec = tween(220),
            label = "topBarAlpha"
        )
        if (topBarAlpha > 0.01f) {
            TopActionBar(
                onSearchClick = { isSearchOpen = true },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .graphicsLayer { alpha = topBarAlpha }
            )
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