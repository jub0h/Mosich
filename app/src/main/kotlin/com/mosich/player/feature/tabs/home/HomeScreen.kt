package com.mosich.player.feature.tabs.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.core.designsystem.theme.screenTitle
import com.mosich.player.core.model.Album
import com.mosich.player.core.model.Song
import com.mosich.player.feature.tabs.albums.components.AlbumCard
import com.mosich.player.feature.tabs.home.components.HomeArtistCard
import com.mosich.player.feature.tabs.home.components.HomeBrandHeader
import com.mosich.player.feature.tabs.home.components.HomeHeaderHeight
import com.mosich.player.feature.tabs.home.components.HomeHeroCarousel
import com.mosich.player.feature.tabs.home.components.HomeRecentTrackRow
import com.mosich.player.feature.tabs.home.components.HomeSectionHeader
import com.mosich.player.feature.tabs.home.components.StatsPanel
import com.mosich.player.feature.tabs.home.components.homeHeroHeight
import java.io.File

/** Same bottom padding as AlbumsScreen (GridBottomPadding). */
private val HomeBottomPadding = 8.dp

/**
 * Horizontal insets of the Home sections.
 *
 * They live on each item instead of the LazyColumn's content padding so the hero can run edge to
 * edge while the sections keep their current alignment.
 */
private val HomeSectionStartPadding = 24.dp
private val HomeSectionEndPadding = 20.dp

/**
 * Home is being redesigned UI-first: the layout lands before the playback wiring, so every Home
 * action is deliberately inert for now and routed through this single declaration. The wiring
 * phase replaces these call sites with real callbacks; nothing here is waiting on a hidden
 * implementation.
 */
private val InertAction: () -> Unit = {}

/**
 * Home tab of Mosich.
 *
 * The hero runs under the status bar and the brand header floats over it, so the screen title lives
 * in the header once the hero has scrolled away. The in-list title is only kept when there is no
 * hero, where the header never leaves the mark.
 *
 * @param modifier Optional Compose modifier.
 * @param isObscured Whether another surface currently covers Home, read at call time, so the hero
 *   stops turning the carousel behind it.
 * @param viewModel Home ViewModel.
 */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    isObscured: () -> Boolean = { false },
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val heroItems by viewModel.heroItems.collectAsStateWithLifecycle()
    val backgroundColor = MosichTheme.colors.bg
    val screenTitleColor = MosichTheme.colors.text.primary
    val titleColor = MosichTheme.colors.text.primary

    val formattedTime = formatPlayedTime(uiState.totalStats.totalPlayedMs)
    val playsLabel = stringResource(R.string.home_total_plays)
    val completedLabel = stringResource(R.string.home_completed_plays)
    val timeLabel = stringResource(R.string.home_hours_listened)

    val listState = rememberLazyListState()
    val hasHero = heroItems.isNotEmpty()

    // The hero leaves the screen over its own height. Once it is no longer the first visible item
    // it has fully gone, whatever the list scrolled afterwards. Without a hero there is nothing to
    // scroll away, so the header stays on the mark.
    val heroHeight = homeHeroHeight()
    val collapseDistancePx = with(LocalDensity.current) { heroHeight.toPx() }
    val heroScrollProgressState = remember(collapseDistancePx, hasHero) {
        derivedStateOf {
            if (!hasHero || collapseDistancePx <= 0f) {
                0f
            } else {
                val offset = if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    collapseDistancePx
                }
                (offset / collapseDistancePx).coerceIn(0f, 1f)
            }
        }
    }
    // Keyed on the state itself so a configuration change never leaves the provider reading a
    // stale distance, and read at call time so scrolling does not recompose Home.
    val heroScrollProgressProvider: () -> Float = remember(heroScrollProgressState) {
        { heroScrollProgressState.value }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = HomeBottomPadding),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            if (hasHero) {
                item(key = "hero") {
                    HomeHeroCarousel(
                        items = heroItems,
                        coverFileOf = viewModel::coverFile,
                        onActionClick = InertAction,
                        heroScrollProgress = heroScrollProgressProvider,
                        isObscured = isObscured
                    )
                }
            }

            item(key = "header_stats") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = HomeSectionStartPadding,
                            end = HomeSectionEndPadding,
                            top = if (hasHero) 0.dp else HomeHeaderHeight
                        )
                ) {
                    // With a hero, the header already carries this title once it scrolls away.
                    if (!hasHero) {
                        Text(
                            text = stringResource(R.string.home_screen_placeholder),
                            style = screenTitle(),
                            color = screenTitleColor
                        )
                    }

                    Text(
                        text = stringResource(R.string.home_your_activity),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = titleColor,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    StatsPanel(
                        stats = uiState.totalStats,
                        formattedTime = formattedTime,
                        totalPlaysLabel = playsLabel,
                        completedLabel = completedLabel,
                        timeLabel = timeLabel
                    )
                }
            }

            if (uiState.recentlyPlayed.isNotEmpty()) {
                item(key = "recent") {
                    RecentlyPlayedSection(
                        songs = uiState.recentlyPlayed,
                        coverFileOf = viewModel::coverFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = HomeSectionStartPadding,
                                end = HomeSectionEndPadding
                            )
                    )
                }
            }

            if (uiState.recentArtists.isNotEmpty()) {
                item(key = "artists") {
                    ArtistsSection(
                        artists = uiState.recentArtists,
                        artistImageFileOf = viewModel::artistImageFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = HomeSectionStartPadding,
                                end = HomeSectionEndPadding
                            )
                    )
                }
            }

            if (uiState.recentAlbums.isNotEmpty()) {
                item(key = "albums") {
                    AlbumsGridSection(
                        albums = uiState.recentAlbums,
                        coverFileOf = viewModel::coverFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = HomeSectionStartPadding,
                                end = HomeSectionEndPadding
                            )
                    )
                }
            }

            if (uiState.songCount == 0 && uiState.totalStats.totalPlays == 0) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.home_no_stats),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MosichTheme.colors.text.secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = HomeSectionStartPadding,
                                end = HomeSectionEndPadding,
                                top = 32.dp,
                                bottom = 32.dp
                            )
                    )
                }
            }
        }

        HomeBrandHeader(
            progress = heroScrollProgressProvider,
            overArtwork = hasHero,
            modifier = Modifier.align(Alignment.TopStart)
        )
    }
}

@Composable
private fun RecentlyPlayedSection(
    songs: List<Song>,
    coverFileOf: (String) -> File?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HomeSectionHeader(
            title = stringResource(R.string.home_recently_played),
            showSeeAll = false
        )
        songs.forEach { song ->
            HomeRecentTrackRow(
                title = song.title,
                artist = song.artist,
                coverFile = song.path.takeIf { it.isNotBlank() }?.let { coverFileOf(it) },
                onClick = InertAction,
                onMoreClick = InertAction
            )
        }
    }
}

@Composable
private fun ArtistsSection(
    artists: List<String>,
    artistImageFileOf: (String) -> File?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeSectionHeader(
            title = stringResource(R.string.home_your_artists),
            showSeeAll = true,
            onSeeAllClick = InertAction
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(
                items = artists,
                key = { "artist-$it" }
            ) { name ->
                HomeArtistCard(
                    artistName = name,
                    imageFile = artistImageFileOf(name),
                    onClick = InertAction
                )
            }
        }
    }
}

@Composable
private fun AlbumsGridSection(
    albums: List<Album>,
    coverFileOf: (String) -> File?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        HomeSectionHeader(
            title = stringResource(R.string.home_albums),
            showSeeAll = true,
            onSeeAllClick = InertAction
        )
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            albums.chunked(2).forEach { rowAlbums ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    rowAlbums.forEach { album ->
                        AlbumCard(
                            title = album.title,
                            artist = album.artist,
                            year = album.year,
                            trackCount = album.trackCount,
                            coverFile = album.coverPath?.let { coverFileOf(it) },
                            onClick = InertAction,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowAlbums.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun formatPlayedTime(playedMs: Long): String {
    val totalMinutes = playedMs / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        stringResource(R.string.home_hours_minutes_format, hours.toInt(), minutes.toInt())
    } else {
        stringResource(R.string.home_only_minutes_format, minutes.toInt())
    }
}